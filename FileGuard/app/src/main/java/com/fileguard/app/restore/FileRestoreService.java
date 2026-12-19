package com.fileguard.app.restore;

import android.content.Context;
import android.net.Uri;

import com.fileguard.app.services.Sha256ChecksumService;
import com.fileguard.app.utils.AppLogger;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Service executing verified file restorations from Backups, Smart Recycle Bin, or File Version History.
 */
public class FileRestoreService {

    private static final String TAG = "FileRestoreService";

    public static class RestoreResult {
        private final boolean success;
        private final Uri restoredUri;
        private final String errorMessage;

        public RestoreResult(boolean success, Uri restoredUri, String errorMessage) {
            this.success = success;
            this.restoredUri = restoredUri;
            this.errorMessage = errorMessage != null ? errorMessage : "";
        }

        public boolean isSuccess() {
            return success;
        }

        public Uri getRestoredUri() {
            return restoredUri;
        }

        public String getErrorMessage() {
            return errorMessage;
        }
    }

    public static RestoreResult restoreFile(Context context, Uri sourceBackupUri, Uri destFolderUri,
                                            String restoredFileName, String expectedSha256) {
        if (context == null || sourceBackupUri == null || destFolderUri == null) {
            return new RestoreResult(false, null, "Invalid parameters");
        }

        File tempStagingFile = null;
        try {
            // 1. Create temporary staging file in cache directory
            tempStagingFile = new File(context.getCacheDir(), "restore_stage_" + System.currentTimeMillis() + ".tmp");

            try (InputStream in = openInputStream(context, sourceBackupUri);
                 OutputStream out = new FileOutputStream(tempStagingFile)) {
                if (in == null) return new RestoreResult(false, null, "Cannot open source restore input stream");
                byte[] buffer = new byte[64 * 1024];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                }
                out.flush();
            }

            // 2. Verify SHA-256 of staged file if expected checksum was provided
            if (expectedSha256 != null && !expectedSha256.isEmpty()) {
                Sha256ChecksumService.ChecksumResult check = Sha256ChecksumService.calculateChecksum(context, Uri.fromFile(tempStagingFile), null);
                if (!check.isSuccess() || !expectedSha256.equalsIgnoreCase(check.getSha256Digest())) {
                    cleanTemp(tempStagingFile);
                    return new RestoreResult(false, null, "Restored file SHA-256 verification failed!");
                }
            }

            // 3. Publish to final destination SAF Uri
            String targetName = restoredFileName != null ? restoredFileName : "restored_" + System.currentTimeMillis();
            Uri targetUri = Uri.withAppendedPath(destFolderUri, targetName);

            try (InputStream in = new FileInputStream(tempStagingFile);
                 OutputStream out = context.getContentResolver().openOutputStream(targetUri)) {
                if (out == null) {
                    cleanTemp(tempStagingFile);
                    return new RestoreResult(false, null, "Failed opening destination output stream");
                }
                byte[] buffer = new byte[64 * 1024];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                }
                out.flush();
            }

            cleanTemp(tempStagingFile);
            AppLogger.i(TAG, "File restored and verified successfully: " + targetUri);
            return new RestoreResult(true, targetUri, null);

        } catch (Exception e) {
            cleanTemp(tempStagingFile);
            AppLogger.e(TAG, "Failed file restore", e);
            return new RestoreResult(false, null, "Restore error: " + e.getMessage());
        }
    }

    private static InputStream openInputStream(Context context, Uri uri) throws Exception {
        if ("file".equalsIgnoreCase(uri.getScheme()) && uri.getPath() != null) {
            return new FileInputStream(new File(uri.getPath()));
        }
        return context.getContentResolver().openInputStream(uri);
    }

    private static void cleanTemp(File tempFile) {
        if (tempFile != null && tempFile.exists()) {
            tempFile.delete();
        }
    }
}
