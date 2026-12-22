package com.fileguard.app.viewmodels;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.storage.StorageAlertManager;
import com.fileguard.app.storage.StorageDeviceDetector;
import com.fileguard.app.storage.StorageHistoryRepository;
import com.fileguard.app.storage.StorageMeasurementProvider;
import com.fileguard.app.utils.AppLogger;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * ViewModel managing Storage Analytics state, multi-volume measurements,
 * historical trend data, and configurable storage warning alerts.
 */
public class StorageAnalyticsViewModel extends AndroidViewModel {

    private static final String TAG = "StorageAnalyticsViewModel";

    private final MutableLiveData<List<StorageDeviceDetector.StorageDeviceRecord>> storageMeasurements = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<List<StorageHistoryRepository.HistoryRecord>> historicalRecords = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<Boolean> isRefreshing = new MutableLiveData<>(false);
    private final MutableLiveData<String> alertMessage = new MutableLiveData<>(null);

    private final StorageMeasurementProvider measurementProvider;
    private final StorageHistoryRepository historyRepository;
    private final StorageAlertManager alertManager;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    public StorageAnalyticsViewModel(@NonNull Application application) {
        super(application);
        DatabaseHelper dbHelper = DatabaseHelper.getInstance(application);
        this.measurementProvider = new StorageMeasurementProvider(application);
        this.historyRepository = new StorageHistoryRepository(dbHelper);
        this.alertManager = new StorageAlertManager(application);
    }

    public LiveData<List<StorageDeviceDetector.StorageDeviceRecord>> getStorageMeasurements() {
        return storageMeasurements;
    }

    public LiveData<List<StorageHistoryRepository.HistoryRecord>> getHistoricalRecords() {
        return historicalRecords;
    }

    public LiveData<Boolean> getIsRefreshing() {
        return isRefreshing;
    }

    public LiveData<String> getAlertMessage() {
        return alertMessage;
    }

    public void loadAnalytics(int historyDays) {
        if (Boolean.TRUE.equals(isRefreshing.getValue())) return;

        isRefreshing.setValue(true);

        executor.execute(() -> {
            try {
                List<StorageDeviceDetector.StorageDeviceRecord> measurements = measurementProvider.getStorageMeasurements();
                storageMeasurements.postValue(measurements);

                // Record daily measurements & evaluate alerts
                for (StorageDeviceDetector.StorageDeviceRecord record : measurements) {
                    if (record.isMounted() && record.getTotalBytes() > 0) {
                        historyRepository.recordDailyMeasurement(record);

                        if (alertManager.evaluateAlert(record.getVolumeId(), record.getUsedPercentage())) {
                            alertMessage.postValue("Warning: " + record.getVolumeName() + " has reached " + record.getUsedPercentage() + "% capacity usage!");
                        }
                    }
                }

                List<StorageHistoryRepository.HistoryRecord> history = historyRepository.getHistoryForPeriod(historyDays);
                historicalRecords.postValue(history);

            } catch (Exception e) {
                AppLogger.e(TAG, "Error loading storage analytics", e);
            } finally {
                isRefreshing.postValue(false);
            }
        });
    }

    public void setAlertThreshold(int threshold) {
        alertManager.setThresholdPercentage(threshold);
        loadAnalytics(30);
    }

    public int getAlertThreshold() {
        return alertManager.getThresholdPercentage();
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        executor.shutdown();
    }
}
