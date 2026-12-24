package com.fileguard.app.database;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.fileguard.app.utils.AppLogger;

import java.util.HashSet;
import java.util.Set;

/**
 * Encapsulates database versioning and safe, non-destructive schema migration strategies.
 * Ensures all tables and required columns exist when upgrading older installs without wiping user data.
 */
public class DatabaseMigrationHandler {

    private static final String TAG = "DatabaseMigrationHandler";

    public void handleMigration(SQLiteDatabase db, int oldVersion, int newVersion) {
        AppLogger.i(TAG, "Upgrading database from version " + oldVersion + " to " + newVersion);
        for (int version = oldVersion + 1; version <= newVersion; version++) {
            migrateToVersion(db, version);
        }
        ensureSchemaComplete(db);
    }

    private void migrateToVersion(SQLiteDatabase db, int targetVersion) {
        AppLogger.i(TAG, "Executing migration for target version: " + targetVersion);
        switch (targetVersion) {
            case 1:
                break;
            case 2:
                ensureSchemaComplete(db);
                break;
            default:
                AppLogger.w(TAG, "No specific migration strategy defined for version: " + targetVersion);
                break;
        }
    }

    /**
     * Idempotently creates any missing tables and adds any missing columns on legacy v1 databases.
     * Preserves all existing rows and uses SQLite-safe defaults for NOT NULL columns.
     */
    public void ensureSchemaComplete(SQLiteDatabase db) {
        if (db == null) return;
        db.beginTransaction();
        try {
            createAllMissingTables(db);
            ensureCoreTableColumns(db);
            db.setTransactionSuccessful();
        } catch (Exception e) {
            AppLogger.e(TAG, "Error ensuring database schema completeness", e);
        } finally {
            db.endTransaction();
        }
    }

    private void createAllMissingTables(SQLiteDatabase db) {
        String[] allCreateSql = new String[]{
                DatabaseContract.ScannedFilesTable.CREATE_TABLE_SQL,
                DatabaseContract.DuplicateGroupsTable.CREATE_TABLE_SQL,
                DatabaseContract.DuplicateGroupItemsTable.CREATE_TABLE_SQL,
                DatabaseContract.EncryptedFilesTable.CREATE_TABLE_SQL,
                DatabaseContract.VaultItemsTable.CREATE_TABLE_SQL,
                DatabaseContract.PasswordEntriesTable.CREATE_TABLE_SQL,
                DatabaseContract.PasswordVaultConfigTable.CREATE_TABLE_SQL,
                DatabaseContract.PasswordCategoriesTable.CREATE_TABLE_SQL,
                DatabaseContract.FavoriteFilesTable.CREATE_TABLE_SQL,
                DatabaseContract.RecycleBinTable.CREATE_TABLE_SQL,
                DatabaseContract.IntegrityRecordsTable.CREATE_TABLE_SQL,
                DatabaseContract.ScanHistoryTable.CREATE_TABLE_SQL,
                DatabaseContract.FileOperationHistoryTable.CREATE_TABLE_SQL,
                DatabaseContract.BackupRecordsTable.CREATE_TABLE_SQL,
                DatabaseContract.AppSettingsTable.CREATE_TABLE_SQL,
                DatabaseContract.RecentFilesTable.CREATE_TABLE_SQL,
                DatabaseContract.FileEncryptionHistoryTable.CREATE_TABLE_SQL,
                DatabaseContract.PrivateVaultFilesTable.CREATE_TABLE_SQL,
                DatabaseContract.PrivateVaultFoldersTable.CREATE_TABLE_SQL,
                DatabaseContract.PrivateVaultOperationsTable.CREATE_TABLE_SQL,
                DatabaseContract.FileIntegrityBaselinesTable.CREATE_TABLE_SQL,
                DatabaseContract.FileIntegrityChecksTable.CREATE_TABLE_SQL,
                DatabaseContract.ChecksumManifestsTable.CREATE_TABLE_SQL,
                DatabaseContract.ChecksumManifestItemsTable.CREATE_TABLE_SQL,
                DatabaseContract.FileChangeEventsTable.CREATE_TABLE_SQL,
                DatabaseContract.FileSignatureResultsTable.CREATE_TABLE_SQL,
                DatabaseContract.ImageMetadataScansTable.CREATE_TABLE_SQL,
                DatabaseContract.ImageCleaningOperationsTable.CREATE_TABLE_SQL,
                DatabaseContract.FileShareOperationsTable.CREATE_TABLE_SQL,
                DatabaseContract.TemporaryShareFilesTable.CREATE_TABLE_SQL,
                DatabaseContract.StorageVolumeSnapshotsTable.CREATE_TABLE_SQL,
                DatabaseContract.StorageCategoryStatisticsTable.CREATE_TABLE_SQL,
                DatabaseContract.StorageAnalysisHistoryTable.CREATE_TABLE_SQL,
                DatabaseContract.StorageCleanupRecommendationsTable.CREATE_TABLE_SQL,
                DatabaseContract.DeviceRamSnapshotsTable.CREATE_TABLE_SQL,
                DatabaseContract.BackupPlansTable.CREATE_TABLE_SQL,
                DatabaseContract.BackupFileRecordsTable.CREATE_TABLE_SQL,
                DatabaseContract.RecycleBinItemsTable.CREATE_TABLE_SQL,
                DatabaseContract.FileVersionsTable.CREATE_TABLE_SQL,
                DatabaseContract.OperationCheckpointsTable.CREATE_TABLE_SQL,
                DatabaseContract.StorageDeviceHistoryTable.CREATE_TABLE_SQL
        };
        for (String sql : allCreateSql) {
            try {
                db.execSQL(sql);
            } catch (Exception e) {
                AppLogger.w(TAG, "Unable to execute CREATE TABLE IF NOT EXISTS: " + e.getMessage());
            }
        }
    }

