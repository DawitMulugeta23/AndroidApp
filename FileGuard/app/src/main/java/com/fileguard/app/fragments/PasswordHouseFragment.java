package com.fileguard.app.fragments;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.fileguard.app.R;
import com.fileguard.app.adapters.PasswordEntryAdapter;
import com.fileguard.app.models.PasswordEntry;
import com.fileguard.app.security.passwordhouse.ClipboardProtectionManager;
import com.fileguard.app.security.passwordhouse.MasterPasswordManager;
import com.fileguard.app.security.passwordhouse.PasswordCredentialPayload;
import com.fileguard.app.security.passwordhouse.PasswordCustomField;
import com.fileguard.app.security.passwordhouse.PasswordStrengthAnalyzer;
import com.fileguard.app.security.passwordhouse.VaultLockManager;
import com.fileguard.app.viewmodels.PasswordHouseViewModel;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.slider.Slider;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.List;

/**
 * Fragment orchestrating Password House Master Password Setup, Unlock, Vault Dashboard,
 * Credential Management (CRUD), Password Generator, Strength Meter, and Encrypted Backups.
 */
public class PasswordHouseFragment extends BaseFragment {

    private PasswordHouseViewModel viewModel;
    private PasswordEntryAdapter adapter;

    private View layoutSetup;
    private View layoutUnlock;
    private View layoutDashboard;

    private TextInputEditText etSetupPassword;
    private TextInputEditText etSetupConfirm;
    private TextInputEditText etUnlockPassword;

    private TextInputEditText etSearch;
    private ChipGroup chipGroupCategories;

    private ActivityResultLauncher<Intent> exportBackupLauncher;
    private ActivityResultLauncher<Intent> importBackupLauncher;

