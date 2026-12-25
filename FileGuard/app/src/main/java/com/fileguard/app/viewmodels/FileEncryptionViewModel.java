package com.fileguard.app.viewmodels;

import android.app.Application;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.security.fileencryption.CryptoOperationMode;
import com.fileguard.app.security.fileencryption.CryptoOperationState;
import com.fileguard.app.security.fileencryption.CryptoWorkflowHelper;
import com.fileguard.app.security.fileencryption.CryptoWorkflowSession;
import com.fileguard.app.security.fileencryption.DecryptionResult;
import com.fileguard.app.security.fileencryption.DecryptionStageResult;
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
 * ViewModel orchestrating the redesigned Encryption and Decryption workflows:
 *   - Independent source file state per mode (Encryption / Decryption)
 *   - Explicit CryptoOperationState lifecycle tracking
 *   - In-memory-only transient password storage (zeroed immediately after use/cancel)
 *   - Two-stage decryption authentication before destination selection
 *   - Duplicate-operation prevention
 */
public class FileEncryptionViewModel extends AndroidViewModel {

    private static final String TAG = "FileEncryptionViewModel";

    public static final class BatchCryptoResult {
        private final CryptoOperationMode mode;
        private final int totalCount;
        private final int successCount;
        private final int failedCount;
        private final boolean cancelled;
        private final String summaryMessage;

        public BatchCryptoResult(CryptoOperationMode mode, int totalCount, int successCount,
                                 int failedCount, boolean cancelled, String summaryMessage) {
            this.mode = mode;
            this.totalCount = totalCount;
            this.successCount = successCount;
            this.failedCount = failedCount;
            this.cancelled = cancelled;
            this.summaryMessage = summaryMessage != null ? summaryMessage : "";
        }

        public CryptoOperationMode getMode() { return mode; }
        public int getTotalCount() { return totalCount; }
        public int getSuccessCount() { return successCount; }
        public int getFailedCount() { return failedCount; }
        public boolean isCancelled() { return cancelled; }
        public String getSummaryMessage() { return summaryMessage; }
    }

    private final CryptoWorkflowSession encryptSession = new CryptoWorkflowSession();
    private final CryptoWorkflowSession decryptSession = new CryptoWorkflowSession();
    private final List<CryptoWorkflowSession.SelectedSource> encryptSelectedSources = new ArrayList<>();
    private final List<CryptoWorkflowSession.SelectedSource> decryptSelectedSources = new ArrayList<>();

    private final MutableLiveData<CryptoOperationMode> activeMode = new MutableLiveData<>(CryptoOperationMode.ENCRYPT);
    private final MutableLiveData<CryptoOperationState> currentState = new MutableLiveData<>(CryptoOperationState.NO_FILE_SELECTED);
    private final MutableLiveData<CryptoWorkflowSession.SelectedSource> selectedSource = new MutableLiveData<>(null);
    private final MutableLiveData<List<CryptoWorkflowSession.SelectedSource>> selectedSources = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<Boolean> isProcessing = new MutableLiveData<>(false);
    private final MutableLiveData<String> statusText = new MutableLiveData<>("No file selected");
    private final MutableLiveData<Integer> progressPercent = new MutableLiveData<>(0);

    private final MutableLiveData<EncryptionResult> lastEncryptionResult = new MutableLiveData<>(null);
    private final MutableLiveData<DecryptionResult> lastDecryptionResult = new MutableLiveData<>(null);
    private final MutableLiveData<BatchCryptoResult> lastBatchResult = new MutableLiveData<>(null);
    private final MutableLiveData<DecryptionStageResult> stageAuthEvent = new MutableLiveData<>(null);

    private final MutableLiveData<List<FileEncryptionHistoryItem>> historyList = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<Integer> encryptedFilesCount = new MutableLiveData<>(0);

    private final FileEncryptionRepositoryImpl repository;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final AtomicBoolean cancelFlag = new AtomicBoolean(false);