    private void ensureCoreTableColumns(SQLiteDatabase db) {
        // scanned_files
        String sf = DatabaseContract.ScannedFilesTable.TABLE_NAME;
        Set<String> sfCols = getExistingColumns(db, sf);
        ensureColumn(db, sf, sfCols, DatabaseContract.ScannedFilesTable.COLUMN_DOCUMENT_URI, "TEXT NOT NULL DEFAULT ''");
        ensureColumn(db, sf, sfCols, DatabaseContract.ScannedFilesTable.COLUMN_DISPLAY_NAME, "TEXT NOT NULL DEFAULT 'file'");
        ensureColumn(db, sf, sfCols, DatabaseContract.ScannedFilesTable.COLUMN_MIME_TYPE, "TEXT");
        ensureColumn(db, sf, sfCols, DatabaseContract.ScannedFilesTable.COLUMN_EXTENSION, "TEXT");
        ensureColumn(db, sf, sfCols, DatabaseContract.ScannedFilesTable.COLUMN_FILE_SIZE, "INTEGER NOT NULL DEFAULT 0");
        ensureColumn(db, sf, sfCols, DatabaseContract.ScannedFilesTable.COLUMN_SHA256_HASH, "TEXT");
        ensureColumn(db, sf, sfCols, DatabaseContract.ScannedFilesTable.COLUMN_LAST_MODIFIED, "INTEGER NOT NULL DEFAULT 0");
        ensureColumn(db, sf, sfCols, DatabaseContract.ScannedFilesTable.COLUMN_SCAN_STATUS, "TEXT DEFAULT 'SCANNED'");
        ensureColumn(db, sf, sfCols, DatabaseContract.ScannedFilesTable.COLUMN_LAST_SCANNED_AT, "INTEGER NOT NULL DEFAULT 0");

        // duplicate_groups
        String dg = DatabaseContract.DuplicateGroupsTable.TABLE_NAME;
        Set<String> dgCols = getExistingColumns(db, dg);
        ensureColumn(db, dg, dgCols, DatabaseContract.DuplicateGroupsTable.COLUMN_GROUP_HASH, "TEXT NOT NULL DEFAULT ''");
        ensureColumn(db, dg, dgCols, DatabaseContract.DuplicateGroupsTable.COLUMN_GROUP_TYPE, "TEXT NOT NULL DEFAULT 'EXACT'");
        ensureColumn(db, dg, dgCols, DatabaseContract.DuplicateGroupsTable.COLUMN_COMPARISON_METHOD, "TEXT NOT NULL DEFAULT 'SHA-256'");
        ensureColumn(db, dg, dgCols, DatabaseContract.DuplicateGroupsTable.COLUMN_SIMILARITY_THRESHOLD, "REAL NOT NULL DEFAULT 100.0");
        ensureColumn(db, dg, dgCols, DatabaseContract.DuplicateGroupsTable.COLUMN_FILE_COUNT, "INTEGER NOT NULL DEFAULT 0");
        ensureColumn(db, dg, dgCols, DatabaseContract.DuplicateGroupsTable.COLUMN_TOTAL_SAVINGS_BYTES, "INTEGER NOT NULL DEFAULT 0");
        ensureColumn(db, dg, dgCols, DatabaseContract.DuplicateGroupsTable.COLUMN_CREATED_AT, "INTEGER NOT NULL DEFAULT 0");
        ensureColumn(db, dg, dgCols, DatabaseContract.DuplicateGroupsTable.COLUMN_LAST_DETECTED_AT, "INTEGER NOT NULL DEFAULT 0");

        // duplicate_group_items
        String dgi = DatabaseContract.DuplicateGroupItemsTable.TABLE_NAME;
        Set<String> dgiCols = getExistingColumns(db, dgi);
        ensureColumn(db, dgi, dgiCols, DatabaseContract.DuplicateGroupItemsTable.COLUMN_DUPLICATE_GROUP_ID, "INTEGER NOT NULL DEFAULT 0");
        ensureColumn(db, dgi, dgiCols, DatabaseContract.DuplicateGroupItemsTable.COLUMN_SCANNED_FILE_ID, "INTEGER NOT NULL DEFAULT 0");
        ensureColumn(db, dgi, dgiCols, DatabaseContract.DuplicateGroupItemsTable.COLUMN_SIMILARITY_SCORE, "REAL NOT NULL DEFAULT 100.0");

        // scan_history
        String sh = DatabaseContract.ScanHistoryTable.TABLE_NAME;
        Set<String> shCols = getExistingColumns(db, sh);
        ensureColumn(db, sh, shCols, DatabaseContract.ScanHistoryTable.COLUMN_SCAN_STARTED_AT, "INTEGER NOT NULL DEFAULT 0");
        ensureColumn(db, sh, shCols, DatabaseContract.ScanHistoryTable.COLUMN_SCAN_COMPLETED_AT, "INTEGER NOT NULL DEFAULT 0");
        ensureColumn(db, sh, shCols, DatabaseContract.ScanHistoryTable.COLUMN_SCAN_STATUS, "TEXT NOT NULL DEFAULT 'COMPLETED'");
        ensureColumn(db, sh, shCols, DatabaseContract.ScanHistoryTable.COLUMN_FILES_EXAMINED, "INTEGER NOT NULL DEFAULT 0");
        ensureColumn(db, sh, shCols, DatabaseContract.ScanHistoryTable.COLUMN_EXACT_GROUPS_FOUND, "INTEGER NOT NULL DEFAULT 0");
        ensureColumn(db, sh, shCols, DatabaseContract.ScanHistoryTable.COLUMN_SIMILAR_GROUPS_FOUND, "INTEGER NOT NULL DEFAULT 0");
        ensureColumn(db, sh, shCols, DatabaseContract.ScanHistoryTable.COLUMN_RECLAIMABLE_BYTES, "INTEGER NOT NULL DEFAULT 0");

        // password_vault_config
        String pvc = DatabaseContract.PasswordVaultConfigTable.TABLE_NAME;
        Set<String> pvcCols = getExistingColumns(db, pvc);
        ensureColumn(db, pvc, pvcCols, DatabaseContract.PasswordVaultConfigTable.COLUMN_VAULT_VERSION, "INTEGER NOT NULL DEFAULT 1");
        ensureColumn(db, pvc, pvcCols, DatabaseContract.PasswordVaultConfigTable.COLUMN_KDF_ALGORITHM, "TEXT NOT NULL DEFAULT 'PBKDF2WithHmacSHA256'");
        ensureColumn(db, pvc, pvcCols, DatabaseContract.PasswordVaultConfigTable.COLUMN_KDF_ITERATIONS, "INTEGER NOT NULL DEFAULT 100000");
        ensureColumn(db, pvc, pvcCols, DatabaseContract.PasswordVaultConfigTable.COLUMN_SALT, "BLOB");
        ensureColumn(db, pvc, pvcCols, DatabaseContract.PasswordVaultConfigTable.COLUMN_VERIFICATION_BLOB, "BLOB");
        ensureColumn(db, pvc, pvcCols, DatabaseContract.PasswordVaultConfigTable.COLUMN_VERIFICATION_IV, "BLOB");
        ensureColumn(db, pvc, pvcCols, DatabaseContract.PasswordVaultConfigTable.COLUMN_RECOVERY_KEY_HASH, "BLOB");
        ensureColumn(db, pvc, pvcCols, DatabaseContract.PasswordVaultConfigTable.COLUMN_RECOVERY_KEY_SALT, "BLOB");
        ensureColumn(db, pvc, pvcCols, DatabaseContract.PasswordVaultConfigTable.COLUMN_AUTO_LOCK_SECONDS, "INTEGER NOT NULL DEFAULT 300");
        ensureColumn(db, pvc, pvcCols, DatabaseContract.PasswordVaultConfigTable.COLUMN_BIOMETRIC_ENABLED, "INTEGER NOT NULL DEFAULT 0");
        ensureColumn(db, pvc, pvcCols, DatabaseContract.PasswordVaultConfigTable.COLUMN_CREATED_AT, "INTEGER NOT NULL DEFAULT 0");
        ensureColumn(db, pvc, pvcCols, DatabaseContract.PasswordVaultConfigTable.COLUMN_UPDATED_AT, "INTEGER NOT NULL DEFAULT 0");

        // password_entries
        String pe = DatabaseContract.PasswordEntriesTable.TABLE_NAME;
        Set<String> peCols = getExistingColumns(db, pe);
        ensureColumn(db, pe, peCols, DatabaseContract.PasswordEntriesTable.COLUMN_WEBSITE_URL, "TEXT");
        ensureColumn(db, pe, peCols, DatabaseContract.PasswordEntriesTable.COLUMN_APP_PACKAGE_NAME, "TEXT");
        ensureColumn(db, pe, peCols, DatabaseContract.PasswordEntriesTable.COLUMN_EMAIL, "TEXT");
        ensureColumn(db, pe, peCols, DatabaseContract.PasswordEntriesTable.COLUMN_IS_FAVORITE, "INTEGER NOT NULL DEFAULT 0");
        ensureColumn(db, pe, peCols, DatabaseContract.PasswordEntriesTable.COLUMN_LAST_ACCESSED_AT, "INTEGER NOT NULL DEFAULT 0");
        ensureColumn(db, pe, peCols, DatabaseContract.PasswordEntriesTable.COLUMN_EXPIRATION_TIMESTAMP, "INTEGER NOT NULL DEFAULT 0");
        ensureColumn(db, pe, peCols, DatabaseContract.PasswordEntriesTable.COLUMN_REMINDER_DAYS, "INTEGER NOT NULL DEFAULT 0");
    }

