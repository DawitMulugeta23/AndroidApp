package com.fileguard.app.database;

/**
 * Contract class defining database name, version, and SQL schemas for fileguard.db.
 * Includes contracts for all required system tables:
 * 1. scanned_files
 * 2. duplicate_groups
 * 3. duplicate_group_items
 * 4. encrypted_files
 * 5. vault_items
 * 6. password_entries
 * 7. favorite_files
 * 8. recycle_bin
 * 9. integrity_records
 * 10. scan_history
 * 11. file_operation_history
 * 12. backup_records
 * 13. app_settings
 * 14. recent_files
 */
public final class DatabaseContract {

    public static final String DATABASE_NAME = "fileguard.db";
    public static final int DATABASE_VERSION = 1;

    private DatabaseContract() {
        // Prevent instantiation
    }

    public static final class ScannedFilesTable {
        public static final String TABLE_NAME = "scanned_files";
        public static final String COLUMN_ID = "id";
        public static final String COLUMN_DOCUMENT_URI = "document_uri";
        public static final String COLUMN_DISPLAY_NAME = "display_name";
        public static final String COLUMN_MIME_TYPE = "mime_type";
        public static final String COLUMN_EXTENSION = "extension";
        public static final String COLUMN_FILE_SIZE = "file_size";
        public static final String COLUMN_SHA256_HASH = "sha256_hash";
        public static final String COLUMN_LAST_MODIFIED = "last_modified";
        public static final String COLUMN_SCAN_STATUS = "scan_status";
        public static final String COLUMN_LAST_SCANNED_AT = "last_scanned_at";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        COLUMN_DOCUMENT_URI + " TEXT NOT NULL UNIQUE, " +
                        COLUMN_DISPLAY_NAME + " TEXT NOT NULL, " +
                        COLUMN_MIME_TYPE + " TEXT, " +
                        COLUMN_EXTENSION + " TEXT, " +
                        COLUMN_FILE_SIZE + " INTEGER NOT NULL, " +
                        COLUMN_SHA256_HASH + " TEXT, " +
                        COLUMN_LAST_MODIFIED + " INTEGER NOT NULL, " +
                        COLUMN_SCAN_STATUS + " TEXT, " +
                        COLUMN_LAST_SCANNED_AT + " INTEGER NOT NULL);";
    }

    public static final class DuplicateGroupsTable {
        public static final String TABLE_NAME = "duplicate_groups";
        public static final String COLUMN_ID = "id";
        public static final String COLUMN_GROUP_HASH = "group_hash";
        public static final String COLUMN_GROUP_TYPE = "group_type";
        public static final String COLUMN_COMPARISON_METHOD = "comparison_method";
        public static final String COLUMN_SIMILARITY_THRESHOLD = "similarity_threshold";
        public static final String COLUMN_FILE_COUNT = "file_count";
        public static final String COLUMN_TOTAL_SAVINGS_BYTES = "total_savings_bytes";
        public static final String COLUMN_CREATED_AT = "created_at";
        public static final String COLUMN_LAST_DETECTED_AT = "last_detected_at";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        COLUMN_GROUP_HASH + " TEXT NOT NULL, " +
                        COLUMN_GROUP_TYPE + " TEXT NOT NULL, " +
                        COLUMN_COMPARISON_METHOD + " TEXT NOT NULL, " +
                        COLUMN_SIMILARITY_THRESHOLD + " REAL NOT NULL, " +
                        COLUMN_FILE_COUNT + " INTEGER NOT NULL DEFAULT 0, " +
                        COLUMN_TOTAL_SAVINGS_BYTES + " INTEGER NOT NULL DEFAULT 0, " +
                        COLUMN_CREATED_AT + " INTEGER NOT NULL, " +
                        COLUMN_LAST_DETECTED_AT + " INTEGER NOT NULL);";
    }

