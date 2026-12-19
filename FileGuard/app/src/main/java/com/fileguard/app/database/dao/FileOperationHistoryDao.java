package com.fileguard.app.database.dao;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.fileguard.app.database.DatabaseContract;
import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.database.entities.FileOperationEntity;

import java.util.ArrayList;
import java.util.List;

/**
 * Data Access Object for file_operation_history table in fileguard.db.
 */
public class FileOperationHistoryDao implements BaseDao<FileOperationEntity> {

    private final DatabaseHelper dbHelper;

    public FileOperationHistoryDao(DatabaseHelper dbHelper) {
        this.dbHelper = dbHelper;
    }

    @Override
    public long insert(FileOperationEntity entity) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(DatabaseContract.FileOperationHistoryTable.COLUMN_OPERATION_TYPE, entity.getOperationType());
        values.put(DatabaseContract.FileOperationHistoryTable.COLUMN_SOURCE_URI, entity.getSourceUri());
        values.put(DatabaseContract.FileOperationHistoryTable.COLUMN_DESTINATION_URI, entity.getDestinationUri());
        values.put(DatabaseContract.FileOperationHistoryTable.COLUMN_TIMESTAMP, entity.getTimestamp());
        values.put(DatabaseContract.FileOperationHistoryTable.COLUMN_SUCCESS, entity.isSuccess() ? 1 : 0);

        return db.insert(DatabaseContract.FileOperationHistoryTable.TABLE_NAME, null, values);
    }

    @Override
    public int update(FileOperationEntity entity) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(DatabaseContract.FileOperationHistoryTable.COLUMN_SUCCESS, entity.isSuccess() ? 1 : 0);

        return db.update(
                DatabaseContract.FileOperationHistoryTable.TABLE_NAME,
                values,
                DatabaseContract.FileOperationHistoryTable.COLUMN_ID + " = ?",
                new String[]{String.valueOf(entity.getId())}
        );
    }

    @Override
    public int delete(FileOperationEntity entity) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        return db.delete(
                DatabaseContract.FileOperationHistoryTable.TABLE_NAME,
                DatabaseContract.FileOperationHistoryTable.COLUMN_ID + " = ?",
                new String[]{String.valueOf(entity.getId())}
        );
    }

    @Override
    public List<FileOperationEntity> getAll() {
        List<FileOperationEntity> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor cursor = db.query(
                DatabaseContract.FileOperationHistoryTable.TABLE_NAME,
                null, null, null, null, null,
                DatabaseContract.FileOperationHistoryTable.COLUMN_TIMESTAMP + " DESC")) {

            if (cursor != null && cursor.moveToFirst()) {
                int idIndex = cursor.getColumnIndexOrThrow(DatabaseContract.FileOperationHistoryTable.COLUMN_ID);
                int typeIndex = cursor.getColumnIndexOrThrow(DatabaseContract.FileOperationHistoryTable.COLUMN_OPERATION_TYPE);
                int srcIndex = cursor.getColumnIndexOrThrow(DatabaseContract.FileOperationHistoryTable.COLUMN_SOURCE_URI);
                int destIndex = cursor.getColumnIndexOrThrow(DatabaseContract.FileOperationHistoryTable.COLUMN_DESTINATION_URI);
                int timeIndex = cursor.getColumnIndexOrThrow(DatabaseContract.FileOperationHistoryTable.COLUMN_TIMESTAMP);
                int successIndex = cursor.getColumnIndexOrThrow(DatabaseContract.FileOperationHistoryTable.COLUMN_SUCCESS);

                do {
                    list.add(new FileOperationEntity(
                            cursor.getLong(idIndex),
                            cursor.getString(typeIndex),
                            cursor.getString(srcIndex),
                            cursor.getString(destIndex),
                            cursor.getLong(timeIndex),
                            cursor.getInt(successIndex) == 1
                    ));
                } while (cursor.moveToNext());
            }
        }
        return list;
    }
}
