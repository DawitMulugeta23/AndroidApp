package com.fileguard.app.database.dao;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;

import com.fileguard.app.database.DatabaseContract;
import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.models.FileItem;

import java.util.ArrayList;
import java.util.List;

/**
 * Data Access Object for scanned_files persistent metadata cache in fileguard.db.
 * Enables lightning-fast first loading from local database cache before background synchronization.
 */
public class ScannedFilesDao {

    private final DatabaseHelper dbHelper;

    public ScannedFilesDao(DatabaseHelper dbHelper) {
        this.dbHelper = dbHelper;
    }

    public void insertOrUpdate(FileItem item) {
        if (item == null || item.getUri() == null) return;
        try {
            SQLiteDatabase db = dbHelper.getWritableDatabase();
            ContentValues values = new ContentValues();
            values.put(DatabaseContract.ScannedFilesTable.COLUMN_DOCUMENT_URI, item.getUri().toString());
            values.put(DatabaseContract.ScannedFilesTable.COLUMN_DISPLAY_NAME, item.getName());
            values.put(DatabaseContract.ScannedFilesTable.COLUMN_MIME_TYPE, item.getMimeType());
            values.put(DatabaseContract.ScannedFilesTable.COLUMN_EXTENSION, item.getExtension());
            values.put(DatabaseContract.ScannedFilesTable.COLUMN_FILE_SIZE, item.getSize());
            values.put(DatabaseContract.ScannedFilesTable.COLUMN_LAST_MODIFIED, item.getLastModified());
            values.put(DatabaseContract.ScannedFilesTable.COLUMN_SCAN_STATUS, "CACHED");
            values.put(DatabaseContract.ScannedFilesTable.COLUMN_LAST_SCANNED_AT, System.currentTimeMillis());

            db.insertWithOnConflict(
                    DatabaseContract.ScannedFilesTable.TABLE_NAME,
                    null,
                    values,
                    SQLiteDatabase.CONFLICT_REPLACE
            );
        } catch (Exception ignored) {
        }
    }

    public List<FileItem> getAllCachedFiles() {
        List<FileItem> list = new ArrayList<>();
        try {
            SQLiteDatabase db = dbHelper.getReadableDatabase();
            try (Cursor cursor = db.query(DatabaseContract.ScannedFilesTable.TABLE_NAME, null, null, null, null, null,
                    DatabaseContract.ScannedFilesTable.COLUMN_LAST_MODIFIED + " DESC")) {
                if (cursor != null && cursor.moveToFirst()) {
                    int uriCol = cursor.getColumnIndexOrThrow(DatabaseContract.ScannedFilesTable.COLUMN_DOCUMENT_URI);
                    int nameCol = cursor.getColumnIndexOrThrow(DatabaseContract.ScannedFilesTable.COLUMN_DISPLAY_NAME);
                    int mimeCol = cursor.getColumnIndexOrThrow(DatabaseContract.ScannedFilesTable.COLUMN_MIME_TYPE);
                    int sizeCol = cursor.getColumnIndexOrThrow(DatabaseContract.ScannedFilesTable.COLUMN_FILE_SIZE);
                    int dateCol = cursor.getColumnIndexOrThrow(DatabaseContract.ScannedFilesTable.COLUMN_LAST_MODIFIED);

                    do {
                        String uriStr = cursor.getString(uriCol);
                        Uri uri = Uri.parse(uriStr);
                        list.add(new FileItem(
                                uriStr,
                                cursor.getString(nameCol),
                                uri,
                                uri.getPath(),
                                cursor.getLong(sizeCol),
                                cursor.getString(mimeCol),
                                cursor.getLong(dateCol),
                                false
                        ));
                    } while (cursor.moveToNext());
                }
            }
        } catch (Exception ignored) {
        }
        return list;
    }
}
