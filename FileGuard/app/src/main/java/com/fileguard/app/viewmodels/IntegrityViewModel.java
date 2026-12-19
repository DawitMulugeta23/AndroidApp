package com.fileguard.app.viewmodels;

import android.app.Application;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.integrity.ChecksumManifest;
import com.fileguard.app.integrity.FileIntegrityBaseline;
import com.fileguard.app.integrity.FileIntegrityCheck;
import com.fileguard.app.integrity.FileIntegrityRepository;
import com.fileguard.app.integrity.FileIntegrityRepositoryImpl;
import com.fileguard.app.models.FileItem;
import com.fileguard.app.models.IntegrityStatus;
import com.fileguard.app.services.ChecksumManifestService;
import com.fileguard.app.services.Sha256ChecksumService;
import com.fileguard.app.utils.AppLogger;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * ViewModel managing file integrity baselines, checksum verification scans,
 * status metrics, manifest generation/export/import, and safe baseline approvals.
 */
public class IntegrityViewModel extends AndroidViewModel {

    private static final String TAG = "IntegrityViewModel";

    private final MutableLiveData<List<FileIntegrityBaseline>> baselinesList = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<List<FileIntegrityCheck>> latestChecksList = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<List<ChecksumManifest>> manifestsList = new MutableLiveData<>(new ArrayList<>());

    private final MutableLiveData<Integer> verifiedCount = new MutableLiveData<>(0);
    private final MutableLiveData<Integer> modifiedCount = new MutableLiveData<>(0);
    private final MutableLiveData<Integer> missingCount = new MutableLiveData<>(0);
    private final MutableLiveData<Integer> inaccessibleCount = new MutableLiveData<>(0);

    private final MutableLiveData<Boolean> isScanning = new MutableLiveData<>(false);
    private final MutableLiveData<Integer> progressPercent = new MutableLiveData<>(0);
    private final MutableLiveData<String> statusText = new MutableLiveData<>("Ready");
    private final MutableLiveData<String> errorMessage = new MutableLiveData<>(null);

    private final FileIntegrityRepository repository;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final AtomicBoolean cancelFlag = new AtomicBoolean(false);

    public IntegrityViewModel(@NonNull Application application) {
        super(application);
        this.repository = new FileIntegrityRepositoryImpl(DatabaseHelper.getInstance(application));
    }

    public LiveData<List<FileIntegrityBaseline>> getBaselinesList() {
        return baselinesList;
    }

    public LiveData<List<FileIntegrityCheck>> getLatestChecksList() {
        return latestChecksList;
    }

    public LiveData<List<ChecksumManifest>> getManifestsList() {
        return manifestsList;
    }

    public LiveData<Integer> getVerifiedCount() {
        return verifiedCount;
    }

    public LiveData<Integer> getModifiedCount() {
        return modifiedCount;
    }

    public LiveData<Integer> getMissingCount() {
        return missingCount;
    }

    public LiveData<Integer> getInaccessibleCount() {
        return inaccessibleCount;
    }

    public LiveData<Boolean> getIsScanning() {
        return isScanning;
    }

    public LiveData<Integer> getProgressPercent() {
        return progressPercent;
    }

    public LiveData<String> getStatusText() {
        return statusText;
    }

    public LiveData<String> getErrorMessage() {
        return errorMessage;
    }

    public void loadIntegrityData() {
        executor.execute(() -> {
            try {
                List<FileIntegrityBaseline> baselines = repository.getActiveBaselines();
                List<FileIntegrityCheck> checks = repository.getLatestVerificationChecks();
                List<ChecksumManifest> manifests = repository.getAllManifests();

                int verified = 0, modified = 0, missing = 0, inaccessible = 0;
                for (FileIntegrityCheck c : checks) {
                    if (c.getVerificationStatus() == IntegrityStatus.VERIFIED) verified++;
                    else if (c.getVerificationStatus() == IntegrityStatus.MODIFIED) modified++;
                    else if (c.getVerificationStatus() == IntegrityStatus.MISSING) missing++;
                    else if (c.getVerificationStatus() == IntegrityStatus.INACCESSIBLE) inaccessible++;
                }

                baselinesList.postValue(baselines);
                latestChecksList.postValue(checks);
                manifestsList.postValue(manifests);

                verifiedCount.postValue(verified);
                modifiedCount.postValue(modified);
                missingCount.postValue(missing);
                inaccessibleCount.postValue(inaccessible);

            } catch (Exception e) {
                AppLogger.e(TAG, "Error loading integrity data", e);
            }
        });
    }

    public void createBaselineForFile(FileItem item, Runnable onSuccess) {
        if (item == null || item.getUri() == null) return;

        executor.execute(() -> {
            try {
                Sha256ChecksumService.ChecksumResult result = Sha256ChecksumService.calculateChecksum(getApplication(), item.getUri(), cancelFlag);
                if (result.isSuccess() && !result.getSha256Digest().isEmpty()) {
                    long now = System.currentTimeMillis();
                    FileIntegrityBaseline baseline = new FileIntegrityBaseline(
                            0,
                            item.getUri().toString(),
                            "Primary",
                            item.getName(),
                            result.getSha256Digest(),
                            result.getFileSizeBytes(),
                            now,
                            now,
                            "Manual Discovery",
                            true,
                            now,
                            now
                    );
                    repository.createBaseline(baseline);
                    loadIntegrityData();
                    if (onSuccess != null) onSuccess.run();
                } else {
                    errorMessage.postValue("Failed calculating baseline SHA-256 for file");
                }
            } catch (Exception e) {
                errorMessage.postValue("Error creating baseline: " + e.getMessage());
            }
        });
    }

