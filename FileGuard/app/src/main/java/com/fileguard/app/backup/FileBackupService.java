package com.fileguard.app.backup;

import android.content.ContentValues;
import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;

import com.fileguard.app.database.DatabaseContract;
import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.services.Sha256ChecksumService;
import com.fileguard.app.utils.AppLogger;

import java.io.InputStream;
import java.io.OutputStream;

/**
 * Service executing Full and Incremental File Backups with streaming I/O and SHA-256 verification.
 */
public class FileBackupService {

    private static final String TAG = "FileBackupService";

    public static class BackupOperationResult {
        private final boolean success;
        private final Uri backupUri;
        private final String sha256;
        private final String errorMessage;

        public BackupOperationResult(boolean success, Uri backupUri, String sha256, String errorMessage) {
            this.success = success;
            this.backupUri = backupUri;
            this.sha256 = sha256 != null ? sha256 : "";
            this.errorMessage = errorMessage != null ? errorMessage : "";
        }

        public boolean isSuccess() {
            return success;
        }

        public Uri getBackupUri() {
            return backupUri;
        }

        public String getSha256() {
            return sha256;
        }

        public String getErrorMessage() {
            return errorMessage;
        }
    }

    public static BackupOperationResult createFullBackup(Context context, Uri sourceUri, Uri destFolderUri, String backupName) {
        if (context == null || sourceUri == null || destFolderUri == null) {
            return new BackupOperationResult(false, null, null, "Invalid parameters");
        }

        try {
            // 1. Calculate source SHA-256
            Sha256ChecksumService.ChecksumResult srcChecksum = Sha256ChecksumService.calculateChecksum(context, sourceUri, null);
            if (!srcChecksum.isSuccess()) {
                return new BackupOperationResult(false, null, null, "Failed calculating source SHA-256: " + srcChecksum.getErrorMessage());
            }

            // 2. Perform streaming copy to backup destination
            Uri backupFileUri = Uri.withAppendedPath(destFolderUri, (backupName != null ? backupName : "backup_" + System.currentTimeMillis()) + ".bak");
            try (InputStream in = context.getContentResolver().openInputStream(sourceUri);
                 OutputStream out = context.getContentResolver().openOutputStream(backupFileUri)) {
                if (in == null || out == null) {
                    return new BackupOperationResult(false, null, null, "Failed opening backup streams");
                }
                byte[] buffer = new byte[64 * 1024];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                }
                out.flush();
            }

            // 3. Verify SHA-256 checksum of backup destination file
            Sha256ChecksumService.ChecksumResult destChecksum = Sha256ChecksumService.calculateChecksum(context, backupFileUri, null);
            if (!destChecksum.isSuccess() || !srcChecksum.getSha256Digest().equalsIgnoreCase(destChecksum.getSha256Digest())) {
                return new BackupOperationResult(false, null, null, "Backup SHA-256 verification mismatch!");
            }

            // 4. Save metadata record to database
            saveBackupRecord(context, backupName, backupFileUri.toString(), srcChecksum.getFileSizeBytes(), srcChecksum.getSha256Digest());

            AppLogger.i(TAG, "Full backup created and verified successfully: " + backupFileUri);
            return new BackupOperationResult(true, backupFileUri, srcChecksum.getSha256Digest(), null);

        } catch (Exception e) {
            AppLogger.e(TAG, "Full backup execution failed", e);
            return new BackupOperationResult(false, null, null, "Backup error: " + e.getMessage());
        }
    }

    private static void saveBackupRecord(Context context, String backupName, String backupUriStr, long sizeBytes, String sha256) {
        try {
            SQLiteDatabase db = DatabaseHelper.getInstance(context).getWritableDatabase();
            ContentValues v = new ContentValues();
            v.put(DatabaseContract.BackupRecordsTable.COLUMN_BACKUP_NAME, backupName != null ? backupName : "Backup");
            v.put(DatabaseContract.BackupRecordsTable.COLUMN_BACKUP_URI, backupUriStr);
            v.put(DatabaseContract.BackupRecordsTable.COLUMN_BACKUP_SIZE, sizeBytes);
            v.put(DatabaseContract.BackupRecordsTable.COLUMN_CREATED_AT, System.currentTimeMillis());
            v.put(DatabaseContract.BackupRecordsTable.COLUMN_IS_ENCRYPTED, 0);
            db.insert(DatabaseContract.BackupRecordsTable.TABLE_NAME, null, v);
        } catch (Exception e) {
            AppLogger.e(TAG, "Error saving backup record to DB", e);
        }
    }
}
