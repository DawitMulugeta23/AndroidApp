package com.fileguard.app.fragments;

import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.fileguard.app.R;
import com.fileguard.app.adapters.FileEncryptionHistoryAdapter;
import com.fileguard.app.models.FileBrowserMode;
import com.fileguard.app.security.fileencryption.CryptoOperationMode;
import com.fileguard.app.security.fileencryption.CryptoOperationState;
import com.fileguard.app.security.fileencryption.CryptoWorkflowHelper;
import com.fileguard.app.security.fileencryption.CryptoWorkflowSession;
import com.fileguard.app.security.fileencryption.FileEncryptionHistoryItem;
import com.fileguard.app.security.fileencryption.FileEncryptionManager;
import com.fileguard.app.storage.StorageStatsHelper;
import com.fileguard.app.utils.AppLogger;
import com.fileguard.app.vault.LockedItemsStore;
import com.fileguard.app.vault.PhysicalVaultManager;
import com.fileguard.app.security.IntrusionCaptureManager;
import com.fileguard.app.viewmodels.FileEncryptionViewModel;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Encryption and Decryption screen featuring:
 *   - Encryption tab: displays ONLY successfully encrypted files (selectable to decrypt)
 *   - Decryption tab: displays ONLY successfully decrypted files (selectable to encrypt)
 *   - Crisp rectangle selection checkboxes with active border and soft tint
 *   - Single or multiple file selection (across folders and SD cards)
 *   - Pinned bottom action buttons (Select File + Encrypt / Decrypt)
 *   - Per-file and overall batch progress tracking
 *   - Already-encrypted guard showing an error Toast if re-encryption is attempted
 */
public class FileEncryptionFragment extends BaseFragment {

    private static final String ARG_INITIAL_MODE = "arg_initial_mode";
    private static final String ARG_PRE_SELECTED_URI = "arg_pre_selected_uri";
    private static final String ARG_PRE_SELECTED_PATH = "arg_pre_selected_path";
    private static final String ARG_PRE_SELECTED_NAME = "arg_pre_selected_name";
    private static final String ARG_PRE_SELECTED_LOCATION = "arg_pre_selected_location";
    private static final String ARG_PRE_SELECTED_SIZE = "arg_pre_selected_size";
    private static final String ARG_PRE_SELECTED_MIME = "arg_pre_selected_mime";

    private static final String REQ_SOURCE_FILE = "req_crypto_source_file";
    private static final String REQ_DEST_FOLDER = "req_crypto_dest_folder";

    private FileEncryptionViewModel viewModel;
    private FileEncryptionHistoryAdapter historyAdapter;
    private List<FileEncryptionHistoryItem> cachedAllHistory = new ArrayList<>();
    private CryptoOperationMode lastRenderedMode = null;

    private MaterialToolbar toolbar;
    private TabLayout tabLayout;
    private ImageView ivSelectedIcon;
    private TextView tvSelectedFileLabel;
    private TextView tvSelectedFileName;
    private TextView tvSelectedFileLocation;
    private TextView tvSelectedFileMeta;
    private TextView tvWorkflowState;
    private TextView tvStatusText;
    private MaterialButton btnClearSelected;
    private LinearLayout layoutSelectedFilesList;

    private TextView tvHistorySectionTitle;
    private TextView tvHistoryCountChip;
    private MaterialButton btnHistoryAction;
    private TextView tvHistoryEmpty;
    private RecyclerView rvCryptoHistory;

    private MaterialButton btnSelectFile;
    private MaterialButton btnPrimaryAction;

    private AlertDialog progressDialog;
    private TextView tvProgressTitle;
    private TextView tvProgressPhase;
    private TextView tvProgressMessage;
    private LinearProgressIndicator progressDialogBar;
    private TextView tvProgressPercent;

    private AlertDialog activeDialog;
    private LockedItemsStore lockedItemsStore;
    private View nestedCryptoContent;
    private View vaultTab;
    private LinearLayout vaultItems;
    private TextView vaultEmpty;
    private boolean preSelectionApplied = false;

    public static FileEncryptionFragment newInstance(CryptoOperationMode initialMode,
                                                     String uriString,
                                                     String path,
                                                     String name,
                                                     String location,
                                                     long sizeBytes,
                                                     String mimeType) {
        FileEncryptionFragment fragment = new FileEncryptionFragment();
        Bundle args = new Bundle();
        args.putString(ARG_INITIAL_MODE, initialMode != null ? initialMode.name() : CryptoOperationMode.ENCRYPT.name());
        args.putString(ARG_PRE_SELECTED_URI, uriString);
        args.putString(ARG_PRE_SELECTED_PATH, path);
        args.putString(ARG_PRE_SELECTED_NAME, name);
        args.putString(ARG_PRE_SELECTED_LOCATION, location);
        args.putLong(ARG_PRE_SELECTED_SIZE, sizeBytes);
        args.putString(ARG_PRE_SELECTED_MIME, mimeType);
        fragment.setArguments(args);
        return fragment;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_file_encryption, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        viewModel = new ViewModelProvider(this).get(FileEncryptionViewModel.class);

        initViews(view);
        registerBrowserResultListeners();
        setupListeners();
        observeViewModel();
        applyInitialArgumentsIfNeeded();
        viewModel.loadHistory();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (viewModel != null) {
            viewModel.loadHistory();
        }
        if (tabLayout != null && tabLayout.getSelectedTabPosition() == 2) {
            renderVaultItems();
        }
    }

    private void initViews(View view) {
        toolbar = view.findViewById(R.id.encryption_toolbar);
        tabLayout = null;
        nestedCryptoContent = view.findViewById(R.id.nested_crypto_content);
        vaultTab = view.findViewById(R.id.layout_vault_tab);
        vaultItems = view.findViewById(R.id.layout_vault_items);
        vaultEmpty = view.findViewById(R.id.tv_vault_empty);
        lockedItemsStore = new LockedItemsStore(requireContext());
        ivSelectedIcon = view.findViewById(R.id.iv_selected_file_icon);
        tvSelectedFileLabel = view.findViewById(R.id.tv_selected_file_label);
        tvSelectedFileName = view.findViewById(R.id.tv_selected_file_name);
        tvSelectedFileLocation = view.findViewById(R.id.tv_selected_file_location);
        tvSelectedFileMeta = view.findViewById(R.id.tv_selected_file_meta);
        tvWorkflowState = view.findViewById(R.id.tv_workflow_state);
        tvStatusText = view.findViewById(R.id.tv_crypto_status);
        btnClearSelected = view.findViewById(R.id.btn_clear_selected);
        layoutSelectedFilesList = view.findViewById(R.id.layout_selected_files_list);

        tvHistorySectionTitle = view.findViewById(R.id.tv_history_section_title);
        tvHistoryCountChip = view.findViewById(R.id.tv_history_count_chip);
        btnHistoryAction = view.findViewById(R.id.btn_history_action);
        tvHistoryEmpty = view.findViewById(R.id.tv_history_empty);
        rvCryptoHistory = view.findViewById(R.id.rv_crypto_history);

        btnSelectFile = view.findViewById(R.id.btn_select_file);
        btnPrimaryAction = view.findViewById(R.id.btn_primary_action);

        if (rvCryptoHistory != null && getContext() != null) {
            historyAdapter = new FileEncryptionHistoryAdapter();
            historyAdapter.setSelectionListener(this::updateHistoryActionButton);
            rvCryptoHistory.setLayoutManager(new LinearLayoutManager(getContext()));
            rvCryptoHistory.setAdapter(historyAdapter);
        }

        if (toolbar != null) {
            toolbar.setNavigationIcon(null);
        }
    }

