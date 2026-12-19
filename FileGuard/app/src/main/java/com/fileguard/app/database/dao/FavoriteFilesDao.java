package com.fileguard.app.database.dao;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.fileguard.app.database.DatabaseContract;
import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.database.entities.FavoriteFileEntity;

import java.util.ArrayList;
import java.util.List;

/**
 * Data Access Object for favorite_files table in fileguard.db.
 */
public class FavoriteFilesDao implements BaseDao<FavoriteFileEntity> {

    private final DatabaseHelper dbHelper;

    public FavoriteFilesDao(DatabaseHelper dbHelper) {
        this.dbHelper = dbHelper;
    }

    @Override
    public long insert(FavoriteFileEntity entity) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(DatabaseContract.FavoriteFilesTable.COLUMN_CONTENT_URI, entity.getContentUri());
        values.put(DatabaseContract.FavoriteFilesTable.COLUMN_FILE_NAME, entity.getFileName());
        values.put(DatabaseContract.FavoriteFilesTable.COLUMN_MIME_TYPE, entity.getMimeType());
        values.put(DatabaseContract.FavoriteFilesTable.COLUMN_FILE_SIZE, entity.getFileSize());
        values.put(DatabaseContract.FavoriteFilesTable.COLUMN_ADDED_AT, entity.getAddedAt());

        return db.insertWithOnConflict(
                DatabaseContract.FavoriteFilesTable.TABLE_NAME,
                null,
                values,
                SQLiteDatabase.CONFLICT_REPLACE
        );
    }

    @Override
    public int update(FavoriteFileEntity entity) {
        return (int) insert(entity);
    }

    @Override
    public int delete(FavoriteFileEntity entity) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        return db.delete(
                DatabaseContract.FavoriteFilesTable.TABLE_NAME,
                DatabaseContract.FavoriteFilesTable.COLUMN_CONTENT_URI + " = ?",
                new String[]{entity.getContentUri()}
        );
    }

    public boolean isFavorite(String uri) {
        if (uri == null) return false;
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor cursor = db.query(
                DatabaseContract.FavoriteFilesTable.TABLE_NAME,
                new String[]{DatabaseContract.FavoriteFilesTable.COLUMN_ID},
                DatabaseContract.FavoriteFilesTable.COLUMN_CONTENT_URI + " = ?",
                new String[]{uri}, null, null, null)) {

            return cursor != null && cursor.getCount() > 0;
        }
    }

    public int removeFavoriteByUri(String uri) {
        if (uri == null) return 0;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        return db.delete(
                DatabaseContract.FavoriteFilesTable.TABLE_NAME,
                DatabaseContract.FavoriteFilesTable.COLUMN_CONTENT_URI + " = ?",
                new String[]{uri}
        );
    }

    @Override
    public List<FavoriteFileEntity> getAll() {
        List<FavoriteFileEntity> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor cursor = db.query(
                DatabaseContract.FavoriteFilesTable.TABLE_NAME,
                null, null, null, null, null,
                DatabaseContract.FavoriteFilesTable.COLUMN_ADDED_AT + " DESC")) {

            if (cursor != null && cursor.moveToFirst()) {
                int idCol = cursor.getColumnIndexOrThrow(DatabaseContract.FavoriteFilesTable.COLUMN_ID);
                int uriCol = cursor.getColumnIndexOrThrow(DatabaseContract.FavoriteFilesTable.COLUMN_CONTENT_URI);
                int nameCol = cursor.getColumnIndexOrThrow(DatabaseContract.FavoriteFilesTable.COLUMN_FILE_NAME);
                int mimeCol = cursor.getColumnIndexOrThrow(DatabaseContract.FavoriteFilesTable.COLUMN_MIME_TYPE);
                int sizeCol = cursor.getColumnIndexOrThrow(DatabaseContract.FavoriteFilesTable.COLUMN_FILE_SIZE);
                int dateCol = cursor.getColumnIndexOrThrow(DatabaseContract.FavoriteFilesTable.COLUMN_ADDED_AT);

                do {
                    list.add(new FavoriteFileEntity(
                            cursor.getLong(idCol),
                            cursor.getString(uriCol),
                            cursor.getString(nameCol),
                            cursor.getString(mimeCol),
                            cursor.getLong(sizeCol),
                            cursor.getLong(dateCol)
                    ));
                } while (cursor.moveToNext());
            }
        }
        return list;
    }
}
