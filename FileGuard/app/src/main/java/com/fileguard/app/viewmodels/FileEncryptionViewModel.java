package com.fileguard.app.viewmodels;

import android.app.Application;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.security.PasswordSecurity;
import com.fileguard.app.security.fileencryption.DecryptionResult;
import com.fileguard.app.security.fileencryption.EncryptionResult;
import com.fileguard.app.security.fileencryption.FileDecryptionManager;
import com.fileguard.app.security.fileencryption.FileEncryptionHistoryItem;
import com.fileguard.app.security.fileencryption.FileEncryptionManager;
import com.fileguard.app.security.fileencryption.FileEncryptionRepositoryImpl;
import com.fileguard.app.utils.AppLogger;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * ViewModel managing file encryption/decryption execution, history logs,
 * progress feedback, cancellation, and password generation.
 */
public class FileEncryptionViewModel extends AndroidViewModel {

    private static final String TAG = "FileEncryptionViewModel";

    private final MutableLiveData<Boolean> isProcessing = new MutableLiveData<>(false);
    private final MutableLiveData<String> statusText = new MutableLiveData<>("Ready");
    private final MutableLiveData<Integer> progressPercent = new MutableLiveData<>(0);
    private final MutableLiveData<EncryptionResult> lastEncryptionResult = new MutableLiveData<>(null);
    private final MutableLiveData<DecryptionResult> lastDecryptionResult = new MutableLiveData<>(null);
    private final MutableLiveData<List<FileEncryptionHistoryItem>> historyList = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<Integer> encryptedFilesCount = new MutableLiveData<>(0);

    private final FileEncryptionRepositoryImpl repository;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final AtomicBoolean cancelFlag = new AtomicBoolean(false);

    public FileEncryptionViewModel(@NonNull Application application) {
        super(application);
        DatabaseHelper dbHelper = DatabaseHelper.getInstance(application);
        this.repository = new FileEncryptionRepositoryImpl(dbHelper);
    }

    public LiveData<Boolean> getIsProcessing() {
        return isProcessing;
    }

    public LiveData<String> getStatusText() {
        return statusText;
    }

    public LiveData<Integer> getProgressPercent() {
        return progressPercent;
    }

    public LiveData<EncryptionResult> getLastEncryptionResult() {
        return lastEncryptionResult;
    }

    public LiveData<DecryptionResult> getLastDecryptionResult() {
        return lastDecryptionResult;
    }

    public LiveData<List<FileEncryptionHistoryItem>> getHistoryList() {
        return historyList;
    }

    public LiveData<Integer> getEncryptedFilesCount() {
        return encryptedFilesCount;
    }

    public void loadHistory() {
        executor.execute(() -> {
            try {
                List<FileEncryptionHistoryItem> history = repository.getHistory();
                int count = repository.getEncryptedFilesCount();
                historyList.postValue(history);
                encryptedFilesCount.postValue(count);
            } catch (Exception e) {
                AppLogger.e(TAG, "Error loading encryption history", e);
            }
        });
    }

    public void encryptFile(Uri sourceUri, Uri destFolderUri, String customName, char[] password) {
        if (Boolean.TRUE.equals(isProcessing.getValue())) return;

        cancelFlag.set(false);
        isProcessing.setValue(true);
        statusText.setValue("Encrypting file using AES-256-GCM...");
        progressPercent.setValue(0);

        executor.execute(() -> {
            EncryptionResult result = FileEncryptionManager.encryptFile(
                    getApplication(), sourceUri, destFolderUri, customName, password, cancelFlag,
                    (bytesProcessed, totalBytes) -> {
                        if (totalBytes > 0) {
                            int pct = (int) ((bytesProcessed * 100.0) / totalBytes);
                            progressPercent.postValue(pct);
                        }
                    }
            );

            lastEncryptionResult.postValue(result);
            isProcessing.postValue(false);
            statusText.postValue(result.isSuccess() ? "Encryption Completed Successfully" : "Encryption Failed");
            loadHistory();
        });
    }

    public void decryptFile(Uri encryptedSourceUri, Uri destFolderUri, char[] password) {
        if (Boolean.TRUE.equals(isProcessing.getValue())) return;

        cancelFlag.set(false);
        isProcessing.setValue(true);
        statusText.setValue("Decrypting and authenticating file...");
        progressPercent.setValue(0);

        executor.execute(() -> {
            DecryptionResult result = FileDecryptionManager.decryptFile(
                    getApplication(), encryptedSourceUri, destFolderUri, password, cancelFlag,
                    (bytesProcessed, totalBytes) -> {
                        if (totalBytes > 0) {
                            int pct = (int) ((bytesProcessed * 100.0) / totalBytes);
                            progressPercent.postValue(pct);
                        }
                    }
            );

            lastDecryptionResult.postValue(result);
            isProcessing.postValue(false);
            statusText.postValue(result.isSuccess() ? "Decryption Completed Successfully" : "Decryption Failed");
            loadHistory();
        });
    }

    public void cancelOperation() {
        cancelFlag.set(true);
        statusText.setValue("Cancelling operation...");
    }

    public String generateStrongPassword() {
        String chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789!@#$%^&*()_+-=";
        SecureRandom random = new SecureRandom();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 20; i++) {
            sb.append(chars.charAt(random.nextInt(chars.length())));
        }
        return sb.toString();
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        cancelOperation();
        executor.shutdown();
    }
}
