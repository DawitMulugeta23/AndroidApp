package com.fileguard.app.viewmodels;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.fileguard.app.models.FileItem;
import com.fileguard.app.models.StorageAnalysisSummary;
import com.fileguard.app.services.FileOperationService;
import com.fileguard.app.services.StorageAnalyzerService;
import com.fileguard.app.utils.AppLogger;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * ViewModel managing Advanced Storage Analyzer state, StatFs capacity, RAM Info,
 * category distribution, large file finder, duplicate savings integration, and recommendations.
 */
public class StorageAnalyzerViewModel extends AndroidViewModel {

    private static final String TAG = "StorageAnalyzerViewModel";

    private final MutableLiveData<StorageAnalysisSummary> analysisSummary = new MutableLiveData<>(null);
    private final MutableLiveData<Boolean> isAnalyzing = new MutableLiveData<>(false);
    private final MutableLiveData<Long> largeFileThreshold = new MutableLiveData<>(100 * 1024 * 1024L); // 100 MB default
    private final MutableLiveData<String> statusText = new MutableLiveData<>("Ready");
    private final MutableLiveData<String> errorMessage = new MutableLiveData<>(null);

    private final StorageAnalyzerService service;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    public StorageAnalyzerViewModel(@NonNull Application application) {
        super(application);
        this.service = new StorageAnalyzerService(application);
    }

    public LiveData<StorageAnalysisSummary> getAnalysisSummary() {
        return analysisSummary;
    }

    public LiveData<Boolean> getIsAnalyzing() {
        return isAnalyzing;
    }

    public LiveData<Long> getLargeFileThreshold() {
        return largeFileThreshold;
    }

    public LiveData<String> getStatusText() {
        return statusText;
    }

    public LiveData<String> getErrorMessage() {
        return errorMessage;
    }

    public void setThresholdAndAnalyze(long minBytes) {
        largeFileThreshold.setValue(minBytes);
        runFullAnalysis();
    }

    public void runFullAnalysis() {
        if (Boolean.TRUE.equals(isAnalyzing.getValue())) return;

        isAnalyzing.setValue(true);
        statusText.setValue("Analyzing physical storage & system RAM...");

        executor.execute(() -> {
            try {
                long threshold = largeFileThreshold.getValue() != null ? largeFileThreshold.getValue() : 100 * 1024 * 1024L;
                StorageAnalysisSummary summary = service.performFullStorageAnalysis(threshold);

                analysisSummary.postValue(summary);
                statusText.postValue("Storage Analysis Complete");

            } catch (Exception e) {
                AppLogger.e(TAG, "Error performing storage analysis", e);
                statusText.postValue("Analysis Error");
                errorMessage.postValue("Failed to analyze storage: " + e.getMessage());
            } finally {
                isAnalyzing.postValue(false);
            }
        });
    }

    public void deleteLargeFile(FileItem file, Runnable onSuccess) {
        if (file == null || file.getUri() == null) return;

        executor.execute(() -> {
            try {
                boolean deleted = FileOperationService.deleteFile(getApplication(), file.getUri());
                if (deleted) {
                    runFullAnalysis();
                    if (onSuccess != null) onSuccess.run();
                } else {
                    errorMessage.postValue("Failed to delete file");
                }
            } catch (Exception e) {
                errorMessage.postValue("Error deleting file: " + e.getMessage());
            }
        });
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        executor.shutdown();
    }
}
