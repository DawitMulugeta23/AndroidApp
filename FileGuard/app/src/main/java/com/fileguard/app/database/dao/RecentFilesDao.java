package com.fileguard.app.database.dao;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.fileguard.app.database.DatabaseContract;
import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.database.entities.RecentFileEntity;

import java.util.ArrayList;
import java.util.List;

/**
 * Data Access Object for recent_files table in fileguard.db.
 */
public class RecentFilesDao implements BaseDao<RecentFileEntity> {

    private final DatabaseHelper dbHelper;

    public RecentFilesDao(DatabaseHelper dbHelper) {
        this.dbHelper = dbHelper;
    }

    @Override
    public long insert(RecentFileEntity entity) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(DatabaseContract.RecentFilesTable.COLUMN_DOCUMENT_URI, entity.getDocumentUri());
        values.put(DatabaseContract.RecentFilesTable.COLUMN_DISPLAY_NAME, entity.getDisplayName());
        values.put(DatabaseContract.RecentFilesTable.COLUMN_MIME_TYPE, entity.getMimeType());
        values.put(DatabaseContract.RecentFilesTable.COLUMN_FILE_SIZE, entity.getFileSize());
        values.put(DatabaseContract.RecentFilesTable.COLUMN_ACCESSED_AT, entity.getAccessedAt());
        values.put(DatabaseContract.RecentFilesTable.COLUMN_OPERATION_TYPE, entity.getOperationType());

        return db.insert(DatabaseContract.RecentFilesTable.TABLE_NAME, null, values);
    }

    @Override
    public int update(RecentFileEntity entity) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(DatabaseContract.RecentFilesTable.COLUMN_ACCESSED_AT, entity.getAccessedAt());

        return db.update(
                DatabaseContract.RecentFilesTable.TABLE_NAME,
                values,
                DatabaseContract.RecentFilesTable.COLUMN_ID + " = ?",
                new String[]{String.valueOf(entity.getId())}
        );
    }

    @Override
    public int delete(RecentFileEntity entity) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        return db.delete(
                DatabaseContract.RecentFilesTable.TABLE_NAME,
                DatabaseContract.RecentFilesTable.COLUMN_ID + " = ?",
                new String[]{String.valueOf(entity.getId())}
        );
    }

    public int deleteByUri(String documentUri) {
        if (documentUri == null) return 0;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        return db.delete(
                DatabaseContract.RecentFilesTable.TABLE_NAME,
                DatabaseContract.RecentFilesTable.COLUMN_DOCUMENT_URI + " = ?",
                new String[]{documentUri}
        );
    }

    public int clearAllRecents() {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        return db.delete(DatabaseContract.RecentFilesTable.TABLE_NAME, null, null);
    }

    @Override
    public List<RecentFileEntity> getAll() {
        List<RecentFileEntity> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor cursor = db.query(
                DatabaseContract.RecentFilesTable.TABLE_NAME,
                null, null, null, null, null,
                DatabaseContract.RecentFilesTable.COLUMN_ACCESSED_AT + " DESC")) {

            if (cursor != null && cursor.moveToFirst()) {
                int idCol = cursor.getColumnIndexOrThrow(DatabaseContract.RecentFilesTable.COLUMN_ID);
                int uriCol = cursor.getColumnIndexOrThrow(DatabaseContract.RecentFilesTable.COLUMN_DOCUMENT_URI);
                int nameCol = cursor.getColumnIndexOrThrow(DatabaseContract.RecentFilesTable.COLUMN_DISPLAY_NAME);
                int mimeCol = cursor.getColumnIndexOrThrow(DatabaseContract.RecentFilesTable.COLUMN_MIME_TYPE);
                int sizeCol = cursor.getColumnIndexOrThrow(DatabaseContract.RecentFilesTable.COLUMN_FILE_SIZE);
                int timeCol = cursor.getColumnIndexOrThrow(DatabaseContract.RecentFilesTable.COLUMN_ACCESSED_AT);
                int typeCol = cursor.getColumnIndexOrThrow(DatabaseContract.RecentFilesTable.COLUMN_OPERATION_TYPE);

                do {
                    list.add(new RecentFileEntity(
                            cursor.getLong(idCol),
                            cursor.getString(uriCol),
                            cursor.getString(nameCol),
                            cursor.getString(mimeCol),
                            cursor.getLong(sizeCol),
                            cursor.getLong(timeCol),
                            cursor.getString(typeCol)
                    ));
                } while (cursor.moveToNext());
            }
        }
        return list;
    }
}
