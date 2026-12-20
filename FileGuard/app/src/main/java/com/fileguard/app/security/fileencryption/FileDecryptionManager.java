package com.fileguard.app.security.fileencryption;

import android.content.Context;
import android.net.Uri;

import androidx.documentfile.provider.DocumentFile;

import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.utils.AppLogger;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Service manager executing end-to-end file decryption workflow via Storage Access Framework,
 * securely enforcing the FileGuard Staging Safety Rule for AES-GCM verification.
 */
public class FileDecryptionManager {

    private static final String TAG = "FileDecryptionManager";

    public static DecryptionResult decryptFile(Context context, Uri sourceUri, Uri destinationFolderUri,
                                               char[] password, AtomicBoolean cancelFlag, FileCryptoEngine.ProgressListener listener) {
        long startTime = System.currentTimeMillis();
        if (context == null || sourceUri == null || destinationFolderUri == null || password == null) {
            return new DecryptionResult(false, null, "", "", 0, 0, "Invalid input parameters");
        }

        FileEncryptionRepository repository = new FileEncryptionRepositoryImpl(DatabaseHelper.getInstance(context));
        String sourceName = "file.fgenc";
        long sourceSize = 0;
        File tempStagingFile = null;

        try {
            DocumentFile sourceDoc = DocumentFile.fromSingleUri(context, sourceUri);
            if (sourceDoc != null) {
                if (sourceDoc.getName() != null) sourceName = sourceDoc.getName();
                sourceSize = sourceDoc.length();
            }

            DocumentFile destDir = DocumentFile.fromTreeUri(context, destinationFolderUri);
            if (destDir == null || !destDir.canWrite()) {
                repository.logOperation(sourceName, "", "DECRYPT", sourceSize, "AES-256-GCM", 1, "FAILED", startTime, System.currentTimeMillis(), "Cannot write to destination directory");
                return new DecryptionResult(false, null, sourceName, "", 0, System.currentTimeMillis() - startTime, "Cannot write to destination folder");
            }

            // STAGING SAFETY RULE: Decrypt into a private temp file first to verify GCM Tag authentication
            tempStagingFile = new File(context.getCacheDir(), "decrypt_stage_" + System.currentTimeMillis() + ".tmp");
            EncryptionResult encResult; // We use EncryptionResult temporarily

            try (InputStream in = context.getContentResolver().openInputStream(sourceUri);
                 OutputStream tempOut = context.getContentResolver().openOutputStream(Uri.fromFile(tempStagingFile))) {

                if (in == null || tempOut == null) {
                    return new DecryptionResult(false, null, sourceName, "", 0, System.currentTimeMillis() - startTime, "Failed to open input or staging stream");
                }
                
                encResult = FileCryptoEngine.decrypt(context, in, tempOut, sourceSize, password, cancelFlag, listener);
            }

            // If Authentication tag fails (e.g. invalid password or modified ciphertext), abort and clear temp file!
            if (encResult == null || !encResult.isSuccess()) {
                cleanTemp(tempStagingFile);
                String msg = encResult != null ? encResult.getErrorMessage() : "Decryption failed";
                repository.logOperation(sourceName, "", "DECRYPT", sourceSize, "AES-256-GCM", 1, "FAILED", startTime, System.currentTimeMillis(), msg);
                return new DecryptionResult(false, null, sourceName, "", 0, System.currentTimeMillis() - startTime, msg);
            }

            // Authentication Passed. Copy temp plaintext to target SAF directory.
            String targetFileName = encResult.getOriginalFilename();
            if (targetFileName == null || targetFileName.isEmpty()) {
                targetFileName = sourceName.replace(".fgenc", "");
                if (targetFileName.equals(sourceName)) targetFileName = "decrypted_" + sourceName;
            }

            DocumentFile destFile = destDir.createFile("application/octet-stream", targetFileName);
            if (destFile == null) {
                cleanTemp(tempStagingFile);
                return new DecryptionResult(false, null, targetFileName, "", 0, System.currentTimeMillis() - startTime, "Failed to create destination file");
            }

            try (InputStream tempIn = new FileInputStream(tempStagingFile);
                 OutputStream finalOut = context.getContentResolver().openOutputStream(destFile.getUri())) {

                byte[] buffer = new byte[64 * 1024];
                int read;
                while ((read = tempIn.read(buffer)) != -1) {
                    finalOut.write(buffer, 0, read);
                }
                finalOut.flush();
            }

            cleanTemp(tempStagingFile);
            repository.logOperation(sourceName, targetFileName, "DECRYPT", sourceSize, "AES-256-GCM", 1, "SUCCESS", startTime, System.currentTimeMillis(), null);

            return new DecryptionResult(true, destFile.getUri(), targetFileName, "", encResult.getEncryptedSizeBytes(), encResult.getDurationMillis(), null);

        } catch (Exception e) {
            cleanTemp(tempStagingFile);
            AppLogger.e(TAG, "File decryption failed", e);
            repository.logOperation(sourceName, "", "DECRYPT", sourceSize, "AES-256-GCM", 1, "FAILED", startTime, System.currentTimeMillis(), e.getMessage());
            return new DecryptionResult(false, null, sourceName, "", 0, System.currentTimeMillis() - startTime, "Error: " + e.getMessage());
        }
    }

    private static void cleanTemp(File tempFile) {
        if (tempFile != null && tempFile.exists()) {
            tempFile.delete();
        }
    }
}