    public void verifyAllActiveBaselines() {
        if (Boolean.TRUE.equals(isScanning.getValue())) return;

        cancelFlag.set(false);
        isScanning.setValue(true);
        statusText.setValue("Starting integrity verification scan...");
        progressPercent.setValue(0);

        executor.execute(() -> {
            try {
                List<FileIntegrityBaseline> baselines = repository.getActiveBaselines();
                int total = baselines.size();

                for (int i = 0; i < total; i++) {
                    if (cancelFlag.get()) {
                        statusText.postValue("Scan Cancelled");
                        isScanning.postValue(false);
                        return;
                    }

                    FileIntegrityBaseline baseline = baselines.get(i);
                    statusText.postValue("Verifying (" + (i + 1) + "/" + total + "): " + baseline.getLogicalIdentifier());
                    progressPercent.postValue((int) (((i + 1) * 100.0) / total));

                    Uri uri = Uri.parse(baseline.getFileReference());
                    Sha256ChecksumService.ChecksumResult result = Sha256ChecksumService.calculateChecksum(getApplication(), uri, cancelFlag);

                    IntegrityStatus status;
                    if (!result.isSuccess()) {
                        status = IntegrityStatus.INACCESSIBLE;
                    } else if (baseline.getExpectedSha256().equalsIgnoreCase(result.getSha256Digest())) {
                        status = IntegrityStatus.VERIFIED;
                    } else {
                        // DIGEST MISMATCH! DO NOT replace trusted baseline automatically!
                        status = IntegrityStatus.MODIFIED;
                    }

                    FileIntegrityCheck check = new FileIntegrityCheck(
                            0,
                            baseline.getId(),
                            baseline.getFileReference(),
                            result.getSha256Digest(),
                            result.getFileSizeBytes(),
                            status,
                            result.getDurationMillis(),
                            result.getErrorMessage(),
                            System.currentTimeMillis()
                    );
                    repository.logVerificationCheck(check);
                }

                statusText.postValue("Verification Scan Complete");
                isScanning.postValue(false);
                loadIntegrityData();

            } catch (Exception e) {
                AppLogger.e(TAG, "Verification scan error", e);
                isScanning.postValue(false);
                statusText.postValue("Scan Error");
            }
        });
    }

    public void approveNewBaseline(FileIntegrityBaseline oldBaseline, String newSha256, long newSize, Runnable onSuccess) {
        if (oldBaseline == null || newSha256 == null) return;

        executor.execute(() -> {
            try {
                long now = System.currentTimeMillis();
                FileIntegrityBaseline updated = new FileIntegrityBaseline(
                        oldBaseline.getId(),
                        oldBaseline.getFileReference(),
                        oldBaseline.getVolumeId(),
                        oldBaseline.getLogicalIdentifier(),
                        newSha256,
                        newSize,
                        oldBaseline.getBaselineCreatedAt(),
                        now,
                        "User Approved Baseline Update",
                        true,
                        oldBaseline.getCreatedAt(),
                        now
                );
                repository.updateBaseline(updated);
                loadIntegrityData();
                if (onSuccess != null) onSuccess.run();
            } catch (Exception e) {
                errorMessage.postValue("Error approving new baseline");
            }
        });
    }

    public void generateAndExportManifest(List<FileItem> selectedFiles, Uri targetSafUri, Runnable onSuccess) {
        if (selectedFiles == null || targetSafUri == null) return;

        isScanning.setValue(true);
        statusText.setValue("Generating Checksum Manifest...");

        executor.execute(() -> {
            boolean success = ChecksumManifestService.generateAndExportManifest(
                    getApplication(), targetSafUri, selectedFiles, "manifest", cancelFlag,
                    (current, total, fileName) -> {
                        statusText.postValue("Hashing (" + current + "/" + total + "): " + fileName);
                        progressPercent.postValue((int) ((current * 100.0) / total));
                    }
            );

            isScanning.postValue(false);
            if (success) {
                statusText.postValue("Manifest Exported Successfully");
                loadIntegrityData();
                if (onSuccess != null) onSuccess.run();
            } else {
                errorMessage.postValue("Failed generating or exporting manifest");
            }
        });
    }

    public void importManifest(Uri sourceSafUri, Runnable onSuccess) {
        if (sourceSafUri == null) return;

        executor.execute(() -> {
            ChecksumManifest manifest = ChecksumManifestService.importAndValidateManifest(getApplication(), sourceSafUri, repository);
            if (manifest != null) {
                loadIntegrityData();
                if (onSuccess != null) onSuccess.run();
            } else {
                errorMessage.postValue("Failed to import or validate manifest");
            }
        });
    }

    public void cancelScan() {
        cancelFlag.set(true);
        statusText.setValue("Cancelling...");
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        cancelScan();
        executor.shutdown();
    }
}
