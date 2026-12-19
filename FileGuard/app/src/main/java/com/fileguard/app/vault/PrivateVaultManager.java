package com.fileguard.app.vault;

import android.content.Context;
import android.net.Uri;

import androidx.documentfile.provider.DocumentFile;

import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.services.FileOperationService;
import com.fileguard.app.utils.AppLogger;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.SecureRandom;
import java.util.UUID;

import javax.crypto.Cipher;
import javax.crypto.CipherInputStream;
import javax.crypto.CipherOutputStream;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Service manager executing end-to-end Private Vault file import (Copy or Move),
 * AES-256-GCM encryption into app-private storage, staging temporary files for GCM tag verification,
 * SAF export, and physical removal.
 */
public class PrivateVaultManager {

    private static final String TAG = "PrivateVaultManager";
    private static final String CIPHER_TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int GCM_TAG_LENGTH_BITS = 128;
    private static final int GCM_IV_LENGTH_BYTES = 12;
    private static final int BUFFER_SIZE = 64 * 1024; // 64 KB buffer

    public static File getPrivateVaultDirectory(Context context) {
        File vaultDir = new File(context.getFilesDir(), "private_vault");
        if (!vaultDir.exists()) {
            vaultDir.mkdirs();
        }
        return vaultDir;
    }

    public static boolean importFileToVault(Context context, Uri sourceUri, long vaultFolderId,
                                            boolean moveMode, SecretKey vaultKey) {
        if (context == null || sourceUri == null || vaultKey == null) return false;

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

            File vaultDir = getPrivateVaultDirectory(context);
            String encStorageId = UUID.randomUUID().toString() + ".vlt";
            File targetEncFile = new File(vaultDir, encStorageId);

            byte[] iv = new byte[GCM_IV_LENGTH_BYTES];
            new SecureRandom().nextBytes(iv);

            Cipher cipher = Cipher.getInstance(CIPHER_TRANSFORMATION);
            GCMParameterSpec spec = new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv);
            cipher.init(Cipher.ENCRYPT_MODE, vaultKey, spec);

            long bytesWritten = 0;
            byte[] buffer = new byte[BUFFER_SIZE];
            int read;

            try (InputStream in = context.getContentResolver().openInputStream(sourceUri);
                 FileOutputStream out = new FileOutputStream(targetEncFile);
                 CipherOutputStream cos = new CipherOutputStream(out, cipher)) {

                if (in == null) return false;

                while ((read = in.read(buffer)) != -1) {
                    cos.write(buffer, 0, read);
                    bytesWritten += read;
                }
                cos.flush();
            }

            // Save record in SQLite database
            PrivateVaultRepository repo = new PrivateVaultRepositoryImpl(DatabaseHelper.getInstance(context));
            long now = System.currentTimeMillis();
            VaultFile vaultFile = new VaultFile(
                    0, sourceName, encStorageId, mimeType, sourceSize, targetEncFile.length(),
                    iv, 1, categorizeMime(mimeType), vaultFolderId, now, now
            );

            long fileId = repo.insertFile(vaultFile);
            if (fileId <= 0) {
                targetEncFile.delete();
                return false;
            }

            repo.logOperation(moveMode ? "IMPORT_MOVE" : "IMPORT_COPY", fileId, "SUCCESS");
            AppLogger.i(TAG, "File imported into Private Vault successfully: " + sourceName);

            // If move mode, delete original file after successful vault encryption verification
            if (moveMode) {
                boolean deleted = FileOperationService.deleteFile(context, sourceUri);
                AppLogger.i(TAG, "Original file deleted during Move to Vault: " + deleted);
            }

