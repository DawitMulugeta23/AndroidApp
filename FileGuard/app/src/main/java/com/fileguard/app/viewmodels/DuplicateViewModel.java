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
import com.fileguard.app.recyclebin.RecycleBinService;
import com.fileguard.app.repositories.DuplicateRepositoryImpl;
import com.fileguard.app.services.DuplicateDetectionService;
import com.fileguard.app.utils.AppLogger;

import android.content.Context;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * ViewModel managing duplicate scan execution, persisted configuration, real progress reporting,
 * responsive cancellation, stale-result revalidation, scan history, and safe Recycle Bin removal.
 */
public class DuplicateViewModel extends AndroidViewModel {

    private static final String TAG = "DuplicateViewModel";

    public static final class RemovalSummary {
        private final int succeededCount;
        private final int failedCount;
        private final String firstError;

        public RemovalSummary(int succeededCount, int failedCount, String firstError) {
            this.succeededCount = succeededCount;
            this.failedCount = failedCount;
            this.firstError = firstError != null ? firstError : "";
        }

        public int getSucceededCount() { return succeededCount; }
        public int getFailedCount() { return failedCount; }
        public String getFirstError() { return firstError; }
    }

    public interface RemovalCallback {
        void onComplete(RemovalSummary summary);
    }

    private final MutableLiveData<List<DuplicateGroup>> exactGroups = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<List<DuplicateGroup>> similarGroups = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<List<ScanHistoryItem>> scanHistory = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<Boolean> isScanning = new MutableLiveData<>(false);
    private final MutableLiveData<String> scanStatus = new MutableLiveData<>("Ready to scan");
    private final MutableLiveData<Integer> progress = new MutableLiveData<>(0);
    private final MutableLiveData<DuplicateDetectionService.ScanProgress> scanProgressDetail = new MutableLiveData<>(null);
    private final MutableLiveData<Long> reclaimableBytes = new MutableLiveData<>(0L);
    private final MutableLiveData<Integer> totalDuplicateFilesCount = new MutableLiveData<>(0);
    private final MutableLiveData<Boolean> hasStaleResults = new MutableLiveData<>(false);
    private final MutableLiveData<String> scanNotes = new MutableLiveData<>("");

    private ScanConfiguration scanConfiguration;
    private final DuplicateRepositoryImpl repository;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final AtomicBoolean cancelFlag = new AtomicBoolean(false);

    public DuplicateViewModel(@NonNull Application application) {
        super(application);
        DatabaseHelper dbHelper = DatabaseHelper.getInstance(application);
        this.repository = new DuplicateRepositoryImpl(dbHelper);
        this.scanConfiguration = ScanConfiguration.loadFromPrefs(application);
    }

    public ScanConfiguration getScanConfiguration() {
        return scanConfiguration != null ? scanConfiguration.copy() : new ScanConfiguration();
    }

    public void updateScanConfiguration(ScanConfiguration config) {
        this.scanConfiguration = config != null ? config.copy() : new ScanConfiguration();
        this.scanConfiguration.saveToPrefs(getApplication());
    }

    public LiveData<List<DuplicateGroup>> getExactGroups() { return exactGroups; }
    public LiveData<List<DuplicateGroup>> getSimilarGroups() { return similarGroups; }
    public LiveData<List<ScanHistoryItem>> getScanHistory() { return scanHistory; }
    public LiveData<Boolean> getIsScanning() { return isScanning; }
    public LiveData<String> getScanStatus() { return scanStatus; }
    public LiveData<Integer> getProgress() { return progress; }
    public LiveData<DuplicateDetectionService.ScanProgress> getScanProgressDetail() { return scanProgressDetail; }
    public LiveData<Long> getReclaimableBytes() { return reclaimableBytes; }
    public LiveData<Integer> getTotalDuplicateFilesCount() { return totalDuplicateFilesCount; }
    public LiveData<Boolean> getHasStaleResults() { return hasStaleResults; }
    public LiveData<String> getScanNotes() { return scanNotes; }

    public void loadSavedGroups() {
        executor.execute(() -> {
            try {
                DuplicateRepositoryImpl.RevalidationResult reval =
                        repository.revalidateSavedGroupsDetailed(getApplication());
                hasStaleResults.postValue(reval.isStaleRemoved());
                Set<String> unavailableUris = reval.getUnavailableUris();

                List<DuplicateGroup> exact = repository.getGroupsByType("EXACT");
                List<DuplicateGroup> similar = repository.getGroupsByType("SIMILAR");
                List<ScanHistoryItem> history = repository.getScanHistory();

                markUnavailableItems(exact, unavailableUris);
                markUnavailableItems(similar, unavailableUris);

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

                long lastCompletedAt = findLastCompletedScanTimestamp(history);
                if (lastCompletedAt > 0) {
                    SimpleDateFormat sdf = new SimpleDateFormat("MMM dd, yyyy • HH:mm", Locale.getDefault());
                    scanStatus.postValue("Saved results from " + sdf.format(new Date(lastCompletedAt)));
                } else {
                    scanStatus.postValue("Ready to scan");
                }

                if (!unavailableUris.isEmpty()) {
                    scanNotes.postValue(unavailableUris.size()
                            + " saved file(s) currently unavailable (access denied, permission revoked, or unmounted).");
                }
            } catch (Exception e) {
                AppLogger.e(TAG, "Error loading saved duplicate groups", e);
                scanStatus.postValue("Error loading saved scan results: " + e.getMessage());
            }
        });
    }