    public static final class DuplicateGroupItemsTable {
        public static final String TABLE_NAME = "duplicate_group_items";
        public static final String COLUMN_ID = "id";
        public static final String COLUMN_DUPLICATE_GROUP_ID = "duplicate_group_id";
        public static final String COLUMN_SCANNED_FILE_ID = "scanned_file_id";
        public static final String COLUMN_SIMILARITY_SCORE = "similarity_score";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        COLUMN_DUPLICATE_GROUP_ID + " INTEGER NOT NULL, " +
                        COLUMN_SCANNED_FILE_ID + " INTEGER NOT NULL, " +
                        COLUMN_SIMILARITY_SCORE + " REAL NOT NULL DEFAULT 100.0, " +
                        "FOREIGN KEY(" + COLUMN_DUPLICATE_GROUP_ID + ") REFERENCES " + DuplicateGroupsTable.TABLE_NAME + "(" + DuplicateGroupsTable.COLUMN_ID + ") ON DELETE CASCADE, " +
                        "FOREIGN KEY(" + COLUMN_SCANNED_FILE_ID + ") REFERENCES " + ScannedFilesTable.TABLE_NAME + "(" + ScannedFilesTable.COLUMN_ID + ") ON DELETE CASCADE);";
    }

    public static final class EncryptedFilesTable {
        public static final String TABLE_NAME = "encrypted_files";
        public static final String COLUMN_ID = "id";
        public static final String COLUMN_ORIGINAL_NAME = "original_name";
        public static final String COLUMN_ENCRYPTED_URI = "encrypted_uri";
        public static final String COLUMN_ORIGINAL_MIME_TYPE = "original_mime_type";
        public static final String COLUMN_FILE_SIZE = "file_size";
        public static final String COLUMN_KEY_ALIAS = "key_alias";
        public static final String COLUMN_IV = "iv";
        public static final String COLUMN_ENCRYPTED_AT = "encrypted_at";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        COLUMN_ORIGINAL_NAME + " TEXT NOT NULL, " +
                        COLUMN_ENCRYPTED_URI + " TEXT NOT NULL, " +
                        COLUMN_ORIGINAL_MIME_TYPE + " TEXT, " +
                        COLUMN_FILE_SIZE + " INTEGER NOT NULL, " +
                        COLUMN_KEY_ALIAS + " TEXT NOT NULL, " +
                        COLUMN_IV + " BLOB NOT NULL, " +
                        COLUMN_ENCRYPTED_AT + " INTEGER NOT NULL);";
    }

    public static final class VaultItemsTable {
        public static final String TABLE_NAME = "vault_items";
        public static final String COLUMN_ID = "id";
        public static final String COLUMN_TITLE = "title";
        public static final String COLUMN_ENCRYPTED_DATA_PATH = "encrypted_data_path";
        public static final String COLUMN_CATEGORY = "category";
        public static final String COLUMN_CREATED_AT = "created_at";
        public static final String COLUMN_UPDATED_AT = "updated_at";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        COLUMN_TITLE + " TEXT NOT NULL, " +
                        COLUMN_ENCRYPTED_DATA_PATH + " TEXT NOT NULL, " +
                        COLUMN_CATEGORY + " TEXT, " +
                        COLUMN_CREATED_AT + " INTEGER NOT NULL, " +
                        COLUMN_UPDATED_AT + " INTEGER NOT NULL);";
    }

    public static final class PasswordEntriesTable {
        public static final String TABLE_NAME = "password_entries";
        public static final String COLUMN_ID = "id";
        public static final String COLUMN_TITLE = "title";
        public static final String COLUMN_USERNAME = "username";
        public static final String COLUMN_ENCRYPTED_PASSWORD_BLOB = "encrypted_password_blob";
        public static final String COLUMN_SALT = "salt";
        public static final String COLUMN_IV = "iv";
        public static final String COLUMN_CATEGORY = "category";
        public static final String COLUMN_NOTES_ENCRYPTED = "notes_encrypted";
        public static final String COLUMN_CREATED_AT = "created_at";
        public static final String COLUMN_UPDATED_AT = "updated_at";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        COLUMN_TITLE + " TEXT NOT NULL, " +
                        COLUMN_USERNAME + " TEXT, " +
                        COLUMN_ENCRYPTED_PASSWORD_BLOB + " BLOB NOT NULL, " +
                        COLUMN_SALT + " BLOB NOT NULL, " +
                        COLUMN_IV + " BLOB NOT NULL, " +
                        COLUMN_CATEGORY + " TEXT, " +
                        COLUMN_NOTES_ENCRYPTED + " BLOB, " +
                        COLUMN_CREATED_AT + " INTEGER NOT NULL, " +
                        COLUMN_UPDATED_AT + " INTEGER NOT NULL);";
    }