    private Set<String> getExistingColumns(SQLiteDatabase db, String tableName) {
        Set<String> cols = new HashSet<>();
        try (Cursor c = db.rawQuery("PRAGMA table_info(" + tableName + ")", null)) {
            if (c != null) {
                int nameIdx = c.getColumnIndex("name");
                while (c.moveToNext()) {
                    if (nameIdx != -1) {
                        String name = c.getString(nameIdx);
                        if (name != null) cols.add(name.toLowerCase());
                    }
                }
            }
        } catch (Exception e) {
            AppLogger.w(TAG, "Unable to inspect columns for " + tableName + ": " + e.getMessage());
        }
        return cols;
    }

    private void ensureColumn(SQLiteDatabase db, String table, Set<String> existingCols,
                              String columnName, String columnDefinition) {
        if (existingCols.contains(columnName.toLowerCase())) {
            return;
        }
        try {
            db.execSQL("ALTER TABLE " + table + " ADD COLUMN " + columnName + " " + columnDefinition);
            existingCols.add(columnName.toLowerCase());
            AppLogger.i(TAG, "Added missing column " + table + "." + columnName);
        } catch (Exception e) {
            AppLogger.w(TAG, "Failed adding column " + table + "." + columnName + ": " + e.getMessage());
        }
    }
}
