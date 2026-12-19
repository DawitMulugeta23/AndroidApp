package com.fileguard.app.fragments;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.fileguard.app.R;
import com.fileguard.app.viewmodels.FileBackupViewModel;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.progressindicator.LinearProgressIndicator;

/**
 * Fragment orchestrating Full/Incremental Backups, Smart Recycle Bin,
 * SHA-256 File Versioning, Verified File Restore, and Interrupted Operation Recovery.
 */
public class FileBackupFragment extends BaseFragment {

    private FileBackupViewModel viewModel;

    private TextView tvRecoveredOps;
    private TextView tvStatusText;
    private LinearProgressIndicator progressBackup;

    private View btnCreateBackup;
    private View btnMoveRecycle;
    private View btnTrackVersion;
    private View btnRestoreFile;
    private View btnRecoverOps;

    private ActivityResultLauncher<Intent> backupSourceLauncher;
    private ActivityResultLauncher<Intent> backupDestFolderLauncher;
    private ActivityResultLauncher<Intent> recycleSourceLauncher;
    private ActivityResultLauncher<Intent> versionSourceLauncher;
    private ActivityResultLauncher<Intent> restoreSourceLauncher;
    private ActivityResultLauncher<Intent> restoreDestFolderLauncher;

    private Uri pendingBackupSourceUri;
    private Uri pendingRestoreSourceUri;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_backup_restore, container, false);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setupPickers();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        viewModel = new ViewModelProvider(this).get(FileBackupViewModel.class);

        initViews(view);
        setupActions();
        observeViewModel();
    }

    private void setupPickers() {
        backupSourceLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        pendingBackupSourceUri = result.getData().getData();
                        if (pendingBackupSourceUri != null) {
                            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                            backupDestFolderLauncher.launch(intent);
                        }
                    }
                }
        );

        backupDestFolderLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        Uri destFolder = result.getData().getData();
                        if (destFolder != null && pendingBackupSourceUri != null) {
                            viewModel.createFullBackup(pendingBackupSourceUri, destFolder, "backup_" + System.currentTimeMillis(), () ->
                                    requireActivity().runOnUiThread(() ->
                                            Toast.makeText(requireContext(), "Full backup created and verified successfully", Toast.LENGTH_SHORT).show()));
                        }
                    }
                }
        );

        recycleSourceLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        Uri sourceUri = result.getData().getData();
                        if (sourceUri != null) {
                            String name = sourceUri.getLastPathSegment() != null ? sourceUri.getLastPathSegment() : "file";
                            viewModel.moveToRecycleBin(sourceUri, name, 0, () ->
                                    requireActivity().runOnUiThread(() ->
                                            Toast.makeText(requireContext(), "Moved file to Smart Recycle Bin", Toast.LENGTH_SHORT).show()));
                        }
                    }
                }
        );

        versionSourceLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        Uri sourceUri = result.getData().getData();
                        if (sourceUri != null) {
                            String logicalId = sourceUri.getLastPathSegment() != null ? sourceUri.getLastPathSegment() : "tracked_file";
                            viewModel.createFileVersion(sourceUri, logicalId, () ->
                                    requireActivity().runOnUiThread(() ->
                                            Toast.makeText(requireContext(), "Tracked new SHA-256 file version", Toast.LENGTH_SHORT).show()));
                        }
                    }
                }
        );

        restoreSourceLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        pendingRestoreSourceUri = result.getData().getData();
                        if (pendingRestoreSourceUri != null) {
                            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                            restoreDestFolderLauncher.launch(intent);
                        }
                    }
                }
        );

        restoreDestFolderLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        Uri destFolder = result.getData().getData();
                        if (destFolder != null && pendingRestoreSourceUri != null) {
                            String restoredName = "restored_" + System.currentTimeMillis();
                            viewModel.restoreFile(pendingRestoreSourceUri, destFolder, restoredName, null, () ->
                                    requireActivity().runOnUiThread(() ->
                                            Toast.makeText(requireContext(), "File restored and verified clean", Toast.LENGTH_SHORT).show()));
                        }
                    }
                }
        );
    }

    private void initViews(View view) {
        MaterialToolbar toolbar = view.findViewById(R.id.backup_toolbar);
        if (toolbar != null) {
            toolbar.setNavigationIcon(R.drawable.ic_backup);
        }

        tvRecoveredOps = view.findViewById(R.id.tv_stat_recovered_ops);
        tvStatusText = view.findViewById(R.id.tv_backup_status);
        progressBackup = view.findViewById(R.id.progress_backup);

        btnCreateBackup = view.findViewById(R.id.btn_create_backup);
        btnMoveRecycle = view.findViewById(R.id.btn_move_recycle);
        btnTrackVersion = view.findViewById(R.id.btn_track_version);
        btnRestoreFile = view.findViewById(R.id.btn_restore_file);
        btnRecoverOps = view.findViewById(R.id.btn_recover_ops);
    }

    private void setupActions() {
        if (btnCreateBackup != null) {
            btnCreateBackup.setOnClickListener(v -> {
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("*/*");
                backupSourceLauncher.launch(intent);
            });
        }

        if (btnMoveRecycle != null) {
            btnMoveRecycle.setOnClickListener(v -> {
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("*/*");
                recycleSourceLauncher.launch(intent);
            });
        }

        if (btnTrackVersion != null) {
            btnTrackVersion.setOnClickListener(v -> {
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("*/*");
                versionSourceLauncher.launch(intent);
            });
        }

        if (btnRestoreFile != null) {
            btnRestoreFile.setOnClickListener(v -> {
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("*/*");
                restoreSourceLauncher.launch(intent);
            });
        }

        if (btnRecoverOps != null) {
            btnRecoverOps.setOnClickListener(v -> viewModel.recoverInterruptedOperations());
        }
    }

    private void observeViewModel() {
        viewModel.getRecoveryCount().observe(getViewLifecycleOwner(), count -> {
            if (tvRecoveredOps != null) tvRecoveredOps.setText(String.valueOf(count));
        });

        viewModel.getIsProcessing().observe(getViewLifecycleOwner(), processing -> {
            boolean active = Boolean.TRUE.equals(processing);
            if (progressBackup != null) progressBackup.setVisibility(active ? View.VISIBLE : View.GONE);
            if (btnCreateBackup != null) btnCreateBackup.setEnabled(!active);
        });

        viewModel.getStatusText().observe(getViewLifecycleOwner(), status -> {
            if (tvStatusText != null) tvStatusText.setText(status);
        });

        viewModel.getErrorMessage().observe(getViewLifecycleOwner(), err -> {
            if (err != null) Toast.makeText(requireContext(), err, Toast.LENGTH_LONG).show();
        });
    }
}
