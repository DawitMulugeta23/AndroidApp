package com.fileguard.app.viewmodels;

import android.app.Application;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.models.PasswordEntry;
import com.fileguard.app.security.IntrusionCaptureManager;
import com.fileguard.app.security.passwordhouse.MasterPasswordManager;
import com.fileguard.app.security.passwordhouse.PasswordBackupManager;
import com.fileguard.app.security.passwordhouse.PasswordCredentialPayload;
import com.fileguard.app.security.passwordhouse.PasswordCryptoEngine;
import com.fileguard.app.security.passwordhouse.PasswordCustomField;
import com.fileguard.app.security.passwordhouse.PasswordGenerator;
import com.fileguard.app.security.passwordhouse.PasswordRepository;
import com.fileguard.app.security.passwordhouse.PasswordRepositoryImpl;
import com.fileguard.app.security.passwordhouse.PasswordStrengthAnalyzer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.crypto.SecretKey;

/**
 * ViewModel managing Password House vault states, authentication, master password derivation,
 * credential encryption/decryption, custom fields, search filtering, and backup/restore.
 */
public class PasswordHouseViewModel extends AndroidViewModel {

    public enum VaultState {
        UNINITIALIZED,
        LOCKED,
        UNLOCKED
    }

    private final MutableLiveData<VaultState> vaultState = new MutableLiveData<>(VaultState.LOCKED);
    private final MutableLiveData<List<PasswordEntry>> entriesList = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<MasterPasswordManager.RecoveryKeyPrompt> recoveryKeyPrompt = new MutableLiveData<>(null);
    private final MutableLiveData<String> errorMessage = new MutableLiveData<>(null);

    private final MasterPasswordManager masterManager;
    private final PasswordRepository repository;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private final Map<Long, PasswordCredentialPayload> decryptedPayloadCache = new HashMap<>();

    public PasswordHouseViewModel(@NonNull Application application) {
        super(application);
        this.masterManager = MasterPasswordManager.getInstance(application);
        this.repository = new PasswordRepositoryImpl(DatabaseHelper.getInstance(application));
    }

    public LiveData<VaultState> getVaultState() {
        return vaultState;
    }

