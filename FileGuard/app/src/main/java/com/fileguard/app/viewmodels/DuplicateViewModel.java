package com.fileguard.app.viewmodels;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.models.DuplicateGroup;
import com.fileguard.app.models.FileItem;
import com.fileguard.app.models.ScanConfiguration;
import com.fileguard.app.models.ScanHistoryItem;
import com.fileguard.app.repositories.DuplicateRepositoryImpl;
import com.fileguard.app.services.DuplicateDetectionService;
import com.fileguard.app.services.FileOperationService;
import com.fileguard.app.utils.AppLogger;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * ViewModel managing duplicate scan execution, background thread execution, cancellation,
 * scan history, reclaimable storage calculations, and file deletion.
 */
public class DuplicateViewModel extends AndroidViewModel {

    private static final String TAG = "DuplicateViewModel";

    private final MutableLiveData<List<DuplicateGroup>> exactGroups = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<List<DuplicateGroup>> similarGroups = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<List<ScanHistoryItem>> scanHistory = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<Boolean> isScanning = new MutableLiveData<>(false);
    private final MutableLiveData<String> scanStatus = new MutableLiveData<>("Ready to scan");
    private final MutableLiveData<Integer> progress = new MutableLiveData<>(0);
    private final MutableLiveData<Long> reclaimableBytes = new MutableLiveData<>(0L);
    private final MutableLiveData<Integer> totalDuplicateFilesCount = new MutableLiveData<>(0);

    private ScanConfiguration scanConfiguration = new ScanConfiguration();
    private final DuplicateRepositoryImpl repository;

    public ScanConfiguration getScanConfiguration() {
        return scanConfiguration;
    }

    public void updateScanConfiguration(ScanConfiguration config) {
        this.scanConfiguration = config != null ? config : new ScanConfiguration();
    }
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final AtomicBoolean cancelFlag = new AtomicBoolean(false);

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

    public LiveData<List<ScanHistoryItem>> getScanHistory() {
        return scanHistory;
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

    public LiveData<Integer> getTotalDuplicateFilesCount() {
        return totalDuplicateFilesCount;
    }

    public void loadSavedGroups() {
        executor.execute(() -> {
            try {
                List<DuplicateGroup> exact = repository.getGroupsByType("EXACT");
                List<DuplicateGroup> similar = repository.getGroupsByType("SIMILAR");
                List<ScanHistoryItem> history = repository.getScanHistory();

                long totalRec = 0;
                int totalDupFiles = 0;
                for (DuplicateGroup g : exact) {
                    totalRec += g.getReclaimableBytes();
                    totalDupFiles += Math.max(0, g.getFiles().size() - 1);
                }

                exactGroups.postValue(exact);
                similarGroups.postValue(similar);
                scanHistory.postValue(history);
                reclaimableBytes.postValue(totalRec);
                totalDuplicateFilesCount.postValue(totalDupFiles);
            } catch (Exception e) {
                AppLogger.e(TAG, "Error loading saved duplicate groups", e);
            }
        });
    }

    public void startScan(ScanConfiguration config) {
        if (Boolean.TRUE.equals(isScanning.getValue())) return;

        cancelFlag.set(false);
        isScanning.setValue(true);
        scanStatus.setValue("Initializing scanner engine...");
        progress.setValue(0);

        executor.execute(() -> {
            DuplicateDetectionService.executeScan(getApplication(), config != null ? config : scanConfiguration, cancelFlag, new DuplicateDetectionService.ScanListener() {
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

                    int dupCount = 0;
                    if (exact != null) {
                        for (DuplicateGroup g : exact) {
                            dupCount += Math.max(0, g.getFiles().size() - 1);
                        }
                    }
                    totalDuplicateFilesCount.postValue(dupCount);

                    loadSavedGroups(); // refresh history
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

    public void cancelScan() {
        cancelFlag.set(true);
        scanStatus.setValue("Cancelling scan...");
    }

    public void deleteSelectedFiles(List<FileItem> selectedFiles, Runnable onFinished) {
        if (selectedFiles == null || selectedFiles.isEmpty()) return;

        executor.execute(() -> {
            try {
                for (FileItem item : selectedFiles) {
                    if (item != null && item.getUri() != null) {
                        boolean deleted = FileOperationService.deleteFile(getApplication(), item.getUri());
                        if (deleted) {
                            repository.deleteFileRecord(item.getUri().toString());
                        }
                    }
                }
                loadSavedGroups();
                if (onFinished != null) onFinished.run();
            } catch (Exception e) {
                AppLogger.e(TAG, "Error deleting duplicate files", e);
            }
        });
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        cancelScan();
        executor.shutdown();
    }
}