    private void markUnavailableItems(List<DuplicateGroup> groups, Set<String> unavailableUris) {
        if (groups == null || unavailableUris == null || unavailableUris.isEmpty()) return;
        for (DuplicateGroup g : groups) {
            for (FileItem item : g.getFiles()) {
                if (item != null && item.getUri() != null
                        && unavailableUris.contains(item.getUri().toString())) {
                    item.setUnavailable(true);
                }
            }
        }
    }

    private long findLastCompletedScanTimestamp(List<ScanHistoryItem> history) {
        if (history == null) return 0L;
        for (ScanHistoryItem item : history) {
            if (item != null && "COMPLETED".equalsIgnoreCase(item.getScanStatus())
                    && item.getScanCompletedAt() > 0) {
                return item.getScanCompletedAt();
            }
        }
        return 0L;
    }

    public void startScan(ScanConfiguration overrideConfig) {
        if (Boolean.TRUE.equals(isScanning.getValue())) return;

        final ScanConfiguration activeConfig = overrideConfig != null ? overrideConfig.copy() : getScanConfiguration();
        String validationError = activeConfig.validate();
        if (!validationError.isEmpty()) {
            scanStatus.setValue(validationError);
            return;
        }
        if (overrideConfig != null) {
            updateScanConfiguration(activeConfig);
        }

        cancelFlag.set(false);
        isScanning.setValue(true);
        hasStaleResults.setValue(false);
        scanNotes.setValue("");
        scanStatus.setValue("Discovering accessible files...");
        progress.setValue(0);
        scanProgressDetail.setValue(new DuplicateDetectionService.ScanProgress(
                "Discovering accessible files...", 0, 0, 0, 0, 0, 0, 0, 0));

        executor.execute(() -> {
            DuplicateDetectionService.executeScan(getApplication(), activeConfig, cancelFlag, new DuplicateDetectionService.ScanListener() {
                @Override
                public void onStatusUpdate(String statusText) {
                    scanStatus.postValue(statusText);
                }

                @Override
                public void onProgress(int current, int total) {
                    if (total > 0) {
                        progress.postValue(Math.min(100, (int) ((current * 100.0) / total)));
                    }
                }

                @Override
                public void onDetailedProgress(DuplicateDetectionService.ScanProgress detail) {
                    scanProgressDetail.postValue(detail);
                    scanStatus.postValue(detail.getStatusText());
                    progress.postValue(detail.getPercent());
                }

                @Override
                public void onCancelled(String message) {
                    scanStatus.postValue("Scan cancelled. Previous valid results preserved.");
                    progress.postValue(0);
                    isScanning.postValue(false);
                }

                @Override
                public void onScanStats(int discovered, int examined, int unsupportedCount, int unreadableCount) {
                    StringBuilder note = new StringBuilder();
                    note.append("Discovered ").append(discovered).append(" • Examined ").append(examined);
                    if (unreadableCount > 0) {
                        note.append(" • Skipped inaccessible: ").append(unreadableCount);
                    }
                    if (unsupportedCount > 0 && activeConfig.isEnableSimilarityScan()) {
                        note.append(" • Not eligible for image/text similarity: ").append(unsupportedCount);
                    }
                    scanNotes.postValue(note.toString());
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
                    scanHistory.postValue(repository.getScanHistory());
                    progress.postValue(100);
                    isScanning.postValue(false);
                    scanStatus.postValue("Scan complete");
                }

                @Override
                public void onError(String errorMsg) {
                    scanStatus.postValue(errorMsg != null ? errorMsg : "Scan failed.");
                    progress.postValue(0);
                    isScanning.postValue(false);
                }
            });
        });
    }

    public void cancelScan() {
        cancelFlag.set(true);
        scanStatus.setValue("Cancelling scan...");
    }

