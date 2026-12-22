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
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.fileguard.app.R;
import com.fileguard.app.adapters.IntegrityCheckAdapter;
import com.fileguard.app.integrity.FileIntegrityBaseline;
import com.fileguard.app.integrity.FileIntegrityCheck;

import com.fileguard.app.models.FileItem;
import com.fileguard.app.storage.MediaStoreManager;
import com.fileguard.app.utils.AppLogger;
import com.fileguard.app.viewmodels.IntegrityViewModel;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.util.List;

/**
 * Fragment orchestrating file integrity baseline management, SHA-256 verification scans,
 * portable Checksum Manifest export/import via SAF, and explicit baseline approval workflows.
 */
public class IntegrityCheckerFragment extends BaseFragment {

    private static final String TAG = "IntegrityCheckerFragment";

    private IntegrityViewModel viewModel;
    private IntegrityCheckAdapter adapter;

    private TextView tvVerifiedCount;
    private TextView tvModifiedCount;
    private TextView tvMissingCount;
    private TextView tvStatusText;

    private LinearProgressIndicator progressIntegrity;
    private View btnScanIntegrity;
    private View btnExportManifest;
    private View btnImportManifest;
    private View layoutEmptyState;

    private ActivityResultLauncher<Intent> exportManifestLauncher;
    private ActivityResultLauncher<Intent> importManifestLauncher;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_integrity_checker, container, false);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setupPickers();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        viewModel = new ViewModelProvider(this).get(IntegrityViewModel.class);

        initViews(view);
        setupActions();
        observeViewModel();

        viewModel.loadIntegrityData();
    }

    private void setupPickers() {
        exportManifestLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        Uri targetSafUri = result.getData().getData();
                        if (targetSafUri != null) {
                            executeExportManifest(targetSafUri);
                        }
                    }
                }
        );

        importManifestLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        Uri sourceSafUri = result.getData().getData();
                        if (sourceSafUri != null) {
                            viewModel.importManifest(sourceSafUri, () ->
                                    requireActivity().runOnUiThread(() ->
                                            Toast.makeText(requireContext(), "Checksum Manifest imported and validated successfully", Toast.LENGTH_SHORT).show()));
                        }
                    }
                }
        );
    }

    private void initViews(View view) {
        MaterialToolbar toolbar = view.findViewById(R.id.integrity_toolbar);
        if (toolbar != null) {
            toolbar.setNavigationIcon(R.drawable.ic_integrity);
        }

        tvVerifiedCount = view.findViewById(R.id.tv_stat_verified);
        tvModifiedCount = view.findViewById(R.id.tv_stat_modified);
        tvMissingCount = view.findViewById(R.id.tv_stat_missing);

        tvStatusText = view.findViewById(R.id.tv_integrity_status);
        progressIntegrity = view.findViewById(R.id.progress_integrity);

        btnScanIntegrity = view.findViewById(R.id.btn_scan_integrity);
        btnExportManifest = view.findViewById(R.id.btn_export_manifest);
        btnImportManifest = view.findViewById(R.id.btn_import_manifest);
        layoutEmptyState = view.findViewById(R.id.layout_integrity_empty);

        RecyclerView rvList = view.findViewById(R.id.rv_integrity_list);
        adapter = new IntegrityCheckAdapter((baseline, newSha256, newSize) -> promptApproveNewBaseline(baseline, newSha256, newSize));

        if (rvList != null) {
            rvList.setLayoutManager(new LinearLayoutManager(requireContext()));
            rvList.setAdapter(adapter);
        }
    }

    private void setupActions() {
        if (btnScanIntegrity != null) {
            btnScanIntegrity.setOnClickListener(v -> {
                // If no baselines exist yet, automatically create baselines for device files
                List<FileIntegrityBaseline> baselines = viewModel.getBaselinesList().getValue();
                if (baselines == null || baselines.isEmpty()) {
                    autoCreateInitialBaselinesAndVerify();
                } else {
                    viewModel.verifyAllActiveBaselines();
                }
            });
        }

        if (btnExportManifest != null) {
            btnExportManifest.setOnClickListener(v -> {
                Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("application/json");
                intent.putExtra(Intent.EXTRA_TITLE, "fileguard_checksum_manifest.json");
                exportManifestLauncher.launch(intent);
            });
        }

        if (btnImportManifest != null) {
            btnImportManifest.setOnClickListener(v -> {
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("*/*");
                importManifestLauncher.launch(intent);
            });
        }
    }

    private void observeViewModel() {
        viewModel.getVerifiedCount().observe(getViewLifecycleOwner(), count -> {
            if (tvVerifiedCount != null) tvVerifiedCount.setText(String.valueOf(count));
        });

        viewModel.getModifiedCount().observe(getViewLifecycleOwner(), count -> {
            if (tvModifiedCount != null) tvModifiedCount.setText(String.valueOf(count));
        });

        viewModel.getMissingCount().observe(getViewLifecycleOwner(), count -> {
            int missing = count != null ? count : 0;
            int inac = viewModel.getInaccessibleCount().getValue() != null ? viewModel.getInaccessibleCount().getValue() : 0;
            if (tvMissingCount != null) tvMissingCount.setText(String.valueOf(missing + inac));
        });

        viewModel.getIsScanning().observe(getViewLifecycleOwner(), scanning -> {
            boolean active = Boolean.TRUE.equals(scanning);
            if (progressIntegrity != null) progressIntegrity.setVisibility(active ? View.VISIBLE : View.GONE);
            if (btnScanIntegrity != null) btnScanIntegrity.setEnabled(!active);
        });

        viewModel.getStatusText().observe(getViewLifecycleOwner(), status -> {
            if (tvStatusText != null) tvStatusText.setText(status);
        });

        viewModel.getProgressPercent().observe(getViewLifecycleOwner(), pct -> {
            if (progressIntegrity != null && pct != null) progressIntegrity.setProgress(pct);
        });

        viewModel.getBaselinesList().observe(getViewLifecycleOwner(), baselines -> {
            updateAdapterData();
        });

        viewModel.getLatestChecksList().observe(getViewLifecycleOwner(), checks -> {
            updateAdapterData();
        });

        viewModel.getErrorMessage().observe(getViewLifecycleOwner(), err -> {
            if (err != null) Toast.makeText(requireContext(), err, Toast.LENGTH_LONG).show();
        });
    }

    private void updateAdapterData() {
        List<FileIntegrityBaseline> baselines = viewModel.getBaselinesList().getValue();
        List<FileIntegrityCheck> checks = viewModel.getLatestChecksList().getValue();

        adapter.setData(baselines, checks);
        boolean empty = baselines == null || baselines.isEmpty();
        if (layoutEmptyState != null) layoutEmptyState.setVisibility(empty ? View.VISIBLE : View.GONE);
    }

    private void autoCreateInitialBaselinesAndVerify() {
        Toast.makeText(requireContext(), "Discovering device files to establish initial SHA-256 baselines...", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            try {
                MediaStoreManager manager = new MediaStoreManager(requireContext());
                List<FileItem> items = manager.queryAllDeviceFiles();

                for (FileItem item : items) {
                    if (item != null && item.getUri() != null && !item.isDirectory()) {
                        viewModel.createBaselineForFile(item, null);
                    }
                }
                viewModel.verifyAllActiveBaselines();
            } catch (Exception e) {
                AppLogger.e(TAG, "Error creating initial baselines", e);
            }
        }).start();
    }

    private void executeExportManifest(Uri targetSafUri) {
        new Thread(() -> {
            MediaStoreManager manager = new MediaStoreManager(requireContext());
            List<FileItem> items = manager.queryAllDeviceFiles();
            viewModel.generateAndExportManifest(items, targetSafUri, () ->
                    requireActivity().runOnUiThread(() ->
                            Toast.makeText(requireContext(), "Checksum Manifest exported successfully", Toast.LENGTH_SHORT).show()));
        }).start();
    }

    private void promptApproveNewBaseline(FileIntegrityBaseline baseline, String newSha256, long newSize) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Approve New Baseline?")
                .setMessage("A digest mismatch was detected for file:\n" + baseline.getLogicalIdentifier() +
                        "\n\nPrevious SHA-256: " + baseline.getExpectedSha256() +
                        "\nNew SHA-256: " + newSha256 +
                        "\n\nAre you sure you want to update the trusted baseline? This action cannot be undone.")
                .setPositiveButton("Approve Baseline", (dialog, which) -> {
                    viewModel.approveNewBaseline(baseline, newSha256, newSize, () ->
                            requireActivity().runOnUiThread(() ->
                                    Toast.makeText(requireContext(), "New trusted baseline established", Toast.LENGTH_SHORT).show()));
                })
                .setNegativeButton("Keep Original Baseline", null)
                .show();
    }
}