    private void applyInitialArgumentsIfNeeded() {
        if (preSelectionApplied) return;
        preSelectionApplied = true;

        Bundle args = getArguments();
        if (args == null) return;

        String modeName = args.getString(ARG_INITIAL_MODE, CryptoOperationMode.ENCRYPT.name());
        CryptoOperationMode mode = CryptoOperationMode.ENCRYPT;
        try {
            mode = CryptoOperationMode.valueOf(modeName);
        } catch (IllegalArgumentException ignored) {
        }

        viewModel.setActiveMode(mode);
        if (tabLayout != null) {
            int tabIndex = (mode == CryptoOperationMode.DECRYPT) ? 1 : 0;
            TabLayout.Tab tab = tabLayout.getTabAt(tabIndex);
            if (tab != null && !tab.isSelected()) {
                tab.select();
            }
        }

        String uriStr = args.getString(ARG_PRE_SELECTED_URI, "");
        String path = args.getString(ARG_PRE_SELECTED_PATH, "");
        String name = args.getString(ARG_PRE_SELECTED_NAME, "");
        String loc = args.getString(ARG_PRE_SELECTED_LOCATION, "");
        long size = args.getLong(ARG_PRE_SELECTED_SIZE, 0L);
        String mime = args.getString(ARG_PRE_SELECTED_MIME, "application/octet-stream");

        if (uriStr != null && !uriStr.isEmpty() && name != null && !name.isEmpty()) {
            if (mode == CryptoOperationMode.ENCRYPT && getContext() != null
                    && FileEncryptionManager.isAlreadyEncryptedFile(getContext(), Uri.parse(uriStr), name)) {
                Toast.makeText(getContext(),
                        "'" + name + "' is already encrypted and cannot be encrypted again.",
                        Toast.LENGTH_LONG).show();
                return;
            }

            boolean exists = true;
            boolean canRead = true;
            boolean isDir = false;
            if (path != null && !path.isEmpty() && uriStr.startsWith("file:")) {
                File f = new File(path);
                exists = f.exists();
                isDir = f.isDirectory();
                canRead = f.canRead();
            }
            CryptoWorkflowSession.SelectedSource source = new CryptoWorkflowSession.SelectedSource(
                    name, loc, uriStr, path, size, mime, isDir
            );
            viewModel.selectSourceFile(mode, source, exists, canRead);
        }
    }

    private void registerBrowserResultListeners() {
        getParentFragmentManager().setFragmentResultListener(REQ_SOURCE_FILE, getViewLifecycleOwner(), (key, bundle) -> {
            if (bundle.getBoolean(FileBrowserFragment.RESULT_CANCELLED, false)) {
                return;
            }
            CryptoOperationMode activeMode = viewModel.getActiveModeValue();

            ArrayList<String> uris = bundle.getStringArrayList(FileBrowserFragment.RESULT_SELECTED_URIS);
            if (uris != null && !uris.isEmpty()) {
                ArrayList<String> paths = bundle.getStringArrayList(FileBrowserFragment.RESULT_SELECTED_PATHS);
                ArrayList<String> names = bundle.getStringArrayList(FileBrowserFragment.RESULT_SELECTED_NAMES);
                ArrayList<String> locations = bundle.getStringArrayList(FileBrowserFragment.RESULT_SELECTED_LOCATIONS);
                long[] sizes = bundle.getLongArray(FileBrowserFragment.RESULT_SELECTED_SIZES);
                ArrayList<String> mimes = bundle.getStringArrayList(FileBrowserFragment.RESULT_SELECTED_MIMES);

                List<CryptoWorkflowSession.SelectedSource> accepted = new ArrayList<>();
                List<String> rejectedEncrypted = new ArrayList<>();

                for (int i = 0; i < uris.size(); i++) {
                    String uriStr = uris.get(i);
                    String path = (paths != null && i < paths.size()) ? paths.get(i) : "";
                    String name = (names != null && i < names.size()) ? names.get(i) : "file";
                    String location = (locations != null && i < locations.size()) ? locations.get(i) : "";
                    long size = (sizes != null && i < sizes.length) ? sizes[i] : 0L;
                    String mime = (mimes != null && i < mimes.size()) ? mimes.get(i) : "application/octet-stream";

                    if (path != null && !path.isEmpty() && uriStr.startsWith("file:")) {
                        File f = new File(path);
                        if (!f.exists() || f.isDirectory() || !f.canRead()) continue;
                        size = f.length();
                    }

                    if (activeMode == CryptoOperationMode.ENCRYPT && getContext() != null
                            && FileEncryptionManager.isAlreadyEncryptedFile(getContext(), Uri.parse(uriStr), name)) {
                        rejectedEncrypted.add(name);
                        continue;
                    }

                    accepted.add(new CryptoWorkflowSession.SelectedSource(
                            name,
                            CryptoWorkflowHelper.getParentLocationDisplay(path, location),
                            uriStr,
                            path,
                            size,
                            mime,
                            false
                    ));
                }

                if (!rejectedEncrypted.isEmpty() && getContext() != null) {
                    String msg = rejectedEncrypted.size() == 1
                            ? "'" + rejectedEncrypted.get(0) + "' is already encrypted and cannot be encrypted again."
                            : rejectedEncrypted.size() + " already-encrypted files were skipped.";
                    Toast.makeText(getContext(), msg, Toast.LENGTH_LONG).show();
                }

                if (!accepted.isEmpty()) {
                    viewModel.setSelectedSources(activeMode, accepted);
                }
                return;
            }

            // Single-file fallback
            boolean isDir = bundle.getBoolean(FileBrowserFragment.RESULT_IS_DIRECTORY, false);
            String uriStr = bundle.getString(FileBrowserFragment.RESULT_SELECTED_URI, "");
            String path = bundle.getString(FileBrowserFragment.RESULT_SELECTED_PATH, "");
            String name = bundle.getString(FileBrowserFragment.RESULT_SELECTED_NAME, "");
            String location = bundle.getString(FileBrowserFragment.RESULT_SELECTED_LOCATION, "");
            long size = bundle.getLong(FileBrowserFragment.RESULT_SELECTED_SIZE, 0L);
            String mime = bundle.getString(FileBrowserFragment.RESULT_SELECTED_MIME, "application/octet-stream");

            if (activeMode == CryptoOperationMode.ENCRYPT && getContext() != null
                    && FileEncryptionManager.isAlreadyEncryptedFile(getContext(), Uri.parse(uriStr), name)) {
                Toast.makeText(getContext(),
                        "'" + name + "' is already encrypted and cannot be encrypted again.",
                        Toast.LENGTH_LONG).show();
                return;
            }

            boolean exists = true;
            boolean canRead = true;
            if (path != null && !path.isEmpty() && uriStr.startsWith("file:")) {
                File f = new File(path);
                exists = f.exists();
                canRead = f.canRead();
                isDir = f.isDirectory();
                if (exists && !isDir) {
                    size = f.length();
                }
            }

            CryptoWorkflowSession.SelectedSource source = new CryptoWorkflowSession.SelectedSource(
                    name,
                    CryptoWorkflowHelper.getParentLocationDisplay(path, location),
                    uriStr,
                    path,
                    size,
                    mime,
                    isDir
            );

            CryptoWorkflowHelper.ValidationResult result = viewModel.selectSourceFile(
                    activeMode, source, exists, canRead
            );
            if (!result.isValid() && getContext() != null) {
                Toast.makeText(getContext(), result.getErrorMessage(), Toast.LENGTH_LONG).show();
            }
        });

        getParentFragmentManager().setFragmentResultListener(REQ_DEST_FOLDER, getViewLifecycleOwner(), (key, bundle) -> {
            AppLogger.d("FileEncryptionFragment",
                    "Destination browser result received. cancelled="
                            + bundle.getBoolean(FileBrowserFragment.RESULT_CANCELLED, false));
            if (bundle.getBoolean(FileBrowserFragment.RESULT_CANCELLED, false)) {
                viewModel.onDestinationSelectionCancelled();
                if (getContext() != null) {
                    Toast.makeText(getContext(), "Operation cancelled. Selected file(s) preserved.", Toast.LENGTH_SHORT).show();
                }
                return;
            }

            String destUriStr = bundle.getString(FileBrowserFragment.RESULT_SELECTED_URI, "");
            String destPath = bundle.getString(FileBrowserFragment.RESULT_SELECTED_PATH, "");
            if (destUriStr == null || destUriStr.isEmpty()) {
                viewModel.onDestinationSelectionCancelled();
                return;
            }

            Uri destUri = Uri.parse(destUriStr);
            View restoredView = getView();
            if (restoredView != null) {
                restoredView.post(() -> {
                    if (!isAdded() || getContext() == null) return;
                    if (viewModel.isBatchModeActive()) {
                        showBatchConfirmationDialog(destUri, destPath);
                    } else {
                        String proposedFilename = viewModel.getProposedOutputFilenameForActiveMode();
                        viewModel.onDestinationSelected(destUriStr, destPath, proposedFilename);
                        showDestinationConfirmationOrConflictDialog(destUri, destPath, proposedFilename);
                    }
                });
            }
        });
    }