    // Transient in-memory secrets / staging (never persisted to Bundle or logs)
    private char[] pendingEncryptPassword;
    private char[] pendingDecryptPassword;
    private DecryptionStageResult pendingDecryptionStage;

    public FileEncryptionViewModel(@NonNull Application application) {
        super(application);
        DatabaseHelper dbHelper = DatabaseHelper.getInstance(application);
        this.repository = new FileEncryptionRepositoryImpl(dbHelper);
    }

    public LiveData<CryptoOperationMode> getActiveMode() {
        return activeMode;
    }

    public CryptoOperationMode getActiveModeValue() {
        CryptoOperationMode mode = activeMode.getValue();
        return mode != null ? mode : CryptoOperationMode.ENCRYPT;
    }

    public LiveData<CryptoOperationState> getCurrentState() {
        return currentState;
    }

    public LiveData<CryptoWorkflowSession.SelectedSource> getSelectedSource() {
        return selectedSource;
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

    public LiveData<DecryptionStageResult> getStageAuthEvent() {
        return stageAuthEvent;
    }

    public LiveData<List<FileEncryptionHistoryItem>> getHistoryList() {
        return historyList;
    }

    public LiveData<Integer> getEncryptedFilesCount() {
        return encryptedFilesCount;
    }

    public void consumeEncryptionResult() {
        lastEncryptionResult.setValue(null);
    }

    public void consumeDecryptionResult() {
        lastDecryptionResult.setValue(null);
    }

    public LiveData<List<CryptoWorkflowSession.SelectedSource>> getSelectedSources() {
        return selectedSources;
    }

    public LiveData<BatchCryptoResult> getLastBatchResult() {
        return lastBatchResult;
    }

    public void consumeBatchResult() {
        lastBatchResult.setValue(null);
    }

    public void consumeStageAuthEvent() {
        stageAuthEvent.setValue(null);
    }

    private CryptoWorkflowSession getSession(CryptoOperationMode mode) {
        return mode == CryptoOperationMode.DECRYPT ? decryptSession : encryptSession;
    }

    private List<CryptoWorkflowSession.SelectedSource> getSourcesList(CryptoOperationMode mode) {
        return mode == CryptoOperationMode.DECRYPT ? decryptSelectedSources : encryptSelectedSources;
    }

    public List<CryptoWorkflowSession.SelectedSource> getActiveSelectedSourcesValue() {
        return new ArrayList<>(getSourcesList(getActiveModeValue()));
    }

    public boolean isBatchModeActive() {
        return getSourcesList(getActiveModeValue()).size() > 1;
    }

    private CryptoWorkflowSession getActiveSession() {
        return getSession(getActiveModeValue());
    }

    public void setActiveMode(CryptoOperationMode mode) {
        if (mode == null) return;
        if (Boolean.TRUE.equals(isProcessing.getValue())) return;
        activeMode.setValue(mode);
        syncLiveDataFromSession(getSession(mode));
        selectedSources.postValue(new ArrayList<>(getSourcesList(mode)));
    }

    private void syncLiveDataFromSession(CryptoWorkflowSession session) {
        CryptoOperationMode mode = (session == decryptSession) ? CryptoOperationMode.DECRYPT : CryptoOperationMode.ENCRYPT;
        selectedSource.postValue(session.getSelectedSource());
        selectedSources.postValue(new ArrayList<>(getSourcesList(mode)));
        currentState.postValue(session.getState());
        statusText.postValue(session.getStatusMessage());
        isProcessing.postValue(session.isProcessing());
    }

    private void syncLiveDataFromSessionImmediate(CryptoWorkflowSession session) {
        CryptoOperationMode mode = (session == decryptSession) ? CryptoOperationMode.DECRYPT : CryptoOperationMode.ENCRYPT;
        selectedSource.setValue(session.getSelectedSource());
        selectedSources.setValue(new ArrayList<>(getSourcesList(mode)));
        currentState.setValue(session.getState());
        statusText.setValue(session.getStatusMessage());
        isProcessing.setValue(session.isProcessing());
    }

    public CryptoWorkflowHelper.ValidationResult selectSourceFile(CryptoOperationMode mode,
                                                                    CryptoWorkflowSession.SelectedSource source,
                                                                    boolean exists,
                                                                    boolean canRead) {
        CryptoWorkflowSession session = getSession(mode);
        if (mode == CryptoOperationMode.DECRYPT) {
            clearPendingDecryptionStage();
            clearPendingDecryptPassword();
        } else {
            clearPendingEncryptPassword();
        }
        List<CryptoWorkflowSession.SelectedSource> list = getSourcesList(mode);
        list.clear();
        CryptoWorkflowHelper.ValidationResult result = session.selectSource(source, exists, canRead);
        if (result.isValid() && source != null) {
            list.add(source);
        }
        if (mode == getActiveModeValue()) {
            syncLiveDataFromSessionImmediate(session);
        }
        return result;
    }

    public void setSelectedSources(CryptoOperationMode mode, List<CryptoWorkflowSession.SelectedSource> sources) {
        if (mode == null) return;
        CryptoWorkflowSession session = getSession(mode);
        if (mode == CryptoOperationMode.DECRYPT) {
            clearPendingDecryptionStage();
            clearPendingDecryptPassword();
        } else {
            clearPendingEncryptPassword();
        }
        List<CryptoWorkflowSession.SelectedSource> list = getSourcesList(mode);
        list.clear();
        if (sources != null) {
            for (CryptoWorkflowSession.SelectedSource src : sources) {
                if (src != null && !src.isDirectory() && !src.getUriString().isEmpty()) {
                    list.add(src);
                }
            }
        }
        if (!list.isEmpty()) {
            session.selectSource(list.get(0), true, true);
        } else {
            session.clearSelection();
        }
        if (mode == getActiveModeValue()) {
            syncLiveDataFromSessionImmediate(session);
        }
    }

    public void removeSelectedSource(int index) {
        CryptoOperationMode mode = getActiveModeValue();
        List<CryptoWorkflowSession.SelectedSource> list = getSourcesList(mode);
        if (index < 0 || index >= list.size()) return;
        list.remove(index);
        CryptoWorkflowSession session = getSession(mode);
        if (list.isEmpty()) {
            session.clearSelection();
        } else {
            session.selectSource(list.get(0), true, true);
        }
        syncLiveDataFromSessionImmediate(session);
    }

    public void clearSelectedSources() {
        CryptoOperationMode mode = getActiveModeValue();
        getSourcesList(mode).clear();
        if (mode == CryptoOperationMode.ENCRYPT) {
            clearPendingEncryptPassword();
        } else {
            clearPendingDecryptPassword();
            clearPendingDecryptionStage();
        }
        CryptoWorkflowSession session = getSession(mode);
        session.clearSelection();
        syncLiveDataFromSessionImmediate(session);
    }

    public CryptoWorkflowHelper.ValidationResult requestStartActiveOperation() {
        CryptoOperationMode mode = getActiveModeValue();
        CryptoWorkflowSession session = getSession(mode);
        CryptoWorkflowHelper.ValidationResult res = session.requestOperationStart(mode);
        syncLiveDataFromSessionImmediate(session);
        return res;
    }

    public void onPasswordDialogCancelled() {
        CryptoOperationMode mode = getActiveModeValue();
        CryptoWorkflowSession session = getSession(mode);
        if (mode == CryptoOperationMode.ENCRYPT) {
            clearPendingEncryptPassword();
        } else {
            clearPendingDecryptionStage();
        }
        session.onCancelled("Cancelled");
        syncLiveDataFromSessionImmediate(session);
        // Keep the selected file ready so user can tap Encrypt/Decrypt again immediately
        session.resetToSelectionStateIfReady();
        selectedSource.setValue(session.getSelectedSource());
    }

    public void storePendingEncryptPassword(char[] password) {
        clearPendingEncryptPassword();
        if (password != null) {
            this.pendingEncryptPassword = password.clone();
        }
        CryptoWorkflowSession session = encryptSession;
        String sourceName = session.getSelectedSource() != null ? session.getSelectedSource().getName() : "file";
        String proposed = CryptoWorkflowHelper.buildProposedEncryptedFileName(sourceName, null);
        session.onPasswordConfirmed(proposed);
        if (getActiveModeValue() == CryptoOperationMode.ENCRYPT) {
            syncLiveDataFromSessionImmediate(session);
        }
    }

    public void storePendingDecryptPassword(char[] password) {
        clearPendingDecryptPassword();
        if (password != null) {
            this.pendingDecryptPassword = password.clone();
        }
        CryptoWorkflowSession session = decryptSession;
        String sourceName = session.getSelectedSource() != null ? session.getSelectedSource().getName() : "files";
        session.onPasswordConfirmed(sourceName);
        if (getActiveModeValue() == CryptoOperationMode.DECRYPT) {
            syncLiveDataFromSessionImmediate(session);
        }
    }

    public boolean hasPendingDecryptPassword() {
        return pendingDecryptPassword != null && pendingDecryptPassword.length > 0;
    }

    public void clearPendingDecryptPassword() {
        if (pendingDecryptPassword != null) {
            CryptoWorkflowHelper.zeroCharArray(pendingDecryptPassword);
            pendingDecryptPassword = null;
        }
    }

    public boolean hasPendingEncryptPassword() {
        return pendingEncryptPassword != null && pendingEncryptPassword.length > 0;
    }

    @Nullable
    public DecryptionStageResult getPendingDecryptionStage() {
        return pendingDecryptionStage;
    }

    public String getProposedOutputFilenameForActiveMode() {
        CryptoWorkflowSession session = getActiveSession();
        if (getActiveModeValue() == CryptoOperationMode.ENCRYPT) {
            String src = session.getSelectedSource() != null ? session.getSelectedSource().getName() : "file";
            return CryptoWorkflowHelper.buildProposedEncryptedFileName(src, null);
        } else {
            String src = session.getSelectedSource() != null ? session.getSelectedSource().getName() : "file";
            String orig = pendingDecryptionStage != null ? pendingDecryptionStage.getOriginalFilename() : null;
            return CryptoWorkflowHelper.buildProposedDecryptedFileName(orig, src, null);
        }
    }

    public void onDestinationSelectionCancelled() {
        CryptoOperationMode mode = getActiveModeValue();
        CryptoWorkflowSession session = getSession(mode);
        if (mode == CryptoOperationMode.ENCRYPT) {
            clearPendingEncryptPassword();
        } else {
            clearPendingDecryptionStage();
        }
        session.onCancelled("Destination selection cancelled");
        syncLiveDataFromSessionImmediate(session);
        // Preserve selected source file!
        session.resetToSelectionStateIfReady();
        selectedSource.setValue(session.getSelectedSource());
    }

    public void onDestinationSelected(String destUri, String destPath, String outputName) {
        CryptoWorkflowSession session = getActiveSession();
        session.onDestinationSelected(destUri, destPath, outputName);
        syncLiveDataFromSessionImmediate(session);
    }

    /**
     * Encrypts the selected source file using the held in-memory password into the confirmed destination.
     */
    public boolean startPendingEncryption(Uri destFolderUri, String customOutputName, boolean overwriteExisting) {
        CryptoWorkflowSession session = encryptSession;
        CryptoWorkflowSession.SelectedSource src = session.getSelectedSource();
        if (src == null || src.getUriString().isEmpty() || !hasPendingEncryptPassword()) {
            session.onFailure("Missing source file or password. Please try again.");
            syncLiveDataFromSessionImmediate(session);
            clearPendingEncryptPassword();
            return false;
        }
        if (!session.tryStartProcessing("Encrypting file using AES-256-GCM...")) {
            return false;
        }

        final char[] passwordCopy = pendingEncryptPassword.clone();
        clearPendingEncryptPassword();

        cancelFlag.set(false);
        progressPercent.setValue(0);
        syncLiveDataFromSessionImmediate(session);

        Uri sourceUri = Uri.parse(src.getUriString());
        executor.execute(() -> {
            try {
                EncryptionResult result = FileEncryptionManager.encryptFile(
                        getApplication(), sourceUri, destFolderUri, customOutputName, overwriteExisting,
                        true, passwordCopy, cancelFlag,
                        (bytesProcessed, totalBytes) -> {
                            if (totalBytes > 0) {
                                int pct = (int) Math.min(100, (bytesProcessed * 100.0) / totalBytes);
                                progressPercent.postValue(pct);
                            }
                        }
                );

                if (cancelFlag.get()) {
                    session.onCancelled("Encryption cancelled");
                } else if (result.isSuccess()) {
                    session.onSuccess("Encryption completed: " + result.getDestinationName());
                } else {
                    session.onFailure(result.getErrorMessage().isEmpty() ? "Encryption failed" : result.getErrorMessage());
                }

                lastEncryptionResult.postValue(result);
                if (getActiveModeValue() == CryptoOperationMode.ENCRYPT) {
                    syncLiveDataFromSession(session);
                }
                loadHistory();
            } finally {
                CryptoWorkflowHelper.zeroCharArray(passwordCopy);
            }
        });
        return true;
    }

    /**
     * Stage 1 of Decryption: validates the encrypted binary format and password,
     * verifying AES-256-GCM authentication into private cache staging before opening destination browser.
     */
    public boolean startDecryptionValidation(char[] password) {
        CryptoWorkflowSession session = decryptSession;
        CryptoWorkflowSession.SelectedSource src = session.getSelectedSource();
        if (src == null || src.getUriString().isEmpty() || password == null || password.length == 0) {
            CryptoWorkflowHelper.zeroCharArray(password);
            session.onFailure("Please select a file and enter the decryption password.");
            syncLiveDataFromSessionImmediate(session);
            return false;
        }

        clearPendingDecryptionStage();
        if (!session.tryStartProcessing("Verifying encrypted file and password...")) {
            CryptoWorkflowHelper.zeroCharArray(password);
            return false;
        }

        final char[] passwordCopy = password.clone();
        CryptoWorkflowHelper.zeroCharArray(password);

        cancelFlag.set(false);
        progressPercent.setValue(0);
        syncLiveDataFromSessionImmediate(session);

        Uri sourceUri = Uri.parse(src.getUriString());
        executor.execute(() -> {
            try {
                DecryptionStageResult stageResult = FileDecryptionManager.stageAndAuthenticate(
                        getApplication(), sourceUri, passwordCopy, cancelFlag,
                        (bytesProcessed, totalBytes) -> {
                            if (totalBytes > 0) {
                                int pct = (int) Math.min(100, (bytesProcessed * 100.0) / totalBytes);
                                progressPercent.postValue(pct);
                            }
                        }
                );

                if (stageResult.isCancelled() || cancelFlag.get()) {
                    FileDecryptionManager.cleanTemp(stageResult.getStagedFile());
                    session.onCancelled("Decryption cancelled");
                } else if (stageResult.isSuccess()) {
                    pendingDecryptionStage = stageResult;
                    session.onDecryptionAuthenticated(stageResult.getOriginalFilename());
                } else {
                    FileDecryptionManager.cleanTemp(stageResult.getStagedFile());
                    session.onFailure(stageResult.getErrorMessage().isEmpty()
                            ? "Decryption failed: invalid password or file format."
                            : stageResult.getErrorMessage());
                }

                if (getActiveModeValue() == CryptoOperationMode.DECRYPT) {
                    syncLiveDataFromSession(session);
                }
                stageAuthEvent.postValue(stageResult);
            } finally {
                CryptoWorkflowHelper.zeroCharArray(passwordCopy);
            }
        });
        return true;
    }

    /**
     * Stage 2 of Decryption: publishes the already-authenticated private temp file to the
     * confirmed destination folder.
     */
    public boolean startPublishStagedDecryption(Uri destFolderUri, String customOutputName, boolean overwriteExisting) {
        CryptoWorkflowSession session = decryptSession;
        DecryptionStageResult stage = pendingDecryptionStage;
        if (stage == null || !stage.isSuccess()) {
            session.onFailure("No verified decrypted data available. Please try again.");
            syncLiveDataFromSessionImmediate(session);
            return false;
        }
        if (!session.tryStartProcessing("Saving decrypted file...")) {
            return false;
        }

        cancelFlag.set(false);
        progressPercent.setValue(0);
        syncLiveDataFromSessionImmediate(session);

        executor.execute(() -> {
            DecryptionResult result = FileDecryptionManager.publishStagedDecryption(
                    getApplication(), stage, destFolderUri, customOutputName, overwriteExisting, cancelFlag
            );

            if (result.isSuccess() || cancelFlag.get()) {
                pendingDecryptionStage = null;
                FileDecryptionManager.cleanTemp(stage.getStagedFile());
            }

            if (cancelFlag.get()) {
                session.onCancelled("Decryption cancelled");
            } else if (result.isSuccess()) {
                session.onSuccess("Decryption completed: " + result.getOriginalFilename());
            } else {
                session.onFailure(result.getErrorMessage().isEmpty() ? "Failed saving decrypted file" : result.getErrorMessage());
            }

            lastDecryptionResult.postValue(result);
            if (getActiveModeValue() == CryptoOperationMode.DECRYPT) {
                syncLiveDataFromSession(session);
            }
            loadHistory();
        });
        return true;
    }

    /**
     * Encrypts multiple selected files sequentially with per-file and overall progress,
     * rejecting any already-encrypted file and auto-renaming collisions safely.
     */
    public boolean startBatchEncryption(Uri destFolderUri) {
        final List<CryptoWorkflowSession.SelectedSource> batch = new ArrayList<>(encryptSelectedSources);
        CryptoWorkflowSession session = encryptSession;
        if (batch.isEmpty() || !hasPendingEncryptPassword()) {
            session.onFailure("Missing selected files or password.");
            syncLiveDataFromSessionImmediate(session);
            clearPendingEncryptPassword();
            return false;
        }
        if (!session.tryStartProcessing("Encrypting 1 of " + batch.size() + "...")) {
            return false;
        }

        final char[] passwordCopy = pendingEncryptPassword.clone();
        clearPendingEncryptPassword();
        cancelFlag.set(false);
        progressPercent.setValue(0);
        syncLiveDataFromSessionImmediate(session);

        executor.execute(() -> {
            int success = 0;
            int failed = 0;
            int originalsNotDeleted = 0;
            List<String> failedDetails = new ArrayList<>();
            java.io.File destDir = "file".equalsIgnoreCase(destFolderUri.getScheme()) && destFolderUri.getPath() != null
                    ? new java.io.File(destFolderUri.getPath())
                    : null;

            try {
                for (int i = 0; i < batch.size(); i++) {
                    if (cancelFlag.get()) break;
                    CryptoWorkflowSession.SelectedSource src = batch.get(i);
                    final int idx = i;
                    final int total = batch.size();
                    Uri srcUri = Uri.parse(src.getUriString());

                    statusText.postValue("Encrypting " + (idx + 1) + " of " + total + ": " + src.getName());

                    if (FileEncryptionManager.isAlreadyEncryptedFile(getApplication(), srcUri, src.getName())) {
                        failed++;
                        failedDetails.add(src.getName() + " (already encrypted)");
                        continue;
                    }

                    String outName = CryptoWorkflowHelper.buildProposedEncryptedFileName(src.getName(), null);
                    if (FileEncryptionManager.outputExists(getApplication(), destFolderUri, outName)) {
                        outName = CryptoWorkflowHelper.suggestRenamedFileName(outName, destDir);
                    }

                    EncryptionResult res = FileEncryptionManager.encryptFile(
                            getApplication(), srcUri, destFolderUri, outName, false, true,
                            passwordCopy, cancelFlag,
                            (bytesProcessed, totalBytes) -> {
                                int filePct = totalBytes > 0 ? (int) Math.min(100, (bytesProcessed * 100.0) / totalBytes) : 0;
                                int overallPct = (int) Math.min(100, ((idx * 100.0) + filePct) / total);
                                progressPercent.postValue(overallPct);
                                statusText.postValue("Encrypting " + (idx + 1) + " of " + total + ": " + src.getName() + " (" + filePct + "%)");
                            }
                    );

                    if (res.isSuccess()) {
                        success++;
                        if (!res.isOriginalDeleted()) {
                            originalsNotDeleted++;
                        }
                    } else if (cancelFlag.get()) {
                        break;
                    } else {
                        failed++;
                        failedDetails.add(src.getName() + " (" + res.getErrorMessage() + ")");
                    }
                }

                boolean cancelled = cancelFlag.get();
                StringBuilder summary = new StringBuilder();
                summary.append("Encrypted ").append(success).append(" of ").append(batch.size()).append(" files (.fgenc).");
                if (failed > 0) {
                    summary.append("\n\nFailed/Skipped (").append(failed).append("):");
                    for (String d : failedDetails) {
                        summary.append("\n• ").append(d);
                    }
                }
                if (cancelled) {
                    summary.append("\n\nOperation was cancelled.");
                    session.onCancelled(summary.toString());
                } else if (failed == 0 && originalsNotDeleted == 0) {
                    summary.append("\n\nOriginal source files were deleted.");
                    session.onSuccess("Encrypted " + success + " files.");
                } else if (success > 0) {
                    if (originalsNotDeleted > 0) {
                        summary.append("\n\nNote: ").append(originalsNotDeleted).append(" original file(s) could not be deleted.");
                    }
                    session.onSuccess("Encrypted " + success + " files (" + failed + " skipped/failed).");
                } else {
                    session.onFailure("Encryption failed for all selected files.");
                }

                lastBatchResult.postValue(new BatchCryptoResult(
                        CryptoOperationMode.ENCRYPT, batch.size(), success, failed, cancelled, summary.toString()
                ));
                if (getActiveModeValue() == CryptoOperationMode.ENCRYPT) {
                    syncLiveDataFromSession(session);
                }
                loadHistory();
            } finally {
                CryptoWorkflowHelper.zeroCharArray(passwordCopy);
            }
        });
        return true;
    }

    /**
     * Decrypts multiple selected files sequentially with per-file and overall progress,
     * preserving the staging safety rule for every file.
     */
    public boolean startBatchDecryption(Uri destFolderUri) {
        final List<CryptoWorkflowSession.SelectedSource> batch = new ArrayList<>(decryptSelectedSources);
        CryptoWorkflowSession session = decryptSession;
        if (batch.isEmpty() || !hasPendingDecryptPassword()) {
            session.onFailure("Missing selected files or password.");
            syncLiveDataFromSessionImmediate(session);
            clearPendingDecryptPassword();
            return false;
        }
        if (!session.tryStartProcessing("Decrypting 1 of " + batch.size() + "...")) {
            return false;
        }

        final char[] passwordCopy = pendingDecryptPassword.clone();
        clearPendingDecryptPassword();
        cancelFlag.set(false);
        progressPercent.setValue(0);
        syncLiveDataFromSessionImmediate(session);

        executor.execute(() -> {
            int success = 0;
            int failed = 0;
            List<String> failedDetails = new ArrayList<>();
            java.io.File destDir = "file".equalsIgnoreCase(destFolderUri.getScheme()) && destFolderUri.getPath() != null
                    ? new java.io.File(destFolderUri.getPath())
                    : null;

            try {
                for (int i = 0; i < batch.size(); i++) {
                    if (cancelFlag.get()) break;
                    CryptoWorkflowSession.SelectedSource src = batch.get(i);
                    final int idx = i;
                    final int total = batch.size();
                    Uri srcUri = Uri.parse(src.getUriString());

                    statusText.postValue("Decrypting " + (idx + 1) + " of " + total + ": " + src.getName());

                    DecryptionStageResult stage = FileDecryptionManager.stageAndAuthenticate(
                            getApplication(), srcUri, passwordCopy, cancelFlag,
                            (bytesProcessed, totalBytes) -> {
                                int filePct = totalBytes > 0 ? (int) Math.min(100, (bytesProcessed * 100.0) / totalBytes) : 0;
                                int overallPct = (int) Math.min(100, ((idx * 100.0) + filePct) / total);
                                progressPercent.postValue(overallPct);
                                statusText.postValue("Decrypting " + (idx + 1) + " of " + total + ": " + src.getName() + " (" + filePct + "%)");
                            }
                    );

                    if (stage.isCancelled() || cancelFlag.get()) {
                        FileDecryptionManager.cleanTemp(stage.getStagedFile());
                        break;
                    }
                    if (!stage.isSuccess()) {
                        FileDecryptionManager.cleanTemp(stage.getStagedFile());
                        failed++;
                        failedDetails.add(src.getName() + " (" + stage.getErrorMessage() + ")");
                        continue;
                    }

                    String outName = CryptoWorkflowHelper.buildProposedDecryptedFileName(
                            stage.getOriginalFilename(), src.getName(), null
                    );
                    if (FileEncryptionManager.outputExists(getApplication(), destFolderUri, outName)) {
                        outName = CryptoWorkflowHelper.suggestRenamedFileName(outName, destDir);
                    }

                    DecryptionResult res = FileDecryptionManager.publishStagedDecryption(
                            getApplication(), stage, destFolderUri, outName, false, cancelFlag
                    );
                    FileDecryptionManager.cleanTemp(stage.getStagedFile());

                    if (res.isSuccess()) {
                        success++;
                    } else if (cancelFlag.get()) {
                        break;
                    } else {
                        failed++;
                        failedDetails.add(src.getName() + " (" + res.getErrorMessage() + ")");
                    }
                }

                boolean cancelled = cancelFlag.get();
                StringBuilder summary = new StringBuilder();
                summary.append("Decrypted ").append(success).append(" of ").append(batch.size()).append(" files.");
                if (failed > 0) {
                    summary.append("\n\nFailed (").append(failed).append("):");
                    for (String d : failedDetails) {
                        summary.append("\n• ").append(d);
                    }
                }
                if (cancelled) {
                    summary.append("\n\nOperation was cancelled.");
                    session.onCancelled(summary.toString());
                } else if (failed == 0) {
                    summary.append("\n\nOriginal encrypted files were preserved.");
                    session.onSuccess("Decrypted " + success + " files.");
                } else if (success > 0) {
                    session.onSuccess("Decrypted " + success + " files (" + failed + " failed).");
                } else {
                    session.onFailure("Decryption failed for all selected files.");
                }

                lastBatchResult.postValue(new BatchCryptoResult(
                        CryptoOperationMode.DECRYPT, batch.size(), success, failed, cancelled, summary.toString()
                ));
                if (getActiveModeValue() == CryptoOperationMode.DECRYPT) {
                    syncLiveDataFromSession(session);
                }
                loadHistory();
            } finally {
                CryptoWorkflowHelper.zeroCharArray(passwordCopy);
            }
        });
        return true;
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

    public void cancelOperation() {
        cancelFlag.set(true);
        statusText.setValue("Cancelling operation...");
    }

    public void clearPendingEncryptPassword() {
        if (pendingEncryptPassword != null) {
            CryptoWorkflowHelper.zeroCharArray(pendingEncryptPassword);
            pendingEncryptPassword = null;
        }
    }

    public void clearPendingDecryptionStage() {
        if (pendingDecryptionStage != null) {
            FileDecryptionManager.cleanTemp(pendingDecryptionStage.getStagedFile());
            pendingDecryptionStage = null;
        }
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
        clearPendingEncryptPassword();
        clearPendingDecryptPassword();
        clearPendingDecryptionStage();
        executor.shutdown();
    }
}
