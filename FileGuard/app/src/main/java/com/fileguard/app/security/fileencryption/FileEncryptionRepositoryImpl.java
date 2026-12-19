package com.fileguard.app.security.fileencryption;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.fileguard.app.database.DatabaseContract;
import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.utils.AppLogger;

import java.util.ArrayList;
import java.util.List;

/**
 * SQLite database implementation for FileEncryptionRepository.
 */
public class FileEncryptionRepositoryImpl implements FileEncryptionRepository {

    private static final String TAG = "FileEncryptionRepositoryImpl";
    private final DatabaseHelper dbHelper;

    public FileEncryptionRepositoryImpl(DatabaseHelper dbHelper) {
        this.dbHelper = dbHelper;
    }

    @Override
    public void logOperation(String sourceName, String destName, String operationType, long fileSizeBytes,
                             String algorithm, int version, String status, long startedAt, long completedAt, String errorCode) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(DatabaseContract.FileEncryptionHistoryTable.COLUMN_SOURCE_DISPLAY_NAME, sourceName != null ? sourceName : "");
        values.put(DatabaseContract.FileEncryptionHistoryTable.COLUMN_DESTINATION_DISPLAY_NAME, destName != null ? destName : "");
        values.put(DatabaseContract.FileEncryptionHistoryTable.COLUMN_OPERATION_TYPE, operationType);
        values.put(DatabaseContract.FileEncryptionHistoryTable.COLUMN_FILE_SIZE_BYTES, fileSizeBytes);
        values.put(DatabaseContract.FileEncryptionHistoryTable.COLUMN_ENCRYPTION_ALGORITHM, algorithm);
        values.put(DatabaseContract.FileEncryptionHistoryTable.COLUMN_FORMAT_VERSION, version);
        values.put(DatabaseContract.FileEncryptionHistoryTable.COLUMN_OPERATION_STATUS, status);
        values.put(DatabaseContract.FileEncryptionHistoryTable.COLUMN_STARTED_AT, startedAt);
        values.put(DatabaseContract.FileEncryptionHistoryTable.COLUMN_COMPLETED_AT, completedAt);
        values.put(DatabaseContract.FileEncryptionHistoryTable.COLUMN_ERROR_CODE, errorCode != null ? errorCode : "");

        try {
            db.insert(DatabaseContract.FileEncryptionHistoryTable.TABLE_NAME, null, values);
            AppLogger.i(TAG, "Logged " + operationType + " operation status: " + status);
        } catch (Exception e) {
            AppLogger.e(TAG, "Error logging encryption history", e);
        }
    }

    @Override
    public List<FileEncryptionHistoryItem> getHistory() {
        List<FileEncryptionHistoryItem> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();

        try (Cursor cursor = db.query(
                DatabaseContract.FileEncryptionHistoryTable.TABLE_NAME,
                null, null, null, null, null,
                DatabaseContract.FileEncryptionHistoryTable.COLUMN_COMPLETED_AT + " DESC")) {

            if (cursor != null && cursor.moveToFirst()) {
                int idCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileEncryptionHistoryTable.COLUMN_ID);
                int srcCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileEncryptionHistoryTable.COLUMN_SOURCE_DISPLAY_NAME);
                int destCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileEncryptionHistoryTable.COLUMN_DESTINATION_DISPLAY_NAME);
                int typeCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileEncryptionHistoryTable.COLUMN_OPERATION_TYPE);
                int sizeCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileEncryptionHistoryTable.COLUMN_FILE_SIZE_BYTES);
                int algCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileEncryptionHistoryTable.COLUMN_ENCRYPTION_ALGORITHM);
                int verCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileEncryptionHistoryTable.COLUMN_FORMAT_VERSION);
                int statCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileEncryptionHistoryTable.COLUMN_OPERATION_STATUS);
                int startCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileEncryptionHistoryTable.COLUMN_STARTED_AT);
                int endCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileEncryptionHistoryTable.COLUMN_COMPLETED_AT);
                int errCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileEncryptionHistoryTable.COLUMN_ERROR_CODE);

                do {
                    list.add(new FileEncryptionHistoryItem(
                            cursor.getLong(idCol),
                            cursor.getString(srcCol),
                            cursor.getString(destCol),
                            cursor.getString(typeCol),
                            cursor.getLong(sizeCol),
                            cursor.getString(algCol),
                            cursor.getInt(verCol),
                            cursor.getString(statCol),
                            cursor.getLong(startCol),
                            cursor.getLong(endCol),
                            cursor.getString(errCol)
                    ));
                } while (cursor.moveToNext());
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Error reading encryption history", e);
        }
        return list;
    }

    @Override
    public int getEncryptedFilesCount() {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor cursor = db.rawQuery("SELECT COUNT(*) FROM " + DatabaseContract.FileEncryptionHistoryTable.TABLE_NAME +
                " WHERE " + DatabaseContract.FileEncryptionHistoryTable.COLUMN_OPERATION_TYPE + " = 'ENCRYPT' AND " +
                DatabaseContract.FileEncryptionHistoryTable.COLUMN_OPERATION_STATUS + " = 'SUCCESS'", null)) {
            if (cursor != null && cursor.moveToFirst()) {
                return cursor.getInt(0);
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Error counting encrypted files", e);
        }
        return 0;
    }
}