    public static final class FavoriteFilesTable {
        public static final String TABLE_NAME = "favorite_files";
        public static final String COLUMN_ID = "id";
        public static final String COLUMN_CONTENT_URI = "content_uri";
        public static final String COLUMN_FILE_NAME = "file_name";
        public static final String COLUMN_MIME_TYPE = "mime_type";
        public static final String COLUMN_FILE_SIZE = "file_size";
        public static final String COLUMN_ADDED_AT = "added_at";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        COLUMN_CONTENT_URI + " TEXT NOT NULL UNIQUE, " +
                        COLUMN_FILE_NAME + " TEXT NOT NULL, " +
                        COLUMN_MIME_TYPE + " TEXT, " +
                        COLUMN_FILE_SIZE + " INTEGER NOT NULL DEFAULT 0, " +
                        COLUMN_ADDED_AT + " INTEGER NOT NULL);";
    }

    public static final class RecycleBinTable {
        public static final String TABLE_NAME = "recycle_bin";
        public static final String COLUMN_ID = "id";
        public static final String COLUMN_ORIGINAL_URI = "original_uri";
        public static final String COLUMN_TRASH_URI = "trash_uri";
        public static final String COLUMN_FILE_NAME = "file_name";
        public static final String COLUMN_DELETED_AT = "deleted_at";
        public static final String COLUMN_EXPIRATION_DATE = "expiration_date";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        COLUMN_ORIGINAL_URI + " TEXT NOT NULL, " +
                        COLUMN_TRASH_URI + " TEXT NOT NULL, " +
                        COLUMN_FILE_NAME + " TEXT NOT NULL, " +
                        COLUMN_DELETED_AT + " INTEGER NOT NULL, " +
                        COLUMN_EXPIRATION_DATE + " INTEGER NOT NULL);";
    }

    public static final class IntegrityRecordsTable {
        public static final String TABLE_NAME = "integrity_records";
        public static final String COLUMN_ID = "id";
        public static final String COLUMN_CONTENT_URI = "content_uri";
        public static final String COLUMN_EXPECTED_HASH = "expected_hash";
        public static final String COLUMN_LAST_VERIFIED = "last_verified";
        public static final String COLUMN_STATUS = "status";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        COLUMN_CONTENT_URI + " TEXT NOT NULL UNIQUE, " +
                        COLUMN_EXPECTED_HASH + " TEXT NOT NULL, " +
                        COLUMN_LAST_VERIFIED + " INTEGER NOT NULL, " +
                        COLUMN_STATUS + " TEXT NOT NULL);";
    }

    public static final class ScanHistoryTable {
        public static final String TABLE_NAME = "scan_history";
        public static final String COLUMN_ID = "id";
        public static final String COLUMN_SCAN_STARTED_AT = "scan_started_at";
        public static final String COLUMN_SCAN_COMPLETED_AT = "scan_completed_at";
        public static final String COLUMN_SCAN_STATUS = "scan_status";
        public static final String COLUMN_FILES_EXAMINED = "files_examined";
        public static final String COLUMN_EXACT_GROUPS_FOUND = "exact_groups_found";
        public static final String COLUMN_SIMILAR_GROUPS_FOUND = "similar_groups_found";
        public static final String COLUMN_RECLAIMABLE_BYTES = "estimated_reclaimable_bytes";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        COLUMN_SCAN_STARTED_AT + " INTEGER NOT NULL, " +
                        COLUMN_SCAN_COMPLETED_AT + " INTEGER NOT NULL, " +
                        COLUMN_SCAN_STATUS + " TEXT NOT NULL, " +
                        COLUMN_FILES_EXAMINED + " INTEGER NOT NULL DEFAULT 0, " +
                        COLUMN_EXACT_GROUPS_FOUND + " INTEGER NOT NULL DEFAULT 0, " +
                        COLUMN_SIMILAR_GROUPS_FOUND + " INTEGER NOT NULL DEFAULT 0, " +
                        COLUMN_RECLAIMABLE_BYTES + " INTEGER NOT NULL DEFAULT 0);";
    }

