package com.fileguard.app.database.dao;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.fileguard.app.database.DatabaseContract;
import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.database.entities.AppSettingsEntity;

import java.util.ArrayList;
import java.util.List;

/**
 * Data Access Object for managing app_settings table in fileguard.db.
 */
public class AppSettingsDao implements BaseDao<AppSettingsEntity> {

    private final DatabaseHelper dbHelper;

    public AppSettingsDao(DatabaseHelper dbHelper) {
        this.dbHelper = dbHelper;
    }

    @Override
    public long insert(AppSettingsEntity entity) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(DatabaseContract.AppSettingsTable.COLUMN_KEY, entity.getKey());
        values.put(DatabaseContract.AppSettingsTable.COLUMN_VALUE, entity.getValue());
        values.put(DatabaseContract.AppSettingsTable.COLUMN_CATEGORY, entity.getCategory());
        values.put(DatabaseContract.AppSettingsTable.COLUMN_UPDATED_AT, entity.getUpdatedAt());

        return db.insertWithOnConflict(
                DatabaseContract.AppSettingsTable.TABLE_NAME,
                null,
                values,
                SQLiteDatabase.CONFLICT_REPLACE
        );
    }

    @Override
    public int update(AppSettingsEntity entity) {
        return (int) insert(entity);
    }

    @Override
    public int delete(AppSettingsEntity entity) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        return db.delete(
                DatabaseContract.AppSettingsTable.TABLE_NAME,
                DatabaseContract.AppSettingsTable.COLUMN_KEY + " = ?",
                new String[]{entity.getKey()}
        );
    }

    @Override
    public List<AppSettingsEntity> getAll() {
        List<AppSettingsEntity> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor cursor = db.query(
                DatabaseContract.AppSettingsTable.TABLE_NAME,
                null, null, null, null, null, null)) {

            if (cursor != null && cursor.moveToFirst()) {
                int keyIndex = cursor.getColumnIndexOrThrow(DatabaseContract.AppSettingsTable.COLUMN_KEY);
                int valueIndex = cursor.getColumnIndexOrThrow(DatabaseContract.AppSettingsTable.COLUMN_VALUE);
                int categoryIndex = cursor.getColumnIndexOrThrow(DatabaseContract.AppSettingsTable.COLUMN_CATEGORY);
                int updatedIndex = cursor.getColumnIndexOrThrow(DatabaseContract.AppSettingsTable.COLUMN_UPDATED_AT);

                do {
                    list.add(new AppSettingsEntity(
                            cursor.getString(keyIndex),
                            cursor.getString(valueIndex),
                            cursor.getString(categoryIndex),
                            cursor.getLong(updatedIndex)
                    ));
                } while (cursor.moveToNext());
            }
        }
        return list;
    }

    public String getValue(String key, String defaultValue) {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor cursor = db.query(
                DatabaseContract.AppSettingsTable.TABLE_NAME,
                new String[]{DatabaseContract.AppSettingsTable.COLUMN_VALUE},
                DatabaseContract.AppSettingsTable.COLUMN_KEY + " = ?",
                new String[]{key}, null, null, null)) {

            if (cursor != null && cursor.moveToFirst()) {
                return cursor.getString(0);
            }
        }
        return defaultValue;
    }
}
