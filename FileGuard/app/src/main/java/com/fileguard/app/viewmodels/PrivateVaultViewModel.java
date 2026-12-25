package com.fileguard.app.viewmodels;

import android.app.Application;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.security.IntrusionCaptureManager;
import com.fileguard.app.security.passwordhouse.MasterPasswordManager;
import com.fileguard.app.vault.PrivateVaultManager;
import com.fileguard.app.vault.PrivateVaultRepository;
import com.fileguard.app.vault.PrivateVaultRepositoryImpl;
import com.fileguard.app.vault.VaultFile;
import com.fileguard.app.vault.VaultFolder;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.crypto.SecretKey;

/**
 * ViewModel managing Private Vault authentication status, protected folders hierarchy,
 * file import/export operations, total encrypted storage statistics, and item management.
 */
public class PrivateVaultViewModel extends AndroidViewModel {

    private static final String TAG = "PrivateVaultViewModel";

    private final MutableLiveData<Boolean> isUnlocked = new MutableLiveData<>(false);
    private final MutableLiveData<List<VaultFolder>> foldersList = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<List<VaultFile>> filesList = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<Integer> totalFilesCount = new MutableLiveData<>(0);
    private final MutableLiveData<Long> totalEncryptedBytes = new MutableLiveData<>(0L);
    private final MutableLiveData<Long> currentFolderId = new MutableLiveData<>(0L);
    private final MutableLiveData<MasterPasswordManager.RecoveryKeyPrompt> recoveryKeyPrompt = new MutableLiveData<>(null);
    private final MutableLiveData<String> errorMessage = new MutableLiveData<>(null);

    private final MasterPasswordManager masterManager;
    private final PrivateVaultRepository repository;
    private final Deque<Long> folderBackStack = new ArrayDeque<>();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    public PrivateVaultViewModel(@NonNull Application application) {
        super(application);
        this.masterManager = MasterPasswordManager.getInstance(application);
        this.repository = new PrivateVaultRepositoryImpl(DatabaseHelper.getInstance(application));
    }

    public LiveData<Boolean> getIsUnlocked() {
        return isUnlocked;
    }

    public LiveData<List<VaultFolder>> getFoldersList() {
        return foldersList;
    }

    public LiveData<List<VaultFile>> getFilesList() {
        return filesList;
    }

    public LiveData<Integer> getTotalFilesCount() {
        return totalFilesCount;
    }

    public LiveData<Long> getTotalEncryptedBytes() {
        return totalEncryptedBytes;
    }

    public LiveData<Long> getCurrentFolderId() {
        return currentFolderId;
    }

    public LiveData<MasterPasswordManager.RecoveryKeyPrompt> getRecoveryKeyPrompt() {
        return recoveryKeyPrompt;
    }

    public void confirmRecoveryKeySaved() {
        executor.execute(() -> {
            try {
                masterManager.confirmRecoveryKeySaved();
                recoveryKeyPrompt.postValue(null);
            } catch (Exception e) {
                errorMessage.postValue("Failed saving confirmation: " + e.getMessage());
            }
        });
    }

    public LiveData<String> getErrorMessage() {
        return errorMessage;
    }

    public void checkVaultState() {
        executor.execute(() -> {
            boolean unlocked = masterManager.isVaultUnlocked();
            isUnlocked.postValue(unlocked);
            if (unlocked) {
                loadCurrentFolderInternal();
            }
        });
    }

    public void unlockVault(char[] masterPassword) {
        executor.execute(() -> {
            try {
                boolean success = masterManager.unlockVault(masterPassword);
                isUnlocked.postValue(success);
                if (success) {
                    MasterPasswordManager.RecoveryKeyPrompt prompt = masterManager.consumePendingRecoveryKeyPrompt();
                    if (prompt != null) {
                        recoveryKeyPrompt.postValue(prompt);
                    }
                    loadCurrentFolderInternal();
                } else {
                    errorMessage.postValue("Invalid Master Password");
                    IntrusionCaptureManager.handleWrongPassword(getApplication());
                }
            } catch (Exception e) {
                errorMessage.postValue(e.getMessage());
            }
        });
    }