    public static final class FileOperationHistoryTable {
        public static final String TABLE_NAME = "file_operation_history";
        public static final String COLUMN_ID = "id";
        public static final String COLUMN_OPERATION_TYPE = "operation_type";
        public static final String COLUMN_SOURCE_URI = "source_uri";
        public static final String COLUMN_DESTINATION_URI = "destination_uri";
        public static final String COLUMN_TIMESTAMP = "timestamp";
        public static final String COLUMN_SUCCESS = "success";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        COLUMN_OPERATION_TYPE + " TEXT NOT NULL, " +
                        COLUMN_SOURCE_URI + " TEXT NOT NULL, " +
                        COLUMN_DESTINATION_URI + " TEXT, " +
                        COLUMN_TIMESTAMP + " INTEGER NOT NULL, " +
                        COLUMN_SUCCESS + " INTEGER NOT NULL);";
    }

    public static final class BackupRecordsTable {
        public static final String TABLE_NAME = "backup_records";
        public static final String COLUMN_ID = "id";
        public static final String COLUMN_BACKUP_NAME = "backup_name";
        public static final String COLUMN_BACKUP_URI = "backup_uri";
        public static final String COLUMN_BACKUP_SIZE = "backup_size";
        public static final String COLUMN_CREATED_AT = "created_at";
        public static final String COLUMN_IS_ENCRYPTED = "is_encrypted";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        COLUMN_BACKUP_NAME + " TEXT NOT NULL, " +
                        COLUMN_BACKUP_URI + " TEXT NOT NULL, " +
                        COLUMN_BACKUP_SIZE + " INTEGER NOT NULL, " +
                        COLUMN_CREATED_AT + " INTEGER NOT NULL, " +
                        COLUMN_IS_ENCRYPTED + " INTEGER NOT NULL);";
    }

    public static final class AppSettingsTable {
        public static final String TABLE_NAME = "app_settings";
        public static final String COLUMN_KEY = "setting_key";
        public static final String COLUMN_VALUE = "setting_value";
        public static final String COLUMN_CATEGORY = "category";
        public static final String COLUMN_UPDATED_AT = "updated_at";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_KEY + " TEXT PRIMARY KEY, " +
                        COLUMN_VALUE + " TEXT NOT NULL, " +
                        COLUMN_CATEGORY + " TEXT, " +
                        COLUMN_UPDATED_AT + " INTEGER NOT NULL);";
    }

    public static final class RecentFilesTable {
        public static final String TABLE_NAME = "recent_files";
        public static final String COLUMN_ID = "id";
        public static final String COLUMN_DOCUMENT_URI = "document_uri";
        public static final String COLUMN_DISPLAY_NAME = "display_name";
        public static final String COLUMN_MIME_TYPE = "mime_type";
        public static final String COLUMN_FILE_SIZE = "file_size";
        public static final String COLUMN_ACCESSED_AT = "accessed_at";
        public static final String COLUMN_OPERATION_TYPE = "operation_type";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        COLUMN_DOCUMENT_URI + " TEXT NOT NULL, " +
                        COLUMN_DISPLAY_NAME + " TEXT NOT NULL, " +
                        COLUMN_MIME_TYPE + " TEXT, " +
                        COLUMN_FILE_SIZE + " INTEGER NOT NULL DEFAULT 0, " +
                        COLUMN_ACCESSED_AT + " INTEGER NOT NULL, " +
                        COLUMN_OPERATION_TYPE + " TEXT NOT NULL);";
    }
}
