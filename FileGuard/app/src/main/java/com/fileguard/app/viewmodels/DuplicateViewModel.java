package com.fileguard.app.viewmodels;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.models.DuplicateGroup;
import com.fileguard.app.models.ScanConfiguration;
import com.fileguard.app.repositories.DuplicateRepositoryImpl;
import com.fileguard.app.services.DuplicateDetectionService;
import com.fileguard.app.utils.AppLogger;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * ViewModel managing duplicate and similarity scan execution, progress feedback,
 * background threading, and SQLite database persistence updates.
 */
public class DuplicateViewModel extends AndroidViewModel {

    private static final String TAG = "DuplicateViewModel";

    private final MutableLiveData<List<DuplicateGroup>> exactGroups = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<List<DuplicateGroup>> similarGroups = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<Boolean> isScanning = new MutableLiveData<>(false);
    private final MutableLiveData<String> scanStatus = new MutableLiveData<>("Ready to scan");
    private final MutableLiveData<Integer> progress = new MutableLiveData<>(0);
    private final MutableLiveData<Long> reclaimableBytes = new MutableLiveData<>(0L);

    private final DuplicateRepositoryImpl repository;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    public DuplicateViewModel(@NonNull Application application) {
        super(application);
        DatabaseHelper dbHelper = DatabaseHelper.getInstance(application);
        this.repository = new DuplicateRepositoryImpl(dbHelper);
    }

    public LiveData<List<DuplicateGroup>> getExactGroups() {
        return exactGroups;
    }

    public LiveData<List<DuplicateGroup>> getSimilarGroups() {
        return similarGroups;
    }

    public LiveData<Boolean> getIsScanning() {
        return isScanning;
    }

    public LiveData<String> getScanStatus() {
        return scanStatus;
    }

    public LiveData<Integer> getProgress() {
        return progress;
    }

    public LiveData<Long> getReclaimableBytes() {
        return reclaimableBytes;
    }

    public void loadSavedGroups() {
        executor.execute(() -> {
            try {
                List<DuplicateGroup> exact = repository.getGroupsByType("EXACT");
                List<DuplicateGroup> similar = repository.getGroupsByType("SIMILAR");

                long totalRec = 0;
                for (DuplicateGroup g : exact) {
                    totalRec += g.getReclaimableBytes();
                }

                exactGroups.postValue(exact);
                similarGroups.postValue(similar);
                reclaimableBytes.postValue(totalRec);
            } catch (Exception e) {
                AppLogger.e(TAG, "Error loading saved duplicate groups", e);
            }
        });
    }

    public void startScan(ScanConfiguration config) {
        if (Boolean.TRUE.equals(isScanning.getValue())) return;

        isScanning.setValue(true);
        scanStatus.setValue("Initializing scanner engine...");
        progress.setValue(0);

        executor.execute(() -> {
            DuplicateDetectionService.executeScan(getApplication(), config, new DuplicateDetectionService.ScanListener() {
                @Override
                public void onStatusUpdate(String statusText) {
                    scanStatus.postValue(statusText);
                }

                @Override
                public void onProgress(int current, int total) {
                    if (total > 0) {
                        int percent = (int) ((current * 100.0) / total);
                        progress.postValue(percent);
                    }
                }

                @Override
                public void onComplete(List<DuplicateGroup> exact, List<DuplicateGroup> similar, long totalReclaimable) {
                    exactGroups.postValue(exact != null ? exact : new ArrayList<>());
                    similarGroups.postValue(similar != null ? similar : new ArrayList<>());
                    reclaimableBytes.postValue(totalReclaimable);
                    isScanning.postValue(false);
                    scanStatus.postValue("Scan Complete");
                }

                @Override
                public void onError(String errorMsg) {
                    scanStatus.postValue(errorMsg);
                    isScanning.postValue(false);
                }
            });
        });
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        executor.shutdown();
    }
}