    public LiveData<List<PasswordEntry>> getEntriesList() {
        return entriesList;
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
            if (!masterManager.isVaultInitialized()) {
                vaultState.postValue(VaultState.UNINITIALIZED);
            } else if (masterManager.isVaultUnlocked()) {
                vaultState.postValue(VaultState.UNLOCKED);
                loadEntriesInternal();
            } else {
                vaultState.postValue(VaultState.LOCKED);
            }
        });
    }

    public void setupVault(char[] masterPassword) {
        executor.execute(() -> {
            try {
                masterManager.setupVault(masterPassword);
                MasterPasswordManager.RecoveryKeyPrompt prompt = masterManager.consumePendingRecoveryKeyPrompt();
                if (prompt != null) {
                    recoveryKeyPrompt.postValue(prompt);
                }
                vaultState.postValue(VaultState.UNLOCKED);
                loadEntriesInternal();
            } catch (Exception e) {
                errorMessage.postValue("Setup failed: " + e.getMessage());
            }
        });
    }

    public void unlockVault(char[] masterPassword) {
        executor.execute(() -> {
            try {
                boolean success = masterManager.unlockVault(masterPassword);
                if (success) {
                    MasterPasswordManager.RecoveryKeyPrompt prompt = masterManager.consumePendingRecoveryKeyPrompt();
                    if (prompt != null) {
                        recoveryKeyPrompt.postValue(prompt);
                    }
                    vaultState.postValue(VaultState.UNLOCKED);
                    loadEntriesInternal();
                } else {
                    errorMessage.postValue("Invalid master password");
                    IntrusionCaptureManager.handleWrongPassword(getApplication());
                }
            } catch (Exception e) {
                errorMessage.postValue(e.getMessage());
            }
        });
    }

    public void unlockWithRecoveryKey(String recoveryKey, char[] newMasterPassword) {
        executor.execute(() -> {
            try {
                boolean success = masterManager.unlockWithRecoveryKey(recoveryKey, newMasterPassword);
                if (success) {
                    vaultState.postValue(VaultState.UNLOCKED);
                    loadEntriesInternal();
                } else {
                    errorMessage.postValue("Invalid recovery key");
                }
            } catch (Exception e) {
                errorMessage.postValue("Recovery failed: " + e.getMessage());
            }
        });
    }

    public void lockVault() {
        masterManager.lockVault();
        decryptedPayloadCache.clear();
        vaultState.setValue(VaultState.LOCKED);
    }

    public void saveCredential(long entryId, String title, String category, String username,
                               String password, String email, String websiteUrl,
                               String appPackageName, String notes, List<PasswordCustomField> customFields,
                               Runnable onSuccess) {
        if (!masterManager.isVaultUnlocked()) return;

        executor.execute(() -> {
            try {
                SecretKey activeKey = masterManager.getActiveVaultKey();
                PasswordCredentialPayload payload = new PasswordCredentialPayload(username, password, email, websiteUrl, appPackageName, notes, customFields);
                String jsonPayload = payload.toJsonString();

                PasswordCryptoEngine.EncryptedBlob blob = PasswordCryptoEngine.encrypt(jsonPayload, activeKey);

                long now = System.currentTimeMillis();
                PasswordEntry entry = new PasswordEntry(
                        entryId, title, username, blob.getCipherText(), new byte[0], blob.getIv(),
                        category != null ? category : "General", entryId > 0 ? 0 : now, now
                );

                boolean saved;
                if (entryId > 0) {
                    saved = repository.updateEntry(entry);
                } else {
                    long insertedId = repository.insertEntry(entry);
                    saved = insertedId > 0;
                }

                if (!saved) {
                    errorMessage.postValue("Error saving credential: database write failed.");
                    return;
                }

                loadEntriesInternal();
                if (onSuccess != null) onSuccess.run();
            } catch (Exception e) {
                errorMessage.postValue("Error saving credential: " + e.getMessage());
            }
        });
    }

    public void deleteCredential(long entryId, Runnable onSuccess) {
        executor.execute(() -> {
            try {
                boolean deleted = repository.deleteEntry(entryId);
                if (deleted) {
                    decryptedPayloadCache.remove(entryId);
                    loadEntriesInternal();
                    if (onSuccess != null) onSuccess.run();
                }
            } catch (Exception e) {
                errorMessage.postValue("Error deleting credential");
            }
        });
    }

    public PasswordCredentialPayload decryptPayloadForEntry(PasswordEntry entry) {
        if (entry == null || !masterManager.isVaultUnlocked()) return null;
        if (decryptedPayloadCache.containsKey(entry.getId())) {
            return decryptedPayloadCache.get(entry.getId());
        }

        try {
            SecretKey activeKey = masterManager.getActiveVaultKey();
            String json = PasswordCryptoEngine.decrypt(entry.getEncryptedPasswordBlob(), entry.getIv(), activeKey);
            PasswordCredentialPayload payload = PasswordCredentialPayload.fromJsonString(json);
            decryptedPayloadCache.put(entry.getId(), payload);
            return payload;
        } catch (Exception e) {
            return null;
        }
    }

    public void filterEntries(String query, String categoryFilter) {
        executor.execute(() -> {
            List<PasswordEntry> all = repository.getAllEntries();
            List<PasswordEntry> filtered = new ArrayList<>();

            String q = query != null ? query.toLowerCase(Locale.getDefault()).trim() : "";
            String cat = categoryFilter != null ? categoryFilter.trim() : "";

            for (PasswordEntry entry : all) {
                boolean matchCat = cat.isEmpty() || cat.equalsIgnoreCase("All") || cat.equalsIgnoreCase(entry.getCategory());
                boolean matchQuery = q.isEmpty() || entry.getTitle().toLowerCase(Locale.getDefault()).contains(q) ||
                        (entry.getUsername() != null && entry.getUsername().toLowerCase(Locale.getDefault()).contains(q));

                if (matchCat && matchQuery) {
                    filtered.add(entry);
                }
            }
            entriesList.postValue(filtered);
        });
    }

    public String generatePassword(int length, boolean upper, boolean lower, boolean digits, boolean symbols) {
        return PasswordGenerator.generatePassword(length, upper, lower, digits, symbols, true);
    }

    public PasswordStrengthAnalyzer.AnalysisResult analyzePassword(String pwd) {
        return PasswordStrengthAnalyzer.analyze(pwd);
    }

    public void exportBackup(Uri destinationUri, char[] backupPassphrase, Runnable onSuccess) {
        executor.execute(() -> {
            boolean success = PasswordBackupManager.exportVault(getApplication(), destinationUri, backupPassphrase, masterManager.getActiveVaultKey());
            if (success) {
                if (onSuccess != null) onSuccess.run();
            } else {
                errorMessage.postValue("Failed exporting backup");
            }
        });
    }

    public void importBackup(Uri sourceUri, char[] backupPassphrase, Runnable onSuccess) {
        executor.execute(() -> {
            boolean success = PasswordBackupManager.importVault(getApplication(), sourceUri, backupPassphrase, masterManager.getActiveVaultKey());
            if (success) {
                loadEntriesInternal();
                if (onSuccess != null) onSuccess.run();
            } else {
                errorMessage.postValue("Failed importing backup (check passphrase)");
            }
        });
    }

    private void loadEntriesInternal() {
        List<PasswordEntry> all = repository.getAllEntries();
        entriesList.postValue(all);
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        masterManager.lockVault();
        decryptedPayloadCache.clear();
        executor.shutdown();
    }
}
