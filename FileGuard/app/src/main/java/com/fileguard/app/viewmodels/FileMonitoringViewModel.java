package com.fileguard.app.viewmodels;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.models.FileItem;
import com.fileguard.app.models.SignatureMatchStatus;
import com.fileguard.app.monitoring.FileChangeEvent;
import com.fileguard.app.monitoring.FileChangeRepository;
import com.fileguard.app.monitoring.FileChangeRepositoryImpl;
import com.fileguard.app.services.FileSignatureDetector;
import com.fileguard.app.utils.AppLogger;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * ViewModel managing filesystem change events, magic bytes binary signature analysis,
 * and extension mismatch detection feedback.
 */
public class FileMonitoringViewModel extends AndroidViewModel {

    private static final String TAG = "FileMonitoringViewModel";

    private final MutableLiveData<List<FileChangeEvent>> changeEventsList = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<List<FileSignatureDetector.FileTypeDetectionResult>> signatureResultsList = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<Integer> mismatchCount = new MutableLiveData<>(0);
    private final MutableLiveData<Boolean> isAnalyzing = new MutableLiveData<>(false);
    private final MutableLiveData<Integer> progressPercent = new MutableLiveData<>(0);
    private final MutableLiveData<String> statusText = new MutableLiveData<>("Ready");

    private final FileChangeRepository repository;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    public FileMonitoringViewModel(@NonNull Application application) {
        super(application);
        this.repository = new FileChangeRepositoryImpl(DatabaseHelper.getInstance(application));
    }

    public LiveData<List<FileChangeEvent>> getChangeEventsList() {
        return changeEventsList;
    }

    public LiveData<List<FileSignatureDetector.FileTypeDetectionResult>> getSignatureResultsList() {
        return signatureResultsList;
    }

    public LiveData<Integer> getMismatchCount() {
        return mismatchCount;
    }

    public LiveData<Boolean> getIsAnalyzing() {
        return isAnalyzing;
    }

    public LiveData<Integer> getProgressPercent() {
        return progressPercent;
    }

    public LiveData<String> getStatusText() {
        return statusText;
    }

    public void loadMonitoringData() {
        executor.execute(() -> {
            try {
                List<FileChangeEvent> events = repository.getRecentChangeEvents(50);
                List<FileSignatureDetector.FileTypeDetectionResult> sigResults = repository.getAllSignatureResults();

                int mismatches = 0;
                for (FileSignatureDetector.FileTypeDetectionResult res : sigResults) {
                    if (res.getMatchStatus() == SignatureMatchStatus.EXTENSION_MISMATCH) {
                        mismatches++;
                    }
                }

                changeEventsList.postValue(events);
                signatureResultsList.postValue(sigResults);
                mismatchCount.postValue(mismatches);

            } catch (Exception e) {
                AppLogger.e(TAG, "Error loading monitoring data", e);
            }
        });
    }

    public void runSignatureDetection(List<FileItem> candidateFiles) {
        if (candidateFiles == null || candidateFiles.isEmpty() || Boolean.TRUE.equals(isAnalyzing.getValue())) return;

        isAnalyzing.setValue(true);
        statusText.setValue("Running binary signature analysis...");
        progressPercent.setValue(0);

        executor.execute(() -> {
            try {
                int total = candidateFiles.size();
                for (int i = 0; i < total; i++) {
                    FileItem item = candidateFiles.get(i);
                    if (item == null || item.isDirectory() || item.getUri() == null) continue;

                    statusText.postValue("Checking signature (" + (i + 1) + "/" + total + "): " + item.getName());
                    progressPercent.postValue((int) (((i + 1) * 100.0) / total));

                    FileSignatureDetector.FileTypeDetectionResult result = FileSignatureDetector.detectFileType(getApplication(), item);
                    repository.saveSignatureResult(result);
                }

                statusText.postValue("Signature Analysis Complete");
                isAnalyzing.postValue(false);
                loadMonitoringData();

            } catch (Exception e) {
                AppLogger.e(TAG, "Error running signature detection", e);
                isAnalyzing.postValue(false);
                statusText.postValue("Analysis Error");
            }
        });
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        executor.shutdown();
    }
}