    public void lockVault() {
        masterManager.lockVault();
        folderBackStack.clear();
        currentFolderId.setValue(0L);
        isUnlocked.setValue(false);
    }

    public void navigateToFolder(long folderId) {
        long current = currentFolderId.getValue() != null ? currentFolderId.getValue() : 0L;
        if (folderId != current) {
            folderBackStack.push(current);
        }
        currentFolderId.setValue(folderId);
        if (Boolean.TRUE.equals(isUnlocked.getValue())) {
            executor.execute(this::loadCurrentFolderInternal);
        }
    }

    public boolean canNavigateUp() {
        return !folderBackStack.isEmpty();
    }

    public void navigateUp() {
        if (folderBackStack.isEmpty()) return;
        long parentId = folderBackStack.pop();
        currentFolderId.setValue(parentId);
        if (Boolean.TRUE.equals(isUnlocked.getValue())) {
            executor.execute(this::loadCurrentFolderInternal);
        }
    }

    public void createFolder(String folderName, Runnable onSuccess) {
        if (!masterManager.isVaultUnlocked()) return;

        executor.execute(() -> {
            try {
                long parentId = currentFolderId.getValue() != null ? currentFolderId.getValue() : 0L;
                long id = repository.createFolder(folderName, parentId);
                if (id > 0) {
                    loadCurrentFolderInternal();
                    if (onSuccess != null) onSuccess.run();
                }
            } catch (Exception e) {
                errorMessage.postValue("Failed creating vault folder");
            }
        });
    }

    public void importFile(Uri sourceUri, boolean moveMode, Runnable onSuccess) {
        if (!masterManager.isVaultUnlocked()) return;

        executor.execute(() -> {
            try {
                SecretKey vaultKey = masterManager.getActiveVaultKey();
                long folderId = currentFolderId.getValue() != null ? currentFolderId.getValue() : 0L;

                boolean success = PrivateVaultManager.importFileToVault(getApplication(), sourceUri, folderId, moveMode, vaultKey);
                if (success) {
                    loadCurrentFolderInternal();
                    if (onSuccess != null) onSuccess.run();
                } else {
                    errorMessage.postValue("Failed to import file into Private Vault");
                }
            } catch (Exception e) {
                errorMessage.postValue("Error importing file: " + e.getMessage());
            }
        });
    }

    public void exportFile(VaultFile vaultFile, Uri destinationFolderUri, Runnable onSuccess) {
        if (!masterManager.isVaultUnlocked()) return;

        executor.execute(() -> {
            try {
                SecretKey vaultKey = masterManager.getActiveVaultKey();
                boolean success = PrivateVaultManager.exportVaultFile(getApplication(), vaultFile, destinationFolderUri, vaultKey);
                if (success) {
                    if (onSuccess != null) onSuccess.run();
                } else {
                    errorMessage.postValue("Failed to export file from Private Vault");
                }
            } catch (Exception e) {
                errorMessage.postValue("Error exporting file: " + e.getMessage());
            }
        });
    }

    public void deleteVaultFile(VaultFile vaultFile, Runnable onSuccess) {
        if (!masterManager.isVaultUnlocked()) return;

        executor.execute(() -> {
            try {
                boolean success = PrivateVaultManager.deleteVaultFile(getApplication(), vaultFile);
                if (success) {
                    loadCurrentFolderInternal();
                    if (onSuccess != null) onSuccess.run();
                } else {
                    errorMessage.postValue("Failed deleting vault file");
                }
            } catch (Exception e) {
                errorMessage.postValue("Error deleting file: " + e.getMessage());
            }
        });
    }

    private void loadCurrentFolderInternal() {
        long folderId = currentFolderId.getValue() != null ? currentFolderId.getValue() : 0L;
        List<VaultFolder> folders = repository.getFoldersByParent(folderId);
        List<VaultFile> files = repository.getFilesByFolder(folderId);

        int totalCount = repository.getTotalFilesCount();
        long totalBytes = repository.getTotalEncryptedBytes();

        foldersList.postValue(folders);
        filesList.postValue(files);
        totalFilesCount.postValue(totalCount);
        totalEncryptedBytes.postValue(totalBytes);
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        masterManager.lockVault();
        executor.shutdown();
    }
}
