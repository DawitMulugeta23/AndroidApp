package com.fileguard.app.integrity;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.fileguard.app.database.DatabaseContract;
import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.models.IntegrityStatus;
import com.fileguard.app.utils.AppLogger;

import java.util.ArrayList;
import java.util.List;

/**
 * SQLite database implementation of FileIntegrityRepository.
 */
public class FileIntegrityRepositoryImpl implements FileIntegrityRepository {

    private static final String TAG = "FileIntegrityRepositoryImpl";
    private final DatabaseHelper dbHelper;

    public FileIntegrityRepositoryImpl(DatabaseHelper dbHelper) {
        this.dbHelper = dbHelper;
    }

    @Override
    public long createBaseline(FileIntegrityBaseline baseline) {
        if (baseline == null) return -1;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(DatabaseContract.FileIntegrityBaselinesTable.COLUMN_FILE_REFERENCE, baseline.getFileReference());
        values.put(DatabaseContract.FileIntegrityBaselinesTable.COLUMN_VOLUME_ID, baseline.getVolumeId());
        values.put(DatabaseContract.FileIntegrityBaselinesTable.COLUMN_LOGICAL_IDENTIFIER, baseline.getLogicalIdentifier());
        values.put(DatabaseContract.FileIntegrityBaselinesTable.COLUMN_EXPECTED_SHA256, baseline.getExpectedSha256());
        values.put(DatabaseContract.FileIntegrityBaselinesTable.COLUMN_EXPECTED_FILE_SIZE, baseline.getExpectedFileSize());
        values.put(DatabaseContract.FileIntegrityBaselinesTable.COLUMN_BASELINE_CREATED_AT, baseline.getBaselineCreatedAt());
        values.put(DatabaseContract.FileIntegrityBaselinesTable.COLUMN_BASELINE_UPDATED_AT, baseline.getBaselineUpdatedAt());
        values.put(DatabaseContract.FileIntegrityBaselinesTable.COLUMN_BASELINE_SOURCE, baseline.getBaselineSource());
        values.put(DatabaseContract.FileIntegrityBaselinesTable.COLUMN_IS_ACTIVE, baseline.isActive() ? 1 : 0);
        values.put(DatabaseContract.FileIntegrityBaselinesTable.COLUMN_CREATED_AT, baseline.getCreatedAt());
        values.put(DatabaseContract.FileIntegrityBaselinesTable.COLUMN_UPDATED_AT, baseline.getUpdatedAt());

        return db.insertWithOnConflict(
                DatabaseContract.FileIntegrityBaselinesTable.TABLE_NAME,
                null,
                values,
                SQLiteDatabase.CONFLICT_REPLACE
        );
    }

    @Override
    public boolean updateBaseline(FileIntegrityBaseline baseline) {
        if (baseline == null || baseline.getFileReference().isEmpty()) return false;
        createBaseline(baseline);
        return true;
    }

