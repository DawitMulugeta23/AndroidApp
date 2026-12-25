package com.fileguard.app.security.fileencryption;

import android.content.Context;
import android.net.Uri;
import android.provider.DocumentsContract;

import androidx.documentfile.provider.DocumentFile;

import com.fileguard.app.utils.AppLogger;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Service manager executing end-to-end file decryption workflow for both
 * internal browser filesystem paths (file://) and Storage Access Framework (content://).
 *
 * Enforces the FileGuard Staging Safety Rule:
 *   1. Parse and validate the actual .fgenc binary header (never trust file extensions).
 *   2. Decrypt into a private temporary staging file in cache storage.
 *   3. Verify AES-256-GCM authentication tag completely BEFORE exposing plaintext.
 *   4. Publish verified plaintext only after destination confirmation.
 *   5. Always clean incomplete outputs and staging files on failure or cancellation.
 *   6. Never delete the original encrypted source file.
 */
public class FileDecryptionManager {

    private static final String TAG = "FileDecryptionManager";

    /**
     * Stage 1: Authenticates the encrypted source file header and AES-256-GCM tag
     * using the supplied password, storing verified plaintext in a private temp file.
     * Does NOT publish plaintext to any user-visible location.
     */
    public static DecryptionStageResult stageAndAuthenticate(Context context, Uri sourceUri,
                                                             char[] password, AtomicBoolean cancelFlag,
                                                             FileCryptoEngine.ProgressListener listener) {
        long startTime = System.currentTimeMillis();
        if (context == null || sourceUri == null || password == null || password.length == 0) {
            return new DecryptionStageResult(false, false, null, "", 0, "", "", 0, 0, "Invalid input parameters or empty password.");
        }

        FileEncryptionRepository repository = FileEncryptionManager.getRepositorySafe(context);
        String sourceName = "file";
        long sourceSize = 0;
        File tempStagingFile = null;

        try {
            if (FileEncryptionManager.isFileUri(sourceUri)) {
                File sourceFile = new File(sourceUri.getPath());
                if (!sourceFile.exists() || !sourceFile.canRead()) {
                    FileEncryptionManager.logSafe(repository, sourceFile.getName(), "", "DECRYPT", 0, "FAILED", startTime, "Source file unavailable or unreadable");
                    return new DecryptionStageResult(false, false, null, sourceFile.getName(), 0, "", "", 0, System.currentTimeMillis() - startTime, "Selected file cannot be read.");
                }
                if (sourceFile.isDirectory()) {
                    FileEncryptionManager.logSafe(repository, sourceFile.getName(), "", "DECRYPT", 0, "FAILED", startTime, "Folders cannot be decrypted directly");
                    return new DecryptionStageResult(false, false, null, sourceFile.getName(), 0, "", "", 0, System.currentTimeMillis() - startTime, "Folders cannot be selected. Please choose a single file.");
                }
                sourceName = sourceFile.getName();
                sourceSize = sourceFile.length();
            } else {
                DocumentFile sourceDoc = DocumentFile.fromSingleUri(context, sourceUri);
                if (sourceDoc != null) {
                    if (sourceDoc.isDirectory()) {
                        return new DecryptionStageResult(false, false, null, sourceDoc.getName(), 0, "", "", 0, System.currentTimeMillis() - startTime, "Folders cannot be selected. Please choose a single file.");
                    }
                    if (sourceDoc.getName() != null) sourceName = sourceDoc.getName();
                    sourceSize = sourceDoc.length();
                }
            }

            File cacheDir = context.getCacheDir() != null ? context.getCacheDir() : new File(System.getProperty("java.io.tmpdir", "."));
            tempStagingFile = File.createTempFile("decrypt_stage_", ".tmp", cacheDir);
            DecryptionResult decResult;

            try (InputStream in = FileEncryptionManager.openInputStream(context, sourceUri);
                 OutputStream tempOut = new FileOutputStream(tempStagingFile)) {
                if (in == null) {
                    cleanTemp(tempStagingFile);
                    FileEncryptionManager.logSafe(repository, sourceName, "", "DECRYPT", sourceSize, "FAILED", startTime, "Cannot open input stream");
                    return new DecryptionStageResult(false, false, null, sourceName, sourceSize, "", "", 0, System.currentTimeMillis() - startTime, "Failed to open source file stream.");
                }

                decResult = FileCryptoEngine.decrypt(context, in, tempOut, sourceSize, password, cancelFlag, listener);
            }

            if (cancelFlag != null && cancelFlag.get()) {
                cleanTemp(tempStagingFile);
                FileEncryptionManager.logSafe(repository, sourceName, "", "DECRYPT", sourceSize, "CANCELLED", startTime, "Decryption cancelled by user");
                return new DecryptionStageResult(false, true, null, sourceName, sourceSize, "", "", 0, System.currentTimeMillis() - startTime, "Decryption cancelled by user.");
            }

            if (decResult == null || !decResult.isSuccess()) {
                cleanTemp(tempStagingFile);
                String msg = decResult != null && !decResult.getErrorMessage().isEmpty()
                        ? decResult.getErrorMessage()
                        : "Authentication failed: incorrect password or invalid encrypted file.";
                FileEncryptionManager.logSafe(repository, sourceName, "", "DECRYPT", sourceSize, "FAILED", startTime, msg);
                return new DecryptionStageResult(false, false, null, sourceName, sourceSize, "", "", 0, System.currentTimeMillis() - startTime, msg);
            }

            String proposedName = CryptoWorkflowHelper.buildProposedDecryptedFileName(
                    decResult.getOriginalFilename(), sourceName, null
            );

            return new DecryptionStageResult(
                    true,
                    false,
                    tempStagingFile,
                    sourceName,
                    sourceSize,
                    proposedName,
                    decResult.getOriginalMimeType(),
                    decResult.getDecryptedSizeBytes(),
                    decResult.getDurationMillis(),
                    null
            );

        } catch (OutOfMemoryError oom) {
            cleanTemp(tempStagingFile);
            AppLogger.e(TAG, "Out of memory during decryption staging", oom);
            FileEncryptionManager.logSafe(repository, sourceName, "", "DECRYPT", sourceSize, "FAILED", startTime, "OutOfMemoryError");
            return new DecryptionStageResult(false, false, null, sourceName, sourceSize, "", "", 0, System.currentTimeMillis() - startTime,
                    "Insufficient memory for decryption. Please close background apps and try again.");
        } catch (Exception e) {
            cleanTemp(tempStagingFile);
            AppLogger.e(TAG, "File decryption staging failed", e);
            String detail = e.getMessage() != null && !e.getMessage().isEmpty()
                    ? e.getClass().getSimpleName() + ": " + e.getMessage()
                    : e.getClass().getSimpleName();
            FileEncryptionManager.logSafe(repository, sourceName, "", "DECRYPT", sourceSize, "FAILED", startTime, detail);
            return new DecryptionStageResult(false, false, null, sourceName, sourceSize, "", "", 0, System.currentTimeMillis() - startTime, "Error: " + detail);
        }
    }

    /**
     * Stage 2: Publishes a previously authenticated private staging file to the confirmed
     * destination folder (file:// or content:// SAF tree).
     * Never silently overwrites an existing file unless overwriteExisting is true.
     * Note: If overwrite conflict prevents publishing, the staging file is retained so the
     * user can Rename or choose another destination without re-entering their password.
     */
    public static DecryptionResult publishStagedDecryption(Context context,
                                                           DecryptionStageResult stageResult,
                                                           Uri destinationFolderUri,
                                                           String customOutputName,
                                                           boolean overwriteExisting,
                                                           AtomicBoolean cancelFlag) {
        long startTime = System.currentTimeMillis();
        if (context == null || stageResult == null || !stageResult.isSuccess() || stageResult.getStagedFile() == null || destinationFolderUri == null) {
            return new DecryptionResult(false, null, "", "", 0, 0, "No verified decryption data available.");
        }

        File stagedFile = stageResult.getStagedFile();
        if (!stagedFile.exists()) {
            return new DecryptionResult(false, null, "", "", 0, 0, "Temporary verified file is no longer available.");
        }

        FileEncryptionRepository repository = FileEncryptionManager.getRepositorySafe(context);
        String sourceName = stageResult.getSourceName();
        long sourceSize = stageResult.getSourceSizeBytes();
        String targetFileName = CryptoWorkflowHelper.buildProposedDecryptedFileName(
                stageResult.getOriginalFilename(), sourceName, customOutputName
        );

        File siblingPartFile = null;
        DocumentFile createdSafFile = null;

        try {
            if (FileEncryptionManager.isFileUri(destinationFolderUri)) {
                File destDir = new File(destinationFolderUri.getPath());
                if (!destDir.exists() || !destDir.isDirectory() || !destDir.canWrite()) {
                    return new DecryptionResult(false, null, targetFileName, stageResult.getOriginalMimeType(), 0, System.currentTimeMillis() - startTime,
                            FileEncryptionManager.formatUnwritableDirectoryMessage());
                }

                File targetFile = new File(destDir, targetFileName);
                if (targetFile.exists() && !overwriteExisting) {
                    return new DecryptionResult(false, null, targetFileName, stageResult.getOriginalMimeType(), 0, System.currentTimeMillis() - startTime, "A file named '" + targetFileName + "' already exists.");
                }

                siblingPartFile = new File(destDir, "." + targetFileName + ".fgpart_" + System.currentTimeMillis());
                FileEncryptionManager.copyFileWithCancel(stagedFile, siblingPartFile, cancelFlag);

                if (cancelFlag != null && cancelFlag.get()) {
                    FileEncryptionManager.cleanFile(siblingPartFile);
                    cleanTemp(stagedFile);
                    FileEncryptionManager.logSafe(repository, sourceName, targetFileName, "DECRYPT", sourceSize, "CANCELLED", startTime, "Decryption cancelled by user");
                    return new DecryptionResult(false, null, targetFileName, stageResult.getOriginalMimeType(), 0, System.currentTimeMillis() - startTime, "Decryption cancelled by user.");
                }

                if (!FileEncryptionManager.replaceAtomically(siblingPartFile, targetFile, overwriteExisting)) {
                    FileEncryptionManager.cleanFile(siblingPartFile);
                    return new DecryptionResult(false, null, targetFileName, stageResult.getOriginalMimeType(), 0, System.currentTimeMillis() - startTime, "Failed to save decrypted file to destination.");
                }
                siblingPartFile = null;
                cleanTemp(stagedFile);

                Uri targetUri = Uri.fromFile(targetFile);
                FileEncryptionManager.logSafeWithUri(repository, sourceName, targetFileName, "DECRYPT", stageResult.getDecryptedSizeBytes(), "SUCCESS", startTime, null, targetUri.toString());
                return new DecryptionResult(true, targetUri, targetFileName, stageResult.getOriginalMimeType(), stageResult.getDecryptedSizeBytes(), System.currentTimeMillis() - startTime, null);
            } else {
                Uri resolvedDirUri = FileEncryptionManager.resolveTreeDirectoryUri(context, destinationFolderUri);
                DocumentFile destDir = resolvedDirUri != null ? DocumentFile.fromSingleUri(context, resolvedDirUri) : null;
                if (destDir == null || !destDir.isDirectory() || !destDir.canWrite()) {
                    return new DecryptionResult(false, null, targetFileName, stageResult.getOriginalMimeType(), 0, System.currentTimeMillis() - startTime,
                            FileEncryptionManager.formatUnwritableDirectoryMessage());
                }

                Uri existingUri = FileEncryptionManager.findChildUriByExactName(context, resolvedDirUri, targetFileName);
                if (existingUri != null && !overwriteExisting) {
                    return new DecryptionResult(false, null, targetFileName, stageResult.getOriginalMimeType(), 0, System.currentTimeMillis() - startTime, "A file named '" + targetFileName + "' already exists.");
                }

                if (existingUri != null && overwriteExisting) {
                    if (!DocumentsContract.deleteDocument(context.getContentResolver(), existingUri)) {
                        return new DecryptionResult(false, null, targetFileName, stageResult.getOriginalMimeType(), 0, System.currentTimeMillis() - startTime, "Could not replace existing file.");
                    }
                }

                String outMime = stageResult.getOriginalMimeType() != null && !stageResult.getOriginalMimeType().isEmpty()
                        ? stageResult.getOriginalMimeType()
                        : "application/octet-stream";
                Uri createdSafUri = DocumentsContract.createDocument(
                        context.getContentResolver(), resolvedDirUri, outMime, targetFileName
                );
                createdSafFile = createdSafUri != null ? DocumentFile.fromSingleUri(context, createdSafUri) : null;
                if (createdSafFile == null) {
                    return new DecryptionResult(false, null, targetFileName, stageResult.getOriginalMimeType(), 0, System.currentTimeMillis() - startTime, "Failed to create destination file.");
                }

                try (InputStream tempIn = new FileInputStream(stagedFile);
                     OutputStream finalOut = context.getContentResolver().openOutputStream(createdSafFile.getUri())) {
                    if (finalOut == null) {
                        throw new IllegalStateException("Cannot open destination output stream");
                    }
                    FileEncryptionManager.copyStreamWithCancel(tempIn, finalOut, cancelFlag);
                    finalOut.flush();
                }

                if (cancelFlag != null && cancelFlag.get()) {
                    createdSafFile.delete();
                    cleanTemp(stagedFile);
                    FileEncryptionManager.logSafe(repository, sourceName, targetFileName, "DECRYPT", sourceSize, "CANCELLED", startTime, "Decryption cancelled by user");
                    return new DecryptionResult(false, null, targetFileName, stageResult.getOriginalMimeType(), 0, System.currentTimeMillis() - startTime, "Decryption cancelled by user.");
                }

                Uri finalUri = createdSafFile.getUri();
                String finalName = createdSafFile.getName() != null ? createdSafFile.getName() : targetFileName;
                createdSafFile = null;
                cleanTemp(stagedFile);

                FileEncryptionManager.logSafeWithUri(repository, sourceName, finalName, "DECRYPT", stageResult.getDecryptedSizeBytes(), "SUCCESS", startTime, null, finalUri.toString());
                return new DecryptionResult(true, finalUri, finalName, stageResult.getOriginalMimeType(), stageResult.getDecryptedSizeBytes(), System.currentTimeMillis() - startTime, null);
            }
        } catch (OutOfMemoryError oom) {
            FileEncryptionManager.cleanFile(siblingPartFile);
            if (createdSafFile != null) {
                try {
                    createdSafFile.delete();
                } catch (Exception ignored) {
                }
            }
            AppLogger.e(TAG, "Out of memory publishing decrypted file", oom);
            FileEncryptionManager.logSafe(repository, sourceName, targetFileName, "DECRYPT", sourceSize, "FAILED", startTime, "OutOfMemoryError");
            return new DecryptionResult(false, null, targetFileName, stageResult.getOriginalMimeType(), 0, System.currentTimeMillis() - startTime,
                    "Insufficient memory saving decrypted file. Please close background apps and try again.");
        } catch (Exception e) {
            FileEncryptionManager.cleanFile(siblingPartFile);
            if (createdSafFile != null) {
                try {
                    createdSafFile.delete();
                } catch (Exception ignored) {
                }
            }
            AppLogger.e(TAG, "Publishing decrypted file failed", e);
            String detail = e.getMessage() != null && !e.getMessage().isEmpty()
                    ? e.getClass().getSimpleName() + ": " + e.getMessage()
                    : e.getClass().getSimpleName();
            FileEncryptionManager.logSafe(repository, sourceName, targetFileName, "DECRYPT", sourceSize, "FAILED", startTime, detail);
            return new DecryptionResult(false, null, targetFileName, stageResult.getOriginalMimeType(), 0, System.currentTimeMillis() - startTime, "Error: " + detail);
        }
    }

    /**
     * Convenience single-shot decryption preserving the original API signature.
     * Still strictly enforces private temp staging and GCM authentication before publishing.
     */
    public static DecryptionResult decryptFile(Context context, Uri sourceUri, Uri destinationFolderUri,
                                               char[] password, AtomicBoolean cancelFlag,
                                               FileCryptoEngine.ProgressListener listener) {
        DecryptionStageResult staged = stageAndAuthenticate(context, sourceUri, password, cancelFlag, listener);
        if (!staged.isSuccess()) {
            return new DecryptionResult(false, null, staged.getSourceName(), "", 0, staged.getDurationMillis(), staged.getErrorMessage());
        }
        try {
            return publishStagedDecryption(context, staged, destinationFolderUri, null, false, cancelFlag);
        } finally {
            cleanTemp(staged.getStagedFile());
        }
    }

    public static boolean outputExists(Context context, Uri destinationFolderUri, String fileName) {
        return FileEncryptionManager.outputExists(context, destinationFolderUri, fileName);
    }

    public static void cleanTemp(File tempFile) {
        FileEncryptionManager.cleanFile(tempFile);
    }
}
