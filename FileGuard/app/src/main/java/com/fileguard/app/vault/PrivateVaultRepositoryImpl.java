package com.fileguard.app.vault;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.fileguard.app.database.DatabaseContract;
import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.utils.AppLogger;

import java.util.ArrayList;
import java.util.List;

/**
 * SQLite database implementation of PrivateVaultRepository.
 */
public class PrivateVaultRepositoryImpl implements PrivateVaultRepository {

    private static final String TAG = "PrivateVaultRepositoryImpl";
    private final DatabaseHelper dbHelper;

    public PrivateVaultRepositoryImpl(DatabaseHelper dbHelper) {
        this.dbHelper = dbHelper;
    }

    @Override
    public long insertFile(VaultFile file) {
        if (file == null) return -1;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(DatabaseContract.PrivateVaultFilesTable.COLUMN_ORIGINAL_DISPLAY_NAME, file.getOriginalDisplayName());
        values.put(DatabaseContract.PrivateVaultFilesTable.COLUMN_ENCRYPTED_STORAGE_IDENTIFIER, file.getEncryptedStorageIdentifier());
        values.put(DatabaseContract.PrivateVaultFilesTable.COLUMN_MIME_TYPE, file.getMimeType());
        values.put(DatabaseContract.PrivateVaultFilesTable.COLUMN_ORIGINAL_SIZE_BYTES, file.getOriginalSizeBytes());
        values.put(DatabaseContract.PrivateVaultFilesTable.COLUMN_ENCRYPTED_SIZE_BYTES, file.getEncryptedSizeBytes());
        values.put(DatabaseContract.PrivateVaultFilesTable.COLUMN_ENCRYPTION_NONCE, file.getEncryptionNonce());
        values.put(DatabaseContract.PrivateVaultFilesTable.COLUMN_ENCRYPTION_VERSION, file.getEncryptionVersion());
        values.put(DatabaseContract.PrivateVaultFilesTable.COLUMN_CATEGORY_ID, file.getCategoryId());
        values.put(DatabaseContract.PrivateVaultFilesTable.COLUMN_VAULT_FOLDER_ID, file.getVaultFolderId());
        values.put(DatabaseContract.PrivateVaultFilesTable.COLUMN_IMPORTED_AT, file.getImportedAt());
        values.put(DatabaseContract.PrivateVaultFilesTable.COLUMN_MODIFIED_AT, file.getModifiedAt());

        return db.insert(DatabaseContract.PrivateVaultFilesTable.TABLE_NAME, null, values);
    }

    @Override
    public boolean updateFile(VaultFile file) {
        if (file == null || file.getId() <= 0) return false;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(DatabaseContract.PrivateVaultFilesTable.COLUMN_ORIGINAL_DISPLAY_NAME, file.getOriginalDisplayName());
        values.put(DatabaseContract.PrivateVaultFilesTable.COLUMN_CATEGORY_ID, file.getCategoryId());
        values.put(DatabaseContract.PrivateVaultFilesTable.COLUMN_VAULT_FOLDER_ID, file.getVaultFolderId());
        values.put(DatabaseContract.PrivateVaultFilesTable.COLUMN_MODIFIED_AT, System.currentTimeMillis());

        return db.update(DatabaseContract.PrivateVaultFilesTable.TABLE_NAME, values,
                DatabaseContract.PrivateVaultFilesTable.COLUMN_ID + " = ?",
                new String[]{String.valueOf(file.getId())}) > 0;
    }

