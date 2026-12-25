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
        logOperation(sourceName, destName, operationType, fileSizeBytes, algorithm, version, status, startedAt, completedAt, errorCode, "");
    }

    @Override
    public void logOperation(String sourceName, String destName, String operationType, long fileSizeBytes,
                             String algorithm, int version, String status, long startedAt, long completedAt,
                             String errorCode, String destinationUri) {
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
        values.put(DatabaseContract.FileEncryptionHistoryTable.COLUMN_DESTINATION_URI, destinationUri != null ? destinationUri : "");

        try {
            long rowId = db.insert(DatabaseContract.FileEncryptionHistoryTable.TABLE_NAME, null, values);
            if (rowId < 0) {
                AppLogger.e(TAG, "Unable to insert " + operationType + " history row");
                return;
            }
            AppLogger.i(TAG, "Logged " + operationType + " operation status: " + status + " (row " + rowId + ")");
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
                int idCol = cursor.getColumnIndex(DatabaseContract.FileEncryptionHistoryTable.COLUMN_ID);
                int srcCol = cursor.getColumnIndex(DatabaseContract.FileEncryptionHistoryTable.COLUMN_SOURCE_DISPLAY_NAME);
                int destCol = cursor.getColumnIndex(DatabaseContract.FileEncryptionHistoryTable.COLUMN_DESTINATION_DISPLAY_NAME);
                int typeCol = cursor.getColumnIndex(DatabaseContract.FileEncryptionHistoryTable.COLUMN_OPERATION_TYPE);
                int sizeCol = cursor.getColumnIndex(DatabaseContract.FileEncryptionHistoryTable.COLUMN_FILE_SIZE_BYTES);
                int algCol = cursor.getColumnIndex(DatabaseContract.FileEncryptionHistoryTable.COLUMN_ENCRYPTION_ALGORITHM);
                int verCol = cursor.getColumnIndex(DatabaseContract.FileEncryptionHistoryTable.COLUMN_FORMAT_VERSION);
                int statCol = cursor.getColumnIndex(DatabaseContract.FileEncryptionHistoryTable.COLUMN_OPERATION_STATUS);
                int startCol = cursor.getColumnIndex(DatabaseContract.FileEncryptionHistoryTable.COLUMN_STARTED_AT);
                int endCol = cursor.getColumnIndex(DatabaseContract.FileEncryptionHistoryTable.COLUMN_COMPLETED_AT);
                int errCol = cursor.getColumnIndex(DatabaseContract.FileEncryptionHistoryTable.COLUMN_ERROR_CODE);
                int destUriCol = cursor.getColumnIndex(DatabaseContract.FileEncryptionHistoryTable.COLUMN_DESTINATION_URI);

                do {
                    String destUri = (destUriCol != -1 && !cursor.isNull(destUriCol)) ? cursor.getString(destUriCol) : "";
                    if (idCol < 0 || srcCol < 0 || destCol < 0 || typeCol < 0 || sizeCol < 0
                            || algCol < 0 || verCol < 0 || statCol < 0 || startCol < 0
                            || endCol < 0 || errCol < 0) {
                        AppLogger.e(TAG, "Encryption history schema is incomplete");
                        break;
                    }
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
                            cursor.getString(errCol),
                            destUri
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
