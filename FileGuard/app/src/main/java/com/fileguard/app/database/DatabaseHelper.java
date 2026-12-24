package com.fileguard.app.database;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import com.fileguard.app.utils.AppLogger;

/**
 * Centralized SQLiteOpenHelper singleton managing life-cycle, connection,
 * schema initialization, and migration strategy for fileguard.db.
 */
public class DatabaseHelper extends SQLiteOpenHelper {

    private static final String TAG = "DatabaseHelper";
    private static DatabaseHelper instance;

    private final DatabaseMigrationHandler migrationHandler;
    private boolean schemaVerified = false;

    private DatabaseHelper(Context context) {
        super(context.getApplicationContext(), DatabaseContract.DATABASE_NAME, null, DatabaseContract.DATABASE_VERSION);
        this.migrationHandler = new DatabaseMigrationHandler();
    }

    public static synchronized DatabaseHelper getInstance(Context context) {
        if (instance == null) {
            instance = new DatabaseHelper(context);
        }
        return instance;
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        AppLogger.i(TAG, "Creating FileGuard database tables...");
        db.beginTransaction();
        try {
            db.execSQL(DatabaseContract.ScannedFilesTable.CREATE_TABLE_SQL);
            db.execSQL(DatabaseContract.DuplicateGroupsTable.CREATE_TABLE_SQL);
            db.execSQL(DatabaseContract.DuplicateGroupItemsTable.CREATE_TABLE_SQL);
            db.execSQL(DatabaseContract.EncryptedFilesTable.CREATE_TABLE_SQL);
            db.execSQL(DatabaseContract.VaultItemsTable.CREATE_TABLE_SQL);
            db.execSQL(DatabaseContract.PasswordEntriesTable.CREATE_TABLE_SQL);
            db.execSQL(DatabaseContract.PasswordVaultConfigTable.CREATE_TABLE_SQL);
            db.execSQL(DatabaseContract.PasswordCategoriesTable.CREATE_TABLE_SQL);
            db.execSQL(DatabaseContract.FavoriteFilesTable.CREATE_TABLE_SQL);
            db.execSQL(DatabaseContract.RecycleBinTable.CREATE_TABLE_SQL);
            db.execSQL(DatabaseContract.IntegrityRecordsTable.CREATE_TABLE_SQL);
            db.execSQL(DatabaseContract.ScanHistoryTable.CREATE_TABLE_SQL);
            db.execSQL(DatabaseContract.FileOperationHistoryTable.CREATE_TABLE_SQL);
            db.execSQL(DatabaseContract.BackupRecordsTable.CREATE_TABLE_SQL);
            db.execSQL(DatabaseContract.AppSettingsTable.CREATE_TABLE_SQL);
            db.execSQL(DatabaseContract.RecentFilesTable.CREATE_TABLE_SQL);
            db.execSQL(DatabaseContract.FileEncryptionHistoryTable.CREATE_TABLE_SQL);
            db.execSQL(DatabaseContract.PrivateVaultFilesTable.CREATE_TABLE_SQL);
            db.execSQL(DatabaseContract.PrivateVaultFoldersTable.CREATE_TABLE_SQL);
            db.execSQL(DatabaseContract.PrivateVaultOperationsTable.CREATE_TABLE_SQL);
            db.execSQL(DatabaseContract.FileIntegrityBaselinesTable.CREATE_TABLE_SQL);
            db.execSQL(DatabaseContract.FileIntegrityChecksTable.CREATE_TABLE_SQL);
            db.execSQL(DatabaseContract.ChecksumManifestsTable.CREATE_TABLE_SQL);
            db.execSQL(DatabaseContract.ChecksumManifestItemsTable.CREATE_TABLE_SQL);
            db.execSQL(DatabaseContract.FileChangeEventsTable.CREATE_TABLE_SQL);
            db.execSQL(DatabaseContract.FileSignatureResultsTable.CREATE_TABLE_SQL);
            db.execSQL(DatabaseContract.ImageMetadataScansTable.CREATE_TABLE_SQL);
            db.execSQL(DatabaseContract.ImageCleaningOperationsTable.CREATE_TABLE_SQL);
            db.execSQL(DatabaseContract.FileShareOperationsTable.CREATE_TABLE_SQL);
            db.execSQL(DatabaseContract.TemporaryShareFilesTable.CREATE_TABLE_SQL);
            db.execSQL(DatabaseContract.StorageVolumeSnapshotsTable.CREATE_TABLE_SQL);
            db.execSQL(DatabaseContract.StorageCategoryStatisticsTable.CREATE_TABLE_SQL);
            db.execSQL(DatabaseContract.StorageAnalysisHistoryTable.CREATE_TABLE_SQL);
            db.execSQL(DatabaseContract.StorageCleanupRecommendationsTable.CREATE_TABLE_SQL);
            db.execSQL(DatabaseContract.DeviceRamSnapshotsTable.CREATE_TABLE_SQL);
            db.execSQL(DatabaseContract.BackupPlansTable.CREATE_TABLE_SQL);
            db.execSQL(DatabaseContract.BackupFileRecordsTable.CREATE_TABLE_SQL);
            db.execSQL(DatabaseContract.RecycleBinItemsTable.CREATE_TABLE_SQL);
            db.execSQL(DatabaseContract.FileVersionsTable.CREATE_TABLE_SQL);
            db.execSQL(DatabaseContract.OperationCheckpointsTable.CREATE_TABLE_SQL);
            db.execSQL(DatabaseContract.StorageDeviceHistoryTable.CREATE_TABLE_SQL);
            db.setTransactionSuccessful();
            schemaVerified = true;
            AppLogger.i(TAG, "All 14 FileGuard database tables created successfully.");
        } catch (Exception e) {
            AppLogger.e(TAG, "Error creating database tables", e);
        } finally {
            db.endTransaction();
        }
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        AppLogger.i(TAG, "Upgrading database version from " + oldVersion + " to " + newVersion);
        migrationHandler.handleMigration(db, oldVersion, newVersion);
        schemaVerified = true;
    }

    @Override
    public void onConfigure(SQLiteDatabase db) {
        super.onConfigure(db);
        db.setForeignKeyConstraintsEnabled(true);
    }

    @Override
    public void onOpen(SQLiteDatabase db) {
        super.onOpen(db);
        if (!db.isReadOnly() && !schemaVerified) {
            migrationHandler.ensureSchemaComplete(db);
            schemaVerified = true;
        }
    }
}
