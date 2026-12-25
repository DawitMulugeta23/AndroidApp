package com.fileguard.app.security.fileencryption;

import android.content.Context;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.provider.DocumentsContract;
import android.webkit.MimeTypeMap;

import androidx.documentfile.provider.DocumentFile;

import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.services.FileOperationService;
import com.fileguard.app.utils.AppLogger;
import com.fileguard.app.utils.PermissionManager;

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
 * or overwrite existing files. Optionally deletes the original source file strictly AFTER
 * the encrypted .fgenc output is completely written and verified at its destination.
 */
public class FileEncryptionManager {

    private static final String TAG = "FileEncryptionManager";
    private static final int COPY_BUFFER_SIZE = 64 * 1024;

    public static EncryptionResult encryptFile(Context context, Uri sourceUri, Uri destinationFolderUri,
                                               String customOutputName, char[] password,
                                               AtomicBoolean cancelFlag, FileCryptoEngine.ProgressListener listener) {
        return encryptFile(context, sourceUri, destinationFolderUri, customOutputName, false, false, password, cancelFlag, listener);
    }

    public static EncryptionResult encryptFile(Context context, Uri sourceUri, Uri destinationFolderUri,
                                               String customOutputName, boolean overwriteExisting,
                                               char[] password, AtomicBoolean cancelFlag,
                                               FileCryptoEngine.ProgressListener listener) {
        return encryptFile(context, sourceUri, destinationFolderUri, customOutputName, overwriteExisting, false, password, cancelFlag, listener);
    }

