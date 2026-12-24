package com.fileguard.app.fragments;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.fileguard.app.R;
import com.fileguard.app.activities.MainActivity;
import com.fileguard.app.adapters.LargeFilesAdapter;
import com.fileguard.app.models.DeviceRamInfo;
import com.fileguard.app.models.FileItem;
import com.fileguard.app.navigation.NavigationDestination;
import com.fileguard.app.storage.StorageStatsHelper;
import com.fileguard.app.viewmodels.StorageAnalyzerViewModel;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;

/**
 * Fragment presenting Advanced Storage Analysis including StatFs hardware volume capacity,
 * ActivityManager system RAM, large file discovery, duplicate savings integration, and recommendations.
 */
public class StorageAnalyzerFragment extends BaseFragment implements LargeFilesAdapter.OnLargeFileActionListener {

    private StorageAnalyzerViewModel viewModel;
    private LargeFilesAdapter adapter;

    private TextView tvHealthBadge;
    private TextView tvStatFsPercent;
    private LinearProgressIndicator progressStatFs;
    private TextView tvStatFsUsed;
    private TextView tvStatFsFree;

    private TextView tvRamInfo;
    private TextView tvDupSavings;
    private LinearProgressIndicator progressAnalyzer;

    private MaterialButtonToggleGroup toggleThreshold;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_storage_analyzer, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        viewModel = new ViewModelProvider(this).get(StorageAnalyzerViewModel.class);

        initViews(view);
        setupActions();
        observeViewModel();

        viewModel.runFullAnalysis();
    }

    private void initViews(View view) {
        MaterialToolbar toolbar = view.findViewById(R.id.analyzer_toolbar);
        if (toolbar != null) {
            toolbar.setNavigationIcon(R.drawable.ic_storage);
        }

        tvHealthBadge = view.findViewById(R.id.tv_health_badge);
        tvStatFsPercent = view.findViewById(R.id.tv_statfs_percent);
        progressStatFs = view.findViewById(R.id.progress_statfs_storage);
        tvStatFsUsed = view.findViewById(R.id.tv_statfs_used);
        tvStatFsFree = view.findViewById(R.id.tv_statfs_free);

        tvRamInfo = view.findViewById(R.id.tv_ram_info);
        tvDupSavings = view.findViewById(R.id.tv_dup_savings);
        progressAnalyzer = view.findViewById(R.id.progress_analyzer);

        toggleThreshold = view.findViewById(R.id.toggle_large_file_threshold);

        RecyclerView rvLarge = view.findViewById(R.id.rv_large_files);
        adapter = new LargeFilesAdapter(this);
        if (rvLarge != null) {
            rvLarge.setLayoutManager(new LinearLayoutManager(requireContext()));
            rvLarge.setAdapter(adapter);
        }
    }

    private void setupActions() {
        View btnNavDup = getView() != null ? getView().findViewById(R.id.btn_nav_duplicates) : null;
        if (btnNavDup != null) {
            btnNavDup.setOnClickListener(v -> {
                if (getActivity() instanceof MainActivity) {
                    ((MainActivity) getActivity()).getNavigator().navigateTo(NavigationDestination.DUPLICATES);
                }
            });
        }

        if (toggleThreshold != null) {
            toggleThreshold.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
                if (!isChecked) return;
                if (checkedId == R.id.btn_thresh_100mb) {
                    viewModel.setThresholdAndAnalyze(100 * 1024 * 1024L);
                } else if (checkedId == R.id.btn_thresh_500mb) {
                    viewModel.setThresholdAndAnalyze(500 * 1024 * 1024L);
                } else if (checkedId == R.id.btn_thresh_1gb) {
                    viewModel.setThresholdAndAnalyze(1024 * 1024 * 1024L);
                }
            });
        }
    }

    private void observeViewModel() {
        viewModel.getAnalysisSummary().observe(getViewLifecycleOwner(), summary -> {
            if (summary == null) return;

            // 1. StatFs Storage Info
            StorageStatsHelper.StorageInfo storage = summary.getStorageInfo();
            if (storage != null && storage.totalBytes > 0) {
                if (tvStatFsPercent != null) tvStatFsPercent.setText(storage.usedPercentage + "% Used");
                if (progressStatFs != null) progressStatFs.setProgress(storage.usedPercentage);

                if (tvStatFsUsed != null) {
                    tvStatFsUsed.setText("Used: " + StorageStatsHelper.formatStorageBytes(storage.usedBytes)
                            + " / " + StorageStatsHelper.formatStorageBytes(storage.totalBytes));
                }
                if (tvStatFsFree != null) {
                    tvStatFsFree.setText("Free: " + StorageStatsHelper.formatStorageBytes(storage.freeBytes));
                }
            }

            // 2. Health Badge
            if (tvHealthBadge != null) {
                tvHealthBadge.setText("HEALTH: " + summary.getStorageHealthStatus());
            }

            // 3. System RAM Info
            DeviceRamInfo ram = summary.getRamInfo();
            if (ram != null && tvRamInfo != null) {
                tvRamInfo.setText("Total RAM: " + ram.getFormattedTotalRam() +
                        " • Available RAM: " + ram.getFormattedAvailableRam() +
                        " (Low Memory: " + ram.isLowMemory() + ")");
            }

            // 4. Duplicate Storage Savings
            if (tvDupSavings != null) {
                tvDupSavings.setText(StorageStatsHelper.formatBytes(summary.getReclaimableDuplicatesBytes()) + " recoverable from duplicate copies");
            }

            // 5. Large Files List
            adapter.setFiles(summary.getLargeFiles());
        });

        viewModel.getIsAnalyzing().observe(getViewLifecycleOwner(), analyzing -> {
            boolean active = Boolean.TRUE.equals(analyzing);
            if (progressAnalyzer != null) progressAnalyzer.setVisibility(active ? View.VISIBLE : View.GONE);
        });

        viewModel.getStatusText().observe(getViewLifecycleOwner(), status -> {
            // Status update
        });

        viewModel.getErrorMessage().observe(getViewLifecycleOwner(), err -> {
            if (err != null) Toast.makeText(requireContext(), err, Toast.LENGTH_LONG).show();
        });
    }

    @Override
    public void onDeleteFile(FileItem file) {
        if (file == null) return;
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Delete Large File?")
                .setMessage("Are you sure you want to delete '" + file.getName() + "' (" + file.getFormattedSize() + ")? This operation cannot be undone.")
                .setPositiveButton("Delete", (dialog, which) -> {
                    viewModel.deleteLargeFile(file, () ->
                            requireActivity().runOnUiThread(() ->
                                    Toast.makeText(requireContext(), "File deleted successfully", Toast.LENGTH_SHORT).show()));
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
