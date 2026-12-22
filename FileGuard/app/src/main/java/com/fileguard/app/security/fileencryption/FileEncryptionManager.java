package com.fileguard.app.security.fileencryption;

import android.content.Context;
import android.net.Uri;
import android.webkit.MimeTypeMap;

import androidx.documentfile.provider.DocumentFile;

import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.utils.AppLogger;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Service manager executing end-to-end file encryption workflow for both
 * direct internal browser filesystem paths (file://) and Storage Access Framework (content://).
 *
 * Preserves the existing FileCryptoEngine, Argon2id key derivation, and .fgenc binary format.
 * Uses temporary staging so failed or cancelled operations never leave corrupt outputs
 * or overwrite existing files, and never deletes the original source file.
 */
public class FileEncryptionManager {

    private static final String TAG = "FileEncryptionManager";
    private static final int COPY_BUFFER_SIZE = 64 * 1024;

    public static EncryptionResult encryptFile(Context context, Uri sourceUri, Uri destinationFolderUri,
                                               String customOutputName, char[] password,
                                               AtomicBoolean cancelFlag, FileCryptoEngine.ProgressListener listener) {
        return encryptFile(context, sourceUri, destinationFolderUri, customOutputName, false, password, cancelFlag, listener);
    }

    public static EncryptionResult encryptFile(Context context, Uri sourceUri, Uri destinationFolderUri,
                                               String customOutputName, boolean overwriteExisting,
                                               char[] password, AtomicBoolean cancelFlag,
                                               FileCryptoEngine.ProgressListener listener) {
        long startTime = System.currentTimeMillis();
        if (context == null || sourceUri == null || destinationFolderUri == null || password == null || password.length == 0) {
            return new EncryptionResult(false, null, "", 0, 0, "Invalid input parameters");
        }

        FileEncryptionRepository repository = getRepositorySafe(context);
        String sourceName = "file";
        String mimeType = "application/octet-stream";
        long sourceSize = 0;
        File tempStagingFile = null;
        File siblingPartFile = null;
        DocumentFile createdSafFile = null;

        try {
            // 1. Inspect source file (support both file:// and content://)
            if (isFileUri(sourceUri)) {
                File sourceFile = new File(sourceUri.getPath());
                if (!sourceFile.exists() || !sourceFile.canRead()) {
                    logSafe(repository, sourceFile.getName(), "", "ENCRYPT", 0, "FAILED", startTime, "Source file unavailable or unreadable");
                    return new EncryptionResult(false, null, sourceFile.getName(), 0, System.currentTimeMillis() - startTime, "Selected source file cannot be read.");
                }
                if (sourceFile.isDirectory()) {
                    logSafe(repository, sourceFile.getName(), "", "ENCRYPT", 0, "FAILED", startTime, "Folders cannot be encrypted directly");
                    return new EncryptionResult(false, null, sourceFile.getName(), 0, System.currentTimeMillis() - startTime, "Folders cannot be selected. Please choose a single file.");
                }
                sourceName = sourceFile.getName();
                sourceSize = sourceFile.length();
                mimeType = resolveMimeType(sourceFile);
            } else {
                DocumentFile sourceDoc = DocumentFile.fromSingleUri(context, sourceUri);
                if (sourceDoc != null) {
                    if (sourceDoc.isDirectory()) {
                        return new EncryptionResult(false, null, sourceDoc.getName(), 0, System.currentTimeMillis() - startTime, "Folders cannot be selected. Please choose a single file.");
                    }
                    if (sourceDoc.getName() != null) sourceName = sourceDoc.getName();
                    if (sourceDoc.getType() != null) mimeType = sourceDoc.getType();
                    sourceSize = sourceDoc.length();
                }
            }

            String targetFileName = CryptoWorkflowHelper.buildProposedEncryptedFileName(sourceName, customOutputName);

            // 2. Stage encrypted output into private cache temp file first
            File cacheDir = context.getCacheDir() != null ? context.getCacheDir() : new File(System.getProperty("java.io.tmpdir", "."));
            tempStagingFile = File.createTempFile("fg_enc_", ".tmp", cacheDir);

            try (InputStream in = openInputStream(context, sourceUri);
                 OutputStream tempOut = new FileOutputStream(tempStagingFile)) {
                if (in == null) {
                    cleanFile(tempStagingFile);
                    logSafe(repository, sourceName, targetFileName, "ENCRYPT", sourceSize, "FAILED", startTime, "Cannot open input stream");
                    return new EncryptionResult(false, null, targetFileName, 0, System.currentTimeMillis() - startTime, "Failed to open source file stream.");
                }

                EncryptionResult cryptoResult = FileCryptoEngine.encrypt(
                        context, in, tempOut, sourceSize, password, sourceName, mimeType, cancelFlag, listener
                );

                if (cancelFlag != null && cancelFlag.get()) {
                    cleanFile(tempStagingFile);
                    logSafe(repository, sourceName, targetFileName, "ENCRYPT", sourceSize, "CANCELLED", startTime, "Encryption cancelled by user");
                    return new EncryptionResult(false, null, targetFileName, 0, System.currentTimeMillis() - startTime, "Encryption cancelled by user");
                }

                if (!cryptoResult.isSuccess()) {
                    cleanFile(tempStagingFile);
                    logSafe(repository, sourceName, targetFileName, "ENCRYPT", sourceSize, "FAILED", startTime, cryptoResult.getErrorMessage());
                    return new EncryptionResult(false, null, targetFileName, 0, cryptoResult.getDurationMillis(), cryptoResult.getErrorMessage());
                }

                long encryptedBytes = tempStagingFile.length();

                // 3. Publish staged ciphertext to destination (file:// or content:// SAF)
                if (isFileUri(destinationFolderUri)) {
                    File destDir = new File(destinationFolderUri.getPath());
                    if (!destDir.exists() || !destDir.isDirectory() || !destDir.canWrite()) {
                        cleanFile(tempStagingFile);
                        logSafe(repository, sourceName, targetFileName, "ENCRYPT", sourceSize, "FAILED", startTime, "Cannot write to destination directory");
                        return new EncryptionResult(false, null, targetFileName, 0, System.currentTimeMillis() - startTime, "Cannot write to destination folder.");
                    }

                    File targetFile = new File(destDir, targetFileName);
                    if (targetFile.exists() && !overwriteExisting) {
                        cleanFile(tempStagingFile);
                        logSafe(repository, sourceName, targetFileName, "ENCRYPT", sourceSize, "FAILED", startTime, "Destination file already exists");
                        return new EncryptionResult(false, null, targetFileName, 0, System.currentTimeMillis() - startTime, "A file named '" + targetFileName + "' already exists.");
                    }

                    siblingPartFile = new File(destDir, "." + targetFileName + ".fgpart_" + System.currentTimeMillis());
                    copyFileWithCancel(tempStagingFile, siblingPartFile, cancelFlag);
                    if (cancelFlag != null && cancelFlag.get()) {
                        cleanFile(siblingPartFile);
                        cleanFile(tempStagingFile);
                        logSafe(repository, sourceName, targetFileName, "ENCRYPT", sourceSize, "CANCELLED", startTime, "Encryption cancelled by user");
                        return new EncryptionResult(false, null, targetFileName, 0, System.currentTimeMillis() - startTime, "Encryption cancelled by user");
                    }

                    if (!replaceAtomically(siblingPartFile, targetFile, overwriteExisting)) {
                        cleanFile(siblingPartFile);
                        cleanFile(tempStagingFile);
                        logSafe(repository, sourceName, targetFileName, "ENCRYPT", sourceSize, "FAILED", startTime, "Failed publishing encrypted file");
                        return new EncryptionResult(false, null, targetFileName, 0, System.currentTimeMillis() - startTime, "Failed to save encrypted file to destination.");
                    }
                    siblingPartFile = null;
                    cleanFile(tempStagingFile);

                    logSafe(repository, sourceName, targetFileName, "ENCRYPT", sourceSize, "SUCCESS", startTime, null);
                    return new EncryptionResult(true, Uri.fromFile(targetFile), targetFileName, encryptedBytes, System.currentTimeMillis() - startTime, null);
                } else {
                    DocumentFile destDir = DocumentFile.fromTreeUri(context, destinationFolderUri);
                    if (destDir == null || !destDir.canWrite()) {
                        cleanFile(tempStagingFile);
                        logSafe(repository, sourceName, targetFileName, "ENCRYPT", sourceSize, "FAILED", startTime, "Cannot write to destination directory");
                        return new EncryptionResult(false, null, targetFileName, 0, System.currentTimeMillis() - startTime, "Cannot write to destination folder.");
                    }

                    DocumentFile existing = findChildByExactName(destDir, targetFileName);
                    if (existing != null && !overwriteExisting) {
                        cleanFile(tempStagingFile);
                        logSafe(repository, sourceName, targetFileName, "ENCRYPT", sourceSize, "FAILED", startTime, "Destination file already exists");
                        return new EncryptionResult(false, null, targetFileName, 0, System.currentTimeMillis() - startTime, "A file named '" + targetFileName + "' already exists.");
                    }

                    if (existing != null && overwriteExisting) {
                        if (!existing.delete()) {
                            cleanFile(tempStagingFile);
                            logSafe(repository, sourceName, targetFileName, "ENCRYPT", sourceSize, "FAILED", startTime, "Could not replace existing destination file");
                            return new EncryptionResult(false, null, targetFileName, 0, System.currentTimeMillis() - startTime, "Could not replace existing file.");
                        }
                    }

                    createdSafFile = destDir.createFile("application/octet-stream", targetFileName);
                    if (createdSafFile == null) {
                        cleanFile(tempStagingFile);
                        logSafe(repository, sourceName, targetFileName, "ENCRYPT", sourceSize, "FAILED", startTime, "Failed creating destination file");
                        return new EncryptionResult(false, null, targetFileName, 0, System.currentTimeMillis() - startTime, "Failed to create destination file.");
                    }

                    try (InputStream stagedIn = new FileInputStream(tempStagingFile);
                         OutputStream finalOut = context.getContentResolver().openOutputStream(createdSafFile.getUri())) {
                        if (finalOut == null) {
                            throw new IllegalStateException("Failed to open destination output stream");
                        }
                        copyStreamWithCancel(stagedIn, finalOut, cancelFlag);
                        finalOut.flush();
                    }

                    if (cancelFlag != null && cancelFlag.get()) {
                        createdSafFile.delete();
                        cleanFile(tempStagingFile);
                        logSafe(repository, sourceName, targetFileName, "ENCRYPT", sourceSize, "CANCELLED", startTime, "Encryption cancelled by user");
                        return new EncryptionResult(false, null, targetFileName, 0, System.currentTimeMillis() - startTime, "Encryption cancelled by user");
                    }

                    Uri finalUri = createdSafFile.getUri();
                    String finalName = createdSafFile.getName() != null ? createdSafFile.getName() : targetFileName;
                    createdSafFile = null;
                    cleanFile(tempStagingFile);

                    logSafe(repository, sourceName, finalName, "ENCRYPT", sourceSize, "SUCCESS", startTime, null);
                    return new EncryptionResult(true, finalUri, finalName, encryptedBytes, System.currentTimeMillis() - startTime, null);
                }
            }
        } catch (Exception e) {
            cleanFile(tempStagingFile);
            cleanFile(siblingPartFile);
            if (createdSafFile != null) {
                try {
                    createdSafFile.delete();
                } catch (Exception ignored) {
                }
            }
            AppLogger.e(TAG, "File encryption failed", e);
            logSafe(repository, sourceName, "", "ENCRYPT", sourceSize, "FAILED", startTime, e.getMessage());
            return new EncryptionResult(false, null, sourceName, 0, System.currentTimeMillis() - startTime, "Error: " + e.getMessage());
        }
    }

    public static boolean outputExists(Context context, Uri destinationFolderUri, String fileName) {
        if (context == null || destinationFolderUri == null || fileName == null || fileName.trim().isEmpty()) {
            return false;
        }
        String safeName = fileName.trim();
        try {
            if (isFileUri(destinationFolderUri)) {
                File destDir = new File(destinationFolderUri.getPath());
                return new File(destDir, safeName).exists();
            }
            DocumentFile destDir = DocumentFile.fromTreeUri(context, destinationFolderUri);
            if (destDir == null) return false;
            return findChildByExactName(destDir, safeName) != null;
        } catch (Exception e) {
            AppLogger.w(TAG, "Error checking output conflict: " + e.getMessage());
            return false;
        }
    }

    public static boolean isDestinationWritable(Context context, Uri destinationFolderUri) {
        if (context == null || destinationFolderUri == null) return false;
        try {
            if (isFileUri(destinationFolderUri)) {
                File dir = new File(destinationFolderUri.getPath());
                return dir.exists() && dir.isDirectory() && dir.canWrite();
            }
            DocumentFile doc = DocumentFile.fromTreeUri(context, destinationFolderUri);
            return doc != null && doc.isDirectory() && doc.canWrite();
        } catch (Exception e) {
            return false;
        }
    }

    static boolean isFileUri(Uri uri) {
        return uri != null && "file".equalsIgnoreCase(uri.getScheme()) && uri.getPath() != null;
    }

    static InputStream openInputStream(Context context, Uri uri) throws Exception {
        if (isFileUri(uri)) {
            return new FileInputStream(new File(uri.getPath()));
        }
        return context.getContentResolver().openInputStream(uri);
    }

    static DocumentFile findChildByExactName(DocumentFile dir, String name) {
        if (dir == null || name == null) return null;
        DocumentFile[] children = dir.listFiles();
        if (children == null) return null;
        for (DocumentFile child : children) {
            if (child != null && name.equals(child.getName())) {
                return child;
            }
        }
        return null;
    }

    static void copyFileWithCancel(File source, File target, AtomicBoolean cancelFlag) throws Exception {
        try (InputStream in = new FileInputStream(source);
             OutputStream out = new FileOutputStream(target)) {
            copyStreamWithCancel(in, out, cancelFlag);
            out.flush();
        }
    }

    static void copyStreamWithCancel(InputStream in, OutputStream out, AtomicBoolean cancelFlag) throws Exception {
        byte[] buffer = new byte[COPY_BUFFER_SIZE];
        int read;
        while ((read = in.read(buffer)) != -1) {
            if (cancelFlag != null && cancelFlag.get()) {
                return;
            }
            out.write(buffer, 0, read);
        }
    }

    static boolean replaceAtomically(File partFile, File targetFile, boolean overwriteExisting) {
        if (targetFile.exists()) {
            if (!overwriteExisting) {
                return false;
            }
            File backup = new File(targetFile.getParentFile(), "." + targetFile.getName() + ".bak_" + System.currentTimeMillis());
            boolean backedUp = targetFile.renameTo(backup);
            if (!backedUp && !targetFile.delete()) {
                return false;
            }
            if (partFile.renameTo(targetFile)) {
                if (backedUp) {
                    backup.delete();
                }
                return true;
            } else {
                // Restore original file if rename failed
                if (backedUp) {
                    backup.renameTo(targetFile);
                }
                return false;
            }
        }
        return partFile.renameTo(targetFile);
    }

    static void cleanFile(File file) {
        if (file != null && file.exists()) {
            try {
                file.delete();
            } catch (Exception ignored) {
            }
        }
    }

    static String resolveMimeType(File file) {
        if (file == null || file.isDirectory()) return "inode/directory";
        String name = file.getName();
        int dot = name.lastIndexOf('.');
        if (dot >= 0 && dot < name.length() - 1) {
            String ext = name.substring(dot + 1).toLowerCase(Locale.ROOT);
            try {
                String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
                if (mime != null && !mime.isEmpty()) {
                    return mime;
                }
            } catch (Exception ignored) {
            }
        }
        return "application/octet-stream";
    }

    static FileEncryptionRepository getRepositorySafe(Context context) {
        try {
            return new FileEncryptionRepositoryImpl(DatabaseHelper.getInstance(context));
        } catch (Exception e) {
            return null;
        }
    }

    static void logSafe(FileEncryptionRepository repository, String sourceName, String destName,
                        String opType, long sizeBytes, String status, long startedAt, String errorCode) {
        if (repository == null) return;
        try {
            repository.logOperation(sourceName, destName, opType, sizeBytes, "AES-256-GCM", 1, status, startedAt, System.currentTimeMillis(), errorCode);
        } catch (Exception e) {
            AppLogger.w(TAG, "Unable to log operation history: " + e.getMessage());
        }
    }
}
