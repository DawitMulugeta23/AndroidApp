package com.fileguard.app.fragments;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.fileguard.app.R;
import com.fileguard.app.adapters.VaultFileAdapter;
import com.fileguard.app.security.passwordhouse.ClipboardProtectionManager;
import com.fileguard.app.security.passwordhouse.MasterPasswordManager;
import com.fileguard.app.storage.StorageStatsHelper;
import com.fileguard.app.vault.VaultFile;
import com.fileguard.app.vault.VaultFolder;
import com.fileguard.app.viewmodels.PrivateVaultViewModel;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;

import java.util.List;

/**
 * Fragment orchestrating Private Vault authentication, protected storage browsing,
 * folder management, Copy/Move to Vault file imports, and authenticated SAF file exports.
 */
public class PrivateVaultFragment extends BaseFragment implements VaultFileAdapter.OnItemClickListener {

    private PrivateVaultViewModel viewModel;
    private VaultFileAdapter adapter;

    private View layoutLocked;
    private View layoutUnlocked;
    private View layoutEmpty;

    private TextInputEditText etUnlockPassword;
    private TextView tvStorageSize;
    private TextView tvFilesCount;

    private ActivityResultLauncher<Intent> importFileLauncher;
    private ActivityResultLauncher<Intent> exportFolderLauncher;

