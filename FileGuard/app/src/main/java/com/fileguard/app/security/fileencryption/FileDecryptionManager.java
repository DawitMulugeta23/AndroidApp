package com.fileguard.app.security.fileencryption;

import android.content.Context;
import android.net.Uri;

import androidx.documentfile.provider.DocumentFile;

import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.utils.AppLogger;

import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Service manager executing end-to-end file decryption workflow via Storage Access Framework.
 */
public class FileDecryptionManager {

    private static final String TAG = "FileDecryptionManager";

    public static DecryptionResult decryptFile(Context context, Uri encryptedSourceUri, Uri destinationFolderUri,
                                               char[] password, AtomicBoolean cancelFlag,
                                               FileCryptoEngine.ProgressListener listener) {
        long startTime = System.currentTimeMillis();
        if (context == null || encryptedSourceUri == null || destinationFolderUri == null || password == null) {
            return new DecryptionResult(false, null, "", "", 0, 0, "Invalid input parameters");
        }

        FileEncryptionRepository repository = new FileEncryptionRepositoryImpl(DatabaseHelper.getInstance(context));
        String sourceName = "encrypted.fgenc";
        long sourceSize = 0;

        try {
            DocumentFile sourceDoc = DocumentFile.fromSingleUri(context, encryptedSourceUri);
            if (sourceDoc != null) {
                if (sourceDoc.getName() != null) sourceName = sourceDoc.getName();
                sourceSize = sourceDoc.length();
            }

            // Inspect header first to get original filename and MIME type
            FileEncryptionMetadata headerMetadata;
            try (InputStream peekIn = context.getContentResolver().openInputStream(encryptedSourceUri)) {
                if (peekIn == null) {
                    repository.logOperation(sourceName, "", "DECRYPT", sourceSize, "AES-256-GCM", 1, "FAILED", startTime, System.currentTimeMillis(), "Cannot open encrypted file stream");
                    return new DecryptionResult(false, null, "", "", 0, System.currentTimeMillis() - startTime, "Cannot open encrypted file");
                }
                headerMetadata = FileEncryptionMetadata.parseHeader(peekIn);
            }

            String targetName = headerMetadata.getOriginalFilename();
            if (targetName == null || targetName.trim().isEmpty()) {
                targetName = "decrypted_file";
            }
            String targetMime = headerMetadata.getOriginalMimeType();

            DocumentFile destDir = DocumentFile.fromTreeUri(context, destinationFolderUri);
            if (destDir == null || !destDir.canWrite()) {
                repository.logOperation(sourceName, targetName, "DECRYPT", sourceSize, "AES-256-GCM", 1, "FAILED", startTime, System.currentTimeMillis(), "Cannot write to destination folder");
                return new DecryptionResult(false, null, targetName, targetMime, 0, System.currentTimeMillis() - startTime, "Cannot write to destination directory");
            }

            DocumentFile destFile = destDir.createFile(targetMime, targetName);
            if (destFile == null) {
                repository.logOperation(sourceName, targetName, "DECRYPT", sourceSize, "AES-256-GCM", 1, "FAILED", startTime, System.currentTimeMillis(), "Failed creating destination decrypted file");
                return new DecryptionResult(false, null, targetName, targetMime, 0, System.currentTimeMillis() - startTime, "Failed to create destination file");
            }

            try (InputStream in = context.getContentResolver().openInputStream(encryptedSourceUri);
                 OutputStream out = context.getContentResolver().openOutputStream(destFile.getUri())) {

                if (in == null || out == null) {
                    repository.logOperation(sourceName, targetName, "DECRYPT", sourceSize, "AES-256-GCM", 1, "FAILED", startTime, System.currentTimeMillis(), "Cannot open input/output streams");
                    return new DecryptionResult(false, destFile.getUri(), targetName, targetMime, 0, System.currentTimeMillis() - startTime, "Cannot open streams");
                }

                DecryptionResult result = FileCryptoEngine.decrypt(
                        context, in, out, sourceSize, password, cancelFlag, listener
                );

                String status = result.isSuccess() ? "SUCCESS" : (cancelFlag != null && cancelFlag.get() ? "CANCELLED" : "FAILED");
                repository.logOperation(sourceName, targetName, "DECRYPT", sourceSize, "AES-256-GCM", 1, status, startTime, System.currentTimeMillis(), result.getErrorMessage());

                return new DecryptionResult(result.isSuccess(), destFile.getUri(), targetName, targetMime, result.getDecryptedSizeBytes(), result.getDurationMillis(), result.getErrorMessage());
            }

        } catch (Exception e) {
            AppLogger.e(TAG, "File decryption failed", e);
            repository.logOperation(sourceName, "", "DECRYPT", sourceSize, "AES-256-GCM", 1, "FAILED", startTime, System.currentTimeMillis(), e.getMessage());
            return new DecryptionResult(false, null, "", "", 0, System.currentTimeMillis() - startTime, "Error: " + e.getMessage());
        }
    }
}
