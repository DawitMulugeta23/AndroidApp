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
import com.fileguard.app.adapters.DuplicateGroupAdapter;
import com.fileguard.app.models.DuplicateGroup;
import com.fileguard.app.models.FileItem;
import com.fileguard.app.cleanup.DuplicateCleanupRecommendationService;
import com.fileguard.app.fragments.ScanConfigurationBottomSheet;
import com.fileguard.app.utils.AppLogger;
import com.fileguard.app.viewmodels.DuplicateViewModel;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.util.ArrayList;
import java.util.List;

/**
 * Fragment coordinating Duplicate Detection scanning, exact group rendering,
 * and safe Duplicate Cleanup recommendations via FileOperationService.
 */
public class DuplicateDetectionFragment extends BaseFragment {

    private DuplicateViewModel viewModel;
    private DuplicateGroupAdapter adapter;

    private TextView tvExactCount;
    private TextView tvExactSavings;
    private TextView tvStatusText;
    private LinearProgressIndicator progressScan;
    private View btnTriggerScan;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_duplicate_detection, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(DuplicateViewModel.class);

        initViews(view);
        setupActions(view);
        observeViewModel();

        viewModel.loadSavedGroups();
    }

    private void initViews(View view) {
        MaterialToolbar toolbar = view.findViewById(R.id.duplicate_toolbar);
        if (toolbar != null) {
            toolbar.setNavigationIcon(R.drawable.ic_duplicate);
        }

        tvExactCount = view.findViewById(R.id.tv_exact_groups_count);
        tvExactSavings = view.findViewById(R.id.tv_reclaimable_storage);
        tvStatusText = view.findViewById(R.id.tv_scan_status_text);
        progressScan = view.findViewById(R.id.progress_scan);
        btnTriggerScan = view.findViewById(R.id.btn_start_scan);

        RecyclerView rvList = view.findViewById(R.id.rv_duplicate_groups);
        adapter = new DuplicateGroupAdapter(new DuplicateGroupAdapter.GroupActionListener() {
            @Override
            public void onDeleteSelected(DuplicateGroup group, List<FileItem> selectedFiles) {
                promptCleanupRecommendation(group);
            }

            @Override
            public void onItemClick(FileItem item) {
                // View properties
            }
        });

        if (rvList != null) {
            rvList.setLayoutManager(new LinearLayoutManager(requireContext()));
            rvList.setAdapter(adapter);
        }
    }

    private void setupActions(View view) {
        if (btnTriggerScan != null) {
            btnTriggerScan.setOnClickListener(v -> viewModel.startScan(null));
        }

        View btnConfigureScan = view != null ? view.findViewById(R.id.btn_configure_scan) : null;
        if (btnConfigureScan != null) {
            btnConfigureScan.setOnClickListener(v -> {
                ScanConfigurationBottomSheet.newInstance(viewModel.getScanConfiguration(), config -> {
                    viewModel.updateScanConfiguration(config);
                    Toast.makeText(requireContext(), "Scan configuration updated", Toast.LENGTH_SHORT).show();
                }).show(getParentFragmentManager(), "ScanConfigurationBottomSheet");
            });
        }
    }

    private void observeViewModel() {
        viewModel.getExactGroups().observe(getViewLifecycleOwner(), groups -> {
            adapter.setGroups(groups);
            if (groups != null) {
                if (tvExactCount != null) tvExactCount.setText(String.valueOf(groups.size()));
                long savings = 0;
                for (DuplicateGroup g : groups) savings += g.getReclaimableBytes();
                if (tvExactSavings != null) tvExactSavings.setText(formatBytes(savings));
            }
        });

        viewModel.getIsScanning().observe(getViewLifecycleOwner(), scanning -> {
            boolean active = Boolean.TRUE.equals(scanning);
            if (progressScan != null) progressScan.setVisibility(active ? View.VISIBLE : View.GONE);
            if (btnTriggerScan != null) btnTriggerScan.setEnabled(!active);
        });

        viewModel.getScanStatus().observe(getViewLifecycleOwner(), status -> {
            if (tvStatusText != null) tvStatusText.setText(status);
        });
    }

    private void promptCleanupRecommendation(DuplicateGroup group) {
        DuplicateCleanupRecommendationService.CleanupRecommendation rec = DuplicateCleanupRecommendationService.generateRecommendation(group);
        if (rec == null) return;

        List<FileItem> removables = rec.getRemovableCopies();
        String[] options = new String[removables.size()];
        boolean[] checkedItems = new boolean[removables.size()];

        for (int i = 0; i < removables.size(); i++) {
            options[i] = removables.get(i).getName() + " (" + formatBytes(removables.get(i).getSize()) + ")";
            checkedItems[i] = true; // Recommend all for removal
        }

        List<FileItem> selectedForDeletion = new ArrayList<>(removables);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Safe Duplicate Cleanup")
                .setMessage("Recommended Action: " + rec.getRecommendationReason() + "\n\nSelect redundant copies to remove:")
                .setMultiChoiceItems(options, checkedItems, (dialog, which, isChecked) -> {
                    if (isChecked) {
                        selectedForDeletion.add(removables.get(which));
                    } else {
                        selectedForDeletion.remove(removables.get(which));
                    }
                })
                .setPositiveButton("Delete Selected", (dialog, which) -> {
                    if (!selectedForDeletion.isEmpty()) {
                        viewModel.deleteSelectedFiles(selectedForDeletion, () ->
                                requireActivity().runOnUiThread(() ->
                                        Toast.makeText(requireContext(), "Redundant duplicates cleaned successfully", Toast.LENGTH_SHORT).show()));
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private String formatBytes(long bytes) {
        if (bytes <= 0) return "0 B";
        final String[] units = new String[]{"B", "KB", "MB", "GB", "TB"};
        int digitGroups = (int) (Math.log10(bytes) / Math.log10(1024));
        digitGroups = Math.min(digitGroups, units.length - 1);
        return String.format(java.util.Locale.getDefault(), "%.1f %s", bytes / Math.pow(1024, digitGroups), units[digitGroups]);
    }
}
