package com.fileguard.app.monitoring;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.fileguard.app.database.DatabaseContract;
import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.models.FileChangeType;
import com.fileguard.app.models.SignatureMatchStatus;
import com.fileguard.app.services.FileSignatureDetector;
import com.fileguard.app.utils.AppLogger;

import java.util.ArrayList;
import java.util.List;

/**
 * SQLite database implementation of FileChangeRepository.
 */
public class FileChangeRepositoryImpl implements FileChangeRepository {

    private static final String TAG = "FileChangeRepositoryImpl";
    private final DatabaseHelper dbHelper;

    public FileChangeRepositoryImpl(DatabaseHelper dbHelper) {
        this.dbHelper = dbHelper;
    }

    @Override
    public long logChangeEvent(FileChangeEvent event) {
        if (event == null) return -1;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(DatabaseContract.FileChangeEventsTable.COLUMN_FILE_REFERENCE, event.getFileReference());
        values.put(DatabaseContract.FileChangeEventsTable.COLUMN_PREVIOUS_PATH, event.getPreviousPath());
        values.put(DatabaseContract.FileChangeEventsTable.COLUMN_CURRENT_PATH, event.getCurrentPath());
        values.put(DatabaseContract.FileChangeEventsTable.COLUMN_EVENT_TYPE, event.getEventType().name());
        values.put(DatabaseContract.FileChangeEventsTable.COLUMN_PREVIOUS_FILE_SIZE, event.getPreviousFileSize());
        values.put(DatabaseContract.FileChangeEventsTable.COLUMN_CURRENT_FILE_SIZE, event.getCurrentFileSize());
        values.put(DatabaseContract.FileChangeEventsTable.COLUMN_PREVIOUS_MODIFIED_AT, event.getPreviousModifiedAt());
        values.put(DatabaseContract.FileChangeEventsTable.COLUMN_CURRENT_MODIFIED_AT, event.getCurrentModifiedAt());
        values.put(DatabaseContract.FileChangeEventsTable.COLUMN_DETECTION_SOURCE, event.getDetectionSource());
        values.put(DatabaseContract.FileChangeEventsTable.COLUMN_PROCESSING_STATUS, event.getProcessingStatus());
        values.put(DatabaseContract.FileChangeEventsTable.COLUMN_DETECTED_AT, event.getDetectedAt());

        return db.insert(DatabaseContract.FileChangeEventsTable.TABLE_NAME, null, values);
    }

    @Override
    public List<FileChangeEvent> getAllChangeEvents() {
        return getRecentChangeEvents(100);
    }