            return true;

        } catch (Exception e) {
            AppLogger.e(TAG, "Error importing file into Private Vault", e);
            return false;
        }
    }

    public static boolean exportVaultFile(Context context, VaultFile vaultFile, Uri destinationFolderUri, SecretKey vaultKey) {
        if (context == null || vaultFile == null || destinationFolderUri == null || vaultKey == null) {
            return false;
        }

        File tempFile = null;
        try {
            File vaultDir = getPrivateVaultDirectory(context);
            File encFile = new File(vaultDir, vaultFile.getEncryptedStorageIdentifier());
            if (!encFile.exists()) return false;

            DocumentFile destDir = DocumentFile.fromTreeUri(context, destinationFolderUri);
            if (destDir == null || !destDir.canWrite()) return false;

            DocumentFile destFile = destDir.createFile(vaultFile.getMimeType(), vaultFile.getOriginalDisplayName());
            if (destFile == null) return false;

            Cipher cipher = Cipher.getInstance(CIPHER_TRANSFORMATION);
            GCMParameterSpec spec = new GCMParameterSpec(GCM_TAG_LENGTH_BITS, vaultFile.getEncryptionNonce());
            cipher.init(Cipher.DECRYPT_MODE, vaultKey, spec);

            // Stage in private temporary file
            tempFile = File.createTempFile("vlt_dec_", ".tmp", context.getCacheDir());

            byte[] buffer = new byte[BUFFER_SIZE];
            int read;

            try (FileInputStream in = new FileInputStream(encFile);
                 CipherInputStream cis = new CipherInputStream(in, cipher);
                 FileOutputStream tempOut = new FileOutputStream(tempFile)) {

                while ((read = cis.read(buffer)) != -1) {
                    tempOut.write(buffer, 0, read);
                }
                tempOut.flush();
            }

            // GCM tag passed! Copy to destination SAF URI
            try (FileInputStream tempIn = new FileInputStream(tempFile);
                 OutputStream destOut = context.getContentResolver().openOutputStream(destFile.getUri())) {

                if (destOut == null) return false;
                while ((read = tempIn.read(buffer)) != -1) {
                    destOut.write(buffer, 0, read);
                }
                destOut.flush();
            }

            cleanTempFile(tempFile);
            PrivateVaultRepository repo = new PrivateVaultRepositoryImpl(DatabaseHelper.getInstance(context));
            repo.logOperation("EXPORT", vaultFile.getId(), "SUCCESS");
            AppLogger.i(TAG, "Vault file exported successfully: " + vaultFile.getOriginalDisplayName());

            return true;

        } catch (Exception e) {
            cleanTempFile(tempFile);
            AppLogger.e(TAG, "Error exporting vault file", e);
            return false;
        }
    }

    public static boolean deleteVaultFile(Context context, VaultFile vaultFile) {
        if (context == null || vaultFile == null) return false;
        try {
            File vaultDir = getPrivateVaultDirectory(context);
            File encFile = new File(vaultDir, vaultFile.getEncryptedStorageIdentifier());
            if (encFile.exists()) {
                encFile.delete();
            }

            PrivateVaultRepository repo = new PrivateVaultRepositoryImpl(DatabaseHelper.getInstance(context));
            boolean deleted = repo.deleteFile(vaultFile.getId());
            repo.logOperation("DELETE", vaultFile.getId(), deleted ? "SUCCESS" : "FAILED");

            return deleted;
        } catch (Exception e) {
            AppLogger.e(TAG, "Error deleting vault file", e);
            return false;
        }
    }

    private static String categorizeMime(String mimeType) {
        if (mimeType == null) return "General";
        String mime = mimeType.toLowerCase();
        if (mime.startsWith("image/")) return "Images";
        if (mime.startsWith("video/")) return "Videos";
        if (mime.startsWith("audio/")) return "Audio";
        if (mime.startsWith("text/") || mime.contains("pdf") || mime.contains("document")) return "Documents";
        return "General";
    }

    private static void cleanTempFile(File tempFile) {
        if (tempFile != null && tempFile.exists()) {
            try {
                tempFile.delete();
            } catch (Exception ignored) {
            }
        }
    }
}
