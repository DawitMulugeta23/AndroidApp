package com.fileguard.app.viewmodels;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.database.dao.FileOperationHistoryDao;
import com.fileguard.app.database.entities.FileOperationEntity;
import com.fileguard.app.models.DashboardData;
import com.fileguard.app.security.KeyStoreManager;
import com.fileguard.app.storage.StorageStatsHelper;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * ViewModel managing dashboard presentation state and background data retrieval.
 */
public class DashboardViewModel extends AndroidViewModel {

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
                // 1. Fetch real hardware storage metrics
                StorageStatsHelper.StorageInfo storageInfo = StorageStatsHelper.getDeviceStorageInfo();

                // 2. Fetch database recent activities
                DatabaseHelper dbHelper = DatabaseHelper.getInstance(getApplication());
                FileOperationHistoryDao historyDao = new FileOperationHistoryDao(dbHelper);
                List<FileOperationEntity> operations = historyDao.getAll();

                // 3. Verify KeyStore security status
                KeyStoreManager keyStoreManager = new KeyStoreManager();
                boolean keyStoreActive = keyStoreManager.getOrCreateMasterKey() != null;

                // 4. Construct live dashboard model
                DashboardData data = new DashboardData(
                        storageInfo,
                        0, // Indexed count (empty until scan)
                        0, // Exact duplicates
                        0, // Similar files
                        0, // Encrypted count
                        operations,
                        keyStoreActive
                );

                dashboardData.postValue(data);
            } catch (Exception e) {
                // Error handling safely
            } finally {
                isLoading.postValue(false);
            }
        });
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        executor.shutdown();
    }
}
