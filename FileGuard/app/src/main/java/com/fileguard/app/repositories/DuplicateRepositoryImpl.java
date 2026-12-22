package com.fileguard.app.repositories;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.fileguard.app.database.DatabaseContract;
import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.domain.repository.DuplicateRepository;
import com.fileguard.app.models.DuplicateGroup;
import com.fileguard.app.models.FileItem;
import com.fileguard.app.models.ScanHistoryItem;
import com.fileguard.app.utils.AppLogger;

import java.util.ArrayList;
import java.util.List;

/**
 * Repository implementation managing SQLite persistence for duplicate detection groups,
 * item associations, hash caching, and scan execution history.
 */
public class DuplicateRepositoryImpl implements DuplicateRepository {

    private static final String TAG = "DuplicateRepositoryImpl";
    private final DatabaseHelper dbHelper;

    public DuplicateRepositoryImpl(DatabaseHelper dbHelper) {
        this.dbHelper = dbHelper;
    }

    @Override
    public void saveScanResults(List<DuplicateGroup> exactGroups, List<DuplicateGroup> similarGroups, int totalFilesExamined) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.beginTransaction();
        try {
            long now = System.currentTimeMillis();
            long totalReclaimable = 0;

            // Clear old scan groups
            db.delete(DatabaseContract.DuplicateGroupsTable.TABLE_NAME, null, null);
            db.delete(DatabaseContract.DuplicateGroupItemsTable.TABLE_NAME, null, null);

            // Save Exact Groups
            if (exactGroups != null) {
                for (DuplicateGroup group : exactGroups) {
                    totalReclaimable += group.getReclaimableBytes();
                    long groupId = insertGroup(db, group, now);
                    insertGroupItems(db, groupId, group.getFiles());
                }
            }

            // Save Similar Groups
            if (similarGroups != null) {
                for (DuplicateGroup group : similarGroups) {
                    long groupId = insertGroup(db, group, now);
                    insertGroupItems(db, groupId, group.getFiles());
                }
            }

            // Save Scan History Record
            ContentValues historyValues = new ContentValues();
            historyValues.put(DatabaseContract.ScanHistoryTable.COLUMN_SCAN_STARTED_AT, now - 3000);
            historyValues.put(DatabaseContract.ScanHistoryTable.COLUMN_SCAN_COMPLETED_AT, now);
            historyValues.put(DatabaseContract.ScanHistoryTable.COLUMN_SCAN_STATUS, "COMPLETED");
            historyValues.put(DatabaseContract.ScanHistoryTable.COLUMN_FILES_EXAMINED, totalFilesExamined);
            historyValues.put(DatabaseContract.ScanHistoryTable.COLUMN_EXACT_GROUPS_FOUND, exactGroups != null ? exactGroups.size() : 0);
            historyValues.put(DatabaseContract.ScanHistoryTable.COLUMN_SIMILAR_GROUPS_FOUND, similarGroups != null ? similarGroups.size() : 0);
            historyValues.put(DatabaseContract.ScanHistoryTable.COLUMN_RECLAIMABLE_BYTES, totalReclaimable);

            db.insert(DatabaseContract.ScanHistoryTable.TABLE_NAME, null, historyValues);

            db.setTransactionSuccessful();
            AppLogger.i(TAG, "Duplicate scan results saved successfully into SQLite database.");
        } catch (Exception e) {
            AppLogger.e(TAG, "Error saving scan results", e);
        } finally {
            db.endTransaction();
        }
    }

    @Override
    public List<DuplicateGroup> getGroupsByType(String groupType) {
        List<DuplicateGroup> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();

        try (Cursor cursor = db.query(
                DatabaseContract.DuplicateGroupsTable.TABLE_NAME,
                null,
                DatabaseContract.DuplicateGroupsTable.COLUMN_GROUP_TYPE + " = ?",
                new String[]{groupType}, null, null,
                DatabaseContract.DuplicateGroupsTable.COLUMN_CREATED_AT + " DESC")) {

            if (cursor != null && cursor.moveToFirst()) {
                int idCol = cursor.getColumnIndexOrThrow(DatabaseContract.DuplicateGroupsTable.COLUMN_ID);
                int hashCol = cursor.getColumnIndexOrThrow(DatabaseContract.DuplicateGroupsTable.COLUMN_GROUP_HASH);
                int methodCol = cursor.getColumnIndexOrThrow(DatabaseContract.DuplicateGroupsTable.COLUMN_COMPARISON_METHOD);
                int thresholdCol = cursor.getColumnIndexOrThrow(DatabaseContract.DuplicateGroupsTable.COLUMN_SIMILARITY_THRESHOLD);

                do {
                    long groupId = cursor.getLong(idCol);
                    String hash = cursor.getString(hashCol);
                    String method = cursor.getString(methodCol);
                    double threshold = cursor.getDouble(thresholdCol);

                    List<FileItem> groupFiles = getItemsForGroup(db, groupId);

                    list.add(new DuplicateGroup(
                            groupId,
                            hash,
                            groupType,
                            method,
                            threshold,
                            threshold,
                            groupFiles
                    ));
                } while (cursor.moveToNext());
            }
        }
        return list;
    }

    @Override
    public List<ScanHistoryItem> getScanHistory() {
        List<ScanHistoryItem> history = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();

        try (Cursor cursor = db.query(
                DatabaseContract.ScanHistoryTable.TABLE_NAME,
                null, null, null, null, null,
                DatabaseContract.ScanHistoryTable.COLUMN_SCAN_COMPLETED_AT + " DESC")) {

            if (cursor != null && cursor.moveToFirst()) {
                int idCol = cursor.getColumnIndexOrThrow(DatabaseContract.ScanHistoryTable.COLUMN_ID);
                int startCol = cursor.getColumnIndexOrThrow(DatabaseContract.ScanHistoryTable.COLUMN_SCAN_STARTED_AT);
                int endCol = cursor.getColumnIndexOrThrow(DatabaseContract.ScanHistoryTable.COLUMN_SCAN_COMPLETED_AT);
                int statusCol = cursor.getColumnIndexOrThrow(DatabaseContract.ScanHistoryTable.COLUMN_SCAN_STATUS);
                int filesCol = cursor.getColumnIndexOrThrow(DatabaseContract.ScanHistoryTable.COLUMN_FILES_EXAMINED);
                int exactCol = cursor.getColumnIndexOrThrow(DatabaseContract.ScanHistoryTable.COLUMN_EXACT_GROUPS_FOUND);
                int similarCol = cursor.getColumnIndexOrThrow(DatabaseContract.ScanHistoryTable.COLUMN_SIMILAR_GROUPS_FOUND);
                int recCol = cursor.getColumnIndexOrThrow(DatabaseContract.ScanHistoryTable.COLUMN_RECLAIMABLE_BYTES);

                do {
                    history.add(new ScanHistoryItem(
                            cursor.getLong(idCol),
                            cursor.getLong(startCol),
                            cursor.getLong(endCol),
                            cursor.getString(statusCol),
                            cursor.getInt(filesCol),
                            cursor.getInt(exactCol),
                            cursor.getInt(similarCol),
                            cursor.getLong(recCol)
                    ));
                } while (cursor.moveToNext());
            }
        }
        return history;
    }

    @Override
    public void clearAllGroups() {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.delete(DatabaseContract.DuplicateGroupsTable.TABLE_NAME, null, null);
        db.delete(DatabaseContract.DuplicateGroupItemsTable.TABLE_NAME, null, null);
    }

    @Override
    public void deleteFileRecord(String documentUri) {
        if (documentUri == null) return;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.delete(DatabaseContract.ScannedFilesTable.TABLE_NAME,
                DatabaseContract.ScannedFilesTable.COLUMN_DOCUMENT_URI + " = ?",
                new String[]{documentUri});
    }

    @Override
    public String getCachedHash(String documentUri, long fileSize, long lastModified) {
        if (documentUri == null) return null;
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor cursor = db.query(
                DatabaseContract.ScannedFilesTable.TABLE_NAME,
                new String[]{DatabaseContract.ScannedFilesTable.COLUMN_SHA256_HASH,
                        DatabaseContract.ScannedFilesTable.COLUMN_FILE_SIZE,
                        DatabaseContract.ScannedFilesTable.COLUMN_LAST_MODIFIED},
                DatabaseContract.ScannedFilesTable.COLUMN_DOCUMENT_URI + " = ?",
                new String[]{documentUri}, null, null, null)) {

            if (cursor != null && cursor.moveToFirst()) {
                long cachedSize = cursor.getLong(cursor.getColumnIndexOrThrow(DatabaseContract.ScannedFilesTable.COLUMN_FILE_SIZE));
                long cachedMod = cursor.getLong(cursor.getColumnIndexOrThrow(DatabaseContract.ScannedFilesTable.COLUMN_LAST_MODIFIED));
                String hash = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseContract.ScannedFilesTable.COLUMN_SHA256_HASH));

                // Invalidate cache if file modified date or size differs
                if (cachedSize == fileSize && cachedMod == lastModified && hash != null && !hash.isEmpty()) {
                    return hash;
                }
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Error reading cached hash for " + documentUri, e);
        }
        return null;
    }

    @Override
    public void cacheFileHash(String documentUri, String fileName, String mimeType, String extension, long fileSize, String sha256Hash, long lastModified) {
        if (documentUri == null || sha256Hash == null) return;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(DatabaseContract.ScannedFilesTable.COLUMN_DOCUMENT_URI, documentUri);
        values.put(DatabaseContract.ScannedFilesTable.COLUMN_DISPLAY_NAME, fileName != null ? fileName : "file");
        values.put(DatabaseContract.ScannedFilesTable.COLUMN_MIME_TYPE, mimeType);
        values.put(DatabaseContract.ScannedFilesTable.COLUMN_EXTENSION, extension);
        values.put(DatabaseContract.ScannedFilesTable.COLUMN_FILE_SIZE, fileSize);
        values.put(DatabaseContract.ScannedFilesTable.COLUMN_SHA256_HASH, sha256Hash);
        values.put(DatabaseContract.ScannedFilesTable.COLUMN_LAST_MODIFIED, lastModified);
        values.put(DatabaseContract.ScannedFilesTable.COLUMN_SCAN_STATUS, "HASHED");
        values.put(DatabaseContract.ScannedFilesTable.COLUMN_LAST_SCANNED_AT, System.currentTimeMillis());

        db.insertWithOnConflict(
                DatabaseContract.ScannedFilesTable.TABLE_NAME,
                null,
                values,
                SQLiteDatabase.CONFLICT_REPLACE
        );
    }

    private long insertGroup(SQLiteDatabase db, DuplicateGroup group, long timestamp) {
        ContentValues values = new ContentValues();
        values.put(DatabaseContract.DuplicateGroupsTable.COLUMN_GROUP_HASH, group.getGroupHash());
        values.put(DatabaseContract.DuplicateGroupsTable.COLUMN_GROUP_TYPE, group.getGroupType());
        values.put(DatabaseContract.DuplicateGroupsTable.COLUMN_COMPARISON_METHOD, group.getComparisonMethod());
        values.put(DatabaseContract.DuplicateGroupsTable.COLUMN_SIMILARITY_THRESHOLD, group.getSimilarityThreshold());
        values.put(DatabaseContract.DuplicateGroupsTable.COLUMN_FILE_COUNT, group.getFiles().size());
        values.put(DatabaseContract.DuplicateGroupsTable.COLUMN_TOTAL_SAVINGS_BYTES, group.getReclaimableBytes());
        values.put(DatabaseContract.DuplicateGroupsTable.COLUMN_CREATED_AT, timestamp);
        values.put(DatabaseContract.DuplicateGroupsTable.COLUMN_LAST_DETECTED_AT, timestamp);

        return db.insert(DatabaseContract.DuplicateGroupsTable.TABLE_NAME, null, values);
    }

    private void insertGroupItems(SQLiteDatabase db, long groupId, List<FileItem> files) {
        if (files == null) return;
        for (FileItem item : files) {
            long scannedFileId = insertOrGetScannedFile(db, item);
            ContentValues itemValues = new ContentValues();
            itemValues.put(DatabaseContract.DuplicateGroupItemsTable.COLUMN_DUPLICATE_GROUP_ID, groupId);
            itemValues.put(DatabaseContract.DuplicateGroupItemsTable.COLUMN_SCANNED_FILE_ID, scannedFileId);
            itemValues.put(DatabaseContract.DuplicateGroupItemsTable.COLUMN_SIMILARITY_SCORE, item.getSimilarityScore());
            db.insert(DatabaseContract.DuplicateGroupItemsTable.TABLE_NAME, null, itemValues);
        }
    }

    private long insertOrGetScannedFile(SQLiteDatabase db, FileItem item) {
        ContentValues values = new ContentValues();
        values.put(DatabaseContract.ScannedFilesTable.COLUMN_DOCUMENT_URI, item.getUri().toString());
        values.put(DatabaseContract.ScannedFilesTable.COLUMN_DISPLAY_NAME, item.getName());
        values.put(DatabaseContract.ScannedFilesTable.COLUMN_MIME_TYPE, item.getMimeType());
        values.put(DatabaseContract.ScannedFilesTable.COLUMN_EXTENSION, item.getExtension());
        values.put(DatabaseContract.ScannedFilesTable.COLUMN_FILE_SIZE, item.getSize());
        values.put(DatabaseContract.ScannedFilesTable.COLUMN_LAST_MODIFIED, item.getLastModified());
        values.put(DatabaseContract.ScannedFilesTable.COLUMN_SCAN_STATUS, "SCANNED");
        values.put(DatabaseContract.ScannedFilesTable.COLUMN_LAST_SCANNED_AT, System.currentTimeMillis());

        return db.insertWithOnConflict(
                DatabaseContract.ScannedFilesTable.TABLE_NAME,
                null,
                values,
                SQLiteDatabase.CONFLICT_REPLACE
        );
    }

    private List<FileItem> getItemsForGroup(SQLiteDatabase db, long groupId) {
        List<FileItem> list = new ArrayList<>();
        String query = "SELECT sf.*, dgi." + DatabaseContract.DuplicateGroupItemsTable.COLUMN_SIMILARITY_SCORE + " as item_score FROM " +
                DatabaseContract.ScannedFilesTable.TABLE_NAME + " sf " +
                "INNER JOIN " + DatabaseContract.DuplicateGroupItemsTable.TABLE_NAME + " dgi " +
                "ON sf." + DatabaseContract.ScannedFilesTable.COLUMN_ID + " = dgi." + DatabaseContract.DuplicateGroupItemsTable.COLUMN_SCANNED_FILE_ID + " " +
                "WHERE dgi." + DatabaseContract.DuplicateGroupItemsTable.COLUMN_DUPLICATE_GROUP_ID + " = ?";

        try (Cursor cursor = db.rawQuery(query, new String[]{String.valueOf(groupId)})) {
            if (cursor != null && cursor.moveToFirst()) {
                int idCol = cursor.getColumnIndexOrThrow(DatabaseContract.ScannedFilesTable.COLUMN_ID);
                int uriCol = cursor.getColumnIndexOrThrow(DatabaseContract.ScannedFilesTable.COLUMN_DOCUMENT_URI);
                int nameCol = cursor.getColumnIndexOrThrow(DatabaseContract.ScannedFilesTable.COLUMN_DISPLAY_NAME);
                int mimeCol = cursor.getColumnIndexOrThrow(DatabaseContract.ScannedFilesTable.COLUMN_MIME_TYPE);
                int sizeCol = cursor.getColumnIndexOrThrow(DatabaseContract.ScannedFilesTable.COLUMN_FILE_SIZE);
                int dateCol = cursor.getColumnIndexOrThrow(DatabaseContract.ScannedFilesTable.COLUMN_LAST_MODIFIED);
                int scoreCol = cursor.getColumnIndexOrThrow("item_score");

                do {
                    FileItem item = new FileItem(
                            String.valueOf(cursor.getLong(idCol)),
                            cursor.getString(nameCol),
                            android.net.Uri.parse(cursor.getString(uriCol)),
                            cursor.getString(uriCol),
                            cursor.getLong(sizeCol),
                            cursor.getString(mimeCol),
                            cursor.getLong(dateCol),
                            false
                    );
                    item.setSimilarityScore(cursor.getDouble(scoreCol));
                    list.add(item);
                } while (cursor.moveToNext());
            }
        }
        return list;
    }
}
