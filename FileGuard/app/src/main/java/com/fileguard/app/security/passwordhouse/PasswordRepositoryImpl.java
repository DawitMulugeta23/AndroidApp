package com.fileguard.app.security.passwordhouse;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.fileguard.app.database.DatabaseContract;
import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.models.PasswordEntry;
import com.fileguard.app.utils.AppLogger;

import java.util.ArrayList;
import java.util.List;

/**
 * SQLite database implementation of PasswordRepository.
 */
public class PasswordRepositoryImpl implements PasswordRepository {

    private static final String TAG = "PasswordRepositoryImpl";
    private final DatabaseHelper dbHelper;

    public PasswordRepositoryImpl(DatabaseHelper dbHelper) {
        this.dbHelper = dbHelper;
    }

    @Override
    public void saveVaultConfig(PasswordVaultConfig config) {
        if (config == null) return;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues values = new ContentValues();
        // Always target the explicit config id (defaulting to row 1) so CONFLICT_REPLACE
        // atomically updates the active row without appending duplicates or deleting other rows.
        values.put(DatabaseContract.PasswordVaultConfigTable.COLUMN_ID, config.getId() > 0 ? config.getId() : 1L);
        values.put(DatabaseContract.PasswordVaultConfigTable.COLUMN_VAULT_VERSION, config.getVaultVersion());
        values.put(DatabaseContract.PasswordVaultConfigTable.COLUMN_KDF_ALGORITHM, config.getKdfAlgorithm());
        values.put(DatabaseContract.PasswordVaultConfigTable.COLUMN_KDF_ITERATIONS, config.getKdfIterations());
        values.put(DatabaseContract.PasswordVaultConfigTable.COLUMN_SALT, config.getSalt());
        values.put(DatabaseContract.PasswordVaultConfigTable.COLUMN_VERIFICATION_BLOB, config.getVerificationBlob());
        values.put(DatabaseContract.PasswordVaultConfigTable.COLUMN_VERIFICATION_IV, config.getVerificationIv());
        values.put(DatabaseContract.PasswordVaultConfigTable.COLUMN_RECOVERY_KEY_HASH, config.getRecoveryKeyHash());
        values.put(DatabaseContract.PasswordVaultConfigTable.COLUMN_RECOVERY_KEY_SALT, config.getRecoveryKeySalt());
        values.put(DatabaseContract.PasswordVaultConfigTable.COLUMN_WRAPPED_DEK_PASSWORD, config.getWrappedDekPassword());
        values.put(DatabaseContract.PasswordVaultConfigTable.COLUMN_WRAPPED_DEK_PASSWORD_IV, config.getWrappedDekPasswordIv());
        values.put(DatabaseContract.PasswordVaultConfigTable.COLUMN_WRAPPED_DEK_RECOVERY, config.getWrappedDekRecovery());
        values.put(DatabaseContract.PasswordVaultConfigTable.COLUMN_WRAPPED_DEK_RECOVERY_IV, config.getWrappedDekRecoveryIv());
        values.put(DatabaseContract.PasswordVaultConfigTable.COLUMN_RECOVERY_CONFIRMED, config.isRecoveryConfirmed() ? 1 : 0);
        values.put(DatabaseContract.PasswordVaultConfigTable.COLUMN_AUTO_LOCK_SECONDS, config.getAutoLockSeconds());
        values.put(DatabaseContract.PasswordVaultConfigTable.COLUMN_BIOMETRIC_ENABLED, config.isBiometricEnabled() ? 1 : 0);
        values.put(DatabaseContract.PasswordVaultConfigTable.COLUMN_CREATED_AT, config.getCreatedAt());
        values.put(DatabaseContract.PasswordVaultConfigTable.COLUMN_UPDATED_AT, config.getUpdatedAt());

        db.insertWithOnConflict(DatabaseContract.PasswordVaultConfigTable.TABLE_NAME, null, values, SQLiteDatabase.CONFLICT_REPLACE);
    }