    @Override
    public boolean deleteFile(long fileId) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        return db.delete(DatabaseContract.PrivateVaultFilesTable.TABLE_NAME,
                DatabaseContract.PrivateVaultFilesTable.COLUMN_ID + " = ?",
                new String[]{String.valueOf(fileId)}) > 0;
    }

    @Override
    public VaultFile getFileById(long fileId) {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor cursor = db.query(DatabaseContract.PrivateVaultFilesTable.TABLE_NAME, null,
                DatabaseContract.PrivateVaultFilesTable.COLUMN_ID + " = ?",
                new String[]{String.valueOf(fileId)}, null, null, null)) {

            if (cursor != null && cursor.moveToFirst()) {
                return parseVaultFile(cursor);
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Error reading vault file by id", e);
        }
        return null;
    }

    @Override
    public List<VaultFile> getFilesByFolder(long folderId) {
        List<VaultFile> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor cursor = db.query(DatabaseContract.PrivateVaultFilesTable.TABLE_NAME, null,
                DatabaseContract.PrivateVaultFilesTable.COLUMN_VAULT_FOLDER_ID + " = ?",
                new String[]{String.valueOf(folderId)}, null, null,
                DatabaseContract.PrivateVaultFilesTable.COLUMN_ORIGINAL_DISPLAY_NAME + " ASC")) {

            if (cursor != null && cursor.moveToFirst()) {
                do {
                    list.add(parseVaultFile(cursor));
                } while (cursor.moveToNext());
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Error fetching files by folder id", e);
        }
        return list;
    }

    @Override
    public List<VaultFile> getAllFiles() {
        List<VaultFile> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor cursor = db.query(DatabaseContract.PrivateVaultFilesTable.TABLE_NAME, null, null, null, null, null,
                DatabaseContract.PrivateVaultFilesTable.COLUMN_ORIGINAL_DISPLAY_NAME + " ASC")) {

            if (cursor != null && cursor.moveToFirst()) {
                do {
                    list.add(parseVaultFile(cursor));
                } while (cursor.moveToNext());
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Error fetching all vault files", e);
        }
        return list;
    }

    @Override
    public long getTotalEncryptedBytes() {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor cursor = db.rawQuery("SELECT SUM(" + DatabaseContract.PrivateVaultFilesTable.COLUMN_ENCRYPTED_SIZE_BYTES + ") FROM " +
                DatabaseContract.PrivateVaultFilesTable.TABLE_NAME, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                return cursor.getLong(0);
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Error calculating total encrypted bytes", e);
        }
        return 0;
    }

    @Override
    public int getTotalFilesCount() {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor cursor = db.rawQuery("SELECT COUNT(*) FROM " + DatabaseContract.PrivateVaultFilesTable.TABLE_NAME, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                return cursor.getInt(0);
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Error counting vault files", e);
        }
        return 0;
    }

    @Override
    public long createFolder(String name, long parentFolderId) {
        if (name == null || name.trim().isEmpty()) return -1;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(DatabaseContract.PrivateVaultFoldersTable.COLUMN_FOLDER_NAME, name.trim());
        values.put(DatabaseContract.PrivateVaultFoldersTable.COLUMN_PARENT_FOLDER_ID, parentFolderId);
        values.put(DatabaseContract.PrivateVaultFoldersTable.COLUMN_CREATED_AT, System.currentTimeMillis());

        return db.insert(DatabaseContract.PrivateVaultFoldersTable.TABLE_NAME, null, values);
    }

    @Override
    public List<VaultFolder> getFoldersByParent(long parentFolderId) {
        List<VaultFolder> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor cursor = db.query(DatabaseContract.PrivateVaultFoldersTable.TABLE_NAME, null,
                DatabaseContract.PrivateVaultFoldersTable.COLUMN_PARENT_FOLDER_ID + " = ?",
                new String[]{String.valueOf(parentFolderId)}, null, null,
                DatabaseContract.PrivateVaultFoldersTable.COLUMN_FOLDER_NAME + " ASC")) {

            if (cursor != null && cursor.moveToFirst()) {
                int idCol = cursor.getColumnIndexOrThrow(DatabaseContract.PrivateVaultFoldersTable.COLUMN_ID);
                int nameCol = cursor.getColumnIndexOrThrow(DatabaseContract.PrivateVaultFoldersTable.COLUMN_FOLDER_NAME);
                int parentCol = cursor.getColumnIndexOrThrow(DatabaseContract.PrivateVaultFoldersTable.COLUMN_PARENT_FOLDER_ID);
                int dateCol = cursor.getColumnIndexOrThrow(DatabaseContract.PrivateVaultFoldersTable.COLUMN_CREATED_AT);

                do {
                    list.add(new VaultFolder(
                            cursor.getLong(idCol),
                            cursor.getString(nameCol),
                            cursor.getLong(parentCol),
                            cursor.getLong(dateCol)
                    ));
                } while (cursor.moveToNext());
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Error fetching vault folders", e);
        }
        return list;
    }

    @Override
    public boolean deleteFolder(long folderId) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        return db.delete(DatabaseContract.PrivateVaultFoldersTable.TABLE_NAME,
                DatabaseContract.PrivateVaultFoldersTable.COLUMN_ID + " = ?",
                new String[]{String.valueOf(folderId)}) > 0;
    }

    @Override
    public void logOperation(String operationType, long fileId, String status) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(DatabaseContract.PrivateVaultOperationsTable.COLUMN_OPERATION_TYPE, operationType);
        values.put(DatabaseContract.PrivateVaultOperationsTable.COLUMN_FILE_ID, fileId);
        values.put(DatabaseContract.PrivateVaultOperationsTable.COLUMN_OPERATION_STATUS, status);
        values.put(DatabaseContract.PrivateVaultOperationsTable.COLUMN_CREATED_AT, System.currentTimeMillis());
        values.put(DatabaseContract.PrivateVaultOperationsTable.COLUMN_COMPLETED_AT, System.currentTimeMillis());

        try {
            db.insert(DatabaseContract.PrivateVaultOperationsTable.TABLE_NAME, null, values);
        } catch (Exception e) {
            AppLogger.e(TAG, "Error logging vault operation", e);
        }
    }

    private VaultFile parseVaultFile(Cursor cursor) {
        int idCol = cursor.getColumnIndexOrThrow(DatabaseContract.PrivateVaultFilesTable.COLUMN_ID);
        int nameCol = cursor.getColumnIndexOrThrow(DatabaseContract.PrivateVaultFilesTable.COLUMN_ORIGINAL_DISPLAY_NAME);
        int encIdCol = cursor.getColumnIndexOrThrow(DatabaseContract.PrivateVaultFilesTable.COLUMN_ENCRYPTED_STORAGE_IDENTIFIER);
        int mimeCol = cursor.getColumnIndexOrThrow(DatabaseContract.PrivateVaultFilesTable.COLUMN_MIME_TYPE);
        int origSizeCol = cursor.getColumnIndexOrThrow(DatabaseContract.PrivateVaultFilesTable.COLUMN_ORIGINAL_SIZE_BYTES);
        int encSizeCol = cursor.getColumnIndexOrThrow(DatabaseContract.PrivateVaultFilesTable.COLUMN_ENCRYPTED_SIZE_BYTES);
        int nonceCol = cursor.getColumnIndexOrThrow(DatabaseContract.PrivateVaultFilesTable.COLUMN_ENCRYPTION_NONCE);
        int verCol = cursor.getColumnIndexOrThrow(DatabaseContract.PrivateVaultFilesTable.COLUMN_ENCRYPTION_VERSION);
        int catCol = cursor.getColumnIndexOrThrow(DatabaseContract.PrivateVaultFilesTable.COLUMN_CATEGORY_ID);
        int folderCol = cursor.getColumnIndexOrThrow(DatabaseContract.PrivateVaultFilesTable.COLUMN_VAULT_FOLDER_ID);
        int impCol = cursor.getColumnIndexOrThrow(DatabaseContract.PrivateVaultFilesTable.COLUMN_IMPORTED_AT);
        int modCol = cursor.getColumnIndexOrThrow(DatabaseContract.PrivateVaultFilesTable.COLUMN_MODIFIED_AT);

        return new VaultFile(
                cursor.getLong(idCol),
                cursor.getString(nameCol),
                cursor.getString(encIdCol),
                cursor.getString(mimeCol),
                cursor.getLong(origSizeCol),
                cursor.getLong(encSizeCol),
                cursor.getBlob(nonceCol),
                cursor.getInt(verCol),
                cursor.getString(catCol),
                cursor.getLong(folderCol),
                cursor.getLong(impCol),
                cursor.getLong(modCol)
        );
    }
}
