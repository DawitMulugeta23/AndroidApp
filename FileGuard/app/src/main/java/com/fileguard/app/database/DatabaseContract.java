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
    public static final int DATABASE_VERSION = 5;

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

    public static final class PasswordVaultConfigTable {
        public static final String TABLE_NAME = "password_vault_config";
        public static final String COLUMN_ID = "id";
        public static final String COLUMN_VAULT_VERSION = "vault_version";
        public static final String COLUMN_KDF_ALGORITHM = "kdf_algorithm";
        public static final String COLUMN_KDF_ITERATIONS = "kdf_iterations";
        public static final String COLUMN_SALT = "salt";
        public static final String COLUMN_VERIFICATION_BLOB = "verification_blob";
        public static final String COLUMN_VERIFICATION_IV = "verification_iv";
        public static final String COLUMN_RECOVERY_KEY_HASH = "recovery_key_hash";
        public static final String COLUMN_RECOVERY_KEY_SALT = "recovery_key_salt";
        public static final String COLUMN_WRAPPED_DEK_PASSWORD = "wrapped_dek_password";
        public static final String COLUMN_WRAPPED_DEK_PASSWORD_IV = "wrapped_dek_password_iv";
        public static final String COLUMN_WRAPPED_DEK_RECOVERY = "wrapped_dek_recovery";
        public static final String COLUMN_WRAPPED_DEK_RECOVERY_IV = "wrapped_dek_recovery_iv";
        public static final String COLUMN_RECOVERY_CONFIRMED = "recovery_confirmed";
        public static final String COLUMN_AUTO_LOCK_SECONDS = "auto_lock_seconds";
        public static final String COLUMN_BIOMETRIC_ENABLED = "biometric_enabled";
        public static final String COLUMN_CREATED_AT = "created_at";
        public static final String COLUMN_UPDATED_AT = "updated_at";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        COLUMN_VAULT_VERSION + " INTEGER NOT NULL DEFAULT 1, " +
                        COLUMN_KDF_ALGORITHM + " TEXT NOT NULL, " +
                        COLUMN_KDF_ITERATIONS + " INTEGER NOT NULL, " +
                        COLUMN_SALT + " BLOB NOT NULL, " +
                        COLUMN_VERIFICATION_BLOB + " BLOB NOT NULL, " +
                        COLUMN_VERIFICATION_IV + " BLOB NOT NULL, " +
                        COLUMN_RECOVERY_KEY_HASH + " BLOB, " +
                        COLUMN_RECOVERY_KEY_SALT + " BLOB, " +
                        COLUMN_WRAPPED_DEK_PASSWORD + " BLOB, " +
                        COLUMN_WRAPPED_DEK_PASSWORD_IV + " BLOB, " +
                        COLUMN_WRAPPED_DEK_RECOVERY + " BLOB, " +
                        COLUMN_WRAPPED_DEK_RECOVERY_IV + " BLOB, " +
                        COLUMN_RECOVERY_CONFIRMED + " INTEGER NOT NULL DEFAULT 0, " +
                        COLUMN_AUTO_LOCK_SECONDS + " INTEGER NOT NULL DEFAULT 300, " +
                        COLUMN_BIOMETRIC_ENABLED + " INTEGER NOT NULL DEFAULT 0, " +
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
        public static final String COLUMN_WEBSITE_URL = "website_url";
        public static final String COLUMN_APP_PACKAGE_NAME = "app_package_name";
        public static final String COLUMN_EMAIL = "email";
        public static final String COLUMN_IS_FAVORITE = "is_favorite";
        public static final String COLUMN_LAST_ACCESSED_AT = "last_accessed_at";
        public static final String COLUMN_EXPIRATION_TIMESTAMP = "expiration_timestamp";
        public static final String COLUMN_REMINDER_DAYS = "reminder_days";
        public static final String COLUMN_CREATED_AT = "created_at";
        public static final String COLUMN_UPDATED_AT = "updated_at";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        COLUMN_TITLE + " TEXT NOT NULL, " +
                        COLUMN_USERNAME + " TEXT, " +
                        COLUMN_ENCRYPTED_PASSWORD_BLOB + " BLOB NOT NULL, " +
                        COLUMN_SALT + " BLOB, " +
                        COLUMN_IV + " BLOB NOT NULL, " +
                        COLUMN_CATEGORY + " TEXT, " +
                        COLUMN_WEBSITE_URL + " TEXT, " +
                        COLUMN_APP_PACKAGE_NAME + " TEXT, " +
                        COLUMN_EMAIL + " TEXT, " +
                        COLUMN_IS_FAVORITE + " INTEGER NOT NULL DEFAULT 0, " +
                        COLUMN_LAST_ACCESSED_AT + " INTEGER NOT NULL DEFAULT 0, " +
                        COLUMN_EXPIRATION_TIMESTAMP + " INTEGER NOT NULL DEFAULT 0, " +
                        COLUMN_REMINDER_DAYS + " INTEGER NOT NULL DEFAULT 0, " +
                        COLUMN_CREATED_AT + " INTEGER NOT NULL, " +
                        COLUMN_UPDATED_AT + " INTEGER NOT NULL);";
    }

    public static final class PasswordCategoriesTable {
        public static final String TABLE_NAME = "password_categories";
        public static final String COLUMN_ID = "id";
        public static final String COLUMN_CATEGORY_NAME = "category_name";
        public static final String COLUMN_ICON = "icon";
        public static final String COLUMN_CREATED_AT = "created_at";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        COLUMN_CATEGORY_NAME + " TEXT NOT NULL UNIQUE, " +
                        COLUMN_ICON + " TEXT, " +
                        COLUMN_CREATED_AT + " INTEGER NOT NULL);";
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

    public static final class FileEncryptionHistoryTable {
        public static final String TABLE_NAME = "file_encryption_history";
        public static final String COLUMN_ID = "id";
        public static final String COLUMN_SOURCE_DISPLAY_NAME = "source_display_name";
        public static final String COLUMN_DESTINATION_DISPLAY_NAME = "destination_display_name";
        public static final String COLUMN_OPERATION_TYPE = "operation_type";
        public static final String COLUMN_FILE_SIZE_BYTES = "file_size_bytes";
        public static final String COLUMN_ENCRYPTION_ALGORITHM = "encryption_algorithm";
        public static final String COLUMN_FORMAT_VERSION = "format_version";
        public static final String COLUMN_OPERATION_STATUS = "operation_status";
        public static final String COLUMN_STARTED_AT = "started_at";
        public static final String COLUMN_COMPLETED_AT = "completed_at";
        public static final String COLUMN_ERROR_CODE = "error_code";
        public static final String COLUMN_DESTINATION_URI = "destination_uri";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        COLUMN_SOURCE_DISPLAY_NAME + " TEXT NOT NULL, " +
                        COLUMN_DESTINATION_DISPLAY_NAME + " TEXT NOT NULL, " +
                        COLUMN_OPERATION_TYPE + " TEXT NOT NULL, " +
                        COLUMN_FILE_SIZE_BYTES + " INTEGER NOT NULL, " +
                        COLUMN_ENCRYPTION_ALGORITHM + " TEXT NOT NULL, " +
                        COLUMN_FORMAT_VERSION + " INTEGER NOT NULL, " +
                        COLUMN_OPERATION_STATUS + " TEXT NOT NULL, " +
                        COLUMN_STARTED_AT + " INTEGER NOT NULL, " +
                        COLUMN_COMPLETED_AT + " INTEGER NOT NULL, " +
                        COLUMN_ERROR_CODE + " TEXT, " +
                        COLUMN_DESTINATION_URI + " TEXT);";
    }

    public static final class PrivateVaultFilesTable {
        public static final String TABLE_NAME = "private_vault_files";
        public static final String COLUMN_ID = "id";
        public static final String COLUMN_ORIGINAL_DISPLAY_NAME = "original_display_name";
        public static final String COLUMN_ENCRYPTED_STORAGE_IDENTIFIER = "encrypted_storage_identifier";
        public static final String COLUMN_MIME_TYPE = "mime_type";
        public static final String COLUMN_ORIGINAL_SIZE_BYTES = "original_size_bytes";
        public static final String COLUMN_ENCRYPTED_SIZE_BYTES = "encrypted_size_bytes";
        public static final String COLUMN_ENCRYPTION_NONCE = "encryption_nonce";
        public static final String COLUMN_ENCRYPTION_VERSION = "encryption_version";
        public static final String COLUMN_CATEGORY_ID = "category_id";
        public static final String COLUMN_VAULT_FOLDER_ID = "vault_folder_id";
        public static final String COLUMN_IMPORTED_AT = "imported_at";
        public static final String COLUMN_MODIFIED_AT = "modified_at";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        COLUMN_ORIGINAL_DISPLAY_NAME + " TEXT NOT NULL, " +
                        COLUMN_ENCRYPTED_STORAGE_IDENTIFIER + " TEXT NOT NULL UNIQUE, " +
                        COLUMN_MIME_TYPE + " TEXT, " +
                        COLUMN_ORIGINAL_SIZE_BYTES + " INTEGER NOT NULL, " +
                        COLUMN_ENCRYPTED_SIZE_BYTES + " INTEGER NOT NULL, " +
                        COLUMN_ENCRYPTION_NONCE + " BLOB NOT NULL, " +
                        COLUMN_ENCRYPTION_VERSION + " INTEGER NOT NULL DEFAULT 1, " +
                        COLUMN_CATEGORY_ID + " TEXT, " +
                        COLUMN_VAULT_FOLDER_ID + " INTEGER NOT NULL DEFAULT 0, " +
                        COLUMN_IMPORTED_AT + " INTEGER NOT NULL, " +
                        COLUMN_MODIFIED_AT + " INTEGER NOT NULL);";
    }

    public static final class PrivateVaultFoldersTable {
        public static final String TABLE_NAME = "private_vault_folders";
        public static final String COLUMN_ID = "id";
        public static final String COLUMN_FOLDER_NAME = "folder_name";
        public static final String COLUMN_PARENT_FOLDER_ID = "parent_folder_id";
        public static final String COLUMN_CREATED_AT = "created_at";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        COLUMN_FOLDER_NAME + " TEXT NOT NULL, " +
                        COLUMN_PARENT_FOLDER_ID + " INTEGER NOT NULL DEFAULT 0, " +
                        COLUMN_CREATED_AT + " INTEGER NOT NULL);";
    }

    public static final class PrivateVaultOperationsTable {
        public static final String TABLE_NAME = "private_vault_operations";
        public static final String COLUMN_ID = "id";
        public static final String COLUMN_OPERATION_TYPE = "operation_type";
        public static final String COLUMN_FILE_ID = "file_id";
        public static final String COLUMN_OPERATION_STATUS = "operation_status";
        public static final String COLUMN_CREATED_AT = "created_at";
        public static final String COLUMN_COMPLETED_AT = "completed_at";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        COLUMN_OPERATION_TYPE + " TEXT NOT NULL, " +
                        COLUMN_FILE_ID + " INTEGER, " +
                        COLUMN_OPERATION_STATUS + " TEXT NOT NULL, " +
                        COLUMN_CREATED_AT + " INTEGER NOT NULL, " +
                        COLUMN_COMPLETED_AT + " INTEGER NOT NULL);";
    }

    public static final class FileIntegrityBaselinesTable {
        public static final String TABLE_NAME = "file_integrity_baselines";
        public static final String COLUMN_ID = "id";
        public static final String COLUMN_FILE_REFERENCE = "file_reference";
        public static final String COLUMN_VOLUME_ID = "volume_id";
        public static final String COLUMN_LOGICAL_IDENTIFIER = "logical_identifier";
        public static final String COLUMN_EXPECTED_SHA256 = "expected_sha256";
        public static final String COLUMN_EXPECTED_FILE_SIZE = "expected_file_size";
        public static final String COLUMN_BASELINE_CREATED_AT = "baseline_created_at";
        public static final String COLUMN_BASELINE_UPDATED_AT = "baseline_updated_at";
        public static final String COLUMN_BASELINE_SOURCE = "baseline_source";
        public static final String COLUMN_IS_ACTIVE = "is_active";
        public static final String COLUMN_CREATED_AT = "created_at";
        public static final String COLUMN_UPDATED_AT = "updated_at";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        COLUMN_FILE_REFERENCE + " TEXT NOT NULL UNIQUE, " +
                        COLUMN_VOLUME_ID + " TEXT, " +
                        COLUMN_LOGICAL_IDENTIFIER + " TEXT, " +
                        COLUMN_EXPECTED_SHA256 + " TEXT NOT NULL, " +
                        COLUMN_EXPECTED_FILE_SIZE + " INTEGER NOT NULL, " +
                        COLUMN_BASELINE_CREATED_AT + " INTEGER NOT NULL, " +
                        COLUMN_BASELINE_UPDATED_AT + " INTEGER NOT NULL, " +
                        COLUMN_BASELINE_SOURCE + " TEXT NOT NULL, " +
                        COLUMN_IS_ACTIVE + " INTEGER NOT NULL DEFAULT 1, " +
                        COLUMN_CREATED_AT + " INTEGER NOT NULL, " +
                        COLUMN_UPDATED_AT + " INTEGER NOT NULL);";
    }

    public static final class FileIntegrityChecksTable {
        public static final String TABLE_NAME = "file_integrity_checks";
        public static final String COLUMN_ID = "id";
        public static final String COLUMN_BASELINE_ID = "baseline_id";
        public static final String COLUMN_FILE_REFERENCE = "file_reference";
        public static final String COLUMN_OBSERVED_SHA256 = "observed_sha256";
        public static final String COLUMN_OBSERVED_FILE_SIZE = "observed_file_size";
        public static final String COLUMN_VERIFICATION_STATUS = "verification_status";
        public static final String COLUMN_VERIFICATION_DURATION_MS = "verification_duration_ms";
        public static final String COLUMN_ERROR_MESSAGE = "error_message";
        public static final String COLUMN_CHECKED_AT = "checked_at";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        COLUMN_BASELINE_ID + " INTEGER NOT NULL, " +
                        COLUMN_FILE_REFERENCE + " TEXT NOT NULL, " +
                        COLUMN_OBSERVED_SHA256 + " TEXT, " +
                        COLUMN_OBSERVED_FILE_SIZE + " INTEGER NOT NULL, " +
                        COLUMN_VERIFICATION_STATUS + " TEXT NOT NULL, " +
                        COLUMN_VERIFICATION_DURATION_MS + " INTEGER NOT NULL, " +
                        COLUMN_ERROR_MESSAGE + " TEXT, " +
                        COLUMN_CHECKED_AT + " INTEGER NOT NULL);";
    }

    public static final class ChecksumManifestsTable {
        public static final String TABLE_NAME = "checksum_manifests";
        public static final String COLUMN_ID = "id";
        public static final String COLUMN_MANIFEST_NAME = "manifest_name";
        public static final String COLUMN_MANIFEST_VERSION = "manifest_version";
        public static final String COLUMN_HASH_ALGORITHM = "hash_algorithm";
        public static final String COLUMN_MANIFEST_SOURCE = "manifest_source";
        public static final String COLUMN_FILE_COUNT = "file_count";
        public static final String COLUMN_IMPORTED_OR_GENERATED = "imported_or_generated";
        public static final String COLUMN_CREATED_AT = "created_at";
        public static final String COLUMN_UPDATED_AT = "updated_at";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        COLUMN_MANIFEST_NAME + " TEXT NOT NULL, " +
                        COLUMN_MANIFEST_VERSION + " INTEGER NOT NULL DEFAULT 1, " +
                        COLUMN_HASH_ALGORITHM + " TEXT NOT NULL DEFAULT 'SHA-256', " +
                        COLUMN_MANIFEST_SOURCE + " TEXT NOT NULL, " +
                        COLUMN_FILE_COUNT + " INTEGER NOT NULL DEFAULT 0, " +
                        COLUMN_IMPORTED_OR_GENERATED + " TEXT NOT NULL, " +
                        COLUMN_CREATED_AT + " INTEGER NOT NULL, " +
                        COLUMN_UPDATED_AT + " INTEGER NOT NULL);";
    }

    public static final class ChecksumManifestItemsTable {
        public static final String TABLE_NAME = "checksum_manifest_items";
        public static final String COLUMN_ID = "id";
        public static final String COLUMN_MANIFEST_ID = "manifest_id";
        public static final String COLUMN_RELATIVE_PATH = "relative_path";
        public static final String COLUMN_EXPECTED_SHA256 = "expected_sha256";
        public static final String COLUMN_EXPECTED_FILE_SIZE = "expected_file_size";
        public static final String COLUMN_MAPPED_FILE_REFERENCE = "mapped_file_reference";
        public static final String COLUMN_VERIFICATION_STATUS = "verification_status";
        public static final String COLUMN_LAST_VERIFIED_AT = "last_verified_at";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        COLUMN_MANIFEST_ID + " INTEGER NOT NULL, " +
                        COLUMN_RELATIVE_PATH + " TEXT NOT NULL, " +
                        COLUMN_EXPECTED_SHA256 + " TEXT NOT NULL, " +
                        COLUMN_EXPECTED_FILE_SIZE + " INTEGER NOT NULL DEFAULT 0, " +
                        COLUMN_MAPPED_FILE_REFERENCE + " TEXT, " +
                        COLUMN_VERIFICATION_STATUS + " TEXT NOT NULL DEFAULT 'PENDING', " +
                        COLUMN_LAST_VERIFIED_AT + " INTEGER NOT NULL DEFAULT 0, " +
                        "FOREIGN KEY(" + COLUMN_MANIFEST_ID + ") REFERENCES " + ChecksumManifestsTable.TABLE_NAME + "(" + ChecksumManifestsTable.COLUMN_ID + ") ON DELETE CASCADE);";
    }

    public static final class FileChangeEventsTable {
        public static final String TABLE_NAME = "file_change_events";
        public static final String COLUMN_ID = "id";
        public static final String COLUMN_FILE_REFERENCE = "file_reference";
        public static final String COLUMN_PREVIOUS_PATH = "previous_path";
        public static final String COLUMN_CURRENT_PATH = "current_path";
        public static final String COLUMN_EVENT_TYPE = "event_type";
        public static final String COLUMN_PREVIOUS_FILE_SIZE = "previous_file_size";
        public static final String COLUMN_CURRENT_FILE_SIZE = "current_file_size";
        public static final String COLUMN_PREVIOUS_MODIFIED_AT = "previous_modified_at";
        public static final String COLUMN_CURRENT_MODIFIED_AT = "current_modified_at";
        public static final String COLUMN_DETECTION_SOURCE = "detection_source";
        public static final String COLUMN_PROCESSING_STATUS = "processing_status";
        public static final String COLUMN_DETECTED_AT = "detected_at";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        COLUMN_FILE_REFERENCE + " TEXT NOT NULL, " +
                        COLUMN_PREVIOUS_PATH + " TEXT, " +
                        COLUMN_CURRENT_PATH + " TEXT, " +
                        COLUMN_EVENT_TYPE + " TEXT NOT NULL, " +
                        COLUMN_PREVIOUS_FILE_SIZE + " INTEGER NOT NULL DEFAULT 0, " +
                        COLUMN_CURRENT_FILE_SIZE + " INTEGER NOT NULL DEFAULT 0, " +
                        COLUMN_PREVIOUS_MODIFIED_AT + " INTEGER NOT NULL DEFAULT 0, " +
                        COLUMN_CURRENT_MODIFIED_AT + " INTEGER NOT NULL DEFAULT 0, " +
                        COLUMN_DETECTION_SOURCE + " TEXT NOT NULL, " +
                        COLUMN_PROCESSING_STATUS + " TEXT NOT NULL DEFAULT 'UNPROCESSED', " +
                        COLUMN_DETECTED_AT + " INTEGER NOT NULL);";
    }

    public static final class FileSignatureResultsTable {
        public static final String TABLE_NAME = "file_signature_results";
        public static final String COLUMN_ID = "id";
        public static final String COLUMN_FILE_REFERENCE = "file_reference";
        public static final String COLUMN_DECLARED_EXTENSION = "declared_extension";
        public static final String COLUMN_DECLARED_MIME_TYPE = "declared_mime_type";
        public static final String COLUMN_DETECTED_FORMAT = "detected_format";
        public static final String COLUMN_SIGNATURE_MATCH_STATUS = "signature_match_status";
        public static final String COLUMN_SIGNATURE_HEX = "signature_hex";
        public static final String COLUMN_MISMATCH_DETAILS = "mismatch_details";
        public static final String COLUMN_DETECTED_AT = "detected_at";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        COLUMN_FILE_REFERENCE + " TEXT NOT NULL UNIQUE, " +
                        COLUMN_DECLARED_EXTENSION + " TEXT, " +
                        COLUMN_DECLARED_MIME_TYPE + " TEXT, " +
                        COLUMN_DETECTED_FORMAT + " TEXT NOT NULL, " +
                        COLUMN_SIGNATURE_MATCH_STATUS + " TEXT NOT NULL, " +
                        COLUMN_SIGNATURE_HEX + " TEXT, " +
                        COLUMN_MISMATCH_DETAILS + " TEXT, " +
                        COLUMN_DETECTED_AT + " INTEGER NOT NULL);";
    }

    public static final class ImageMetadataScansTable {
        public static final String TABLE_NAME = "image_metadata_scans";
        public static final String COLUMN_ID = "id";
        public static final String COLUMN_FILE_REFERENCE = "file_reference";
        public static final String COLUMN_IMAGE_FORMAT = "image_format";
        public static final String COLUMN_IMAGE_WIDTH = "image_width";
        public static final String COLUMN_IMAGE_HEIGHT = "image_height";
        public static final String COLUMN_HAS_GPS = "has_gps";
        public static final String COLUMN_HAS_CAMERA_METADATA = "has_camera_metadata";
        public static final String COLUMN_HAS_CAPTURE_TIMESTAMP = "has_capture_timestamp";
        public static final String COLUMN_METADATA_SUMMARY = "metadata_summary";
        public static final String COLUMN_SCAN_STATUS = "scan_status";
        public static final String COLUMN_SCANNED_AT = "scanned_at";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        COLUMN_FILE_REFERENCE + " TEXT NOT NULL UNIQUE, " +
                        COLUMN_IMAGE_FORMAT + " TEXT NOT NULL, " +
                        COLUMN_IMAGE_WIDTH + " INTEGER NOT NULL DEFAULT 0, " +
                        COLUMN_IMAGE_HEIGHT + " INTEGER NOT NULL DEFAULT 0, " +
                        COLUMN_HAS_GPS + " INTEGER NOT NULL DEFAULT 0, " +
                        COLUMN_HAS_CAMERA_METADATA + " INTEGER NOT NULL DEFAULT 0, " +
                        COLUMN_HAS_CAPTURE_TIMESTAMP + " INTEGER NOT NULL DEFAULT 0, " +
                        COLUMN_METADATA_SUMMARY + " TEXT, " +
                        COLUMN_SCAN_STATUS + " TEXT NOT NULL DEFAULT 'SCANNED', " +
                        COLUMN_SCANNED_AT + " INTEGER NOT NULL);";
    }

    public static final class ImageCleaningOperationsTable {
        public static final String TABLE_NAME = "image_cleaning_operations";
        public static final String COLUMN_ID = "id";
        public static final String COLUMN_SOURCE_FILE_REFERENCE = "source_file_reference";
        public static final String COLUMN_OUTPUT_FILE_REFERENCE = "output_file_reference";
        public static final String COLUMN_CLEANING_MODE = "cleaning_mode";
        public static final String COLUMN_REMOVED_METADATA_CATEGORIES = "removed_metadata_categories";
        public static final String COLUMN_PROCESSING_STATUS = "processing_status";
        public static final String COLUMN_VALIDATION_STATUS = "validation_status";
        public static final String COLUMN_CREATED_AT = "created_at";
        public static final String COLUMN_COMPLETED_AT = "completed_at";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        COLUMN_SOURCE_FILE_REFERENCE + " TEXT NOT NULL, " +
                        COLUMN_OUTPUT_FILE_REFERENCE + " TEXT NOT NULL, " +
                        COLUMN_CLEANING_MODE + " TEXT NOT NULL, " +
                        COLUMN_REMOVED_METADATA_CATEGORIES + " TEXT, " +
                        COLUMN_PROCESSING_STATUS + " TEXT NOT NULL, " +
                        COLUMN_VALIDATION_STATUS + " TEXT NOT NULL, " +
                        COLUMN_CREATED_AT + " INTEGER NOT NULL, " +
                        COLUMN_COMPLETED_AT + " INTEGER NOT NULL);";
    }

    public static final class FileShareOperationsTable {
        public static final String TABLE_NAME = "file_share_operations";
        public static final String COLUMN_ID = "id";
        public static final String COLUMN_FILE_REFERENCE = "file_reference";
        public static final String COLUMN_SHARED_FILE_REFERENCE = "shared_file_reference";
        public static final String COLUMN_SHARING_MODE = "sharing_mode";
        public static final String COLUMN_MIME_TYPE = "mime_type";
        public static final String COLUMN_ENCRYPTION_ENABLED = "encryption_enabled";
        public static final String COLUMN_OPERATION_STATUS = "operation_status";
        public static final String COLUMN_CREATED_AT = "created_at";
        public static final String COLUMN_EXPIRES_AT = "expires_at";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        COLUMN_FILE_REFERENCE + " TEXT NOT NULL, " +
                        COLUMN_SHARED_FILE_REFERENCE + " TEXT NOT NULL, " +
                        COLUMN_SHARING_MODE + " TEXT NOT NULL, " +
                        COLUMN_MIME_TYPE + " TEXT NOT NULL, " +
                        COLUMN_ENCRYPTION_ENABLED + " INTEGER NOT NULL DEFAULT 0, " +
                        COLUMN_OPERATION_STATUS + " TEXT NOT NULL, " +
                        COLUMN_CREATED_AT + " INTEGER NOT NULL, " +
                        COLUMN_EXPIRES_AT + " INTEGER NOT NULL DEFAULT 0);";
    }

    public static final class TemporaryShareFilesTable {
        public static final String TABLE_NAME = "temporary_share_files";
        public static final String COLUMN_ID = "id";
        public static final String COLUMN_INTERNAL_FILE_REFERENCE = "internal_file_reference";
        public static final String COLUMN_CONTENT_URI_IDENTIFIER = "content_uri_identifier";
        public static final String COLUMN_MIME_TYPE = "mime_type";
        public static final String COLUMN_EXPIRATION_TIMESTAMP = "expiration_timestamp";
        public static final String COLUMN_ACCESS_STATUS = "access_status";
        public static final String COLUMN_CREATED_AT = "created_at";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        COLUMN_INTERNAL_FILE_REFERENCE + " TEXT NOT NULL, " +
                        COLUMN_CONTENT_URI_IDENTIFIER + " TEXT NOT NULL UNIQUE, " +
                        COLUMN_MIME_TYPE + " TEXT NOT NULL, " +
                        COLUMN_EXPIRATION_TIMESTAMP + " INTEGER NOT NULL, " +
                        COLUMN_ACCESS_STATUS + " TEXT NOT NULL DEFAULT 'ACTIVE', " +
                        COLUMN_CREATED_AT + " INTEGER NOT NULL);";
    }

    public static final class StorageVolumeSnapshotsTable {
        public static final String TABLE_NAME = "storage_volume_snapshots";
        public static final String COLUMN_ID = "id";
        public static final String COLUMN_VOLUME_ID = "volume_id";
        public static final String COLUMN_VOLUME_NAME = "volume_name";
        public static final String COLUMN_STORAGE_TYPE = "storage_type";
        public static final String COLUMN_TOTAL_BYTES = "total_bytes";
        public static final String COLUMN_USED_BYTES = "used_bytes";
        public static final String COLUMN_AVAILABLE_BYTES = "available_bytes";
        public static final String COLUMN_USED_PERCENTAGE = "used_percentage";
        public static final String COLUMN_AVAILABLE_PERCENTAGE = "available_percentage";
        public static final String COLUMN_VOLUME_AVAILABLE = "volume_available";
        public static final String COLUMN_SNAPSHOT_TIMESTAMP = "snapshot_timestamp";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        COLUMN_VOLUME_ID + " TEXT NOT NULL, " +
                        COLUMN_VOLUME_NAME + " TEXT NOT NULL, " +
                        COLUMN_STORAGE_TYPE + " TEXT NOT NULL, " +
                        COLUMN_TOTAL_BYTES + " INTEGER NOT NULL, " +
                        COLUMN_USED_BYTES + " INTEGER NOT NULL, " +
                        COLUMN_AVAILABLE_BYTES + " INTEGER NOT NULL, " +
                        COLUMN_USED_PERCENTAGE + " INTEGER NOT NULL, " +
                        COLUMN_AVAILABLE_PERCENTAGE + " INTEGER NOT NULL, " +
                        COLUMN_VOLUME_AVAILABLE + " INTEGER NOT NULL DEFAULT 1, " +
                        COLUMN_SNAPSHOT_TIMESTAMP + " INTEGER NOT NULL);";
    }

    public static final class StorageCategoryStatisticsTable {
        public static final String TABLE_NAME = "storage_category_statistics";
        public static final String COLUMN_ID = "id";
        public static final String COLUMN_VOLUME_ID = "volume_id";
        public static final String COLUMN_CATEGORY = "category";
        public static final String COLUMN_FILE_COUNT = "file_count";
        public static final String COLUMN_TOTAL_BYTES = "total_bytes";
        public static final String COLUMN_LARGEST_FILE_REFERENCE = "largest_file_reference";
        public static final String COLUMN_CALCULATED_AT = "calculated_at";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        COLUMN_VOLUME_ID + " TEXT NOT NULL, " +
                        COLUMN_CATEGORY + " TEXT NOT NULL, " +
                        COLUMN_FILE_COUNT + " INTEGER NOT NULL DEFAULT 0, " +
                        COLUMN_TOTAL_BYTES + " INTEGER NOT NULL DEFAULT 0, " +
                        COLUMN_LARGEST_FILE_REFERENCE + " TEXT, " +
                        COLUMN_CALCULATED_AT + " INTEGER NOT NULL);";
    }

    public static final class StorageAnalysisHistoryTable {
        public static final String TABLE_NAME = "storage_analysis_history";
        public static final String COLUMN_ID = "id";
        public static final String COLUMN_SCAN_TYPE = "scan_type";
        public static final String COLUMN_SCAN_SCOPE = "scan_scope";
        public static final String COLUMN_FILES_SCANNED = "files_scanned";
        public static final String COLUMN_INDEXED_BYTES = "indexed_bytes";
        public static final String COLUMN_SCAN_STATUS = "scan_status";
        public static final String COLUMN_STARTED_AT = "started_at";
        public static final String COLUMN_COMPLETED_AT = "completed_at";
        public static final String COLUMN_ERROR_MESSAGE = "error_message";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        COLUMN_SCAN_TYPE + " TEXT NOT NULL, " +
                        COLUMN_SCAN_SCOPE + " TEXT NOT NULL, " +
                        COLUMN_FILES_SCANNED + " INTEGER NOT NULL DEFAULT 0, " +
                        COLUMN_INDEXED_BYTES + " INTEGER NOT NULL DEFAULT 0, " +
                        COLUMN_SCAN_STATUS + " TEXT NOT NULL, " +
                        COLUMN_STARTED_AT + " INTEGER NOT NULL, " +
                        COLUMN_COMPLETED_AT + " INTEGER NOT NULL, " +
                        COLUMN_ERROR_MESSAGE + " TEXT);";
    }

    public static final class StorageCleanupRecommendationsTable {
        public static final String TABLE_NAME = "storage_cleanup_recommendations";
        public static final String COLUMN_ID = "id";
        public static final String COLUMN_RECOMMENDATION_TYPE = "recommendation_type";
        public static final String COLUMN_TITLE = "title";
        public static final String COLUMN_DESCRIPTION = "description";
        public static final String COLUMN_AFFECTED_FILE_COUNT = "affected_file_count";
        public static final String COLUMN_ESTIMATED_BYTES = "estimated_bytes";
        public static final String COLUMN_RECOMMENDATION_STATUS = "recommendation_status";
        public static final String COLUMN_CREATED_AT = "created_at";
        public static final String COLUMN_UPDATED_AT = "updated_at";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        COLUMN_RECOMMENDATION_TYPE + " TEXT NOT NULL, " +
                        COLUMN_TITLE + " TEXT NOT NULL, " +
                        COLUMN_DESCRIPTION + " TEXT NOT NULL, " +
                        COLUMN_AFFECTED_FILE_COUNT + " INTEGER NOT NULL DEFAULT 0, " +
                        COLUMN_ESTIMATED_BYTES + " INTEGER NOT NULL DEFAULT 0, " +
                        COLUMN_RECOMMENDATION_STATUS + " TEXT NOT NULL DEFAULT 'ACTIVE', " +
                        COLUMN_CREATED_AT + " INTEGER NOT NULL, " +
                        COLUMN_UPDATED_AT + " INTEGER NOT NULL);";
    }

    public static final class DeviceRamSnapshotsTable {
        public static final String TABLE_NAME = "device_ram_snapshots";
        public static final String COLUMN_ID = "id";
        public static final String COLUMN_TOTAL_RAM_BYTES = "total_ram_bytes";
        public static final String COLUMN_AVAILABLE_RAM_BYTES = "available_ram_bytes";
        public static final String COLUMN_LOW_MEMORY = "low_memory";
        public static final String COLUMN_CAPTURED_AT = "captured_at";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        COLUMN_TOTAL_RAM_BYTES + " INTEGER NOT NULL, " +
                        COLUMN_AVAILABLE_RAM_BYTES + " INTEGER NOT NULL, " +
                        COLUMN_LOW_MEMORY + " INTEGER NOT NULL DEFAULT 0, " +
                        COLUMN_CAPTURED_AT + " INTEGER NOT NULL);";
    }

    public static final class BackupPlansTable {
        public static final String TABLE_NAME = "backup_plans";
        public static final String COLUMN_ID = "id";
        public static final String COLUMN_PLAN_NAME = "plan_name";
        public static final String COLUMN_BACKUP_SCOPE = "backup_scope";
        public static final String COLUMN_SOURCE_VOLUME_ID = "source_volume_id";
        public static final String COLUMN_DESTINATION_REFERENCE = "destination_reference";
        public static final String COLUMN_BACKUP_TYPE = "backup_type";
        public static final String COLUMN_SCHEDULE_CONFIGURATION = "schedule_configuration";
        public static final String COLUMN_ENABLED = "enabled";
        public static final String COLUMN_CREATED_AT = "created_at";
        public static final String COLUMN_UPDATED_AT = "updated_at";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        COLUMN_PLAN_NAME + " TEXT NOT NULL, " +
                        COLUMN_BACKUP_SCOPE + " TEXT NOT NULL, " +
                        COLUMN_SOURCE_VOLUME_ID + " TEXT, " +
                        COLUMN_DESTINATION_REFERENCE + " TEXT NOT NULL, " +
                        COLUMN_BACKUP_TYPE + " TEXT NOT NULL, " +
                        COLUMN_SCHEDULE_CONFIGURATION + " TEXT, " +
                        COLUMN_ENABLED + " INTEGER NOT NULL DEFAULT 1, " +
                        COLUMN_CREATED_AT + " INTEGER NOT NULL, " +
                        COLUMN_UPDATED_AT + " INTEGER NOT NULL);";
    }

    public static final class BackupFileRecordsTable {
        public static final String TABLE_NAME = "backup_file_records";
        public static final String COLUMN_ID = "id";
        public static final String COLUMN_BACKUP_RECORD_ID = "backup_record_id";
        public static final String COLUMN_SOURCE_FILE_REFERENCE = "source_file_reference";
        public static final String COLUMN_BACKUP_FILE_REFERENCE = "backup_file_reference";
        public static final String COLUMN_ORIGINAL_LOGICAL_IDENTIFIER = "original_logical_identifier";
        public static final String COLUMN_FILE_SIZE = "file_size";
        public static final String COLUMN_SHA256 = "sha256";
        public static final String COLUMN_BACKUP_STATUS = "backup_status";
        public static final String COLUMN_CREATED_AT = "created_at";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        COLUMN_BACKUP_RECORD_ID + " INTEGER NOT NULL, " +
                        COLUMN_SOURCE_FILE_REFERENCE + " TEXT NOT NULL, " +
                        COLUMN_BACKUP_FILE_REFERENCE + " TEXT NOT NULL, " +
                        COLUMN_ORIGINAL_LOGICAL_IDENTIFIER + " TEXT, " +
                        COLUMN_FILE_SIZE + " INTEGER NOT NULL DEFAULT 0, " +
                        COLUMN_SHA256 + " TEXT NOT NULL, " +
                        COLUMN_BACKUP_STATUS + " TEXT NOT NULL DEFAULT 'SUCCESS', " +
                        COLUMN_CREATED_AT + " INTEGER NOT NULL);";
    }

    public static final class RecycleBinItemsTable {
        public static final String TABLE_NAME = "recycle_bin_items";
        public static final String COLUMN_ID = "id";
        public static final String COLUMN_ORIGINAL_FILE_REFERENCE = "original_file_reference";
        public static final String COLUMN_RECOVERABLE_FILE_REFERENCE = "recoverable_file_reference";
        public static final String COLUMN_ORIGINAL_LOGICAL_IDENTIFIER = "original_logical_identifier";
        public static final String COLUMN_ORIGINAL_FILENAME = "original_filename";
        public static final String COLUMN_FILE_SIZE = "file_size";
        public static final String COLUMN_SHA256 = "sha256";
        public static final String COLUMN_DELETION_METHOD = "deletion_method";
        public static final String COLUMN_DELETED_AT = "deleted_at";
        public static final String COLUMN_EXPIRES_AT = "expires_at";
        public static final String COLUMN_RECOVERY_STATUS = "recovery_status";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        COLUMN_ORIGINAL_FILE_REFERENCE + " TEXT NOT NULL, " +
                        COLUMN_RECOVERABLE_FILE_REFERENCE + " TEXT NOT NULL, " +
                        COLUMN_ORIGINAL_LOGICAL_IDENTIFIER + " TEXT, " +
                        COLUMN_ORIGINAL_FILENAME + " TEXT NOT NULL, " +
                        COLUMN_FILE_SIZE + " INTEGER NOT NULL DEFAULT 0, " +
                        COLUMN_SHA256 + " TEXT, " +
                        COLUMN_DELETION_METHOD + " TEXT NOT NULL DEFAULT 'VERIFIED_MOVE', " +
                        COLUMN_DELETED_AT + " INTEGER NOT NULL, " +
                        COLUMN_EXPIRES_AT + " INTEGER NOT NULL DEFAULT 0, " +
                        COLUMN_RECOVERY_STATUS + " TEXT NOT NULL DEFAULT 'RECOVERABLE');";
    }

    public static final class FileVersionsTable {
        public static final String TABLE_NAME = "file_versions";
        public static final String COLUMN_ID = "id";
        public static final String COLUMN_LOGICAL_FILE_IDENTIFIER = "logical_file_identifier";
        public static final String COLUMN_ORIGINAL_FILE_REFERENCE = "original_file_reference";
        public static final String COLUMN_VERSION_NUMBER = "version_number";
        public static final String COLUMN_VERSION_FILE_REFERENCE = "version_file_reference";
        public static final String COLUMN_FILE_SIZE = "file_size";
        public static final String COLUMN_SHA256 = "sha256";
        public static final String COLUMN_CREATED_AT = "created_at";
        public static final String COLUMN_VERSION_STATUS = "version_status";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        COLUMN_LOGICAL_FILE_IDENTIFIER + " TEXT NOT NULL, " +
                        COLUMN_ORIGINAL_FILE_REFERENCE + " TEXT NOT NULL, " +
                        COLUMN_VERSION_NUMBER + " INTEGER NOT NULL DEFAULT 1, " +
                        COLUMN_VERSION_FILE_REFERENCE + " TEXT NOT NULL, " +
                        COLUMN_FILE_SIZE + " INTEGER NOT NULL DEFAULT 0, " +
                        COLUMN_SHA256 + " TEXT NOT NULL, " +
                        COLUMN_CREATED_AT + " INTEGER NOT NULL, " +
                        COLUMN_VERSION_STATUS + " TEXT NOT NULL DEFAULT 'ACTIVE');";
    }

    public static final class OperationCheckpointsTable {
        public static final String TABLE_NAME = "operation_checkpoints";
        public static final String COLUMN_ID = "id";
        public static final String COLUMN_OPERATION_IDENTIFIER = "operation_identifier";
        public static final String COLUMN_CHECKPOINT_NUMBER = "checkpoint_number";
        public static final String COLUMN_BYTES_PROCESSED = "bytes_processed";
        public static final String COLUMN_TEMPORARY_OUTPUT_REFERENCE = "temporary_output_reference";
        public static final String COLUMN_CHECKPOINT_STATE = "checkpoint_state";
        public static final String COLUMN_CREATED_AT = "created_at";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        COLUMN_OPERATION_IDENTIFIER + " TEXT NOT NULL, " +
                        COLUMN_CHECKPOINT_NUMBER + " INTEGER NOT NULL DEFAULT 1, " +
                        COLUMN_BYTES_PROCESSED + " INTEGER NOT NULL DEFAULT 0, " +
                        COLUMN_TEMPORARY_OUTPUT_REFERENCE + " TEXT, " +
                        COLUMN_CHECKPOINT_STATE + " TEXT NOT NULL DEFAULT 'IN_PROGRESS', " +
                        COLUMN_CREATED_AT + " INTEGER NOT NULL);";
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

    public static final class StorageDeviceHistoryTable {
        public static final String TABLE_NAME = "storage_device_history";
        public static final String COLUMN_ID = "id";
        public static final String COLUMN_VOLUME_ID = "volume_id";
        public static final String COLUMN_VOLUME_NAME = "volume_name";
        public static final String COLUMN_DEVICE_TYPE = "device_type";
        public static final String COLUMN_TOTAL_BYTES = "total_bytes";
        public static final String COLUMN_USED_BYTES = "used_bytes";
        public static final String COLUMN_AVAILABLE_BYTES = "available_bytes";
        public static final String COLUMN_TIMESTAMP = "timestamp";
        public static final String COLUMN_IS_CONNECTED = "is_connected";

        public static final String CREATE_TABLE_SQL =
                "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                        COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        COLUMN_VOLUME_ID + " TEXT NOT NULL, " +
                        COLUMN_VOLUME_NAME + " TEXT NOT NULL, " +
                        COLUMN_DEVICE_TYPE + " TEXT NOT NULL, " +
                        COLUMN_TOTAL_BYTES + " INTEGER NOT NULL DEFAULT 0, " +
                        COLUMN_USED_BYTES + " INTEGER NOT NULL DEFAULT 0, " +
                        COLUMN_AVAILABLE_BYTES + " INTEGER NOT NULL DEFAULT 0, " +
                        COLUMN_TIMESTAMP + " INTEGER NOT NULL, " +
                        COLUMN_IS_CONNECTED + " INTEGER NOT NULL DEFAULT 1);";
    }
}