    @Override
    public PasswordVaultConfig getVaultConfig() {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        // Always read the earliest row (row 1) deterministically; never delete extra rows.
        try (Cursor cursor = db.query(DatabaseContract.PasswordVaultConfigTable.TABLE_NAME, null, null, null, null, null,
                DatabaseContract.PasswordVaultConfigTable.COLUMN_ID + " ASC", "1")) {
            if (cursor != null && cursor.moveToFirst()) {
                long id = cursor.getLong(cursor.getColumnIndexOrThrow(DatabaseContract.PasswordVaultConfigTable.COLUMN_ID));
                int ver = cursor.getInt(cursor.getColumnIndexOrThrow(DatabaseContract.PasswordVaultConfigTable.COLUMN_VAULT_VERSION));
                String alg = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseContract.PasswordVaultConfigTable.COLUMN_KDF_ALGORITHM));
                int iter = cursor.getInt(cursor.getColumnIndexOrThrow(DatabaseContract.PasswordVaultConfigTable.COLUMN_KDF_ITERATIONS));
                byte[] salt = cursor.getBlob(cursor.getColumnIndexOrThrow(DatabaseContract.PasswordVaultConfigTable.COLUMN_SALT));
                byte[] blob = cursor.getBlob(cursor.getColumnIndexOrThrow(DatabaseContract.PasswordVaultConfigTable.COLUMN_VERIFICATION_BLOB));
                byte[] iv = cursor.getBlob(cursor.getColumnIndexOrThrow(DatabaseContract.PasswordVaultConfigTable.COLUMN_VERIFICATION_IV));
                byte[] recHash = cursor.getBlob(cursor.getColumnIndexOrThrow(DatabaseContract.PasswordVaultConfigTable.COLUMN_RECOVERY_KEY_HASH));
                byte[] recSalt = cursor.getBlob(cursor.getColumnIndexOrThrow(DatabaseContract.PasswordVaultConfigTable.COLUMN_RECOVERY_KEY_SALT));
                byte[] wrappedPw = getOptionalBlob(cursor, DatabaseContract.PasswordVaultConfigTable.COLUMN_WRAPPED_DEK_PASSWORD);
                byte[] wrappedPwIv = getOptionalBlob(cursor, DatabaseContract.PasswordVaultConfigTable.COLUMN_WRAPPED_DEK_PASSWORD_IV);
                byte[] wrappedRec = getOptionalBlob(cursor, DatabaseContract.PasswordVaultConfigTable.COLUMN_WRAPPED_DEK_RECOVERY);
                byte[] wrappedRecIv = getOptionalBlob(cursor, DatabaseContract.PasswordVaultConfigTable.COLUMN_WRAPPED_DEK_RECOVERY_IV);
                int recConfIdx = cursor.getColumnIndex(DatabaseContract.PasswordVaultConfigTable.COLUMN_RECOVERY_CONFIRMED);
                boolean recConfirmed = recConfIdx != -1 && cursor.getInt(recConfIdx) == 1;
                int lockSec = cursor.getInt(cursor.getColumnIndexOrThrow(DatabaseContract.PasswordVaultConfigTable.COLUMN_AUTO_LOCK_SECONDS));
                boolean bio = cursor.getInt(cursor.getColumnIndexOrThrow(DatabaseContract.PasswordVaultConfigTable.COLUMN_BIOMETRIC_ENABLED)) == 1;
                long created = cursor.getLong(cursor.getColumnIndexOrThrow(DatabaseContract.PasswordVaultConfigTable.COLUMN_CREATED_AT));
                long updated = cursor.getLong(cursor.getColumnIndexOrThrow(DatabaseContract.PasswordVaultConfigTable.COLUMN_UPDATED_AT));

                return new PasswordVaultConfig(id, ver, alg, iter, salt, blob, iv, recHash, recSalt,
                        wrappedPw, wrappedPwIv, wrappedRec, wrappedRecIv, recConfirmed, lockSec, bio, created, updated);
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Error fetching vault config", e);
        }
        return null;
    }

    private byte[] getOptionalBlob(Cursor cursor, String columnName) {
        int idx = cursor.getColumnIndex(columnName);
        if (idx == -1 || cursor.isNull(idx)) {
            return null;
        }
        return cursor.getBlob(idx);
    }

    @Override
    public void updateVaultConfig(PasswordVaultConfig config) {
        saveVaultConfig(config);
    }

    @Override
    public long insertEntry(PasswordEntry entry) {
        if (entry == null) return -1;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(DatabaseContract.PasswordEntriesTable.COLUMN_TITLE, entry.getTitle());
        values.put(DatabaseContract.PasswordEntriesTable.COLUMN_USERNAME, entry.getUsername());
        values.put(DatabaseContract.PasswordEntriesTable.COLUMN_ENCRYPTED_PASSWORD_BLOB, entry.getEncryptedPasswordBlob());
        values.put(DatabaseContract.PasswordEntriesTable.COLUMN_SALT, entry.getSalt() != null ? entry.getSalt() : new byte[0]);
        values.put(DatabaseContract.PasswordEntriesTable.COLUMN_IV, entry.getIv());
        values.put(DatabaseContract.PasswordEntriesTable.COLUMN_CATEGORY, entry.getCategory());
        values.put(DatabaseContract.PasswordEntriesTable.COLUMN_CREATED_AT, entry.getCreatedAt());
        values.put(DatabaseContract.PasswordEntriesTable.COLUMN_UPDATED_AT, entry.getUpdatedAt());

        return db.insertOrThrow(DatabaseContract.PasswordEntriesTable.TABLE_NAME, null, values);
    }

    @Override
    public boolean updateEntry(PasswordEntry entry) {
        if (entry == null || entry.getId() <= 0) return false;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(DatabaseContract.PasswordEntriesTable.COLUMN_TITLE, entry.getTitle());
        values.put(DatabaseContract.PasswordEntriesTable.COLUMN_USERNAME, entry.getUsername());
        values.put(DatabaseContract.PasswordEntriesTable.COLUMN_ENCRYPTED_PASSWORD_BLOB, entry.getEncryptedPasswordBlob());
        values.put(DatabaseContract.PasswordEntriesTable.COLUMN_SALT, entry.getSalt() != null ? entry.getSalt() : new byte[0]);
        values.put(DatabaseContract.PasswordEntriesTable.COLUMN_IV, entry.getIv());
        values.put(DatabaseContract.PasswordEntriesTable.COLUMN_CATEGORY, entry.getCategory());
        values.put(DatabaseContract.PasswordEntriesTable.COLUMN_UPDATED_AT, System.currentTimeMillis());

        return db.update(DatabaseContract.PasswordEntriesTable.TABLE_NAME, values,
                DatabaseContract.PasswordEntriesTable.COLUMN_ID + " = ?",
                new String[]{String.valueOf(entry.getId())}) > 0;
    }

    @Override
    public boolean deleteEntry(long entryId) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        return db.delete(DatabaseContract.PasswordEntriesTable.TABLE_NAME,
                DatabaseContract.PasswordEntriesTable.COLUMN_ID + " = ?",
                new String[]{String.valueOf(entryId)}) > 0;
    }

    @Override
    public List<PasswordEntry> getAllEntries() {
        List<PasswordEntry> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();

        try (Cursor cursor = db.query(DatabaseContract.PasswordEntriesTable.TABLE_NAME, null, null, null, null, null,
                DatabaseContract.PasswordEntriesTable.COLUMN_TITLE + " ASC")) {

            if (cursor != null && cursor.moveToFirst()) {
                int idCol = cursor.getColumnIndexOrThrow(DatabaseContract.PasswordEntriesTable.COLUMN_ID);
                int titleCol = cursor.getColumnIndexOrThrow(DatabaseContract.PasswordEntriesTable.COLUMN_TITLE);
                int userCol = cursor.getColumnIndexOrThrow(DatabaseContract.PasswordEntriesTable.COLUMN_USERNAME);
                int blobCol = cursor.getColumnIndexOrThrow(DatabaseContract.PasswordEntriesTable.COLUMN_ENCRYPTED_PASSWORD_BLOB);
                int saltCol = cursor.getColumnIndexOrThrow(DatabaseContract.PasswordEntriesTable.COLUMN_SALT);
                int ivCol = cursor.getColumnIndexOrThrow(DatabaseContract.PasswordEntriesTable.COLUMN_IV);
                int catCol = cursor.getColumnIndexOrThrow(DatabaseContract.PasswordEntriesTable.COLUMN_CATEGORY);
                int createCol = cursor.getColumnIndexOrThrow(DatabaseContract.PasswordEntriesTable.COLUMN_CREATED_AT);
                int updateCol = cursor.getColumnIndexOrThrow(DatabaseContract.PasswordEntriesTable.COLUMN_UPDATED_AT);

                do {
                    list.add(new PasswordEntry(
                            cursor.getLong(idCol),
                            cursor.getString(titleCol),
                            cursor.getString(userCol),
                            cursor.getBlob(blobCol),
                            cursor.getBlob(saltCol),
                            cursor.getBlob(ivCol),
                            cursor.getString(catCol),
                            cursor.getLong(createCol),
                            cursor.getLong(updateCol)
                    ));
                } while (cursor.moveToNext());
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Error fetching all password entries", e);
        }
        return list;
    }

    @Override
    public PasswordEntry getEntryById(long entryId) {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor cursor = db.query(DatabaseContract.PasswordEntriesTable.TABLE_NAME, null,
                DatabaseContract.PasswordEntriesTable.COLUMN_ID + " = ?",
                new String[]{String.valueOf(entryId)}, null, null, null)) {

            if (cursor != null && cursor.moveToFirst()) {
                return new PasswordEntry(
                        cursor.getLong(cursor.getColumnIndexOrThrow(DatabaseContract.PasswordEntriesTable.COLUMN_ID)),
                        cursor.getString(cursor.getColumnIndexOrThrow(DatabaseContract.PasswordEntriesTable.COLUMN_TITLE)),
                        cursor.getString(cursor.getColumnIndexOrThrow(DatabaseContract.PasswordEntriesTable.COLUMN_USERNAME)),
                        cursor.getBlob(cursor.getColumnIndexOrThrow(DatabaseContract.PasswordEntriesTable.COLUMN_ENCRYPTED_PASSWORD_BLOB)),
                        cursor.getBlob(cursor.getColumnIndexOrThrow(DatabaseContract.PasswordEntriesTable.COLUMN_SALT)),
                        cursor.getBlob(cursor.getColumnIndexOrThrow(DatabaseContract.PasswordEntriesTable.COLUMN_IV)),
                        cursor.getString(cursor.getColumnIndexOrThrow(DatabaseContract.PasswordEntriesTable.COLUMN_CATEGORY)),
                        cursor.getLong(cursor.getColumnIndexOrThrow(DatabaseContract.PasswordEntriesTable.COLUMN_CREATED_AT)),
                        cursor.getLong(cursor.getColumnIndexOrThrow(DatabaseContract.PasswordEntriesTable.COLUMN_UPDATED_AT))
                );
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Error fetching password entry by id", e);
        }
        return null;
    }

    @Override
    public void clearVault() {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.delete(DatabaseContract.PasswordEntriesTable.TABLE_NAME, null, null);
        db.delete(DatabaseContract.PasswordVaultConfigTable.TABLE_NAME, null, null);
    }
}