    @Override
    public boolean deleteBaseline(long baselineId) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        return db.delete(DatabaseContract.FileIntegrityBaselinesTable.TABLE_NAME,
                DatabaseContract.FileIntegrityBaselinesTable.COLUMN_ID + " = ?",
                new String[]{String.valueOf(baselineId)}) > 0;
    }

    @Override
    public FileIntegrityBaseline getBaselineByFileRef(String fileReference) {
        if (fileReference == null || fileReference.isEmpty()) return null;
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor cursor = db.query(DatabaseContract.FileIntegrityBaselinesTable.TABLE_NAME, null,
                DatabaseContract.FileIntegrityBaselinesTable.COLUMN_FILE_REFERENCE + " = ?",
                new String[]{fileReference}, null, null, null)) {

            if (cursor != null && cursor.moveToFirst()) {
                return parseBaseline(cursor);
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Error fetching baseline for ref: " + fileReference, e);
        }
        return null;
    }

    @Override
    public List<FileIntegrityBaseline> getAllBaselines() {
        List<FileIntegrityBaseline> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor cursor = db.query(DatabaseContract.FileIntegrityBaselinesTable.TABLE_NAME, null, null, null, null, null,
                DatabaseContract.FileIntegrityBaselinesTable.COLUMN_CREATED_AT + " DESC")) {

            if (cursor != null && cursor.moveToFirst()) {
                do {
                    list.add(parseBaseline(cursor));
                } while (cursor.moveToNext());
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Error fetching all baselines", e);
        }
        return list;
    }

    @Override
    public List<FileIntegrityBaseline> getActiveBaselines() {
        List<FileIntegrityBaseline> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor cursor = db.query(DatabaseContract.FileIntegrityBaselinesTable.TABLE_NAME, null,
                DatabaseContract.FileIntegrityBaselinesTable.COLUMN_IS_ACTIVE + " = 1",
                null, null, null, DatabaseContract.FileIntegrityBaselinesTable.COLUMN_CREATED_AT + " DESC")) {

            if (cursor != null && cursor.moveToFirst()) {
                do {
                    list.add(parseBaseline(cursor));
                } while (cursor.moveToNext());
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Error fetching active baselines", e);
        }
        return list;
    }

    @Override
    public long logVerificationCheck(FileIntegrityCheck check) {
        if (check == null) return -1;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(DatabaseContract.FileIntegrityChecksTable.COLUMN_BASELINE_ID, check.getBaselineId());
        values.put(DatabaseContract.FileIntegrityChecksTable.COLUMN_FILE_REFERENCE, check.getFileReference());
        values.put(DatabaseContract.FileIntegrityChecksTable.COLUMN_OBSERVED_SHA256, check.getObservedSha256());
        values.put(DatabaseContract.FileIntegrityChecksTable.COLUMN_OBSERVED_FILE_SIZE, check.getObservedFileSize());
        values.put(DatabaseContract.FileIntegrityChecksTable.COLUMN_VERIFICATION_STATUS, check.getVerificationStatus().name());
        values.put(DatabaseContract.FileIntegrityChecksTable.COLUMN_VERIFICATION_DURATION_MS, check.getVerificationDurationMs());
        values.put(DatabaseContract.FileIntegrityChecksTable.COLUMN_ERROR_MESSAGE, check.getErrorMessage());
        values.put(DatabaseContract.FileIntegrityChecksTable.COLUMN_CHECKED_AT, check.getCheckedAt());

        return db.insert(DatabaseContract.FileIntegrityChecksTable.TABLE_NAME, null, values);
    }

    @Override
    public List<FileIntegrityCheck> getLatestVerificationChecks() {
        List<FileIntegrityCheck> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor cursor = db.query(DatabaseContract.FileIntegrityChecksTable.TABLE_NAME, null, null, null, null, null,
                DatabaseContract.FileIntegrityChecksTable.COLUMN_CHECKED_AT + " DESC")) {

            if (cursor != null && cursor.moveToFirst()) {
                int idCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileIntegrityChecksTable.COLUMN_ID);
                int baseCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileIntegrityChecksTable.COLUMN_BASELINE_ID);
                int refCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileIntegrityChecksTable.COLUMN_FILE_REFERENCE);
                int shaCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileIntegrityChecksTable.COLUMN_OBSERVED_SHA256);
                int sizeCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileIntegrityChecksTable.COLUMN_OBSERVED_FILE_SIZE);
                int statCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileIntegrityChecksTable.COLUMN_VERIFICATION_STATUS);
                int durCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileIntegrityChecksTable.COLUMN_VERIFICATION_DURATION_MS);
                int errCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileIntegrityChecksTable.COLUMN_ERROR_MESSAGE);
                int dateCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileIntegrityChecksTable.COLUMN_CHECKED_AT);

                do {
                    IntegrityStatus status;
                    try {
                        status = IntegrityStatus.valueOf(cursor.getString(statCol));
                    } catch (Exception e) {
                        status = IntegrityStatus.ERROR;
                    }

                    list.add(new FileIntegrityCheck(
                            cursor.getLong(idCol),
                            cursor.getLong(baseCol),
                            cursor.getString(refCol),
                            cursor.getString(shaCol),
                            cursor.getLong(sizeCol),
                            status,
                            cursor.getLong(durCol),
                            cursor.getString(errCol),
                            cursor.getLong(dateCol)
                    ));
                } while (cursor.moveToNext());
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Error reading verification checks", e);
        }
        return list;
    }

    @Override
    public long saveManifest(ChecksumManifest manifest) {
        if (manifest == null) return -1;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues values = new ContentValues();
            values.put(DatabaseContract.ChecksumManifestsTable.COLUMN_MANIFEST_NAME, manifest.getManifestName());
            values.put(DatabaseContract.ChecksumManifestsTable.COLUMN_MANIFEST_VERSION, manifest.getManifestVersion());
            values.put(DatabaseContract.ChecksumManifestsTable.COLUMN_HASH_ALGORITHM, manifest.getHashAlgorithm());
            values.put(DatabaseContract.ChecksumManifestsTable.COLUMN_MANIFEST_SOURCE, manifest.getManifestSource());
            values.put(DatabaseContract.ChecksumManifestsTable.COLUMN_FILE_COUNT, manifest.getItems().size());
            values.put(DatabaseContract.ChecksumManifestsTable.COLUMN_IMPORTED_OR_GENERATED, manifest.getImportedOrGenerated());
            values.put(DatabaseContract.ChecksumManifestsTable.COLUMN_CREATED_AT, manifest.getCreatedAt());
            values.put(DatabaseContract.ChecksumManifestsTable.COLUMN_UPDATED_AT, manifest.getUpdatedAt());

            long manifestId = db.insert(DatabaseContract.ChecksumManifestsTable.TABLE_NAME, null, values);

            if (manifest.getItems() != null) {
                for (ChecksumManifestItem item : manifest.getItems()) {
                    ContentValues itemValues = new ContentValues();
                    itemValues.put(DatabaseContract.ChecksumManifestItemsTable.COLUMN_MANIFEST_ID, manifestId);
                    itemValues.put(DatabaseContract.ChecksumManifestItemsTable.COLUMN_RELATIVE_PATH, item.getRelativePath());
                    itemValues.put(DatabaseContract.ChecksumManifestItemsTable.COLUMN_EXPECTED_SHA256, item.getExpectedSha256());
                    itemValues.put(DatabaseContract.ChecksumManifestItemsTable.COLUMN_EXPECTED_FILE_SIZE, item.getExpectedFileSize());
                    itemValues.put(DatabaseContract.ChecksumManifestItemsTable.COLUMN_MAPPED_FILE_REFERENCE, item.getMappedFileReference());
                    itemValues.put(DatabaseContract.ChecksumManifestItemsTable.COLUMN_VERIFICATION_STATUS, item.getVerificationStatus().name());
                    itemValues.put(DatabaseContract.ChecksumManifestItemsTable.COLUMN_LAST_VERIFIED_AT, item.getLastVerifiedAt());
                    db.insert(DatabaseContract.ChecksumManifestItemsTable.TABLE_NAME, null, itemValues);
                }
            }

            db.setTransactionSuccessful();
            return manifestId;
        } catch (Exception e) {
            AppLogger.e(TAG, "Error saving checksum manifest", e);
            return -1;
        } finally {
            db.endTransaction();
        }
    }

    @Override
    public List<ChecksumManifest> getAllManifests() {
        List<ChecksumManifest> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor cursor = db.query(DatabaseContract.ChecksumManifestsTable.TABLE_NAME, null, null, null, null, null,
                DatabaseContract.ChecksumManifestsTable.COLUMN_CREATED_AT + " DESC")) {

            if (cursor != null && cursor.moveToFirst()) {
                int idCol = cursor.getColumnIndexOrThrow(DatabaseContract.ChecksumManifestsTable.COLUMN_ID);
                int nameCol = cursor.getColumnIndexOrThrow(DatabaseContract.ChecksumManifestsTable.COLUMN_MANIFEST_NAME);
                int verCol = cursor.getColumnIndexOrThrow(DatabaseContract.ChecksumManifestsTable.COLUMN_MANIFEST_VERSION);
                int algCol = cursor.getColumnIndexOrThrow(DatabaseContract.ChecksumManifestsTable.COLUMN_HASH_ALGORITHM);
                int srcCol = cursor.getColumnIndexOrThrow(DatabaseContract.ChecksumManifestsTable.COLUMN_MANIFEST_SOURCE);
                int countCol = cursor.getColumnIndexOrThrow(DatabaseContract.ChecksumManifestsTable.COLUMN_FILE_COUNT);
                int typeCol = cursor.getColumnIndexOrThrow(DatabaseContract.ChecksumManifestsTable.COLUMN_IMPORTED_OR_GENERATED);
                int createCol = cursor.getColumnIndexOrThrow(DatabaseContract.ChecksumManifestsTable.COLUMN_CREATED_AT);
                int updateCol = cursor.getColumnIndexOrThrow(DatabaseContract.ChecksumManifestsTable.COLUMN_UPDATED_AT);

                do {
                    long manifestId = cursor.getLong(idCol);
                    List<ChecksumManifestItem> items = getManifestItems(db, manifestId);

                    list.add(new ChecksumManifest(
                            manifestId,
                            cursor.getString(nameCol),
                            cursor.getInt(verCol),
                            cursor.getString(algCol),
                            cursor.getString(srcCol),
                            cursor.getInt(countCol),
                            cursor.getString(typeCol),
                            cursor.getLong(createCol),
                            cursor.getLong(updateCol),
                            items
                    ));
                } while (cursor.moveToNext());
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Error fetching manifests", e);
        }
        return list;
    }

    @Override
    public ChecksumManifest getManifestById(long manifestId) {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor cursor = db.query(DatabaseContract.ChecksumManifestsTable.TABLE_NAME, null,
                DatabaseContract.ChecksumManifestsTable.COLUMN_ID + " = ?",
                new String[]{String.valueOf(manifestId)}, null, null, null)) {

            if (cursor != null && cursor.moveToFirst()) {
                List<ChecksumManifestItem> items = getManifestItems(db, manifestId);
                return new ChecksumManifest(
                        cursor.getLong(cursor.getColumnIndexOrThrow(DatabaseContract.ChecksumManifestsTable.COLUMN_ID)),
                        cursor.getString(cursor.getColumnIndexOrThrow(DatabaseContract.ChecksumManifestsTable.COLUMN_MANIFEST_NAME)),
                        cursor.getInt(cursor.getColumnIndexOrThrow(DatabaseContract.ChecksumManifestsTable.COLUMN_MANIFEST_VERSION)),
                        cursor.getString(cursor.getColumnIndexOrThrow(DatabaseContract.ChecksumManifestsTable.COLUMN_HASH_ALGORITHM)),
                        cursor.getString(cursor.getColumnIndexOrThrow(DatabaseContract.ChecksumManifestsTable.COLUMN_MANIFEST_SOURCE)),
                        cursor.getInt(cursor.getColumnIndexOrThrow(DatabaseContract.ChecksumManifestsTable.COLUMN_FILE_COUNT)),
                        cursor.getString(cursor.getColumnIndexOrThrow(DatabaseContract.ChecksumManifestsTable.COLUMN_IMPORTED_OR_GENERATED)),
                        cursor.getLong(cursor.getColumnIndexOrThrow(DatabaseContract.ChecksumManifestsTable.COLUMN_CREATED_AT)),
                        cursor.getLong(cursor.getColumnIndexOrThrow(DatabaseContract.ChecksumManifestsTable.COLUMN_UPDATED_AT)),
                        items
                );
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Error fetching manifest by id", e);
        }
        return null;
    }

    @Override
    public boolean deleteManifest(long manifestId) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        return db.delete(DatabaseContract.ChecksumManifestsTable.TABLE_NAME,
                DatabaseContract.ChecksumManifestsTable.COLUMN_ID + " = ?",
                new String[]{String.valueOf(manifestId)}) > 0;
    }

    private List<ChecksumManifestItem> getManifestItems(SQLiteDatabase db, long manifestId) {
        List<ChecksumManifestItem> items = new ArrayList<>();
        try (Cursor cursor = db.query(DatabaseContract.ChecksumManifestItemsTable.TABLE_NAME, null,
                DatabaseContract.ChecksumManifestItemsTable.COLUMN_MANIFEST_ID + " = ?",
                new String[]{String.valueOf(manifestId)}, null, null, null)) {

            if (cursor != null && cursor.moveToFirst()) {
                int idCol = cursor.getColumnIndexOrThrow(DatabaseContract.ChecksumManifestItemsTable.COLUMN_ID);
                int pathCol = cursor.getColumnIndexOrThrow(DatabaseContract.ChecksumManifestItemsTable.COLUMN_RELATIVE_PATH);
                int shaCol = cursor.getColumnIndexOrThrow(DatabaseContract.ChecksumManifestItemsTable.COLUMN_EXPECTED_SHA256);
                int sizeCol = cursor.getColumnIndexOrThrow(DatabaseContract.ChecksumManifestItemsTable.COLUMN_EXPECTED_FILE_SIZE);
                int refCol = cursor.getColumnIndexOrThrow(DatabaseContract.ChecksumManifestItemsTable.COLUMN_MAPPED_FILE_REFERENCE);
                int statCol = cursor.getColumnIndexOrThrow(DatabaseContract.ChecksumManifestItemsTable.COLUMN_VERIFICATION_STATUS);
                int dateCol = cursor.getColumnIndexOrThrow(DatabaseContract.ChecksumManifestItemsTable.COLUMN_LAST_VERIFIED_AT);

                do {
                    IntegrityStatus status;
                    try {
                        status = IntegrityStatus.valueOf(cursor.getString(statCol));
                    } catch (Exception e) {
                        status = IntegrityStatus.PENDING;
                    }

                    items.add(new ChecksumManifestItem(
                            cursor.getLong(idCol),
                            manifestId,
                            cursor.getString(pathCol),
                            cursor.getString(shaCol),
                            cursor.getLong(sizeCol),
                            cursor.getString(refCol),
                            status,
                            cursor.getLong(dateCol)
                    ));
                } while (cursor.moveToNext());
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Error reading manifest items", e);
        }
        return items;
    }

    private FileIntegrityBaseline parseBaseline(Cursor cursor) {
        int idCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileIntegrityBaselinesTable.COLUMN_ID);
        int refCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileIntegrityBaselinesTable.COLUMN_FILE_REFERENCE);
        int volCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileIntegrityBaselinesTable.COLUMN_VOLUME_ID);
        int logCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileIntegrityBaselinesTable.COLUMN_LOGICAL_IDENTIFIER);
        int shaCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileIntegrityBaselinesTable.COLUMN_EXPECTED_SHA256);
        int sizeCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileIntegrityBaselinesTable.COLUMN_EXPECTED_FILE_SIZE);
        int bStartCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileIntegrityBaselinesTable.COLUMN_BASELINE_CREATED_AT);
        int bEndCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileIntegrityBaselinesTable.COLUMN_BASELINE_UPDATED_AT);
        int srcCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileIntegrityBaselinesTable.COLUMN_BASELINE_SOURCE);
        int actCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileIntegrityBaselinesTable.COLUMN_IS_ACTIVE);
        int createCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileIntegrityBaselinesTable.COLUMN_CREATED_AT);
        int updateCol = cursor.getColumnIndexOrThrow(DatabaseContract.FileIntegrityBaselinesTable.COLUMN_UPDATED_AT);

        return new FileIntegrityBaseline(
                cursor.getLong(idCol),
                cursor.getString(refCol),
                cursor.getString(volCol),
                cursor.getString(logCol),
                cursor.getString(shaCol),
                cursor.getLong(sizeCol),
                cursor.getLong(bStartCol),
                cursor.getLong(bEndCol),
                cursor.getString(srcCol),
                cursor.getInt(actCol) == 1,
                cursor.getLong(createCol),
                cursor.getLong(updateCol)
        );
    }
}