    private PasswordEntry pendingExportEntryPlaceholder; // unused directly for file picking

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_password_house, container, false);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setupBackupPickers();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        viewModel = new ViewModelProvider(this).get(PasswordHouseViewModel.class);

        initViews(view);
        setupActions(view);
        observeViewModel();

        viewModel.checkVaultState();
    }

    private void setupBackupPickers() {
        exportBackupLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        Uri uri = result.getData().getData();
                        if (uri != null) {
                            promptPassphraseAndBackup(uri, true);
                        }
                    }
                }
        );

        importBackupLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        Uri uri = result.getData().getData();
                        if (uri != null) {
                            promptPassphraseAndBackup(uri, false);
                        }
                    }
                }
        );
    }

    private void initViews(View view) {
        MaterialToolbar toolbar = view.findViewById(R.id.password_toolbar);
        if (toolbar != null) {
            toolbar.setNavigationIcon(R.drawable.ic_password);
        }

        layoutSetup = view.findViewById(R.id.layout_master_setup);
        layoutUnlock = view.findViewById(R.id.layout_master_unlock);
        layoutDashboard = view.findViewById(R.id.layout_vault_dashboard);

        etSetupPassword = view.findViewById(R.id.et_setup_password);
        etSetupConfirm = view.findViewById(R.id.et_setup_confirm);
        etUnlockPassword = view.findViewById(R.id.et_unlock_password);

        etSearch = view.findViewById(R.id.et_search_passwords);
        chipGroupCategories = view.findViewById(R.id.chip_group_categories);

        RecyclerView rvEntries = view.findViewById(R.id.rv_password_entries);
        adapter = new PasswordEntryAdapter(this::showCredentialDetailsDialog);
        if (rvEntries != null) {
            rvEntries.setLayoutManager(new LinearLayoutManager(requireContext()));
            rvEntries.setAdapter(adapter);
        }
    }

    private void setupActions(View view) {
        // Setup Vault Action
        view.findViewById(R.id.btn_do_setup).setOnClickListener(v -> {
            String p1 = etSetupPassword != null && etSetupPassword.getText() != null ? etSetupPassword.getText().toString() : "";
            String p2 = etSetupConfirm != null && etSetupConfirm.getText() != null ? etSetupConfirm.getText().toString() : "";

            if (p1.length() < 6) {
                Toast.makeText(requireContext(), "Master password must be at least 6 characters", Toast.LENGTH_SHORT).show();
                return;
            }
            if (!p1.equals(p2)) {
                Toast.makeText(requireContext(), "Master passwords do not match", Toast.LENGTH_SHORT).show();
                return;
            }
            viewModel.setupVault(p1.toCharArray());
        });

        // Unlock Vault Action
        view.findViewById(R.id.btn_do_unlock).setOnClickListener(v -> {
            String p = etUnlockPassword != null && etUnlockPassword.getText() != null ? etUnlockPassword.getText().toString() : "";
            if (p.isEmpty()) {
                Toast.makeText(requireContext(), "Please enter master password", Toast.LENGTH_SHORT).show();
                return;
            }
            viewModel.unlockVault(p.toCharArray());
        });

        // Recovery Key Unlock
        view.findViewById(R.id.btn_recovery_key_unlock).setOnClickListener(v -> showRecoveryKeyDialog());

        // Lock Vault Action
        view.findViewById(R.id.btn_lock_vault).setOnClickListener(v -> viewModel.lockVault());

        // Add Credential FAB
        view.findViewById(R.id.btn_add_credential).setOnClickListener(v -> showAddEditCredentialDialog(null));

        // Generator Shortcut
        view.findViewById(R.id.btn_open_generator).setOnClickListener(v -> showPasswordGeneratorDialog(null));

        // Settings Shortcut
        view.findViewById(R.id.btn_vault_settings).setOnClickListener(v -> showVaultSettingsDialog());

        // Search Filter
        if (etSearch != null) {
            etSearch.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    filterList();
                }

                @Override
                public void afterTextChanged(Editable s) {}
            });
        }

        // Category Filter Chips
        if (chipGroupCategories != null) {
            chipGroupCategories.setOnCheckedChangeListener((group, checkedId) -> filterList());
        }
    }

    private void filterList() {
        String q = etSearch != null && etSearch.getText() != null ? etSearch.getText().toString() : "";
        String cat = "";
        if (chipGroupCategories != null) {
            int checked = chipGroupCategories.getCheckedChipId();
            if (checked == R.id.chip_cat_web) cat = "Websites";
            else if (checked == R.id.chip_cat_apps) cat = "Applications";
            else if (checked == R.id.chip_cat_banking) cat = "Banking & Finance";
        }
        viewModel.filterEntries(q, cat);
    }

    private void observeViewModel() {
        viewModel.getVaultState().observe(getViewLifecycleOwner(), state -> {
            if (state == null) return;
            layoutSetup.setVisibility(state == PasswordHouseViewModel.VaultState.UNINITIALIZED ? View.VISIBLE : View.GONE);
            layoutUnlock.setVisibility(state == PasswordHouseViewModel.VaultState.LOCKED ? View.VISIBLE : View.GONE);
            layoutDashboard.setVisibility(state == PasswordHouseViewModel.VaultState.UNLOCKED ? View.VISIBLE : View.GONE);

            if (state == PasswordHouseViewModel.VaultState.UNLOCKED) {
                VaultLockManager.getInstance().userActivityDetected(requireContext());
            }
        });

        viewModel.getEntriesList().observe(getViewLifecycleOwner(), entries -> {
            adapter.setEntries(entries);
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

    private void showCredentialDetailsDialog(PasswordEntry entry) {
        if (entry == null) return;
        PasswordCredentialPayload payload = viewModel.decryptPayloadForEntry(entry);
        if (payload == null) {
            Toast.makeText(requireContext(), "Failed to decrypt entry payload", Toast.LENGTH_SHORT).show();
            return;
        }

        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_credential_details, null);
        TextView tvTitle = dialogView.findViewById(R.id.tv_detail_title);
        TextView tvCategory = dialogView.findViewById(R.id.tv_detail_category);
        TextView tvUser = dialogView.findViewById(R.id.tv_detail_username);
        TextView tvPwd = dialogView.findViewById(R.id.tv_detail_password);
        TextView tvEmail = dialogView.findViewById(R.id.tv_detail_email);
        TextView tvWeb = dialogView.findViewById(R.id.tv_detail_website);
        TextView tvNotes = dialogView.findViewById(R.id.tv_detail_notes);

        if (tvTitle != null) tvTitle.setText(entry.getTitle());
        if (tvCategory != null) tvCategory.setText(entry.getCategory());
        if (tvUser != null) tvUser.setText(payload.getUsername());
        if (tvPwd != null) tvPwd.setText("••••••••••••");
        if (tvEmail != null) tvEmail.setText(payload.getEmail());
        if (tvWeb != null) tvWeb.setText(payload.getWebsiteUrl());
        if (tvNotes != null) tvNotes.setText(payload.getNotes());

        boolean[] isRevealed = new boolean[]{false};
        View btnReveal = dialogView.findViewById(R.id.btn_reveal_password);
        if (btnReveal != null) {
            btnReveal.setOnClickListener(v -> {
                isRevealed[0] = !isRevealed[0];
                if (tvPwd != null) tvPwd.setText(isRevealed[0] ? payload.getPassword() : "••••••••••••");
            });
        }

        View btnCopyUser = dialogView.findViewById(R.id.btn_copy_username);
        if (btnCopyUser != null) {
            btnCopyUser.setOnClickListener(v -> {
                ClipboardProtectionManager.copyToClipboard(requireContext(), "Username", payload.getUsername());
                Toast.makeText(requireContext(), "Username copied", Toast.LENGTH_SHORT).show();
            });
        }

        View btnCopyPwd = dialogView.findViewById(R.id.btn_copy_password);
        if (btnCopyPwd != null) {
            btnCopyPwd.setOnClickListener(v -> {
                ClipboardProtectionManager.copyToClipboard(requireContext(), "Password", payload.getPassword());
                Toast.makeText(requireContext(), "Password copied (clears in 30s)", Toast.LENGTH_SHORT).show();
            });
        }

        new MaterialAlertDialogBuilder(requireContext())
                .setView(dialogView)
                .setPositiveButton("Edit", (dialog, which) -> showAddEditCredentialDialog(entry))
                .setNegativeButton("Delete", (dialog, which) -> {
                    new MaterialAlertDialogBuilder(requireContext())
                            .setTitle("Delete Credential?")
                            .setMessage("Are you sure you want to delete '" + entry.getTitle() + "'?")
                            .setPositiveButton("Delete", (d2, w2) -> viewModel.deleteCredential(entry.getId(), null))
                            .setNegativeButton("Cancel", null)
                            .show();
                })
                .setNeutralButton("Close", null)
                .show();
    }

    private void showAddEditCredentialDialog(PasswordEntry existingEntry) {
        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_add_edit_credential, null);

        TextView tvTitle = dialogView.findViewById(R.id.tv_dialog_title);
        TextInputLayout tilTitle = dialogView.findViewById(R.id.til_cred_title);
        TextInputLayout tilPwd = dialogView.findViewById(R.id.til_cred_password);
        TextInputEditText etTitle = dialogView.findViewById(R.id.et_cred_title);
        TextInputEditText etUser = dialogView.findViewById(R.id.et_cred_username);
        TextInputEditText etPwd = dialogView.findViewById(R.id.et_cred_password);
        TextView tvStrength = dialogView.findViewById(R.id.tv_cred_strength);

        // Preserve any existing metadata when editing an older entry
        String existingCategory = "General";
        String existingEmail = "";
        String existingWeb = "";
        String existingPkg = "";
        String existingNotes = "";
        List<PasswordCustomField> existingCustomFields = new ArrayList<>();

        if (existingEntry != null) {
            if (tvTitle != null) tvTitle.setText("Edit Credential");
            if (etTitle != null) etTitle.setText(existingEntry.getTitle());
            if (existingEntry.getCategory() != null && !existingEntry.getCategory().isEmpty()) {
                existingCategory = existingEntry.getCategory();
            }

            PasswordCredentialPayload payload = viewModel.decryptPayloadForEntry(existingEntry);
            if (payload != null) {
                if (etUser != null) etUser.setText(payload.getUsername());
                if (etPwd != null) etPwd.setText(payload.getPassword());
                existingEmail = payload.getEmail() != null ? payload.getEmail() : "";
                existingWeb = payload.getWebsiteUrl() != null ? payload.getWebsiteUrl() : "";
                existingPkg = payload.getAppPackageName() != null ? payload.getAppPackageName() : "";
                existingNotes = payload.getNotes() != null ? payload.getNotes() : "";
                if (payload.getCustomFields() != null) {
                    existingCustomFields = new ArrayList<>(payload.getCustomFields());
                }
            }
        }

        if (etPwd != null && tvStrength != null) {
            etPwd.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    PasswordStrengthAnalyzer.AnalysisResult res = viewModel.analyzePassword(s != null ? s.toString() : "");
                    tvStrength.setText("Strength: " + res.getRating().getLabel() + " (" + res.getSuggestion() + ")");
                }

                @Override
                public void afterTextChanged(Editable s) {}
            });
        }

        final String catToSave = existingCategory;
        final String emailToSave = existingEmail;
        final String webToSave = existingWeb;
        final String pkgToSave = existingPkg;
        final String notesToSave = existingNotes;
        final List<PasswordCustomField> customFieldsToSave = existingCustomFields;

        AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
                .setView(dialogView)
                .create();

        dialogView.findViewById(R.id.btn_cancel_cred).setOnClickListener(v -> dialog.dismiss());
        dialogView.findViewById(R.id.btn_save_cred).setOnClickListener(v -> {
            if (tilTitle != null) tilTitle.setError(null);
            if (tilPwd != null) tilPwd.setError(null);

            String title = etTitle != null && etTitle.getText() != null ? etTitle.getText().toString().trim() : "";
            String user = etUser != null && etUser.getText() != null ? etUser.getText().toString().trim() : "";
            String pwd = etPwd != null && etPwd.getText() != null ? etPwd.getText().toString() : "";

            boolean valid = true;
            if (title.isEmpty()) {
                if (tilTitle != null) tilTitle.setError("Please enter the app or service name");
                valid = false;
            }
            if (pwd.isEmpty()) {
                if (tilPwd != null) tilPwd.setError("Please enter the password");
                valid = false;
            }
            if (!valid) return;

            long entryId = existingEntry != null ? existingEntry.getId() : 0;
            viewModel.saveCredential(entryId, title, catToSave, user, pwd, emailToSave, webToSave, pkgToSave, notesToSave, customFieldsToSave, () -> {
                requireActivity().runOnUiThread(() -> {
                    Toast.makeText(requireContext(), "Credential saved successfully", Toast.LENGTH_SHORT).show();
                    dialog.dismiss();
                });
            });
        });

        dialog.show();
    }

    private void showPasswordGeneratorDialog(TextInputEditText targetField) {
        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_password_generator, null);

        TextView tvPreview = dialogView.findViewById(R.id.tv_gen_preview);
        TextView tvLengthLabel = dialogView.findViewById(R.id.tv_gen_length_label);
        Slider slider = dialogView.findViewById(R.id.slider_gen_length);

        CheckBox cbUpper = dialogView.findViewById(R.id.cb_gen_upper);
        CheckBox cbLower = dialogView.findViewById(R.id.cb_gen_lower);
        CheckBox cbDigits = dialogView.findViewById(R.id.cb_gen_digits);
        CheckBox cbSymbols = dialogView.findViewById(R.id.cb_gen_symbols);

        Runnable updateGen = () -> {
            int len = slider != null ? (int) slider.getValue() : 16;
            if (tvLengthLabel != null) tvLengthLabel.setText("Password Length: " + len);
            boolean up = cbUpper != null && cbUpper.isChecked();
            boolean lo = cbLower != null && cbLower.isChecked();
            boolean dig = cbDigits != null && cbDigits.isChecked();
            boolean sym = cbSymbols != null && cbSymbols.isChecked();

            String pwd = viewModel.generatePassword(len, up, lo, dig, sym);
            if (tvPreview != null) tvPreview.setText(pwd);
        };

        if (slider != null) {
            slider.addOnChangeListener((s, val, fromUser) -> updateGen.run());
        }
        if (cbUpper != null) cbUpper.setOnCheckedChangeListener((b, c) -> updateGen.run());
        if (cbLower != null) cbLower.setOnCheckedChangeListener((b, c) -> updateGen.run());
        if (cbDigits != null) cbDigits.setOnCheckedChangeListener((b, c) -> updateGen.run());
        if (cbSymbols != null) cbSymbols.setOnCheckedChangeListener((b, c) -> updateGen.run());

        dialogView.findViewById(R.id.btn_gen_refresh).setOnClickListener(v -> updateGen.run());
        updateGen.run();

        AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
                .setView(dialogView)
                .create();

        dialogView.findViewById(R.id.btn_gen_close).setOnClickListener(v -> dialog.dismiss());
        dialogView.findViewById(R.id.btn_gen_copy).setOnClickListener(v -> {
            String genPwd = tvPreview != null ? tvPreview.getText().toString() : "";
            ClipboardProtectionManager.copyToClipboard(requireContext(), "Generated Password", genPwd);
            if (targetField != null) targetField.setText(genPwd);
            Toast.makeText(requireContext(), "Password copied to clipboard", Toast.LENGTH_SHORT).show();
            dialog.dismiss();
        });

        dialog.show();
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

    private void showRecoveryKeyDialog() {
        EditText etRecKey = new EditText(requireContext());
        etRecKey.setHint("Enter 24-character Recovery Key");

        EditText etNewPwd = new EditText(requireContext());
        etNewPwd.setHint("New Master Password");
        etNewPwd.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);

        LinearLayout layout = new LinearLayout(requireContext());
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(32, 32, 32, 32);
        layout.addView(etRecKey);
        layout.addView(etNewPwd);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Vault Recovery")
                .setView(layout)
                .setPositiveButton("Reset Master Password", (dialog, which) -> {
                    String rec = etRecKey.getText().toString();
                    String pwd = etNewPwd.getText().toString();
                    if (rec.isEmpty() || pwd.length() < 6) {
                        Toast.makeText(requireContext(), "Invalid recovery key or short password", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    viewModel.unlockWithRecoveryKey(rec, pwd.toCharArray());
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showVaultSettingsDialog() {
        String[] options = new String[]{"Export Encrypted Vault Backup (.fgvlt)", "Import Encrypted Vault Backup (.fgvlt)"};

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Vault Security Settings")
                .setItems(options, (dialog, which) -> {
                    if (which == 0) { // Export
                        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                        intent.addCategory(Intent.CATEGORY_OPENABLE);
                        intent.setType("application/octet-stream");
                        intent.putExtra(Intent.EXTRA_TITLE, "fileguard_vault_backup.fgvlt");
                        exportBackupLauncher.launch(intent);
                    } else if (which == 1) { // Import
                        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                        intent.addCategory(Intent.CATEGORY_OPENABLE);
                        intent.setType("*/*");
                        importBackupLauncher.launch(intent);
                    }
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private void promptPassphraseAndBackup(Uri uri, boolean isExport) {
        EditText etPass = new EditText(requireContext());
        etPass.setHint("Backup Passphrase");
        etPass.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(isExport ? "Export Vault Backup" : "Import Vault Backup")
                .setMessage("Enter backup encryption passphrase:")
                .setView(etPass)
                .setPositiveButton("Proceed", (dialog, which) -> {
                    String p = etPass.getText().toString();
                    if (p.isEmpty()) return;
                    if (isExport) {
                        viewModel.exportBackup(uri, p.toCharArray(), () ->
                                requireActivity().runOnUiThread(() ->
                                        Toast.makeText(requireContext(), "Vault backup exported successfully", Toast.LENGTH_SHORT).show()));
                    } else {
                        viewModel.importBackup(uri, p.toCharArray(), () ->
                                requireActivity().runOnUiThread(() ->
                                        Toast.makeText(requireContext(), "Vault restored successfully", Toast.LENGTH_SHORT).show()));
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