    private void setupListeners() {
        if (tabLayout != null) {
            tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
                @Override
                public void onTabSelected(TabLayout.Tab tab) {
                    if (Boolean.TRUE.equals(viewModel.getIsProcessing().getValue())) return;
                    if (tab.getPosition() == 2) {
                        showVaultTab();
                        return;
                    }
                    showCryptoTab();
                    CryptoOperationMode mode = (tab.getPosition() == 1)
                            ? CryptoOperationMode.DECRYPT
                            : CryptoOperationMode.ENCRYPT;
                    viewModel.setActiveMode(mode);
                }

                @Override public void onTabUnselected(TabLayout.Tab tab) {}
                @Override public void onTabReselected(TabLayout.Tab tab) {}
            });
        }

        if (btnSelectFile != null) {
            btnSelectFile.setOnClickListener(v -> {
                if (Boolean.TRUE.equals(viewModel.getIsProcessing().getValue())
                        || (activeDialog != null && activeDialog.isShowing())) {
                    return;
                }
                openInternalSourceBrowser();
            });
        }

        if (btnPrimaryAction != null) {
            btnPrimaryAction.setOnClickListener(v -> onPrimaryActionClicked());
        }

        if (btnClearSelected != null) {
            btnClearSelected.setOnClickListener(v -> {
                if (Boolean.TRUE.equals(viewModel.getIsProcessing().getValue())) return;
                viewModel.clearSelectedSources();
            });
        }

        if (btnHistoryAction != null) {
            btnHistoryAction.setOnClickListener(v -> onHistoryCrossActionClicked());
        }
    }

    private void onHistoryCrossActionClicked() {
        if (historyAdapter == null || getContext() == null) return;
        if (Boolean.TRUE.equals(viewModel.getIsProcessing().getValue())
                || (activeDialog != null && activeDialog.isShowing())) {
            return;
        }

        List<FileEncryptionHistoryItem> selectedHistory = historyAdapter.getSelectedItems();
        if (selectedHistory.isEmpty()) {
            Toast.makeText(getContext(), "Select at least one file first.", Toast.LENGTH_SHORT).show();
            return;
        }

        // Encryption Tab lists encrypted files -> user selects them to DECRYPT
        // Decryption Tab lists decrypted files -> user selects them to ENCRYPT
        CryptoOperationMode currentTabMode = viewModel.getActiveModeValue();
        CryptoOperationMode targetMode = (currentTabMode == CryptoOperationMode.ENCRYPT)
                ? CryptoOperationMode.DECRYPT
                : CryptoOperationMode.ENCRYPT;

        List<CryptoWorkflowSession.SelectedSource> validSources = new ArrayList<>();
        List<String> unavailableNames = new ArrayList<>();
        List<String> alreadyEncryptedNames = new ArrayList<>();

        for (FileEncryptionHistoryItem item : selectedHistory) {
            String uriStr = item.getDestinationUri();
            String displayName = item.getEffectiveDisplayName();
            if (uriStr == null || uriStr.trim().isEmpty()) {
                unavailableNames.add(displayName);
                continue;
            }

            Uri uri = Uri.parse(uriStr);
            String path = ("file".equalsIgnoreCase(uri.getScheme()) && uri.getPath() != null) ? uri.getPath() : "";
            long size = item.getFileSizeBytes();

            if (!path.isEmpty()) {
                File f = new File(path);
                if (!f.exists() || !f.canRead() || f.isDirectory()) {
                    unavailableNames.add(displayName);
                    continue;
                }
                size = f.length();
            }

            if (targetMode == CryptoOperationMode.ENCRYPT
                    && FileEncryptionManager.isAlreadyEncryptedFile(getContext(), uri, displayName)) {
                alreadyEncryptedNames.add(displayName);
                continue;
            }

            validSources.add(new CryptoWorkflowSession.SelectedSource(
                    displayName,
                    CryptoWorkflowHelper.getParentLocationDisplay(path, ""),
                    uriStr,
                    path,
                    size,
                    "application/octet-stream",
                    false
            ));
        }

        if (!alreadyEncryptedNames.isEmpty()) {
            String msg = alreadyEncryptedNames.size() == 1
                    ? "'" + alreadyEncryptedNames.get(0) + "' is already encrypted and cannot be encrypted again."
                    : alreadyEncryptedNames.size() + " already-encrypted files were skipped.";
            Toast.makeText(getContext(), msg, Toast.LENGTH_LONG).show();
        }
        if (!unavailableNames.isEmpty()) {
            String msg = unavailableNames.size() == 1
                    ? "'" + unavailableNames.get(0) + "' is unavailable on disk. Use Select File to pick it."
                    : unavailableNames.size() + " files are unavailable on disk. Use Select File to pick them.";
            Toast.makeText(getContext(), msg, Toast.LENGTH_LONG).show();
        }

        if (validSources.isEmpty()) {
            return;
        }

        historyAdapter.clearSelection();
        viewModel.setSelectedSources(targetMode, validSources);
        viewModel.setActiveMode(targetMode);

        if (targetMode == CryptoOperationMode.DECRYPT) {
            showDecryptionPasswordDialog();
        } else {
            showEncryptionPasswordDialog();
        }
    }

    private void observeViewModel() {
        viewModel.getActiveMode().observe(getViewLifecycleOwner(), mode -> {
            if (lastRenderedMode != null && lastRenderedMode != mode && historyAdapter != null) {
                historyAdapter.clearSelection();
            }
            lastRenderedMode = mode;
            updateModeChrome(mode);
            renderFilteredHistory(mode);
        });
        viewModel.getSelectedSources().observe(getViewLifecycleOwner(), this::updateSelectedFilesCard);
        viewModel.getCurrentState().observe(getViewLifecycleOwner(), this::updateStateBadge);

        viewModel.getHistoryList().observe(getViewLifecycleOwner(), history -> {
            cachedAllHistory = history != null ? history : new ArrayList<>();
            renderFilteredHistory(viewModel.getActiveModeValue());
        });

        viewModel.getStatusText().observe(getViewLifecycleOwner(), status -> {
            if (tvStatusText != null && status != null) {
                tvStatusText.setText(status);
            }
            if (tvProgressMessage != null && status != null) {
                tvProgressMessage.setText(status);
            }
        });

        viewModel.getProgressPercent().observe(getViewLifecycleOwner(), pct -> {
            int value = pct != null ? pct : 0;
            if (progressDialogBar != null) {
                progressDialogBar.setIndeterminate(false);
                progressDialogBar.setProgressCompat(value, true);
            }
            if (tvProgressPercent != null) {
                tvProgressPercent.setText(value + "%");
            }
            if (tvProgressPhase != null) {
                tvProgressPhase.setText(value <= 0 ? "Preparing" : "Processing");
            }
        });

        viewModel.getIsProcessing().observe(getViewLifecycleOwner(), processing -> {
            boolean active = Boolean.TRUE.equals(processing);
            if (btnSelectFile != null) btnSelectFile.setEnabled(!active);
            if (btnPrimaryAction != null) btnPrimaryAction.setEnabled(!active);
            if (btnClearSelected != null) btnClearSelected.setEnabled(!active);
            if (btnHistoryAction != null) btnHistoryAction.setEnabled(!active);
            if (tabLayout != null) {
                View strip = tabLayout.getChildAt(0);
                if (strip instanceof ViewGroup) {
                    ViewGroup vg = (ViewGroup) strip;
                    for (int i = 0; i < vg.getChildCount(); i++) {
                        View tabView = vg.getChildAt(i);
                        if (tabView != null) tabView.setEnabled(!active);
                    }
                }
            }

            if (active) {
                showProgressDialog();
            } else {
                dismissProgressDialog();
            }
        });

        viewModel.getStageAuthEvent().observe(getViewLifecycleOwner(), stageResult -> {
            if (stageResult == null) return;
            viewModel.consumeStageAuthEvent();

            if (stageResult.isCancelled()) {
                if (getContext() != null) {
                    Toast.makeText(getContext(), "Decryption cancelled.", Toast.LENGTH_SHORT).show();
                }
                return;
            }

            if (stageResult.isSuccess()) {
                showDecryptionStartConfirmation(stageResult.getOriginalFilename());
            } else {
                showResultDialog("Decryption Failed",
                        stageResult.getErrorMessage().isEmpty()
                                ? "Incorrect password or invalid encrypted file format."
                                : stageResult.getErrorMessage(),
                        false);
            }
        });

        viewModel.getLastEncryptionResult().observe(getViewLifecycleOwner(), result -> {
            if (result == null) return;
            viewModel.consumeEncryptionResult();
            dismissProgressDialog();
            if (viewModel.getActiveModeValue() != CryptoOperationMode.ENCRYPT) {
                viewModel.setActiveMode(CryptoOperationMode.ENCRYPT);
            }
            viewModel.loadHistory();

            if (result.isSuccess()) {
                if (result.isOriginalDeleted()) {
                    viewModel.clearSelectedSources();
                }
                String path = result.getDestinationUri() != null && result.getDestinationUri().getPath() != null
                        ? result.getDestinationUri().getPath()
                        : result.getDestinationName();
                String originalNote = result.isOriginalDeleted()
                        ? "\n\nOriginal source file was deleted."
                        : "\n\nNote: Original source file could not be deleted"
                        + (result.getOriginalDeleteError().isEmpty() ? "." : " (" + result.getOriginalDeleteError() + ").");
                showResultDialog("Encryption Successful",
                        "Encrypted file saved as:\n" + result.getDestinationName()
                                + "\n\nLocation:\n" + path
                                + originalNote,
                        true);
            } else {
                boolean cancelled = result.getErrorMessage().toLowerCase().contains("cancel");
                if (!cancelled && result.getErrorMessage().toLowerCase().contains("already encrypted") && getContext() != null) {
                    Toast.makeText(getContext(), result.getErrorMessage(), Toast.LENGTH_LONG).show();
                } else {
                    showResultDialog(cancelled ? "Encryption Cancelled" : "Encryption Failed",
                            result.getErrorMessage().isEmpty() ? "Encryption could not be completed." : result.getErrorMessage(),
                            false);
                }
            }
        });

        viewModel.getLastDecryptionResult().observe(getViewLifecycleOwner(), result -> {
            if (result == null) return;
            viewModel.consumeDecryptionResult();

            if (result.isSuccess()) {
                String path = result.getDestinationUri() != null && result.getDestinationUri().getPath() != null
                        ? result.getDestinationUri().getPath()
                        : result.getOriginalFilename();
                showResultDialog("Decryption Successful",
                        "Decrypted file saved as:\n" + result.getOriginalFilename()
                                + "\n\nLocation:\n" + path
                                + "\n\nOriginal encrypted file was preserved.",
                        true);
            } else {
                boolean cancelled = result.getErrorMessage().toLowerCase().contains("cancel");
                showResultDialog(cancelled ? "Decryption Cancelled" : "Decryption Failed",
                        result.getErrorMessage().isEmpty() ? "Decryption could not be completed." : result.getErrorMessage(),
                        false);
            }
        });

        viewModel.getLastBatchResult().observe(getViewLifecycleOwner(), batch -> {
            if (batch == null) return;
            viewModel.consumeBatchResult();

            boolean isEncrypt = batch.getMode() == CryptoOperationMode.ENCRYPT;
            String title;
            boolean iconSuccess;
            if (batch.isCancelled()) {
                title = isEncrypt ? "Batch Encryption Cancelled" : "Batch Decryption Cancelled";
                iconSuccess = false;
            } else if (batch.getFailedCount() == 0) {
                title = isEncrypt ? "Encryption Successful" : "Decryption Successful";
                iconSuccess = true;
            } else if (batch.getSuccessCount() > 0) {
                title = isEncrypt ? "Encryption Completed with Warnings" : "Decryption Completed with Warnings";
                iconSuccess = true;
            } else {
                title = isEncrypt ? "Encryption Failed" : "Decryption Failed";
                iconSuccess = false;
            }
            if (isEncrypt && !batch.isCancelled() && batch.getSuccessCount() > 0 && batch.getFailedCount() == 0) {
                viewModel.clearSelectedSources();
            }
            showResultDialog(title, batch.getSummaryMessage(), iconSuccess);
        });
    }

    /**
     * Strictly displays:
     *   - Encryption tab: ONLY successfully encrypted files (ENCRYPT + SUCCESS)
     *   - Decryption tab: ONLY successfully decrypted files (DECRYPT + SUCCESS)
     * Deduplicated by destination URI (or name if legacy entry has no URI), newest first.
     */
    private void renderFilteredHistory(CryptoOperationMode mode) {
        boolean isEncrypt = (mode != CryptoOperationMode.DECRYPT);
        String targetType = isEncrypt ? "ENCRYPT" : "DECRYPT";

        List<FileEncryptionHistoryItem> filtered = new ArrayList<>();
        Set<String> seenKeys = new LinkedHashSet<>();
        for (FileEncryptionHistoryItem item : cachedAllHistory) {
            if (item == null) continue;
            if (!targetType.equalsIgnoreCase(item.getOperationType())) continue;
            if (!"SUCCESS".equalsIgnoreCase(item.getOperationStatus())) continue;

            String dedupKey = !item.getDestinationUri().isEmpty()
                    ? item.getDestinationUri()
                    : item.getEffectiveDisplayName().toLowerCase();
            if (seenKeys.add(dedupKey)) {
                filtered.add(item);
            }
        }

        if (tvHistorySectionTitle != null) {
            tvHistorySectionTitle.setText(isEncrypt ? "Encrypted Files" : "Decrypted Files");
        }
        if (tvHistoryCountChip != null) {
            tvHistoryCountChip.setText(String.valueOf(filtered.size()));
        }
        if (historyAdapter != null) {
            historyAdapter.setHistory(filtered);
            updateHistoryActionButton(historyAdapter.getSelectedItems());
        }
        boolean empty = filtered.isEmpty();
        if (tvHistoryEmpty != null) {
            tvHistoryEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
            tvHistoryEmpty.setText(isEncrypt
                    ? "No encrypted files yet. Select one or more files below to encrypt."
                    : "No decrypted files yet. Select one or more encrypted files below to decrypt.");
        }
        if (rvCryptoHistory != null) {
            rvCryptoHistory.setVisibility(empty ? View.GONE : View.VISIBLE);
        }
        AppLogger.d("FileEncryptionFragment",
                "Rendered " + filtered.size() + " " + targetType + " history entries for "
                        + (isEncrypt ? "Encrypt" : "Decrypt") + " tab");
    }

    private void updateHistoryActionButton(List<FileEncryptionHistoryItem> selectedItems) {
        if (btnHistoryAction == null) return;
        int count = selectedItems != null ? selectedItems.size() : 0;
        if (count == 0) {
            btnHistoryAction.setVisibility(View.GONE);
            return;
        }
        boolean isEncryptTab = (viewModel.getActiveModeValue() != CryptoOperationMode.DECRYPT);
        btnHistoryAction.setVisibility(View.VISIBLE);
        if (isEncryptTab) {
            btnHistoryAction.setText(count == 1 ? "Decrypt Selected (1)" : "Decrypt Selected (" + count + ")");
            btnHistoryAction.setIconResource(R.drawable.ic_decrypt);
        } else {
            btnHistoryAction.setText(count == 1 ? "Encrypt Selected (1)" : "Encrypt Selected (" + count + ")");
            btnHistoryAction.setIconResource(R.drawable.ic_encrypt);
        }
    }

    private void updateModeChrome(CryptoOperationMode mode) {
        if (toolbar != null) toolbar.setTitle("Security");
        showVaultTab();
        return;
        /*
        boolean isEncrypt = (mode != CryptoOperationMode.DECRYPT);
        if (toolbar != null) {
            toolbar.setTitle("Security");
        }
        updatePrimaryActionButtonLabel(mode, viewModel.getActiveSelectedSourcesValue().size());
        if (tabLayout != null) {
            int expectedIndex = isEncrypt ? 0 : 1;
            if (tabLayout.getSelectedTabPosition() != expectedIndex) {
                TabLayout.Tab tab = tabLayout.getTabAt(expectedIndex);
                if (tab != null) tab.select();
            }
        }
        */
    }

    private void showCryptoTab() {
        if (nestedCryptoContent != null) nestedCryptoContent.setVisibility(View.VISIBLE);
        if (vaultTab != null) vaultTab.setVisibility(View.GONE);
        View bottomActions = getView() != null ? getView().findViewById(R.id.layout_crypto_bottom_actions) : null;
        if (bottomActions != null) bottomActions.setVisibility(View.VISIBLE);
    }

    private void showVaultTab() {
        if (nestedCryptoContent != null) nestedCryptoContent.setVisibility(View.GONE);
        if (vaultTab != null) vaultTab.setVisibility(View.VISIBLE);
        View bottomActions = getView() != null ? getView().findViewById(R.id.layout_crypto_bottom_actions) : null;
        if (bottomActions != null) bottomActions.setVisibility(View.GONE);
        renderVaultItems();
    }

    private void renderVaultItems() {
        if (vaultItems == null || vaultEmpty == null || lockedItemsStore == null) return;
        vaultItems.removeAllViews();
        List<LockedItemsStore.LockedItem> items = lockedItemsStore.getItems();
        vaultEmpty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
        for (LockedItemsStore.LockedItem item : items) {
            LinearLayout row = new LinearLayout(requireContext());
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            int padding = (int) (16 * getResources().getDisplayMetrics().density);
            row.setPadding(padding, padding, padding, padding);

            TextView name = new TextView(requireContext());
            name.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            name.setText(item.name + (item.directory ? "  • Folder" : "  • File"));
            row.addView(name);

            MaterialButton unlock = new MaterialButton(requireContext());
            unlock.setText("Unlock");
            unlock.setOnClickListener(v -> promptUnlockLockedItem(item));
            row.addView(unlock);
            vaultItems.addView(row);
        }
    }

    private void promptUnlockLockedItem(LockedItemsStore.LockedItem item) {
        TextInputLayout passwordLayout = new TextInputLayout(requireContext());
        passwordLayout.setEndIconMode(TextInputLayout.END_ICON_PASSWORD_TOGGLE);
        passwordLayout.setHint("Password");
        TextInputEditText password = new TextInputEditText(passwordLayout.getContext());
        password.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        passwordLayout.addView(password);
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Unlock " + item.name)
                .setMessage("Enter the password to remove the lock.")
                .setView(passwordLayout)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Unlock", (d, which) -> {
                    char[] value = password.getText().toString().toCharArray();
                    if (lockedItemsStore.verify(item.originalUri.isEmpty() ? item.uri : item.originalUri,
                            item.originalPath.isEmpty() ? item.path : item.originalPath, value)) {
                        IntrusionCaptureManager.reset(requireContext());
                        startVaultUnlock(item, value.clone());
                    } else {
                        Toast.makeText(requireContext(), "Incorrect password", Toast.LENGTH_SHORT).show();
                        IntrusionCaptureManager.handleWrongPassword(requireContext(), item.name);
                    }
                    java.util.Arrays.fill(value, '\0');
                })
                .show();
    }

    private void startVaultUnlock(LockedItemsStore.LockedItem item, char[] password) {
        View progressView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_crypto_progress, null);
        TextView title = progressView.findViewById(R.id.tv_crypto_progress_title);
        TextView phase = progressView.findViewById(R.id.tv_crypto_progress_phase);
        TextView message = progressView.findViewById(R.id.tv_crypto_progress_message);
        TextView percent = progressView.findViewById(R.id.tv_crypto_progress_percent);
        com.google.android.material.progressindicator.LinearProgressIndicator bar =
                progressView.findViewById(R.id.progress_crypto_dialog);
        title.setText("Unlocking " + item.name);
        phase.setText("Preparing");
        message.setText("Verifying password and encrypted vault...");
        percent.setText("0%");
        bar.setProgress(0);

        androidx.appcompat.app.AlertDialog progressDialog =
                new MaterialAlertDialogBuilder(requireContext())
                        .setView(progressView)
                        .setCancelable(false)
                        .create();
        progressDialog.show();

        java.util.concurrent.Executors.newSingleThreadExecutor().execute(() -> {
            try {
                String restorePath = item.originalPath;
                if (restorePath == null || restorePath.isEmpty()) restorePath = item.path;
                File restoredFile = null;
                if (!item.quarantinePath.isEmpty()) {
                    restoredFile = new PhysicalVaultManager(requireContext()).restoreInPlace(
                            new java.io.File(item.quarantinePath),
                            new java.io.File(restorePath), password,
                            (progress, stage, detail) -> requireActivity().runOnUiThread(() -> {
                                if (!progressDialog.isShowing()) return;
                                phase.setText(stage);
                                message.setText(detail);
                                percent.setText(progress + "%");
                                bar.setProgress(progress);
                            }));
                }
                lockedItemsStore.remove(item.uri, item.path);
                final String restoredName = restoredFile != null ? restoredFile.getName() : item.name;
                requireActivity().runOnUiThread(() -> {
                    percent.setText("100%");
                    bar.setProgress(100);
                    phase.setText("Complete");
                    message.setText(restoredName + " decrypted and restored");
                    progressDialog.dismiss();
                    Toast.makeText(requireContext(), restoredName + " unlocked", Toast.LENGTH_SHORT).show();
                    renderVaultItems();
                });
            } catch (Exception e) {
                requireActivity().runOnUiThread(() -> {
                    progressDialog.dismiss();
                    Toast.makeText(requireContext(), "Unable to restore item: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            } finally {
                java.util.Arrays.fill(password, '\0');
            }
        });
    }

    private void updatePrimaryActionButtonLabel(CryptoOperationMode mode, int count) {
        if (btnPrimaryAction == null) return;
        boolean isEncrypt = (mode != CryptoOperationMode.DECRYPT);
        String base = isEncrypt ? "Encrypt" : "Decrypt";
        btnPrimaryAction.setText(count > 1 ? base + " (" + count + ")" : base);
        btnPrimaryAction.setIconResource(isEncrypt ? R.drawable.ic_encrypt : R.drawable.ic_decrypt);
    }

    private void updateSelectedFilesCard(@Nullable List<CryptoWorkflowSession.SelectedSource> sources) {
        if (getContext() == null) return;
        int count = sources != null ? sources.size() : 0;
        updatePrimaryActionButtonLabel(viewModel.getActiveModeValue(), count);

        if (layoutSelectedFilesList != null) {
            layoutSelectedFilesList.removeAllViews();
        }

        if (count == 0) {
            if (tvSelectedFileLabel != null) tvSelectedFileLabel.setText(R.string.label_selected_file);
            if (tvSelectedFileName != null) tvSelectedFileName.setText("No file selected");
            if (tvSelectedFileLocation != null) {
                tvSelectedFileLocation.setText("Tap Select File to choose one or more files using FileGuard.");
            }
            if (tvSelectedFileMeta != null) tvSelectedFileMeta.setVisibility(View.GONE);
            if (btnClearSelected != null) btnClearSelected.setVisibility(View.GONE);
            if (layoutSelectedFilesList != null) layoutSelectedFilesList.setVisibility(View.GONE);
            if (ivSelectedIcon != null) {
                ivSelectedIcon.setImageResource(R.drawable.ic_files);
                ivSelectedIcon.setColorFilter(ContextCompat.getColor(getContext(), R.color.text_muted));
            }
            return;
        }

        if (btnClearSelected != null) btnClearSelected.setVisibility(View.VISIBLE);

        if (count == 1) {
            CryptoWorkflowSession.SelectedSource source = sources.get(0);
            if (tvSelectedFileLabel != null) tvSelectedFileLabel.setText(R.string.label_selected_file);
            if (tvSelectedFileName != null) tvSelectedFileName.setText(source.getName());
            if (tvSelectedFileLocation != null) {
                tvSelectedFileLocation.setText("Location: " + CryptoWorkflowHelper.formatDisplayPath(source.getLocation()));
            }
            if (tvSelectedFileMeta != null) {
                tvSelectedFileMeta.setVisibility(View.VISIBLE);
                tvSelectedFileMeta.setText("Size: " + StorageStatsHelper.formatBytes(source.getSizeBytes()));
            }
            if (layoutSelectedFilesList != null) layoutSelectedFilesList.setVisibility(View.GONE);
            if (ivSelectedIcon != null) {
                String lower = source.getName().toLowerCase();
                if (lower.endsWith(".fgenc") || lower.endsWith(".enc")) {
                    ivSelectedIcon.setImageResource(R.drawable.ic_encrypt);
                } else {
                    ivSelectedIcon.setImageResource(R.drawable.ic_files);
                }
                ivSelectedIcon.setColorFilter(ContextCompat.getColor(getContext(), R.color.accent_primary));
            }
            return;
        }

        long totalSize = 0L;
        for (CryptoWorkflowSession.SelectedSource s : sources) {
            totalSize += Math.max(0L, s.getSizeBytes());
        }
        if (tvSelectedFileLabel != null) tvSelectedFileLabel.setText("SELECTED FILES");
        if (tvSelectedFileName != null) tvSelectedFileName.setText(count + " files selected");
        if (tvSelectedFileLocation != null) {
            tvSelectedFileLocation.setText("Total size: " + StorageStatsHelper.formatBytes(totalSize));
        }
        if (tvSelectedFileMeta != null) tvSelectedFileMeta.setVisibility(View.GONE);
        if (ivSelectedIcon != null) {
            ivSelectedIcon.setImageResource(R.drawable.ic_files);
            ivSelectedIcon.setColorFilter(ContextCompat.getColor(getContext(), R.color.accent_primary));
        }

        if (layoutSelectedFilesList != null) {
            layoutSelectedFilesList.setVisibility(View.VISIBLE);
            for (int i = 0; i < sources.size(); i++) {
                final int index = i;
                CryptoWorkflowSession.SelectedSource s = sources.get(i);

                LinearLayout row = new LinearLayout(getContext());
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(android.view.Gravity.CENTER_VERTICAL);
                row.setPadding(0, 6, 0, 6);

                TextView tvName = new TextView(getContext());
                tvName.setText("• " + s.getName() + " (" + StorageStatsHelper.formatBytes(s.getSizeBytes()) + ")");
                tvName.setTextColor(ContextCompat.getColor(getContext(), R.color.text_secondary));
                tvName.setTextSize(12.5f);
                tvName.setSingleLine(true);
                tvName.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
                LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                tvName.setLayoutParams(nameLp);

                ImageButton btnRemove = new ImageButton(getContext());
                btnRemove.setImageResource(R.drawable.ic_error);
                btnRemove.setBackgroundColor(android.graphics.Color.TRANSPARENT);
                btnRemove.setColorFilter(ContextCompat.getColor(getContext(), R.color.text_muted));
                btnRemove.setContentDescription("Remove file");
                LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(64, 64);
                btnRemove.setLayoutParams(btnLp);
                btnRemove.setOnClickListener(v -> viewModel.removeSelectedSource(index));

                row.addView(tvName);
                row.addView(btnRemove);
                layoutSelectedFilesList.addView(row);
            }
        }
    }

    private void updateStateBadge(@Nullable CryptoOperationState state) {
        if (tvWorkflowState == null || state == null || getContext() == null) return;
        String label;
        int colorRes;
        switch (state) {
            case FILE_SELECTED:
                label = "File selected";
                colorRes = R.color.accent_secondary;
                break;
            case PASSWORD_DIALOG_OPEN:
                label = "Password";
                colorRes = R.color.accent_primary;
                break;
            case DESTINATION_SELECTION:
                label = "Destination";
                colorRes = R.color.accent_primary;
                break;
            case READY_TO_PROCESS:
                label = "Ready";
                colorRes = R.color.accent_primary;
                break;
            case PROCESSING:
                label = "Processing";
                colorRes = R.color.status_warning;
                break;
            case SUCCESS:
                label = "Success";
                colorRes = R.color.status_success;
                break;
            case FAILURE:
                label = "Failed";
                colorRes = R.color.status_error;
                break;
            case CANCELLED:
                label = "Cancelled";
                colorRes = R.color.text_secondary;
                break;
            case NO_FILE_SELECTED:
            default:
                label = "No file selected";
                colorRes = R.color.text_secondary;
                break;
        }
        tvWorkflowState.setText(label);
        tvWorkflowState.setTextColor(ContextCompat.getColor(getContext(), colorRes));
    }

    private void onPrimaryActionClicked() {
        if (Boolean.TRUE.equals(viewModel.getIsProcessing().getValue())
                || (activeDialog != null && activeDialog.isShowing())) {
            return;
        }

        CryptoWorkflowHelper.ValidationResult check = viewModel.requestStartActiveOperation();
        if (!check.isValid()) {
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle("No File Selected")
                    .setMessage(check.getErrorMessage())
                    .setPositiveButton("OK", null)
                    .show();
            return;
        }

        if (viewModel.getActiveModeValue() == CryptoOperationMode.ENCRYPT) {
            List<CryptoWorkflowSession.SelectedSource> selected = viewModel.getActiveSelectedSourcesValue();
            for (CryptoWorkflowSession.SelectedSource src : selected) {
                if (getContext() != null && FileEncryptionManager.isAlreadyEncryptedFile(
                        getContext(), Uri.parse(src.getUriString()), src.getName())) {
                    Toast.makeText(getContext(),
                            "'" + src.getName() + "' is already encrypted and cannot be encrypted again.",
                            Toast.LENGTH_LONG).show();
                    return;
                }
            }
            showEncryptionPasswordDialog();
        } else {
            showDecryptionPasswordDialog();
        }
    }

    private void openInternalSourceBrowser() {
        if (!isAdded() || isStateSaved() || (activeDialog != null && activeDialog.isShowing())) {
            return;
        }
        boolean blockEncrypted = (viewModel.getActiveModeValue() == CryptoOperationMode.ENCRYPT);
        FileBrowserFragment browser = FileBrowserFragment.newInstance(
                FileBrowserMode.MULTI_FILE_SELECTION,
                REQ_SOURCE_FILE,
                null,
                null,
                blockEncrypted
        );
        getParentFragmentManager().beginTransaction()
                .replace(R.id.fragment_container, browser, "MULTI_FILE_BROWSER")
                .addToBackStack("MULTI_FILE_BROWSER")
                .commit();
    }

    private void openInternalDestinationBrowser(String proposedFilename) {
        if (!isAdded() || isStateSaved() || (activeDialog != null && activeDialog.isShowing())) {
            return;
        }
        CryptoWorkflowSession.SelectedSource source = viewModel.getSelectedSource().getValue();
        String initialDir = source != null ? source.getLocation() : null;
        FileBrowserFragment browser = FileBrowserFragment.newInstance(
                FileBrowserMode.DESTINATION_FOLDER_SELECTION,
                REQ_DEST_FOLDER,
                initialDir,
                proposedFilename
        );
        getParentFragmentManager().beginTransaction()
                .replace(R.id.fragment_container, browser, "DEST_FOLDER_BROWSER")
                .addToBackStack("DEST_FOLDER_BROWSER")
                .commit();
    }

    private void showEncryptionPasswordDialog() {
        if (getContext() == null) return;

        View dialogView = LayoutInflater.from(getContext()).inflate(R.layout.dialog_encrypt_password, null);
        TextInputLayout tilPwd = dialogView.findViewById(R.id.til_dialog_encrypt_password);
        TextInputLayout tilConfirm = dialogView.findViewById(R.id.til_dialog_encrypt_confirm);
        TextInputEditText etPwd = dialogView.findViewById(R.id.et_dialog_encrypt_password);
        TextInputEditText etConfirm = dialogView.findViewById(R.id.et_dialog_encrypt_confirm);

        AlertDialog dialog = new MaterialAlertDialogBuilder(getContext())
                .setTitle("Encryption Password")
                .setView(dialogView)
                .setCancelable(true)
                .setPositiveButton("Next", null)
                .setNegativeButton(R.string.btn_cancel, (d, which) -> viewModel.onPasswordDialogCancelled())
                .create();

        dialog.setOnCancelListener(d -> viewModel.onPasswordDialogCancelled());
        dialog.setOnDismissListener(d -> {
            if (activeDialog == dialog) activeDialog = null;
        });

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (tilPwd != null) tilPwd.setError(null);
            if (tilConfirm != null) tilConfirm.setError(null);

            char[] pwd = readCharsFromEditText(etPwd);
            char[] confirm = readCharsFromEditText(etConfirm);

            CryptoWorkflowHelper.ValidationResult validation = CryptoWorkflowHelper.validateEncryptPassword(pwd, confirm);
            if (!validation.isValid()) {
                CryptoWorkflowHelper.zeroCharArray(pwd);
                CryptoWorkflowHelper.zeroCharArray(confirm);
                String msg = validation.getErrorMessage();
                if (msg.toLowerCase().contains("match") || msg.toLowerCase().contains("confirm")) {
                    if (tilConfirm != null) tilConfirm.setError(msg);
                } else {
                    if (tilPwd != null) tilPwd.setError(msg);
                }
                return;
            }

            CryptoWorkflowHelper.zeroCharArray(confirm);
            viewModel.storePendingEncryptPassword(pwd);
            CryptoWorkflowHelper.zeroCharArray(pwd);
            if (activeDialog == dialog) activeDialog = null;
            dialog.dismiss();

            String proposedLabel = viewModel.isBatchModeActive()
                    ? viewModel.getActiveSelectedSourcesValue().size() + " encrypted files (.fgenc)"
                    : viewModel.getProposedOutputFilenameForActiveMode();
            AppLogger.d("FileEncryptionFragment",
                    "Encryption password Next completed. Showing start-encryption confirmation.");
            if (viewModel.isBatchModeActive()) {
                openInternalDestinationBrowser(proposedLabel);
            } else {
                showEncryptionStartConfirmation(proposedLabel);
            }
        }));

        activeDialog = dialog;
        dialog.show();
    }

    private void showEncryptionStartConfirmation(String proposedLabel) {
        if (!isAdded() || getContext() == null) return;

        CryptoWorkflowSession.SelectedSource source = viewModel.getSelectedSource().getValue();
        File destinationDir = source != null ? getSourceParentDirectory(source) : null;
        if (destinationDir == null || !destinationDir.isDirectory() || !destinationDir.canWrite()) {
            openInternalDestinationBrowser(proposedLabel);
            return;
        }

        Uri destinationUri = Uri.fromFile(destinationDir);
        String destinationPath = destinationDir.getAbsolutePath();
        String outputFilename = proposedLabel != null && !proposedLabel.isEmpty()
                ? proposedLabel
                : viewModel.getProposedOutputFilenameForActiveMode();
        viewModel.onDestinationSelected(destinationUri.toString(), destinationPath, outputFilename);
        showDestinationConfirmationOrConflictDialog(destinationUri, destinationPath, outputFilename);
    }

    private void showDecryptionStartConfirmation(String originalFilename) {
        if (!isAdded() || getContext() == null) return;

        CryptoWorkflowSession.SelectedSource source = viewModel.getSelectedSource().getValue();
        File destinationDir = source != null ? getSourceParentDirectory(source) : null;
        if (destinationDir == null || !destinationDir.isDirectory() || !destinationDir.canWrite()) {
            openInternalDestinationBrowser(originalFilename);
            return;
        }

        Uri destinationUri = Uri.fromFile(destinationDir);
        String destinationPath = destinationDir.getAbsolutePath();
        String outputFilename = viewModel.getProposedOutputFilenameForActiveMode();
        if (outputFilename == null || outputFilename.isEmpty()) {
            outputFilename = originalFilename;
        }
        viewModel.onDestinationSelected(destinationUri.toString(), destinationPath, outputFilename);
        showDestinationConfirmationOrConflictDialog(destinationUri, destinationPath, outputFilename);
    }

    private File getSourceParentDirectory(CryptoWorkflowSession.SelectedSource source) {
        if (source == null) return null;

        if (source.getPath() != null && !source.getPath().isEmpty()) {
            File sourceFile = new File(source.getPath());
            File parent = sourceFile.getParentFile();
            if (parent != null && parent.isDirectory()) return parent;
        }

        if (source.getUriString() != null && !source.getUriString().isEmpty()) {
            Uri sourceUri = Uri.parse(source.getUriString());
            if ("file".equalsIgnoreCase(sourceUri.getScheme()) && sourceUri.getPath() != null) {
                File parent = new File(sourceUri.getPath()).getParentFile();
                if (parent != null && parent.isDirectory()) return parent;
            }
        }
        if (source.getLocation() != null && source.getLocation().startsWith("/")) {
            File loc = new File(source.getLocation());
            if (loc.isDirectory()) return loc;
        }
        return null;
    }

    private void showDecryptionPasswordDialog() {
        if (getContext() == null) return;

        View dialogView = LayoutInflater.from(getContext()).inflate(R.layout.dialog_decrypt_password, null);
        TextInputLayout tilPwd = dialogView.findViewById(R.id.til_dialog_decrypt_password);
        TextInputEditText etPwd = dialogView.findViewById(R.id.et_dialog_decrypt_password);

        boolean isBatch = viewModel.isBatchModeActive();

        AlertDialog dialog = new MaterialAlertDialogBuilder(getContext())
                .setTitle("Decryption Password")
                .setView(dialogView)
                .setCancelable(true)
                .setPositiveButton(isBatch ? "Next" : "Verify & Continue", null)
                .setNegativeButton(R.string.btn_cancel, (d, which) -> viewModel.onPasswordDialogCancelled())
                .create();

        dialog.setOnCancelListener(d -> viewModel.onPasswordDialogCancelled());
        dialog.setOnDismissListener(d -> {
            if (activeDialog == dialog) activeDialog = null;
        });

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (tilPwd != null) tilPwd.setError(null);

            char[] pwd = readCharsFromEditText(etPwd);
            CryptoWorkflowHelper.ValidationResult validation = CryptoWorkflowHelper.validateDecryptPassword(pwd);
            if (!validation.isValid()) {
                CryptoWorkflowHelper.zeroCharArray(pwd);
                if (tilPwd != null) tilPwd.setError(validation.getErrorMessage());
                return;
            }

            if (activeDialog == dialog) activeDialog = null;
            dialog.dismiss();

            if (isBatch) {
                viewModel.storePendingDecryptPassword(pwd);
                CryptoWorkflowHelper.zeroCharArray(pwd);
                openInternalDestinationBrowser(viewModel.getActiveSelectedSourcesValue().size() + " decrypted files");
            } else {
                viewModel.startDecryptionValidation(pwd);
                CryptoWorkflowHelper.zeroCharArray(pwd);
            }
        }));

        activeDialog = dialog;
        dialog.show();
    }

    private void showBatchConfirmationDialog(Uri destUri, String destPath) {
        if (getContext() == null) return;
        boolean isEncrypt = viewModel.getActiveModeValue() == CryptoOperationMode.ENCRYPT;
        int count = viewModel.getActiveSelectedSourcesValue().size();
        String displayDest = destPath != null && !destPath.isEmpty() ? destPath : destUri.toString();

        String message = "Selected files: " + count
                + "\n\nDestination folder:\n" + displayDest
                + (isEncrypt
                ? "\n\nExisting output names will be renamed safely. Encrypted .fgenc files will be saved here and original source files will be deleted after encryption succeeds."
                : "\n\nExisting output names will be renamed safely. Original files will be preserved.");

        AlertDialog dialog = new MaterialAlertDialogBuilder(getContext())
                .setTitle(isEncrypt ? "Confirm Batch Encryption" : "Confirm Batch Decryption")
                .setMessage(message)
                .setCancelable(true)
                .setPositiveButton(isEncrypt ? "Start Encryption" : "Start Decryption", (d, which) -> {
                    if (isEncrypt) {
                        viewModel.startBatchEncryption(destUri);
                    } else {
                        viewModel.startBatchDecryption(destUri);
                    }
                })
                .setNegativeButton(R.string.btn_cancel, (d, which) -> viewModel.onDestinationSelectionCancelled())
                .create();

        dialog.setOnCancelListener(d -> viewModel.onDestinationSelectionCancelled());
        dialog.setOnDismissListener(d -> {
            if (activeDialog == dialog) activeDialog = null;
        });
        activeDialog = dialog;
        dialog.show();
    }

    private void showDestinationConfirmationOrConflictDialog(Uri destUri, String destPath, String outputFilename) {
        if (getContext() == null) return;
        boolean exists = FileEncryptionManager.outputExists(getContext(), destUri, outputFilename);
        if (exists) {
            showConflictResolutionDialog(destUri, destPath, outputFilename);
        } else {
            showDestinationConfirmationDialog(destUri, destPath, outputFilename, false);
        }
    }

    private void showDestinationConfirmationDialog(Uri destUri, String destPath, String outputFilename, boolean overwriteExisting) {
        if (getContext() == null) return;
        boolean isEncrypt = viewModel.getActiveModeValue() == CryptoOperationMode.ENCRYPT;
        CryptoWorkflowSession.SelectedSource src = viewModel.getSelectedSource().getValue();
        String srcName = src != null ? src.getName() : "file";
        String displayDest = destPath != null && !destPath.isEmpty() ? destPath : destUri.toString();
        AppLogger.d("FileEncryptionFragment",
                "Showing " + (isEncrypt ? "Confirm Encryption" : "Confirm Decryption") + " overlay");

        String message = "Source file:\n" + srcName
                + "\n\nDestination folder:\n" + displayDest
                + "\n\nOutput filename:\n" + outputFilename
                + (isEncrypt
                ? "\n\nThe original source file will be deleted after the .fgenc file is saved."
                : "\n\nThe original source file will be preserved.");

        AlertDialog dialog = new MaterialAlertDialogBuilder(getContext())
                .setTitle(isEncrypt ? "Confirm Encryption" : "Confirm Decryption")
                .setMessage(message)
                .setCancelable(true)
                .setPositiveButton(isEncrypt ? "Start Encryption" : "Start Decryption", (d, which) -> {
                    if (isEncrypt) {
                        viewModel.startPendingEncryption(destUri, outputFilename, overwriteExisting);
                    } else {
                        viewModel.startPublishStagedDecryption(destUri, outputFilename, overwriteExisting);
                    }
                })
                .setNegativeButton(R.string.btn_cancel, (d, which) -> viewModel.onDestinationSelectionCancelled())
                .create();

        dialog.setOnCancelListener(d -> viewModel.onDestinationSelectionCancelled());
        dialog.setOnDismissListener(d -> {
            if (activeDialog == dialog) activeDialog = null;
        });
        activeDialog = dialog;
        dialog.show();
    }

    private void showConflictResolutionDialog(Uri destUri, String destPath, String existingFilename) {
        if (getContext() == null) return;

        AlertDialog dialog = new MaterialAlertDialogBuilder(getContext())
                .setTitle("File Already Exists")
                .setMessage("A file named '" + existingFilename + "' already exists in:\n" + destPath
                        + "\n\nChoose how to proceed. FileGuard will never overwrite an existing file silently.")
                .setCancelable(true)
                .setPositiveButton("Replace", (d, which) ->
                        showDestinationConfirmationDialog(destUri, destPath, existingFilename, true))
                .setNeutralButton("Rename", (d, which) ->
                        showRenameOutputDialog(destUri, destPath, existingFilename))
                .setNegativeButton(R.string.btn_cancel, (d, which) -> viewModel.onDestinationSelectionCancelled())
                .create();

        dialog.setOnCancelListener(d -> viewModel.onDestinationSelectionCancelled());
        dialog.setOnDismissListener(d -> {
            if (activeDialog == dialog) activeDialog = null;
        });
        activeDialog = dialog;
        dialog.show();
    }

    private void showRenameOutputDialog(Uri destUri, String destPath, String existingFilename) {
        if (getContext() == null) return;

        File destDir = "file".equalsIgnoreCase(destUri.getScheme()) && destUri.getPath() != null
                ? new File(destUri.getPath())
                : null;
        String suggested = CryptoWorkflowHelper.suggestRenamedFileName(existingFilename, destDir);

        View dialogView = LayoutInflater.from(getContext()).inflate(R.layout.dialog_rename_file, null);
        TextInputEditText etName = dialogView.findViewById(R.id.et_new_name);
        if (etName != null) {
            etName.setText(suggested);
            etName.setSelection(suggested.length());
        }

        AlertDialog dialog = new MaterialAlertDialogBuilder(getContext())
                .setTitle("Rename Output File")
                .setView(dialogView)
                .setCancelable(true)
                .setPositiveButton("Continue", null)
                .setNegativeButton(R.string.btn_cancel, (d, which) -> viewModel.onDestinationSelectionCancelled())
                .create();

        dialog.setOnCancelListener(d -> viewModel.onDestinationSelectionCancelled());
        dialog.setOnDismissListener(d -> {
            if (activeDialog == dialog) activeDialog = null;
        });

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String raw = etName != null && etName.getText() != null ? etName.getText().toString().trim() : "";
            if (!CryptoWorkflowHelper.isValidOutputFileName(raw)) {
                if (etName != null) etName.setError("Enter a valid filename without path separators.");
                return;
            }
            String finalName = viewModel.getActiveModeValue() == CryptoOperationMode.ENCRYPT
                    ? CryptoWorkflowHelper.buildProposedEncryptedFileName(existingFilename, raw)
                    : CryptoWorkflowHelper.buildProposedDecryptedFileName(raw, existingFilename, raw);

            dialog.dismiss();
            showDestinationConfirmationOrConflictDialog(destUri, destPath, finalName);
        }));

        activeDialog = dialog;
        dialog.show();
    }

    private void showProgressDialog() {
        if (getContext() == null || (progressDialog != null && progressDialog.isShowing())) {
            return;
        }
        View view = LayoutInflater.from(getContext()).inflate(R.layout.dialog_crypto_progress, null);
        tvProgressTitle = view.findViewById(R.id.tv_crypto_progress_title);
        tvProgressPhase = view.findViewById(R.id.tv_crypto_progress_phase);
        tvProgressMessage = view.findViewById(R.id.tv_crypto_progress_message);
        progressDialogBar = view.findViewById(R.id.progress_crypto_dialog);
        tvProgressPercent = view.findViewById(R.id.tv_crypto_progress_percent);

        boolean isEncrypt = viewModel.getActiveModeValue() == CryptoOperationMode.ENCRYPT;
        if (tvProgressTitle != null) {
            tvProgressTitle.setText(isEncrypt ? "Encrypting file" : "Decrypting file");
        }
        if (tvProgressPhase != null) {
            tvProgressPhase.setText("Preparing");
        }
        String status = viewModel.getStatusText().getValue();
        if (tvProgressMessage != null && status != null) {
            tvProgressMessage.setText(status);
        }
        if (tvProgressPercent != null) {
            tvProgressPercent.setText("0%");
        }
        if (progressDialogBar != null) {
            progressDialogBar.setIndeterminate(false);
            progressDialogBar.setProgressCompat(0, false);
        }

        progressDialog = new MaterialAlertDialogBuilder(getContext())
                .setTitle(isEncrypt ? "Encryption in progress" : "Decryption in progress")
                .setView(view)
                .setCancelable(false)
                .setNegativeButton(R.string.btn_cancel, (d, which) -> viewModel.cancelOperation())
                .create();
        progressDialog.show();
    }

    private void dismissProgressDialog() {
        if (progressDialog != null && progressDialog.isShowing()) {
            progressDialog.dismiss();
        }
        progressDialog = null;
        tvProgressTitle = null;
        tvProgressPhase = null;
        tvProgressMessage = null;
        progressDialogBar = null;
        tvProgressPercent = null;
    }

    private void showResultDialog(String title, String message, boolean success) {
        if (getContext() == null || !isAdded()) return;
        if (activeDialog != null && activeDialog.isShowing()) {
            activeDialog.dismiss();
        }
        activeDialog = new MaterialAlertDialogBuilder(getContext())
                .setTitle(title)
                .setMessage(message)
                .setIcon(success ? R.drawable.ic_check_circle : R.drawable.ic_error)
                .setPositiveButton("OK", null)
                .setOnDismissListener(dialog -> {
                    if (activeDialog != null) {
                        activeDialog = null;
                    }
                })
                .create();
        activeDialog.show();
    }

    private char[] readCharsFromEditText(@Nullable TextInputEditText editText) {
        if (editText == null || editText.getText() == null) {
            return new char[0];
        }
        int len = editText.getText().length();
        char[] chars = new char[len];
        editText.getText().getChars(0, len, chars, 0);
        return chars;
    }

    @Override
    public void onDestroyView() {
        dismissProgressDialog();
        super.onDestroyView();
    }
}
