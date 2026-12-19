package com.fileguard.app.versioning;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;

import com.fileguard.app.database.DatabaseContract;
import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.services.Sha256ChecksumService;
import com.fileguard.app.utils.AppLogger;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Service tracking file versions based on SHA-256 content changes (not timestamp alone).
 */
public class FileVersionService {

    private static final String TAG = "FileVersionService";

    public static boolean createFileVersion(Context context, Uri fileUri, String logicalIdentifier) {
        if (context == null || fileUri == null || logicalIdentifier == null) return false;

        try {
            // 1. Compute SHA-256 of file content
            Sha256ChecksumService.ChecksumResult checksum = Sha256ChecksumService.calculateChecksum(context, fileUri, null);
            if (!checksum.isSuccess()) return false;

            SQLiteDatabase db = DatabaseHelper.getInstance(context).getWritableDatabase();

            // 2. Check if latest version has the exact same SHA-256 checksum
            String lastSha256 = getLastVersionSha256(db, logicalIdentifier);
            if (checksum.getSha256Digest().equalsIgnoreCase(lastSha256)) {
                AppLogger.d(TAG, "Content unchanged for " + logicalIdentifier + ". Skipping duplicate version creation.");
                return true;
            }

            // 3. Save new version copy to app-private storage
            File verDir = new File(context.getFilesDir(), "file_versions");
            if (!verDir.exists() && !verDir.mkdirs()) return false;

            int nextVerNum = getNextVersionNumber(db, logicalIdentifier);
            File verFile = new File(verDir, "v" + nextVerNum + "_" + logicalIdentifier);

            try (InputStream in = context.getContentResolver().openInputStream(fileUri);
                 OutputStream out = new FileOutputStream(verFile)) {
                if (in == null) return false;
                byte[] buffer = new byte[64 * 1024];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                }
                out.flush();
            }

            // 4. Save record to SQLite
            ContentValues v = new ContentValues();
            v.put(DatabaseContract.FileVersionsTable.COLUMN_LOGICAL_FILE_IDENTIFIER, logicalIdentifier);
            v.put(DatabaseContract.FileVersionsTable.COLUMN_ORIGINAL_FILE_REFERENCE, fileUri.toString());
            v.put(DatabaseContract.FileVersionsTable.COLUMN_VERSION_NUMBER, nextVerNum);
            v.put(DatabaseContract.FileVersionsTable.COLUMN_VERSION_FILE_REFERENCE, verFile.getAbsolutePath());
            v.put(DatabaseContract.FileVersionsTable.COLUMN_FILE_SIZE, checksum.getFileSizeBytes());
            v.put(DatabaseContract.FileVersionsTable.COLUMN_SHA256, checksum.getSha256Digest());
            v.put(DatabaseContract.FileVersionsTable.COLUMN_CREATED_AT, System.currentTimeMillis());
            v.put(DatabaseContract.FileVersionsTable.COLUMN_VERSION_STATUS, "ACTIVE");

            db.insert(DatabaseContract.FileVersionsTable.TABLE_NAME, null, v);
            AppLogger.i(TAG, "Created File Version v" + nextVerNum + " for " + logicalIdentifier);
            return true;

        } catch (Exception e) {
            AppLogger.e(TAG, "Error creating file version", e);
            return false;
        }
    }

    private static String getLastVersionSha256(SQLiteDatabase db, String logicalId) {
        try (Cursor c = db.query(
                DatabaseContract.FileVersionsTable.TABLE_NAME,
                new String[]{DatabaseContract.FileVersionsTable.COLUMN_SHA256},
                DatabaseContract.FileVersionsTable.COLUMN_LOGICAL_FILE_IDENTIFIER + " = ?",
                new String[]{logicalId}, null, null,
                DatabaseContract.FileVersionsTable.COLUMN_VERSION_NUMBER + " DESC", "1")) {

            if (c != null && c.moveToFirst()) {
                return c.getString(0);
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Error querying last version SHA-256", e);
        }
        return "";
    }

    private static int getNextVersionNumber(SQLiteDatabase db, String logicalId) {
        try (Cursor c = db.query(
                DatabaseContract.FileVersionsTable.TABLE_NAME,
                new String[]{"MAX(" + DatabaseContract.FileVersionsTable.COLUMN_VERSION_NUMBER + ")"},
                DatabaseContract.FileVersionsTable.COLUMN_LOGICAL_FILE_IDENTIFIER + " = ?",
                new String[]{logicalId}, null, null, null)) {

            if (c != null && c.moveToFirst()) {
                return c.getInt(0) + 1;
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Error querying max version number", e);
        }
        return 1;
    }
}
