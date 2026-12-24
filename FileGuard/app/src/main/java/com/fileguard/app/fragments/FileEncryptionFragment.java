package com.fileguard.app.fragments;

import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;

import com.fileguard.app.R;
import com.fileguard.app.models.FileBrowserMode;
import com.fileguard.app.security.fileencryption.CryptoOperationMode;
import com.fileguard.app.security.fileencryption.CryptoOperationState;
import com.fileguard.app.security.fileencryption.CryptoWorkflowHelper;
import com.fileguard.app.security.fileencryption.CryptoWorkflowSession;
import com.fileguard.app.security.fileencryption.FileEncryptionManager;
import com.fileguard.app.storage.StorageStatsHelper;
import com.fileguard.app.viewmodels.FileEncryptionViewModel;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;

/**
 * Redesigned Encryption and Decryption UI with a minimal two-button workflow per screen:
 *   - Select File (opens FileGuard's internal browser in SOURCE_FILE_SELECTION mode)
 *   - Encrypt / Decrypt (opens password dialog, then validates & opens internal destination browser)
 *
 * Preserves the existing AES-256-GCM engine, Argon2id key derivation, PBKDF2 legacy support,
 * binary format, private staging, and original source files.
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

    private MaterialToolbar toolbar;
    private TabLayout tabLayout;
    private ImageView ivSelectedIcon;
    private TextView tvSelectedFileName;
    private TextView tvSelectedFileLocation;
    private TextView tvSelectedFileMeta;
    private TextView tvWorkflowState;
    private TextView tvStatusText;
    private MaterialButton btnSelectFile;
    private MaterialButton btnPrimaryAction;

    private AlertDialog progressDialog;
    private TextView tvProgressMessage;
    private LinearProgressIndicator progressDialogBar;
    private TextView tvProgressPercent;

    private AlertDialog activeDialog;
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
    }

    private void initViews(View view) {
        toolbar = view.findViewById(R.id.encryption_toolbar);
        tabLayout = view.findViewById(R.id.tab_layout_encryption);
        ivSelectedIcon = view.findViewById(R.id.iv_selected_file_icon);
        tvSelectedFileName = view.findViewById(R.id.tv_selected_file_name);
        tvSelectedFileLocation = view.findViewById(R.id.tv_selected_file_location);
        tvSelectedFileMeta = view.findViewById(R.id.tv_selected_file_meta);
        tvWorkflowState = view.findViewById(R.id.tv_workflow_state);
        tvStatusText = view.findViewById(R.id.tv_crypto_status);
        btnSelectFile = view.findViewById(R.id.btn_select_file);
        btnPrimaryAction = view.findViewById(R.id.btn_primary_action);

        if (toolbar != null) {
            toolbar.setNavigationOnClickListener(v -> {
                if (Boolean.TRUE.equals(viewModel.getIsProcessing().getValue())) {
                    return;
                }
                getParentFragmentManager().popBackStack();
            });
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
            boolean isDir = bundle.getBoolean(FileBrowserFragment.RESULT_IS_DIRECTORY, false);
            String uriStr = bundle.getString(FileBrowserFragment.RESULT_SELECTED_URI, "");
            String path = bundle.getString(FileBrowserFragment.RESULT_SELECTED_PATH, "");
            String name = bundle.getString(FileBrowserFragment.RESULT_SELECTED_NAME, "");
            String location = bundle.getString(FileBrowserFragment.RESULT_SELECTED_LOCATION, "");
            long size = bundle.getLong(FileBrowserFragment.RESULT_SELECTED_SIZE, 0L);
            String mime = bundle.getString(FileBrowserFragment.RESULT_SELECTED_MIME, "application/octet-stream");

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
                    viewModel.getActiveModeValue(), source, exists, canRead
            );
            if (!result.isValid() && getContext() != null) {
                Toast.makeText(getContext(), result.getErrorMessage(), Toast.LENGTH_LONG).show();
            }
        });

        getParentFragmentManager().setFragmentResultListener(REQ_DEST_FOLDER, getViewLifecycleOwner(), (key, bundle) -> {
            if (bundle.getBoolean(FileBrowserFragment.RESULT_CANCELLED, false)) {
                viewModel.onDestinationSelectionCancelled();
                if (getContext() != null) {
                    Toast.makeText(getContext(), "Operation cancelled. Selected file preserved.", Toast.LENGTH_SHORT).show();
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
            String proposedFilename = viewModel.getProposedOutputFilenameForActiveMode();
            viewModel.onDestinationSelected(destUriStr, destPath, proposedFilename);

            showDestinationConfirmationOrConflictDialog(destUri, destPath, proposedFilename);
        });
    }

    private void setupListeners() {
        if (tabLayout != null) {
            tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
                @Override
                public void onTabSelected(TabLayout.Tab tab) {
                    if (Boolean.TRUE.equals(viewModel.getIsProcessing().getValue())) return;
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
    }

    private void observeViewModel() {
        viewModel.getActiveMode().observe(getViewLifecycleOwner(), this::updateModeChrome);
        viewModel.getSelectedSource().observe(getViewLifecycleOwner(), this::updateSelectedFileCard);
        viewModel.getCurrentState().observe(getViewLifecycleOwner(), this::updateStateBadge);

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
                progressDialogBar.setIndeterminate(value <= 0);
                progressDialogBar.setProgress(value);
            }
            if (tvProgressPercent != null) {
                tvProgressPercent.setText(value + "%");
            }
        });

        viewModel.getIsProcessing().observe(getViewLifecycleOwner(), processing -> {
            boolean active = Boolean.TRUE.equals(processing);
            if (btnSelectFile != null) btnSelectFile.setEnabled(!active);
            if (btnPrimaryAction != null) btnPrimaryAction.setEnabled(!active);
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
                openInternalDestinationBrowser(stageResult.getOriginalFilename());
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

            if (result.isSuccess()) {
                String path = result.getDestinationUri() != null && result.getDestinationUri().getPath() != null
                        ? result.getDestinationUri().getPath()
                        : result.getDestinationName();
                showResultDialog("Encryption Successful",
                        "Encrypted file saved as:\n" + result.getDestinationName()
                                + "\n\nLocation:\n" + path
                                + "\n\nOriginal source file was preserved.",
                        true);
            } else {
                boolean cancelled = result.getErrorMessage().toLowerCase().contains("cancel");
                showResultDialog(cancelled ? "Encryption Cancelled" : "Encryption Failed",
                        result.getErrorMessage().isEmpty() ? "Encryption could not be completed." : result.getErrorMessage(),
                        false);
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
    }

    private void updateModeChrome(CryptoOperationMode mode) {
        boolean isEncrypt = (mode != CryptoOperationMode.DECRYPT);
        if (toolbar != null) {
            toolbar.setTitle(isEncrypt ? "Encryption" : "Decryption");
        }
        if (btnPrimaryAction != null) {
            btnPrimaryAction.setText(isEncrypt ? "Encrypt" : "Decrypt");
            btnPrimaryAction.setIconResource(isEncrypt ? R.drawable.ic_encrypt : R.drawable.ic_decrypt);
        }
        if (tabLayout != null) {
            int expectedIndex = isEncrypt ? 0 : 1;
            if (tabLayout.getSelectedTabPosition() != expectedIndex) {
                TabLayout.Tab tab = tabLayout.getTabAt(expectedIndex);
                if (tab != null) tab.select();
            }
        }
    }

    private void updateSelectedFileCard(@Nullable CryptoWorkflowSession.SelectedSource source) {
        if (getContext() == null) return;
        if (source == null || source.getName().isEmpty()) {
            if (tvSelectedFileName != null) tvSelectedFileName.setText("No file selected");
            if (tvSelectedFileLocation != null) {
                tvSelectedFileLocation.setText("Tap Select File to choose one file using FileGuard.");
            }
            if (tvSelectedFileMeta != null) tvSelectedFileMeta.setVisibility(View.GONE);
            if (ivSelectedIcon != null) {
                ivSelectedIcon.setImageResource(R.drawable.ic_files);
                ivSelectedIcon.setColorFilter(ContextCompat.getColor(getContext(), R.color.text_muted));
            }
            return;
        }

        if (tvSelectedFileName != null) tvSelectedFileName.setText(source.getName());
        if (tvSelectedFileLocation != null) {
            tvSelectedFileLocation.setText("Location: " + CryptoWorkflowHelper.formatDisplayPath(source.getLocation()));
        }
        if (tvSelectedFileMeta != null) {
            tvSelectedFileMeta.setVisibility(View.VISIBLE);
            tvSelectedFileMeta.setText("Size: " + StorageStatsHelper.formatBytes(source.getSizeBytes()));
        }
        if (ivSelectedIcon != null) {
            String lower = source.getName().toLowerCase();
            if (lower.endsWith(".fgenc") || lower.endsWith(".enc")) {
                ivSelectedIcon.setImageResource(R.drawable.ic_encrypt);
            } else {
                ivSelectedIcon.setImageResource(R.drawable.ic_files);
            }
            ivSelectedIcon.setColorFilter(ContextCompat.getColor(getContext(), R.color.accent_primary));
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
            showEncryptionPasswordDialog();
        } else {
            showDecryptionPasswordDialog();
        }
    }

    private void openInternalSourceBrowser() {
        if (!isAdded() || isStateSaved() || (activeDialog != null && activeDialog.isShowing())) {
            return;
        }
        FileBrowserFragment browser = FileBrowserFragment.newInstance(
                FileBrowserMode.SOURCE_FILE_SELECTION,
                REQ_SOURCE_FILE,
                null,
                null
        );
        getParentFragmentManager().beginTransaction()
                .replace(R.id.fragment_container, browser, "SOURCE_FILE_BROWSER")
                .addToBackStack("SOURCE_FILE_BROWSER")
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

            openInternalDestinationBrowser(viewModel.getProposedOutputFilenameForActiveMode());
        }));

        activeDialog = dialog;
        dialog.show();
    }

    private void showDecryptionPasswordDialog() {
        if (getContext() == null) return;

        View dialogView = LayoutInflater.from(getContext()).inflate(R.layout.dialog_decrypt_password, null);
        TextInputLayout tilPwd = dialogView.findViewById(R.id.til_dialog_decrypt_password);
        TextInputEditText etPwd = dialogView.findViewById(R.id.et_dialog_decrypt_password);

        AlertDialog dialog = new MaterialAlertDialogBuilder(getContext())
                .setTitle("Decryption Password")
                .setView(dialogView)
                .setCancelable(true)
                .setPositiveButton("Verify & Continue", null)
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
            viewModel.startDecryptionValidation(pwd);
            CryptoWorkflowHelper.zeroCharArray(pwd);
        }));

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

        String message = "Source file:\n" + srcName
                + "\n\nDestination folder:\n" + displayDest
                + "\n\nOutput filename:\n" + outputFilename
                + "\n\nThe original source file will be preserved.";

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
        tvProgressMessage = view.findViewById(R.id.tv_crypto_progress_message);
        progressDialogBar = view.findViewById(R.id.progress_crypto_dialog);
        tvProgressPercent = view.findViewById(R.id.tv_crypto_progress_percent);

        String status = viewModel.getStatusText().getValue();
        if (tvProgressMessage != null && status != null) {
            tvProgressMessage.setText(status);
        }

        progressDialog = new MaterialAlertDialogBuilder(getContext())
                .setTitle(viewModel.getActiveModeValue() == CryptoOperationMode.ENCRYPT ? "Encrypting" : "Decrypting")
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
        tvProgressMessage = null;
        progressDialogBar = null;
        tvProgressPercent = null;
    }

    private void showResultDialog(String title, String message, boolean success) {
        if (getContext() == null || !isAdded()) return;
        new MaterialAlertDialogBuilder(getContext())
                .setTitle(title)
                .setMessage(message)
                .setIcon(success ? R.drawable.ic_check_circle : R.drawable.ic_error)
                .setPositiveButton("OK", null)
                .show();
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