    public static EncryptionResult encryptFile(Context context, Uri sourceUri, Uri destinationFolderUri,
                                               String customOutputName, boolean overwriteExisting,
                                               boolean deleteOriginalAfterSuccess,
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

            // Prevent encrypting an already-encrypted file (.fgenc / .enc / FGENC binary header)
            if (isAlreadyEncryptedFile(context, sourceUri, sourceName)) {
                String msg = "'" + sourceName + "' is already encrypted and cannot be encrypted again.";
                logSafe(repository, sourceName, "", "ENCRYPT", sourceSize, "FAILED", startTime, "ALREADY_ENCRYPTED");
                return new EncryptionResult(false, null, sourceName, 0, System.currentTimeMillis() - startTime, msg);
            }

            String targetFileName = CryptoWorkflowHelper.buildProposedEncryptedFileName(sourceName, customOutputName);

            // 2. Stage encrypted output into private cache temp file first
            File cacheDir = context.getCacheDir() != null ? context.getCacheDir() : new File(System.getProperty("java.io.tmpdir", "."));
            if (!cacheDir.exists()) {
                cacheDir.mkdirs();
            }
            tempStagingFile = File.createTempFile("fg_enc_", ".tmp", cacheDir);

            EncryptionResult cryptoResult;
            try (InputStream in = openInputStream(context, sourceUri);
                 OutputStream tempOut = new FileOutputStream(tempStagingFile)) {
                if (in == null) {
                    cleanFile(tempStagingFile);
                    logSafe(repository, sourceName, targetFileName, "ENCRYPT", sourceSize, "FAILED", startTime, "Cannot open input stream");
                    return new EncryptionResult(false, null, targetFileName, 0, System.currentTimeMillis() - startTime, "Failed to open source file stream.");
                }

                cryptoResult = FileCryptoEngine.encrypt(
                        context, in, tempOut, sourceSize, password, sourceName, mimeType, cancelFlag, listener
                );
                tempOut.flush();
            }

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
                    String reason = formatUnwritableDirectoryMessage();
                    logSafe(repository, sourceName, targetFileName, "ENCRYPT", sourceSize, "FAILED", startTime, reason);
                    return new EncryptionResult(false, null, targetFileName, 0, System.currentTimeMillis() - startTime, reason);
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

                Uri targetUri = Uri.fromFile(targetFile);
                boolean originalDeleted = false;
                String deleteError = "";
                if (deleteOriginalAfterSuccess) {
                    if (!targetFile.exists() || !targetFile.isFile() || targetFile.length() != encryptedBytes || encryptedBytes <= 0) {
                        deleteError = "Encrypted file verification failed; original was kept.";
                    } else if (isSameFileReference(sourceUri, targetUri)) {
                        deleteError = "Source and destination refer to the same file; original was kept.";
                    } else {
                        originalDeleted = deleteOriginalSource(context, sourceUri);
                        if (!originalDeleted) {
                            deleteError = "Permission denied or unable to delete original file.";
                        }
                    }
                }
                notifyMediaScanner(context, sourceUri, targetUri);
                logSafeWithUri(repository, sourceName, targetFileName, "ENCRYPT", encryptedBytes, "SUCCESS", startTime, null, targetUri.toString());
                return new EncryptionResult(true, targetUri, targetFileName, encryptedBytes, System.currentTimeMillis() - startTime, null, originalDeleted, deleteError);
            } else {
                Uri resolvedDirUri = resolveTreeDirectoryUri(context, destinationFolderUri);
                DocumentFile destDir = resolvedDirUri != null ? DocumentFile.fromSingleUri(context, resolvedDirUri) : null;
                if (destDir == null || !destDir.isDirectory() || !destDir.canWrite()) {
                    cleanFile(tempStagingFile);
                    String reason = formatUnwritableDirectoryMessage();
                    logSafe(repository, sourceName, targetFileName, "ENCRYPT", sourceSize, "FAILED", startTime, reason);
                    return new EncryptionResult(false, null, targetFileName, 0, System.currentTimeMillis() - startTime, reason);
                }

                Uri existingUri = findChildUriByExactName(context, resolvedDirUri, targetFileName);
                if (existingUri != null && !overwriteExisting) {
                    cleanFile(tempStagingFile);
                    logSafe(repository, sourceName, targetFileName, "ENCRYPT", sourceSize, "FAILED", startTime, "Destination file already exists");
                    return new EncryptionResult(false, null, targetFileName, 0, System.currentTimeMillis() - startTime, "A file named '" + targetFileName + "' already exists.");
                }

                if (existingUri != null && overwriteExisting) {
                    if (!DocumentsContract.deleteDocument(context.getContentResolver(), existingUri)) {
                        cleanFile(tempStagingFile);
                        logSafe(repository, sourceName, targetFileName, "ENCRYPT", sourceSize, "FAILED", startTime, "Could not replace existing destination file");
                        return new EncryptionResult(false, null, targetFileName, 0, System.currentTimeMillis() - startTime, "Could not replace existing file.");
                    }
                }

                Uri createdSafUri = DocumentsContract.createDocument(
                        context.getContentResolver(), resolvedDirUri, "application/octet-stream", targetFileName
                );
                createdSafFile = createdSafUri != null ? DocumentFile.fromSingleUri(context, createdSafUri) : null;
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

                boolean originalDeleted = false;
                String deleteError = "";
                if (deleteOriginalAfterSuccess) {
                    if (isSameFileReference(sourceUri, finalUri)) {
                        deleteError = "Source and destination refer to the same file; original was kept.";
                    } else {
                        originalDeleted = deleteOriginalSource(context, sourceUri);
                        if (!originalDeleted) {
                            deleteError = "Permission denied or unable to delete original file.";
                        }
                    }
                }
                notifyMediaScanner(context, sourceUri, finalUri);
                logSafeWithUri(repository, sourceName, finalName, "ENCRYPT", encryptedBytes, "SUCCESS", startTime, null, finalUri.toString());
                return new EncryptionResult(true, finalUri, finalName, encryptedBytes, System.currentTimeMillis() - startTime, null, originalDeleted, deleteError);
            }
        } catch (OutOfMemoryError oom) {
            cleanFile(tempStagingFile);
            cleanFile(siblingPartFile);
            if (createdSafFile != null) {
                try {
                    createdSafFile.delete();
                } catch (Exception ignored) {
                }
            }
            AppLogger.e(TAG, "Out of memory during file encryption", oom);
            logSafe(repository, sourceName, "", "ENCRYPT", sourceSize, "FAILED", startTime, "OutOfMemoryError");
            return new EncryptionResult(false, null, sourceName, 0, System.currentTimeMillis() - startTime,
                    "Insufficient memory for encryption. Please close background apps and try again.");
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
            String detail = e.getMessage() != null && !e.getMessage().isEmpty()
                    ? e.getClass().getSimpleName() + ": " + e.getMessage()
                    : e.getClass().getSimpleName();
            logSafe(repository, sourceName, "", "ENCRYPT", sourceSize, "FAILED", startTime, detail);
            return new EncryptionResult(false, null, sourceName, 0, System.currentTimeMillis() - startTime, "Error: " + detail);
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
            Uri resolvedDirUri = resolveTreeDirectoryUri(context, destinationFolderUri);
            if (resolvedDirUri == null) return false;
            return findChildUriByExactName(context, resolvedDirUri, safeName) != null;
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
            Uri resolvedDirUri = resolveTreeDirectoryUri(context, destinationFolderUri);
            DocumentFile doc = resolvedDirUri != null ? DocumentFile.fromSingleUri(context, resolvedDirUri) : null;
            return doc != null && doc.isDirectory() && doc.canWrite();
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Resolves a SAF tree or nested document-in-tree directory URI without losing the subfolder ID.
     */
    static Uri resolveTreeDirectoryUri(Context context, Uri uri) {
        if (context == null || uri == null) return null;
        try {
            String docId;
            if (DocumentsContract.isDocumentUri(context, uri)) {
                docId = DocumentsContract.getDocumentId(uri);
            } else {
                docId = DocumentsContract.getTreeDocumentId(uri);
            }
            if (docId != null && !docId.isEmpty()) {
                return DocumentsContract.buildDocumentUriUsingTree(uri, docId);
            }
        } catch (Exception ignored) {
            // Fall through to original URI
        }
        return uri;
    }

    static Uri findChildUriByExactName(Context context, Uri dirUri, String name) {
        if (context == null || dirUri == null || name == null) return null;
        try {
            String parentDocId = DocumentsContract.getDocumentId(dirUri);
            Uri childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(dirUri, parentDocId);
            String[] projection = new String[]{
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME
            };
            try (android.database.Cursor cursor = context.getContentResolver().query(childrenUri, projection, null, null, null)) {
                if (cursor != null) {
                    int idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID);
                    int nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME);
                    while (cursor.moveToNext()) {
                        String displayName = nameCol != -1 ? cursor.getString(nameCol) : null;
                        if (name.equals(displayName) && idCol != -1) {
                            String childId = cursor.getString(idCol);
                            return DocumentsContract.buildDocumentUriUsingTree(dirUri, childId);
                        }
                    }
                }
            }
        } catch (Exception e) {
            AppLogger.w(TAG, "Error querying SAF directory children: " + e.getMessage());
        }
        return null;
    }

    static String formatUnwritableDirectoryMessage() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !PermissionManager.hasManageExternalStoragePermission()) {
            return "Cannot write to destination folder. All Files Access permission may be required on Android 11+.";
        }
        return "Cannot write to destination folder.";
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

    static boolean isSameFileReference(Uri sourceUri, Uri destUri) {
        if (sourceUri == null || destUri == null) return false;
        if (sourceUri.toString().equals(destUri.toString())) return true;
        if (isFileUri(sourceUri) && isFileUri(destUri)) {
            try {
                File src = new File(sourceUri.getPath());
                File dst = new File(destUri.getPath());
                return src.getCanonicalPath().equals(dst.getCanonicalPath());
            } catch (Exception ignored) {
                return new File(sourceUri.getPath()).getAbsolutePath()
                        .equals(new File(destUri.getPath()).getAbsolutePath());
            }
        }
        return false;
    }

    static boolean deleteOriginalSource(Context context, Uri sourceUri) {
        if (sourceUri == null) return false;
        try {
            if (isFileUri(sourceUri)) {
                File sourceFile = new File(sourceUri.getPath());
                if (!sourceFile.exists()) return true;
                return sourceFile.delete() || !sourceFile.exists();
            }
            return FileOperationService.deleteFile(context, sourceUri);
        } catch (Exception e) {
            AppLogger.w(TAG, "Unable to delete original source file after encryption: " + e.getMessage());
            return false;
        }
    }

    private static void notifyMediaScanner(Context context, Uri sourceUri, Uri destUri) {
        if (context == null) return;
        try {
            java.util.List<String> paths = new java.util.ArrayList<>(2);
            if (isFileUri(sourceUri)) paths.add(sourceUri.getPath());
            if (isFileUri(destUri)) paths.add(destUri.getPath());
            if (!paths.isEmpty()) {
                MediaScannerConnection.scanFile(context, paths.toArray(new String[0]), null, null);
            }
        } catch (Exception ignored) {
        }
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

    /**
     * Checks both filename extension (.fgenc / .enc) and actual binary header magic bytes ("FGENC")
     * so already-encrypted files (even if renamed) cannot be encrypted again.
     */
    public static boolean isAlreadyEncryptedFile(Context context, Uri uri, String displayName) {
        if (CryptoWorkflowHelper.isAlreadyEncryptedFileName(displayName)) {
            return true;
        }
        if (uri == null || context == null) {
            return false;
        }
        byte[] magic = FileEncryptionMetadata.MAGIC_BYTES;
        byte[] header = new byte[magic.length];
        try (InputStream in = openInputStream(context, uri)) {
            if (in == null) return false;
            int totalRead = 0;
            while (totalRead < magic.length) {
                int r = in.read(header, totalRead, magic.length - totalRead);
                if (r <= 0) break;
                totalRead += r;
            }
            if (totalRead == magic.length) {
                for (int i = 0; i < magic.length; i++) {
                    if (header[i] != magic[i]) {
                        return false;
                    }
                }
                return true;
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    static void logSafe(FileEncryptionRepository repository, String sourceName, String destName,
                        String opType, long sizeBytes, String status, long startedAt, String errorCode) {
        logSafeWithUri(repository, sourceName, destName, opType, sizeBytes, status, startedAt, errorCode, "");
    }

    static void logSafeWithUri(FileEncryptionRepository repository, String sourceName, String destName,
                               String opType, long sizeBytes, String status, long startedAt,
                               String errorCode, String destinationUri) {
        if (repository == null) return;
        try {
            repository.logOperation(sourceName, destName, opType, sizeBytes, "AES-256-GCM", 1, status, startedAt, System.currentTimeMillis(), errorCode, destinationUri);
        } catch (Exception e) {
            AppLogger.w(TAG, "Unable to log operation history: " + e.getMessage());
        }
    }
}
