package com.fileguard.app.viewmodels;

import android.app.Application;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.fileguard.app.backup.FileBackupService;
import com.fileguard.app.recovery.InterruptedOperationRecoveryService;
import com.fileguard.app.recyclebin.RecycleBinService;
import com.fileguard.app.restore.FileRestoreService;
import com.fileguard.app.utils.AppLogger;
import com.fileguard.app.versioning.FileVersionService;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * ViewModel managing Full/Incremental File Backups, Smart Recycle Bin,
 * SHA-256 File Versioning, Verified File Restore, and Interrupted Operation Recovery.
 */
public class FileBackupViewModel extends AndroidViewModel {

    private static final String TAG = "FileBackupViewModel";

    private final MutableLiveData<Boolean> isProcessing = new MutableLiveData<>(false);
    private final MutableLiveData<String> statusText = new MutableLiveData<>("Ready");
    private final MutableLiveData<String> errorMessage = new MutableLiveData<>(null);
    private final MutableLiveData<Integer> recoveryCount = new MutableLiveData<>(0);

    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    public FileBackupViewModel(@NonNull Application application) {
        super(application);
    }

    public LiveData<Boolean> getIsProcessing() {
        return isProcessing;
    }

    public LiveData<String> getStatusText() {
        return statusText;
    }

    public LiveData<String> getErrorMessage() {
        return errorMessage;
    }

    public LiveData<Integer> getRecoveryCount() {
        return recoveryCount;
    }

    public void createFullBackup(Uri sourceUri, Uri destFolderUri, String backupName, Runnable onSuccess) {
        if (sourceUri == null || destFolderUri == null) return;

        isProcessing.setValue(true);
        statusText.setValue("Creating full verified file backup...");

        executor.execute(() -> {
            FileBackupService.BackupOperationResult result = FileBackupService.createFullBackup(
                    getApplication(), sourceUri, destFolderUri, backupName
            );

            isProcessing.postValue(false);
            if (result.isSuccess()) {
                statusText.postValue("Backup created & verified successfully");
                if (onSuccess != null) onSuccess.run();
            } else {
                errorMessage.postValue("Failed creating backup: " + result.getErrorMessage());
            }
        });
    }

    public void moveToRecycleBin(Uri originalUri, String originalName, long fileSize, Runnable onSuccess) {
        if (originalUri == null || originalName == null) return;

        isProcessing.setValue(true);
        statusText.setValue("Moving file to Smart Recycle Bin...");

        executor.execute(() -> {
            boolean success = RecycleBinService.moveToRecycleBin(getApplication(), originalUri, originalName, fileSize);
            isProcessing.postValue(false);

            if (success) {
                statusText.postValue("File moved to Smart Recycle Bin");
                if (onSuccess != null) onSuccess.run();
            } else {
                errorMessage.postValue("Failed moving file to Smart Recycle Bin");
            }
        });
    }

    public void createFileVersion(Uri fileUri, String logicalIdentifier, Runnable onSuccess) {
        if (fileUri == null || logicalIdentifier == null) return;

        isProcessing.setValue(true);
        statusText.setValue("Tracking SHA-256 file version...");

        executor.execute(() -> {
            boolean success = FileVersionService.createFileVersion(getApplication(), fileUri, logicalIdentifier);
            isProcessing.postValue(false);

            if (success) {
                statusText.postValue("File version tracked");
                if (onSuccess != null) onSuccess.run();
            } else {
                errorMessage.postValue("Failed tracking file version");
            }
        });
    }

    public void restoreFile(Uri sourceBackupUri, Uri destFolderUri, String restoredName, String expectedSha256, Runnable onSuccess) {
        if (sourceBackupUri == null || destFolderUri == null) return;

        isProcessing.setValue(true);
        statusText.setValue("Restoring file from backup & verifying SHA-256...");

        executor.execute(() -> {
            FileRestoreService.RestoreResult result = FileRestoreService.restoreFile(
                    getApplication(), sourceBackupUri, destFolderUri, restoredName, expectedSha256
            );

            isProcessing.postValue(false);
            if (result.isSuccess()) {
                statusText.postValue("File restored and verified clean");
                if (onSuccess != null) onSuccess.run();
            } else {
                errorMessage.postValue("Restore failed: " + result.getErrorMessage());
            }
        });
    }

    public void recoverInterruptedOperations() {
        isProcessing.setValue(true);
        statusText.setValue("Checking for interrupted operations...");

        executor.execute(() -> {
            try {
                int count = InterruptedOperationRecoveryService.recoverInterruptedOperations(getApplication());
                recoveryCount.postValue(count);
                statusText.postValue("Recovery scan complete (" + count + " recovered)");
            } catch (Exception e) {
                AppLogger.e(TAG, "Error recovering interrupted operations", e);
                statusText.postValue("Recovery error");
            } finally {
                isProcessing.postValue(false);
            }
        });
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        executor.shutdown();
    }
}