    @Override
    public List<FileChangeEvent> getRecentChangeEvents(int limit) {
        List<FileChangeEvent> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        String limitClause = limit > 0 ? String.valueOf(limit) : "100";

        try (Cursor cursor = db.query(
                DatabaseContract.FileChangeEventsTable.TABLE_NAME,
                null, null, null, null, null,
                DatabaseContract.FileChangeEventsTable.COLUMN_DETECTED_AT + " DESC",
                limitClause)) {

            if (cursor != null && cursor.moveToFirst()) {
                int idCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileChangeEventsTable.COLUMN_ID);
                int refCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileChangeEventsTable.COLUMN_FILE_REFERENCE);
                int prevPathCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileChangeEventsTable.COLUMN_PREVIOUS_PATH);
                int currPathCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileChangeEventsTable.COLUMN_CURRENT_PATH);
                int typeCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileChangeEventsTable.COLUMN_EVENT_TYPE);
                int prevSizeCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileChangeEventsTable.COLUMN_PREVIOUS_FILE_SIZE);
                int currSizeCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileChangeEventsTable.COLUMN_CURRENT_FILE_SIZE);
                int prevDateCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileChangeEventsTable.COLUMN_PREVIOUS_MODIFIED_AT);
                int currDateCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileChangeEventsTable.COLUMN_CURRENT_MODIFIED_AT);
                int srcCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileChangeEventsTable.COLUMN_DETECTION_SOURCE);
                int statCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileChangeEventsTable.COLUMN_PROCESSING_STATUS);
                int dateCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileChangeEventsTable.COLUMN_DETECTED_AT);

                do {
                    FileChangeType type;
                    try {
                        type = FileChangeType.valueOf(cursor.getString(typeCol));
                    } catch (Exception e) {
                        type = FileChangeType.UNKNOWN_CHANGE;
                    }

                    list.add(new FileChangeEvent(
                            cursor.getLong(idCol),
                            cursor.getString(refCol),
                            cursor.getString(prevPathCol),
                            cursor.getString(currPathCol),
                            type,
                            cursor.getLong(prevSizeCol),
                            cursor.getLong(currSizeCol),
                            cursor.getLong(prevDateCol),
                            cursor.getLong(currDateCol),
                            cursor.getString(srcCol),
                            cursor.getString(statCol),
                            cursor.getLong(dateCol)
                    ));
                } while (cursor.moveToNext());
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Error fetching file change events", e);
        }
        return list;
    }

    @Override
    public void saveSignatureResult(FileSignatureDetector.FileTypeDetectionResult result) {
        if (result == null || result.getFileUri() == null) return;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(DatabaseContract.FileSignatureResultsTable.COLUMN_FILE_REFERENCE, result.getFileUri().toString());
        values.put(DatabaseContract.FileSignatureResultsTable.COLUMN_DECLARED_EXTENSION, result.getDeclaredExtension());
        values.put(DatabaseContract.FileSignatureResultsTable.COLUMN_DECLARED_MIME_TYPE, result.getDeclaredMimeType());
        values.put(DatabaseContract.FileSignatureResultsTable.COLUMN_DETECTED_FORMAT, result.getDetectedFormat());
        values.put(DatabaseContract.FileSignatureResultsTable.COLUMN_SIGNATURE_MATCH_STATUS, result.getMatchStatus().name());
        values.put(DatabaseContract.FileSignatureResultsTable.COLUMN_SIGNATURE_HEX, result.getSignatureHex());
        values.put(DatabaseContract.FileSignatureResultsTable.COLUMN_MISMATCH_DETAILS, result.getMismatchDetails());
        values.put(DatabaseContract.FileSignatureResultsTable.COLUMN_DETECTED_AT, System.currentTimeMillis());

        db.insertWithOnConflict(
                DatabaseContract.FileSignatureResultsTable.TABLE_NAME,
                null,
                values,
                SQLiteDatabase.CONFLICT_REPLACE
        );
    }

    @Override
    public List<FileSignatureDetector.FileTypeDetectionResult> getAllSignatureResults() {
        List<FileSignatureDetector.FileTypeDetectionResult> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();

        try (Cursor cursor = db.query(DatabaseContract.FileSignatureResultsTable.TABLE_NAME, null, null, null, null, null,
                DatabaseContract.FileSignatureResultsTable.COLUMN_DETECTED_AT + " DESC")) {

            if (cursor != null && cursor.moveToFirst()) {
                do {
                    list.add(parseSignatureResult(cursor));
                } while (cursor.moveToNext());
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Error reading signature results", e);
        }
        return list;
    }

    @Override
    public FileSignatureDetector.FileTypeDetectionResult getSignatureResultByRef(String fileReference) {
        if (fileReference == null || fileReference.isEmpty()) return null;
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor cursor = db.query(DatabaseContract.FileSignatureResultsTable.TABLE_NAME, null,
                DatabaseContract.FileSignatureResultsTable.COLUMN_FILE_REFERENCE + " = ?",
                new String[]{fileReference}, null, null, null)) {

            if (cursor != null && cursor.moveToFirst()) {
                return parseSignatureResult(cursor);
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Error fetching signature result by ref", e);
        }
        return null;
    }

    private FileSignatureDetector.FileTypeDetectionResult parseSignatureResult(Cursor cursor) {
        int refCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileSignatureResultsTable.COLUMN_FILE_REFERENCE);
        int extCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileSignatureResultsTable.COLUMN_DECLARED_EXTENSION);
        int mimeCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileSignatureResultsTable.COLUMN_DECLARED_MIME_TYPE);
        int fmtCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileSignatureResultsTable.COLUMN_DETECTED_FORMAT);
        int statCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileSignatureResultsTable.COLUMN_SIGNATURE_MATCH_STATUS);
        int hexCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileSignatureResultsTable.COLUMN_SIGNATURE_HEX);
        int detCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileSignatureResultsTable.COLUMN_MISMATCH_DETAILS);

        SignatureMatchStatus status;
        try {
            status = SignatureMatchStatus.valueOf(cursor.getString(statCol));
        } catch (Exception e) {
            status = SignatureMatchStatus.UNKNOWN_SIGNATURE;
        }

        return new FileSignatureDetector.FileTypeDetectionResult(
                android.net.Uri.parse(cursor.getString(refCol)),
                cursor.getString(extCol),
                cursor.getString(mimeCol),
                cursor.getString(fmtCol),
                status,
                cursor.getString(hexCol),
                cursor.getString(detCol)
        );
    }
}
