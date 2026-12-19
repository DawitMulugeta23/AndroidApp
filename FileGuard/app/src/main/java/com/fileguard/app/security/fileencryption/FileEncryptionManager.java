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
 * Service manager executing end-to-end file encryption workflow via Storage Access Framework.
 */
public class FileEncryptionManager {

    private static final String TAG = "FileEncryptionManager";

    public static EncryptionResult encryptFile(Context context, Uri sourceUri, Uri destinationFolderUri,
                                               String customOutputName, char[] password,
                                               AtomicBoolean cancelFlag, FileCryptoEngine.ProgressListener listener) {
        long startTime = System.currentTimeMillis();
        if (context == null || sourceUri == null || destinationFolderUri == null || password == null) {
            return new EncryptionResult(false, null, "", 0, 0, "Invalid input parameters");
        }

        FileEncryptionRepository repository = new FileEncryptionRepositoryImpl(DatabaseHelper.getInstance(context));
        String sourceName = "file";
        String mimeType = "application/octet-stream";
        long sourceSize = 0;

        try {
            DocumentFile sourceDoc = DocumentFile.fromSingleUri(context, sourceUri);
            if (sourceDoc != null) {
                if (sourceDoc.getName() != null) sourceName = sourceDoc.getName();
                if (sourceDoc.getType() != null) mimeType = sourceDoc.getType();
                sourceSize = sourceDoc.length();
            }

            DocumentFile destDir = DocumentFile.fromTreeUri(context, destinationFolderUri);
            if (destDir == null || !destDir.canWrite()) {
                repository.logOperation(sourceName, "", "ENCRYPT", sourceSize, "AES-256-GCM", 1, "FAILED", startTime, System.currentTimeMillis(), "Cannot write to destination directory");
                return new EncryptionResult(false, null, sourceName, 0, System.currentTimeMillis() - startTime, "Cannot write to destination folder");
            }

            String targetFileName = customOutputName != null && !customOutputName.trim().isEmpty() ? customOutputName.trim() : sourceName + ".fgenc";
            if (!targetFileName.endsWith(".fgenc")) {
                targetFileName += ".fgenc";
            }

            DocumentFile destFile = destDir.createFile("application/octet-stream", targetFileName);
            if (destFile == null) {
                repository.logOperation(sourceName, targetFileName, "ENCRYPT", sourceSize, "AES-256-GCM", 1, "FAILED", startTime, System.currentTimeMillis(), "Failed creating destination file");
                return new EncryptionResult(false, null, targetFileName, 0, System.currentTimeMillis() - startTime, "Failed to create destination file");
            }

            try (InputStream in = context.getContentResolver().openInputStream(sourceUri);
                 OutputStream out = context.getContentResolver().openOutputStream(destFile.getUri())) {

                if (in == null || out == null) {
                    repository.logOperation(sourceName, targetFileName, "ENCRYPT", sourceSize, "AES-256-GCM", 1, "FAILED", startTime, System.currentTimeMillis(), "Cannot open input/output stream");
                    return new EncryptionResult(false, destFile.getUri(), targetFileName, 0, System.currentTimeMillis() - startTime, "Failed to open input or output stream");
                }

                EncryptionResult result = FileCryptoEngine.encrypt(
                        context, in, out, sourceSize, password, sourceName, mimeType, cancelFlag, listener
                );

                String status = result.isSuccess() ? "SUCCESS" : (cancelFlag != null && cancelFlag.get() ? "CANCELLED" : "FAILED");
                repository.logOperation(sourceName, targetFileName, "ENCRYPT", sourceSize, "AES-256-GCM", 1, status, startTime, System.currentTimeMillis(), result.getErrorMessage());

                return new EncryptionResult(result.isSuccess(), destFile.getUri(), targetFileName, result.getEncryptedSizeBytes(), result.getDurationMillis(), result.getErrorMessage());
            }

        } catch (Exception e) {
            AppLogger.e(TAG, "File encryption failed", e);
            repository.logOperation(sourceName, "", "ENCRYPT", sourceSize, "AES-256-GCM", 1, "FAILED", startTime, System.currentTimeMillis(), e.getMessage());
            return new EncryptionResult(false, null, sourceName, 0, System.currentTimeMillis() - startTime, "Error: " + e.getMessage());
        }
    }
}
