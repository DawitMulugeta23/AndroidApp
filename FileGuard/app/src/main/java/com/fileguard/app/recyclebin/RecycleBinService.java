package com.fileguard.app.recyclebin;

import android.content.ContentValues;
import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;

import com.fileguard.app.database.DatabaseContract;
import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.services.FileOperationService;
import com.fileguard.app.services.Sha256ChecksumService;
import com.fileguard.app.utils.AppLogger;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Service executing verified copy-and-delete Smart Recycle Bin operations.
 * Deletes original file ONLY after SHA-256 verification of the recycled copy.
 */
public class RecycleBinService {

    private static final String TAG = "RecycleBinService";

    public static boolean moveToRecycleBin(Context context, Uri originalUri, String originalName, long fileSize) {
        if (context == null || originalUri == null || originalName == null) return false;

        try {
            // 1. Calculate original SHA-256
            Sha256ChecksumService.ChecksumResult srcChecksum = Sha256ChecksumService.calculateChecksum(context, originalUri, null);
            if (!srcChecksum.isSuccess()) {
                AppLogger.e(TAG, "Failed calculating original SHA-256 for recycle bin move");
                return false;
            }

            // 2. Prepare recycle bin app-private storage folder
            File recycleDir = new File(context.getFilesDir(), "recycle_bin");
            if (!recycleDir.exists() && !recycleDir.mkdirs()) return false;

            File recycleFile = new File(recycleDir, "rec_" + System.currentTimeMillis() + "_" + originalName);

            // 3. Stream copy to recycle file
            try (InputStream in = context.getContentResolver().openInputStream(originalUri);
                 OutputStream out = new FileOutputStream(recycleFile)) {
                if (in == null) return false;
                byte[] buffer = new byte[64 * 1024];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                }
                out.flush();
            }

            // 4. Verify SHA-256 of recycled copy
            Sha256ChecksumService.ChecksumResult destChecksum = Sha256ChecksumService.calculateChecksum(context, Uri.fromFile(recycleFile), null);
            if (!destChecksum.isSuccess() || !srcChecksum.getSha256Digest().equalsIgnoreCase(destChecksum.getSha256Digest())) {
                AppLogger.e(TAG, "Recycle Bin copy SHA-256 verification failed!");
                if (recycleFile.exists()) recycleFile.delete();
                return false;
            }

            // 5. Delete original file ONLY AFTER verification!
            boolean originalDeleted = FileOperationService.deleteFile(context, originalUri);
            if (!originalDeleted) {
                AppLogger.w(TAG, "Failed deleting original file after recycling copy created.");
            }

            // 6. Record in SQLite Database
            saveRecycleBinRecord(context, originalUri.toString(), recycleFile.getAbsolutePath(), originalName, srcChecksum.getFileSizeBytes(), srcChecksum.getSha256Digest());

            AppLogger.i(TAG, "Successfully moved file to Smart Recycle Bin: " + originalName);
            return true;

        } catch (Exception e) {
            AppLogger.e(TAG, "Error moving file to Smart Recycle Bin", e);
            return false;
        }
    }

    private static void saveRecycleBinRecord(Context context, String origRef, String recRef, String filename, long size, String sha256) {
        try {
            SQLiteDatabase db = DatabaseHelper.getInstance(context).getWritableDatabase();
            long now = System.currentTimeMillis();
            long expiresAt = now + (30L * 24 * 60 * 60 * 1000); // 30-day retention default

            ContentValues v = new ContentValues();
            v.put(DatabaseContract.RecycleBinItemsTable.COLUMN_ORIGINAL_FILE_REFERENCE, origRef);
            v.put(DatabaseContract.RecycleBinItemsTable.COLUMN_RECOVERABLE_FILE_REFERENCE, recRef);
            v.put(DatabaseContract.RecycleBinItemsTable.COLUMN_ORIGINAL_LOGICAL_IDENTIFIER, filename);
            v.put(DatabaseContract.RecycleBinItemsTable.COLUMN_ORIGINAL_FILENAME, filename);
            v.put(DatabaseContract.RecycleBinItemsTable.COLUMN_FILE_SIZE, size);
            v.put(DatabaseContract.RecycleBinItemsTable.COLUMN_SHA256, sha256);
            v.put(DatabaseContract.RecycleBinItemsTable.COLUMN_DELETION_METHOD, "VERIFIED_COPY_DELETE");
            v.put(DatabaseContract.RecycleBinItemsTable.COLUMN_DELETED_AT, now);
            v.put(DatabaseContract.RecycleBinItemsTable.COLUMN_EXPIRES_AT, expiresAt);
            v.put(DatabaseContract.RecycleBinItemsTable.COLUMN_RECOVERY_STATUS, "RECOVERABLE");

            db.insert(DatabaseContract.RecycleBinItemsTable.TABLE_NAME, null, v);
        } catch (Exception e) {
            AppLogger.e(TAG, "Error saving recycle bin record to DB", e);
        }
    }
}