    /**
     * Safely moves selected files to FileGuard's Smart Recycle Bin (verified SHA-256 copy + delete).
     * Never permanently deletes directly. Requires at least one unselected file in the group that
     * is verified as currently existing and readable (an Unavailable file cannot be the kept copy).
     * Reports per-file success/failure accurately and refreshes groups.
     */
    public void deleteSelectedFilesToRecycleBin(DuplicateGroup group, List<FileItem> selectedFiles, RemovalCallback callback) {
        if (selectedFiles == null || selectedFiles.isEmpty()) {
            if (callback != null) callback.onComplete(new RemovalSummary(0, 0, "No files selected."));
            return;
        }
        if (group == null || group.getFiles().isEmpty()) {
            if (callback != null) {
                callback.onComplete(new RemovalSummary(0, selectedFiles.size(),
                        "Cannot verify a kept copy because the duplicate group is missing."));
            }
            return;
        }
        if (selectedFiles.size() >= group.getFiles().size()) {
            if (callback != null) {
                callback.onComplete(new RemovalSummary(0, selectedFiles.size(),
                        "At least one file must be kept in each duplicate group."));
            }
            return;
        }

        executor.execute(() -> {
            // Re-verify right now that at least one unselected file exists, is readable, and matches size.
            // Unavailable or missing/changed files can never count as the kept copy.
            boolean hasVerifiedKeeper = hasVerifiedUnselectedKeeper(
                    getApplication(), group, selectedFiles, DuplicateRepositoryImpl::validateFileState);
            if (!hasVerifiedKeeper) {
                exactGroups.postValue(exactGroups.getValue());
                similarGroups.postValue(similarGroups.getValue());
                if (callback != null) {
                    callback.onComplete(new RemovalSummary(0, selectedFiles.size(),
                            "Cannot remove selected files: no unselected copy could be verified as existing and readable right now. Unavailable files cannot be used as the kept copy."));
                }
                return;
            }

            int succeeded = 0;
            int failed = 0;
            String firstError = "";

            for (FileItem item : selectedFiles) {
                if (item == null || item.getUri() == null) {
                    failed++;
                    if (firstError.isEmpty()) firstError = "Invalid file reference.";
                    continue;
                }
                RecycleBinService.RecycleResult result = RecycleBinService.moveToRecycleBinDetailed(
                        getApplication(), item.getUri(), item.getName(), item.getPath(), item.getSize()
                );
                if (result.isSuccess()) {
                    repository.removeFileFromGroups(item.getUri().toString());
                    succeeded++;
                } else {
                    failed++;
                    if (firstError.isEmpty()) firstError = result.getErrorMessage();
                }
            }

            // Refresh UI groups from SQLite after removals
            List<DuplicateGroup> exact = repository.getGroupsByType("EXACT");
            List<DuplicateGroup> similar = repository.getGroupsByType("SIMILAR");
            long totalRec = 0;
            int dupCount = 0;
            for (DuplicateGroup g : exact) {
                totalRec += g.getReclaimableBytes();
                dupCount += Math.max(0, g.getFiles().size() - 1);
            }
            exactGroups.postValue(exact);
            similarGroups.postValue(similar);
            reclaimableBytes.postValue(totalRec);
            totalDuplicateFilesCount.postValue(dupCount);

            if (callback != null) {
                callback.onComplete(new RemovalSummary(succeeded, failed, firstError));
            }
        });
    }

    /**
     * Checks that at least one unselected item in the group is currently VALID (exists, readable, size matches).
     * Marks any newly unavailable unselected item so callers/UI reflect its state.
     */
    public static boolean hasVerifiedUnselectedKeeper(Context context,
                                                      DuplicateGroup group,
                                                      List<FileItem> selectedFiles,
                                                      DuplicateRepositoryImpl.FileValidator validator) {
        if (group == null || group.getFiles().isEmpty() || validator == null) return false;
        Set<String> selectedKeys = new HashSet<>();
        if (selectedFiles != null) {
            for (FileItem item : selectedFiles) {
                String key = itemKey(item);
                if (key != null) selectedKeys.add(key);
            }
        }

        boolean foundValidKeeper = false;
        for (FileItem candidate : group.getFiles()) {
            if (candidate == null) continue;
            String key = itemKey(candidate);
            if (key != null && selectedKeys.contains(key)) continue;

            DuplicateRepositoryImpl.FileValidationState state = validator.validate(context, candidate);
            if (state == DuplicateRepositoryImpl.FileValidationState.VALID) {
                candidate.setUnavailable(false);
                foundValidKeeper = true;
                break;
            } else if (state == DuplicateRepositoryImpl.FileValidationState.UNAVAILABLE) {
                candidate.setUnavailable(true);
            }
        }
        return foundValidKeeper;
    }

    private static String itemKey(FileItem item) {
        if (item == null) return null;
        if (item.getUri() != null) return item.getUri().toString();
        if (item.getPath() != null && !item.getPath().isEmpty()) return item.getPath();
        return item.getId();
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        cancelScan();
        executor.shutdown();
    }
}
