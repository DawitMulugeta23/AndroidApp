package com.fileguard.app.viewmodels;

import android.app.Application;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.fileguard.app.database.DatabaseContract;
import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.database.dao.FileOperationHistoryDao;
import com.fileguard.app.database.entities.FileOperationEntity;
import com.fileguard.app.models.DashboardData;
import com.fileguard.app.security.KeyStoreManager;
import com.fileguard.app.security.fileencryption.FileEncryptionRepositoryImpl;
import com.fileguard.app.storage.StorageStatsHelper;
import com.fileguard.app.utils.AppLogger;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * ViewModel managing dashboard presentation state and background retrieval
 * of real hardware storage metrics and SQLite repository counts.
 */
public class DashboardViewModel extends AndroidViewModel {

    private static final String TAG = "DashboardViewModel";

    private final MutableLiveData<DashboardData> dashboardData = new MutableLiveData<>();
    private final MutableLiveData<Boolean> isLoading = new MutableLiveData<>(true);
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    public DashboardViewModel(@NonNull Application application) {
        super(application);
    }

    public LiveData<DashboardData> getDashboardData() {
        return dashboardData;
    }

    public LiveData<Boolean> getIsLoading() {
        return isLoading;
    }

    public void loadDashboardData() {
        isLoading.postValue(true);
        executor.execute(() -> {
            try {
                // 1. Fetch real hardware storage metrics (matching Android System Settings)
                StorageStatsHelper.StorageInfo storageInfo = StorageStatsHelper.getDeviceStorageInfo(getApplication());

                // 2. Fetch real repository counts from SQLite (never fabricated)
                DatabaseHelper dbHelper = DatabaseHelper.getInstance(getApplication());
                SQLiteDatabase db = dbHelper.getReadableDatabase();

                int indexedFiles = queryCount(db, "SELECT COUNT(*) FROM " + DatabaseContract.ScannedFilesTable.TABLE_NAME);
                int exactDuplicates = queryCount(db, "SELECT COUNT(*) FROM " + DatabaseContract.DuplicateGroupsTable.TABLE_NAME
                        + " WHERE " + DatabaseContract.DuplicateGroupsTable.COLUMN_GROUP_TYPE + " = 'EXACT'");
                int similarFiles = queryCount(db, "SELECT COUNT(*) FROM " + DatabaseContract.DuplicateGroupsTable.TABLE_NAME
                        + " WHERE " + DatabaseContract.DuplicateGroupsTable.COLUMN_GROUP_TYPE + " = 'SIMILAR'");

                FileEncryptionRepositoryImpl encryptionRepo = new FileEncryptionRepositoryImpl(dbHelper);
                int encryptedFiles = encryptionRepo.getEncryptedFilesCount();
                int documentCount = queryCount(db, "SELECT COUNT(*) FROM " + DatabaseContract.ScannedFilesTable.TABLE_NAME
                        + " WHERE LOWER(" + DatabaseContract.ScannedFilesTable.COLUMN_MIME_TYPE + ") LIKE 'application/pdf'"
                        + " OR LOWER(" + DatabaseContract.ScannedFilesTable.COLUMN_MIME_TYPE + ") LIKE 'application/msword'"
                        + " OR LOWER(" + DatabaseContract.ScannedFilesTable.COLUMN_MIME_TYPE + ") LIKE 'application/vnd.%'");
                int imageCount = queryCount(db, "SELECT COUNT(*) FROM " + DatabaseContract.ScannedFilesTable.TABLE_NAME
                        + " WHERE LOWER(" + DatabaseContract.ScannedFilesTable.COLUMN_MIME_TYPE + ") LIKE 'image/%'");
                int audioCount = queryCount(db, "SELECT COUNT(*) FROM " + DatabaseContract.ScannedFilesTable.TABLE_NAME
                        + " WHERE LOWER(" + DatabaseContract.ScannedFilesTable.COLUMN_MIME_TYPE + ") LIKE 'audio/%'");
                int otherCount = Math.max(0, indexedFiles - documentCount - imageCount - audioCount);

                // 3. Fetch database recent activities
                FileOperationHistoryDao historyDao = new FileOperationHistoryDao(dbHelper);
                List<FileOperationEntity> operations = historyDao.getAll();

                // 4. Verify KeyStore security status
                boolean keyStoreActive = false;
                try {
                    KeyStoreManager keyStoreManager = new KeyStoreManager();
                    keyStoreActive = keyStoreManager.getOrCreateMasterKey() != null;
                } catch (Exception e) {
                    AppLogger.w(TAG, "Keystore check unavailable: " + e.getMessage());
                }

                DashboardData data = new DashboardData(
                        storageInfo,
                        indexedFiles,
                        exactDuplicates,
                        similarFiles,
                        encryptedFiles,
                        operations,
                        keyStoreActive,
                        documentCount,
                        imageCount,
                        audioCount,
                        otherCount
                );

                dashboardData.postValue(data);
            } catch (Exception e) {
                AppLogger.e(TAG, "Error loading dashboard metrics", e);
            } finally {
                isLoading.postValue(false);
            }
        });
    }

    private int queryCount(SQLiteDatabase db, String sql) {
        try (Cursor cursor = db.rawQuery(sql, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                return cursor.getInt(0);
            }
        } catch (Exception e) {
            AppLogger.w(TAG, "Count query skipped: " + e.getMessage());
        }
        return 0;
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        executor.shutdown();
    }
}
