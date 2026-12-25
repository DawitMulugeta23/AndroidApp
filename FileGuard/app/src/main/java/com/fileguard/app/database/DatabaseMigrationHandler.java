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
            case 3:
            case 4:
            case 5:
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
            rebuildLegacyIncompatibleTables(db);
            db.setTransactionSuccessful();
        } catch (Exception e) {
            AppLogger.e(TAG, "Error ensuring database schema completeness", e);
        } finally {
            db.endTransaction();
        }
    }

    /**
     * Rebuilds tables that still carry obsolete NOT NULL columns (with no default)
     * from very early FileGuard v1 builds so inserts succeed cleanly without losing data.
     */
    private void rebuildLegacyIncompatibleTables(SQLiteDatabase db) {
        // 1. scanned_files had legacy NOT NULL content_uri / file_name
        Set<String> sfCols = getExistingColumns(db, DatabaseContract.ScannedFilesTable.TABLE_NAME);
        if (sfCols.contains("content_uri") || sfCols.contains("file_name")) {
            AppLogger.i(TAG, "Rebuilding legacy scanned_files table to match current schema.");
            db.execSQL("CREATE TABLE IF NOT EXISTS scanned_files_v3 (" +
                    DatabaseContract.ScannedFilesTable.COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    DatabaseContract.ScannedFilesTable.COLUMN_DOCUMENT_URI + " TEXT NOT NULL UNIQUE, " +
                    DatabaseContract.ScannedFilesTable.COLUMN_DISPLAY_NAME + " TEXT NOT NULL, " +
                    DatabaseContract.ScannedFilesTable.COLUMN_MIME_TYPE + " TEXT, " +
                    DatabaseContract.ScannedFilesTable.COLUMN_EXTENSION + " TEXT, " +
                    DatabaseContract.ScannedFilesTable.COLUMN_FILE_SIZE + " INTEGER NOT NULL, " +
                    DatabaseContract.ScannedFilesTable.COLUMN_SHA256_HASH + " TEXT, " +
                    DatabaseContract.ScannedFilesTable.COLUMN_LAST_MODIFIED + " INTEGER NOT NULL, " +
                    DatabaseContract.ScannedFilesTable.COLUMN_SCAN_STATUS + " TEXT, " +
                    DatabaseContract.ScannedFilesTable.COLUMN_LAST_SCANNED_AT + " INTEGER NOT NULL);");
            db.execSQL("INSERT OR IGNORE INTO scanned_files_v3 (" +
                    "document_uri, display_name, mime_type, extension, file_size, sha256_hash, last_modified, scan_status, last_scanned_at) " +
                    "SELECT " +
                    "COALESCE(NULLIF(document_uri, ''), content_uri), " +
                    "COALESCE(NULLIF(display_name, ''), file_name), " +
                    "mime_type, extension, file_size, " +
                    "COALESCE(sha256_hash, checksum), " +
                    "last_modified, COALESCE(scan_status, 'SCANNED'), last_scanned_at " +
                    "FROM scanned_files WHERE COALESCE(NULLIF(document_uri, ''), content_uri) IS NOT NULL;");
            db.execSQL("DROP TABLE IF EXISTS duplicate_group_items;");
            db.execSQL("DROP TABLE IF EXISTS scanned_files;");
            db.execSQL("ALTER TABLE scanned_files_v3 RENAME TO scanned_files;");
            db.execSQL(DatabaseContract.DuplicateGroupItemsTable.CREATE_TABLE_SQL);
        }

        // 2. scan_history had legacy NOT NULL scan_type / total_files_scanned / scan_duration_ms / scanned_at
        Set<String> shCols = getExistingColumns(db, DatabaseContract.ScanHistoryTable.TABLE_NAME);
        if (shCols.contains("scan_type") || shCols.contains("total_files_scanned") || shCols.contains("scanned_at")) {
            AppLogger.i(TAG, "Rebuilding legacy scan_history table to match current schema.");
            db.execSQL("CREATE TABLE IF NOT EXISTS scan_history_v3 (" +
                    DatabaseContract.ScanHistoryTable.COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    DatabaseContract.ScanHistoryTable.COLUMN_SCAN_STARTED_AT + " INTEGER NOT NULL, " +
                    DatabaseContract.ScanHistoryTable.COLUMN_SCAN_COMPLETED_AT + " INTEGER NOT NULL, " +
                    DatabaseContract.ScanHistoryTable.COLUMN_SCAN_STATUS + " TEXT NOT NULL, " +
                    DatabaseContract.ScanHistoryTable.COLUMN_FILES_EXAMINED + " INTEGER NOT NULL DEFAULT 0, " +
                    DatabaseContract.ScanHistoryTable.COLUMN_EXACT_GROUPS_FOUND + " INTEGER NOT NULL DEFAULT 0, " +
                    DatabaseContract.ScanHistoryTable.COLUMN_SIMILAR_GROUPS_FOUND + " INTEGER NOT NULL DEFAULT 0, " +
                    DatabaseContract.ScanHistoryTable.COLUMN_RECLAIMABLE_BYTES + " INTEGER NOT NULL DEFAULT 0);");
            db.execSQL("INSERT INTO scan_history_v3 (" +
                    "scan_started_at, scan_completed_at, scan_status, files_examined, exact_groups_found, similar_groups_found, estimated_reclaimable_bytes) " +
                    "SELECT " +
                    "CASE WHEN scan_started_at > 0 THEN scan_started_at ELSE scanned_at END, " +
                    "CASE WHEN scan_completed_at > 0 THEN scan_completed_at ELSE scanned_at END, " +
                    "COALESCE(scan_status, 'COMPLETED'), " +
                    "CASE WHEN files_examined > 0 THEN files_examined ELSE total_files_scanned END, " +
                    "exact_groups_found, similar_groups_found, estimated_reclaimable_bytes " +
                    "FROM scan_history;");
            db.execSQL("DROP TABLE IF EXISTS scan_history;");
            db.execSQL("ALTER TABLE scan_history_v3 RENAME TO scan_history;");
        }

        // 3. password_entries may have legacy NOT NULL salt or extra legacy NOT NULL columns
        if (needsPasswordEntriesRebuild(db)) {
            AppLogger.i(TAG, "Rebuilding legacy password_entries table to match current schema.");
            Set<String> peCols = getExistingColumns(db, DatabaseContract.PasswordEntriesTable.TABLE_NAME);
            db.execSQL("CREATE TABLE IF NOT EXISTS password_entries_v4 (" +
                    DatabaseContract.PasswordEntriesTable.COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    DatabaseContract.PasswordEntriesTable.COLUMN_TITLE + " TEXT NOT NULL, " +
                    DatabaseContract.PasswordEntriesTable.COLUMN_USERNAME + " TEXT, " +
                    DatabaseContract.PasswordEntriesTable.COLUMN_ENCRYPTED_PASSWORD_BLOB + " BLOB NOT NULL, " +
                    DatabaseContract.PasswordEntriesTable.COLUMN_SALT + " BLOB, " +
                    DatabaseContract.PasswordEntriesTable.COLUMN_IV + " BLOB NOT NULL, " +
                    DatabaseContract.PasswordEntriesTable.COLUMN_CATEGORY + " TEXT, " +
                    DatabaseContract.PasswordEntriesTable.COLUMN_WEBSITE_URL + " TEXT, " +
                    DatabaseContract.PasswordEntriesTable.COLUMN_APP_PACKAGE_NAME + " TEXT, " +
                    DatabaseContract.PasswordEntriesTable.COLUMN_EMAIL + " TEXT, " +
                    DatabaseContract.PasswordEntriesTable.COLUMN_IS_FAVORITE + " INTEGER NOT NULL DEFAULT 0, " +
                    DatabaseContract.PasswordEntriesTable.COLUMN_LAST_ACCESSED_AT + " INTEGER NOT NULL DEFAULT 0, " +
                    DatabaseContract.PasswordEntriesTable.COLUMN_EXPIRATION_TIMESTAMP + " INTEGER NOT NULL DEFAULT 0, " +
                    DatabaseContract.PasswordEntriesTable.COLUMN_REMINDER_DAYS + " INTEGER NOT NULL DEFAULT 0, " +
                    DatabaseContract.PasswordEntriesTable.COLUMN_CREATED_AT + " INTEGER NOT NULL, " +
                    DatabaseContract.PasswordEntriesTable.COLUMN_UPDATED_AT + " INTEGER NOT NULL);");

            if (peCols.contains("title") && peCols.contains("encrypted_password_blob") && peCols.contains("iv")) {
                String userExpr = peCols.contains("username") ? "username" : "''";
                String saltExpr = peCols.contains("salt") ? "salt" : "NULL";
                String catExpr = peCols.contains("category") ? "COALESCE(category, 'General')" : "'General'";
                String webExpr = peCols.contains("website_url") ? "website_url" : "NULL";
                String pkgExpr = peCols.contains("app_package_name") ? "app_package_name" : "NULL";
                String emailExpr = peCols.contains("email") ? "email" : "NULL";
                String favExpr = peCols.contains("is_favorite") ? "COALESCE(is_favorite, 0)" : "0";
                String accExpr = peCols.contains("last_accessed_at") ? "COALESCE(last_accessed_at, 0)" : "0";
                String expExpr = peCols.contains("expiration_timestamp") ? "COALESCE(expiration_timestamp, 0)" : "0";
                String remExpr = peCols.contains("reminder_days") ? "COALESCE(reminder_days, 0)" : "0";
                String crtExpr = peCols.contains("created_at") ? "COALESCE(created_at, 0)" : "0";
                String updExpr = peCols.contains("updated_at") ? "COALESCE(updated_at, 0)" : "0";

                db.execSQL("INSERT INTO password_entries_v4 (" +
                        "title, username, encrypted_password_blob, salt, iv, category, website_url, app_package_name, email, " +
                        "is_favorite, last_accessed_at, expiration_timestamp, reminder_days, created_at, updated_at) " +
                        "SELECT title, " + userExpr + ", encrypted_password_blob, " + saltExpr + ", iv, " + catExpr + ", " +
                        webExpr + ", " + pkgExpr + ", " + emailExpr + ", " + favExpr + ", " + accExpr + ", " + expExpr + ", " +
                        remExpr + ", " + crtExpr + ", " + updExpr + " FROM password_entries " +
                        "WHERE title IS NOT NULL AND encrypted_password_blob IS NOT NULL AND iv IS NOT NULL;");
            }
            db.execSQL("DROP TABLE IF EXISTS password_entries;");
            db.execSQL("ALTER TABLE password_entries_v4 RENAME TO password_entries;");
        }

        // 4. Ensure duplicate_group_items exists cleanly
        db.execSQL(DatabaseContract.DuplicateGroupItemsTable.CREATE_TABLE_SQL);
    }

    private boolean needsPasswordEntriesRebuild(SQLiteDatabase db) {
        Set<String> allowed = new HashSet<>();
        allowed.add("id");
        allowed.add("title");
        allowed.add("username");
        allowed.add("encrypted_password_blob");
        allowed.add("salt");
        allowed.add("iv");
        allowed.add("category");
        allowed.add("website_url");
        allowed.add("app_package_name");
        allowed.add("email");
        allowed.add("is_favorite");
        allowed.add("last_accessed_at");
        allowed.add("expiration_timestamp");
        allowed.add("reminder_days");
        allowed.add("created_at");
        allowed.add("updated_at");

        try (Cursor c = db.rawQuery("PRAGMA table_info(" + DatabaseContract.PasswordEntriesTable.TABLE_NAME + ")", null)) {
            if (c == null) return false;
            int nameIdx = c.getColumnIndex("name");
            int notNullIdx = c.getColumnIndex("notnull");
            int defIdx = c.getColumnIndex("dflt_value");
            while (c.moveToNext()) {
                String name = nameIdx != -1 ? c.getString(nameIdx) : "";
                int notNull = notNullIdx != -1 ? c.getInt(notNullIdx) : 0;
                String defVal = defIdx != -1 ? c.getString(defIdx) : null;
                if (name == null) continue;
                String lower = name.toLowerCase();
                // Legacy salt NOT NULL or any obsolete NOT NULL column without default
                if ("salt".equals(lower) && notNull == 1) {
                    return true;
                }
                if (!allowed.contains(lower) && notNull == 1 && defVal == null) {
                    return true;
                }
            }
        } catch (Exception e) {
            AppLogger.w(TAG, "Unable to inspect password_entries schema: " + e.getMessage());
        }
        return false;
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
        ensureColumn(db, pvc, pvcCols, DatabaseContract.PasswordVaultConfigTable.COLUMN_WRAPPED_DEK_PASSWORD, "BLOB");
        ensureColumn(db, pvc, pvcCols, DatabaseContract.PasswordVaultConfigTable.COLUMN_WRAPPED_DEK_PASSWORD_IV, "BLOB");
        ensureColumn(db, pvc, pvcCols, DatabaseContract.PasswordVaultConfigTable.COLUMN_WRAPPED_DEK_RECOVERY, "BLOB");
        ensureColumn(db, pvc, pvcCols, DatabaseContract.PasswordVaultConfigTable.COLUMN_WRAPPED_DEK_RECOVERY_IV, "BLOB");
        ensureColumn(db, pvc, pvcCols, DatabaseContract.PasswordVaultConfigTable.COLUMN_RECOVERY_CONFIRMED, "INTEGER NOT NULL DEFAULT 0");
        ensureColumn(db, pvc, pvcCols, DatabaseContract.PasswordVaultConfigTable.COLUMN_AUTO_LOCK_SECONDS, "INTEGER NOT NULL DEFAULT 300");
        ensureColumn(db, pvc, pvcCols, DatabaseContract.PasswordVaultConfigTable.COLUMN_BIOMETRIC_ENABLED, "INTEGER NOT NULL DEFAULT 0");
        ensureColumn(db, pvc, pvcCols, DatabaseContract.PasswordVaultConfigTable.COLUMN_CREATED_AT, "INTEGER NOT NULL DEFAULT 0");
        ensureColumn(db, pvc, pvcCols, DatabaseContract.PasswordVaultConfigTable.COLUMN_UPDATED_AT, "INTEGER NOT NULL DEFAULT 0");

        // password_entries
        String pe = DatabaseContract.PasswordEntriesTable.TABLE_NAME;
        Set<String> peCols = getExistingColumns(db, pe);
        ensureColumn(db, pe, peCols, DatabaseContract.PasswordEntriesTable.COLUMN_USERNAME, "TEXT");
        ensureColumn(db, pe, peCols, DatabaseContract.PasswordEntriesTable.COLUMN_SALT, "BLOB");
        ensureColumn(db, pe, peCols, DatabaseContract.PasswordEntriesTable.COLUMN_CATEGORY, "TEXT DEFAULT 'General'");
        ensureColumn(db, pe, peCols, DatabaseContract.PasswordEntriesTable.COLUMN_WEBSITE_URL, "TEXT");
        ensureColumn(db, pe, peCols, DatabaseContract.PasswordEntriesTable.COLUMN_APP_PACKAGE_NAME, "TEXT");
        ensureColumn(db, pe, peCols, DatabaseContract.PasswordEntriesTable.COLUMN_EMAIL, "TEXT");
        ensureColumn(db, pe, peCols, DatabaseContract.PasswordEntriesTable.COLUMN_IS_FAVORITE, "INTEGER NOT NULL DEFAULT 0");
        ensureColumn(db, pe, peCols, DatabaseContract.PasswordEntriesTable.COLUMN_LAST_ACCESSED_AT, "INTEGER NOT NULL DEFAULT 0");
        ensureColumn(db, pe, peCols, DatabaseContract.PasswordEntriesTable.COLUMN_EXPIRATION_TIMESTAMP, "INTEGER NOT NULL DEFAULT 0");
        ensureColumn(db, pe, peCols, DatabaseContract.PasswordEntriesTable.COLUMN_REMINDER_DAYS, "INTEGER NOT NULL DEFAULT 0");
        ensureColumn(db, pe, peCols, DatabaseContract.PasswordEntriesTable.COLUMN_CREATED_AT, "INTEGER NOT NULL DEFAULT 0");
        ensureColumn(db, pe, peCols, DatabaseContract.PasswordEntriesTable.COLUMN_UPDATED_AT, "INTEGER NOT NULL DEFAULT 0");

        // file_encryption_history
        String feh = DatabaseContract.FileEncryptionHistoryTable.TABLE_NAME;
        Set<String> fehCols = getExistingColumns(db, feh);
        ensureColumn(db, feh, fehCols, DatabaseContract.FileEncryptionHistoryTable.COLUMN_DESTINATION_URI, "TEXT");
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