    private VaultFile pendingExportFile;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_private_vault, container, false);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setupPickers();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        viewModel = new ViewModelProvider(this).get(PrivateVaultViewModel.class);

        initViews(view);
        setupActions(view);
        observeViewModel();

        requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(), new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (Boolean.TRUE.equals(viewModel.getIsUnlocked().getValue()) && viewModel.canNavigateUp()) {
                    viewModel.navigateUp();
                    return;
                }
                setEnabled(false);
                requireActivity().getOnBackPressedDispatcher().onBackPressed();
                if (isAdded()) {
                    setEnabled(true);
                }
            }
        });

        viewModel.checkVaultState();
    }

    private void setupPickers() {
        importFileLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        Uri sourceUri = result.getData().getData();
                        if (sourceUri != null) {
                            promptImportModeAndExecute(sourceUri);
                        }
                    }
                }
        );

        exportFolderLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        Uri destFolderUri = result.getData().getData();
                        if (destFolderUri != null && pendingExportFile != null) {
                            executeExport(pendingExportFile, destFolderUri);
                        }
                    }
                }
        );
    }

    private void initViews(View view) {
        MaterialToolbar toolbar = view.findViewById(R.id.vault_toolbar);
        if (toolbar != null) {
            toolbar.setNavigationIcon(R.drawable.ic_vault);
        }

        layoutLocked = view.findViewById(R.id.layout_vault_locked);
        layoutUnlocked = view.findViewById(R.id.layout_vault_unlocked);
        layoutEmpty = view.findViewById(R.id.layout_vault_empty);

        etUnlockPassword = view.findViewById(R.id.et_vault_unlock_password);
        tvStorageSize = view.findViewById(R.id.tv_vault_storage_size);
        tvFilesCount = view.findViewById(R.id.tv_vault_files_count);

        RecyclerView rvItems = view.findViewById(R.id.rv_vault_items);
        adapter = new VaultFileAdapter(this);
        if (rvItems != null) {
            rvItems.setLayoutManager(new LinearLayoutManager(requireContext()));
            rvItems.setAdapter(adapter);
        }
    }

    private void setupActions(View view) {
        // Unlock Vault Button
        view.findViewById(R.id.btn_unlock_vault).setOnClickListener(v -> {
            String pwd = etUnlockPassword != null && etUnlockPassword.getText() != null ? etUnlockPassword.getText().toString() : "";
            if (pwd.isEmpty()) {
                Toast.makeText(requireContext(), "Please enter master password", Toast.LENGTH_SHORT).show();
                return;
            }
            viewModel.unlockVault(pwd.toCharArray());
        });

        // Lock Vault Dashboard Button
        view.findViewById(R.id.btn_lock_vault_dashboard).setOnClickListener(v -> viewModel.lockVault());

        // Import File FAB/Button
        view.findViewById(R.id.btn_import_file_vault).setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
            importFileLauncher.launch(intent);
        });

        // Create Folder Button
        view.findViewById(R.id.btn_create_folder_vault).setOnClickListener(v -> promptCreateFolder());
    }

    private void observeViewModel() {
        viewModel.getIsUnlocked().observe(getViewLifecycleOwner(), unlocked -> {
            boolean active = Boolean.TRUE.equals(unlocked);
            if (layoutLocked != null) layoutLocked.setVisibility(active ? View.GONE : View.VISIBLE);
            if (layoutUnlocked != null) layoutUnlocked.setVisibility(active ? View.VISIBLE : View.GONE);
        });

        viewModel.getFoldersList().observe(getViewLifecycleOwner(), folders -> {
            updateAdapterData();
        });

        viewModel.getFilesList().observe(getViewLifecycleOwner(), files -> {
            updateAdapterData();
        });

        viewModel.getTotalEncryptedBytes().observe(getViewLifecycleOwner(), bytes -> {
            if (tvStorageSize != null) tvStorageSize.setText(StorageStatsHelper.formatBytes(bytes != null ? bytes : 0L));
        });

        viewModel.getTotalFilesCount().observe(getViewLifecycleOwner(), count -> {
            if (tvFilesCount != null) tvFilesCount.setText((count != null ? count : 0) + " protected files");
        });

        viewModel.getRecoveryKeyPrompt().observe(getViewLifecycleOwner(), prompt -> {
            if (prompt != null) {
                showRecoveryKeyConfirmationDialog(prompt);
            }
        });

        viewModel.getErrorMessage().observe(getViewLifecycleOwner(), error -> {
            if (error != null) {
                Toast.makeText(requireContext(), error, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void updateAdapterData() {
        List<VaultFolder> folders = viewModel.getFoldersList().getValue();
        List<VaultFile> files = viewModel.getFilesList().getValue();
        adapter.setData(folders, files);

        boolean empty = (folders == null || folders.isEmpty()) && (files == null || files.isEmpty());
        if (layoutEmpty != null) layoutEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
    }

    @Override
    public void onFolderClick(VaultFolder folder) {
        if (folder != null) {
            viewModel.navigateToFolder(folder.getId());
        }
    }

    @Override
    public void onFileClick(VaultFile file) {
        if (file != null) {
            showFileDetailsDialog(file);
        }
    }

    @Override
    public void onFileMoreClick(VaultFile file, View anchor) {
        if (file == null || anchor == null) return;
        PopupMenu popup = new PopupMenu(requireContext(), anchor);
        popup.getMenu().add("Export to Device Storage");
        popup.getMenu().add("Details");
        popup.getMenu().add("Delete from Vault");

        popup.setOnMenuItemClickListener(item -> {
            String title = item.getTitle().toString();
            if ("Export to Device Storage".equals(title)) {
                pendingExportFile = file;
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                exportFolderLauncher.launch(intent);
            } else if ("Details".equals(title)) {
                showFileDetailsDialog(file);
            } else if ("Delete from Vault".equals(title)) {
                confirmDeleteVaultFile(file);
            }
            return true;
        });

        popup.show();
    }

    private void promptImportModeAndExecute(Uri sourceUri) {
        String[] options = new String[]{"Copy to Vault (Keep Original File)", "Move to Vault (Delete Original File After Verification)"};

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Select Vault Import Option")
                .setItems(options, (dialog, which) -> {
                    boolean moveMode = (which == 1);
                    viewModel.importFile(sourceUri, moveMode, () ->
                            requireActivity().runOnUiThread(() ->
                                    Toast.makeText(requireContext(), "File imported into Private Vault successfully", Toast.LENGTH_SHORT).show()));
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void executeExport(VaultFile vaultFile, Uri destFolderUri) {
        viewModel.exportFile(vaultFile, destFolderUri, () ->
                requireActivity().runOnUiThread(() ->
                        Toast.makeText(requireContext(), "File exported and authenticated successfully", Toast.LENGTH_SHORT).show()));
    }

    private void promptCreateFolder() {
        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_create_folder, null);
        EditText etFolderName = dialogView.findViewById(R.id.et_folder_name);

        new AlertDialog.Builder(requireContext())
                .setView(dialogView)
                .setPositiveButton("Create", (dialog, which) -> {
                    String name = etFolderName != null ? etFolderName.getText().toString() : "";
                    if (!name.trim().isEmpty()) {
                        viewModel.createFolder(name.trim(), () ->
                                requireActivity().runOnUiThread(() ->
                                        Toast.makeText(requireContext(), "Vault folder created", Toast.LENGTH_SHORT).show()));
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirmDeleteVaultFile(VaultFile file) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Delete from Private Vault?")
                .setMessage("Are you sure you want to delete '" + file.getOriginalDisplayName() + "' from your Private Vault? Encrypted data will be permanently removed.")
                .setPositiveButton("Delete", (dialog, which) -> {
                    viewModel.deleteVaultFile(file, () ->
                            requireActivity().runOnUiThread(() ->
                                    Toast.makeText(requireContext(), "File removed from Private Vault", Toast.LENGTH_SHORT).show()));
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showRecoveryKeyConfirmationDialog(MasterPasswordManager.RecoveryKeyPrompt prompt) {
        String key = prompt.getRecoveryKey();
        String title = prompt.isOldKeyInvalidated()
                ? "New Recovery Key Issued"
                : "Vault Recovery Key Generated";
        String intro = prompt.isOldKeyInvalidated()
                ? "Your vault recovery has been upgraded. Your old recovery key no longer works. Save this new recovery key in a safe offline location."
                : "Save this 24-character Recovery Key in a safe offline location. If you ever forget your Master Password, this key is the ONLY way to recover your vault.";

        LinearLayout container = new LinearLayout(requireContext());
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        container.setPadding(pad, pad / 2, pad, 0);

        TextView tvMessage = new TextView(requireContext());
        tvMessage.setText(intro);
        container.addView(tvMessage);

        TextView tvKey = new TextView(requireContext());
        tvKey.setText(key);
        tvKey.setTextIsSelectable(true);
        tvKey.setTypeface(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD);
        tvKey.setTextSize(16f);
        tvKey.setPadding(0, pad, 0, pad / 2);
        container.addView(tvKey);

        CheckBox cbConfirmed = new CheckBox(requireContext());
        cbConfirmed.setText("I have saved this recovery key offline");
        container.addView(cbConfirmed);

        AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(title)
                .setView(container)
                .setPositiveButton("Continue", null)
                .setNeutralButton("Copy Recovery Key", null)
                .setCancelable(false)
                .create();

        dialog.setOnShowListener(d -> {
            android.widget.Button btnContinue = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            android.widget.Button btnCopy = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
            btnContinue.setEnabled(false);
            cbConfirmed.setOnCheckedChangeListener((buttonView, isChecked) -> btnContinue.setEnabled(isChecked));
            btnCopy.setOnClickListener(v -> {
                ClipboardProtectionManager.copyToClipboard(requireContext(), "Recovery Key", key);
                Toast.makeText(requireContext(), "Recovery key copied (clears in 30s)", Toast.LENGTH_SHORT).show();
            });
            btnContinue.setOnClickListener(v -> {
                if (!cbConfirmed.isChecked()) return;
                viewModel.confirmRecoveryKeySaved();
                dialog.dismiss();
            });
        });
        dialog.show();
    }

    private void showFileDetailsDialog(VaultFile file) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Vault File Details")
                .setMessage("File Name: " + file.getOriginalDisplayName() +
                        "\nCategory: " + file.getCategoryId() +
                        "\nOriginal Size: " + file.getFormattedSize() +
                        "\nMIME Type: " + file.getMimeType() +
                        "\nEncryption: AES-256-GCM (v" + file.getEncryptionVersion() + ")" +
                        "\nStorage Location: App-Private Hardware Storage")
                .setPositiveButton("Export", (dialog, which) -> {
                    pendingExportFile = file;
                    Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                    exportFolderLauncher.launch(intent);
                })
                .setNegativeButton("Close", null)
                .show();
    }
}
