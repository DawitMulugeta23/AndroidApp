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
import com.fileguard.app.adapters.ScanHistoryAdapter;
import com.fileguard.app.models.DuplicateGroup;
import com.fileguard.app.models.FileBrowserMode;
import com.fileguard.app.models.FileItem;
import com.fileguard.app.models.ScanHistoryItem;
import com.fileguard.app.services.FileOperationService;
import com.fileguard.app.storage.StorageStatsHelper;
import com.fileguard.app.viewmodels.DuplicateViewModel;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.tabs.TabLayout;

import java.io.File;
import java.util.List;
import java.util.Locale;

/**
 * Duplicate Detection UI wiring real scanning, persisted configuration, live progress,
 * responsive cancellation, Exact/Similar/History tabs, group expand/collapse,
 * file open/folder/compare actions, and confirmed Recycle Bin removal.
 */
public class DuplicateDetectionFragment extends BaseFragment {

    private DuplicateViewModel viewModel;
    private DuplicateGroupAdapter groupAdapter;
    private ScanHistoryAdapter historyAdapter;

    private TextView tvExactCount;
    private TextView tvSimilarCount;
    private TextView tvExactSavings;
    private TextView tvStatusText;
    private TextView tvMetrics;
    private TextView tvStaleWarning;
    private LinearProgressIndicator progressScan;
    private View btnTriggerScan;
    private View btnCancelScan;
    private View btnConfigureScan;
    private TabLayout tabLayout;
    private RecyclerView rvGroups;
    private RecyclerView rvHistory;
    private View layoutEmpty;

    private int activeTab = 0; // 0=Exact, 1=Similar, 2=History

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
        setupActions();
        observeViewModel();

        viewModel.loadSavedGroups();
    }

    private void initViews(View view) {
        MaterialToolbar toolbar = view.findViewById(R.id.duplicate_toolbar);
        if (toolbar != null) {
            toolbar.setTitle("Duplicate Detection");
            toolbar.setNavigationIcon(R.drawable.ic_duplicate);
        }

        tvExactCount = view.findViewById(R.id.tv_exact_groups_count);
        tvSimilarCount = view.findViewById(R.id.tv_similar_groups_count);
        tvExactSavings = view.findViewById(R.id.tv_reclaimable_storage);
        tvStatusText = view.findViewById(R.id.tv_scan_status_text);
        tvMetrics = view.findViewById(R.id.tv_scan_metrics);
        tvStaleWarning = view.findViewById(R.id.tv_stale_warning);
        progressScan = view.findViewById(R.id.progress_scan);
        btnTriggerScan = view.findViewById(R.id.btn_start_scan);
        btnCancelScan = view.findViewById(R.id.btn_cancel_scan);
        btnConfigureScan = view.findViewById(R.id.btn_configure_scan);
        tabLayout = view.findViewById(R.id.tab_layout_duplicates);
        rvGroups = view.findViewById(R.id.rv_duplicate_groups);
        rvHistory = view.findViewById(R.id.rv_scan_history);
        layoutEmpty = view.findViewById(R.id.layout_empty_state);

        groupAdapter = new DuplicateGroupAdapter(new DuplicateGroupAdapter.GroupActionListener() {
            @Override
            public void onDeleteSelected(DuplicateGroup group, List<FileItem> selectedFiles) {
                confirmMoveToRecycleBin(group, selectedFiles);
            }

            @Override
            public void onCompareGroup(DuplicateGroup group) {
                showCompareGroupDialog(group);
            }

            @Override
            public void onItemClick(FileItem item) {
                showFileActionsDialog(item);
            }
        });

        historyAdapter = new ScanHistoryAdapter();

        if (rvGroups != null) {
            rvGroups.setLayoutManager(new LinearLayoutManager(requireContext()));
            rvGroups.setAdapter(groupAdapter);
        }
        if (rvHistory != null) {
            rvHistory.setLayoutManager(new LinearLayoutManager(requireContext()));
            rvHistory.setAdapter(historyAdapter);
        }
    }

    private void setupActions() {
        if (btnTriggerScan != null) {
            btnTriggerScan.setOnClickListener(v -> viewModel.startScan(null));
        }

        if (btnCancelScan != null) {
            btnCancelScan.setOnClickListener(v -> viewModel.cancelScan());
        }

        if (btnConfigureScan != null) {
            btnConfigureScan.setOnClickListener(v -> {
                if (Boolean.TRUE.equals(viewModel.getIsScanning().getValue())) return;
                ScanConfigurationBottomSheet.newInstance(viewModel.getScanConfiguration(), config -> {
                    viewModel.updateScanConfiguration(config);
                    if (getContext() != null) {
                        Toast.makeText(getContext(), "Scan configuration saved", Toast.LENGTH_SHORT).show();
                    }
                }).show(getParentFragmentManager(), "ScanConfigurationBottomSheet");
            });
        }

        if (tabLayout != null) {
            tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
                @Override
                public void onTabSelected(TabLayout.Tab tab) {
                    activeTab = tab.getPosition();
                    renderActiveTab();
                }

                @Override public void onTabUnselected(TabLayout.Tab tab) {}
                @Override public void onTabReselected(TabLayout.Tab tab) {}
            });
        }
    }

    private void observeViewModel() {
        viewModel.getExactGroups().observe(getViewLifecycleOwner(), groups -> {
            int count = groups != null ? groups.size() : 0;
            if (tvExactCount != null) tvExactCount.setText(String.valueOf(count));
            long savings = 0;
            if (groups != null) {
                for (DuplicateGroup g : groups) savings += g.getReclaimableBytes();
            }
            if (tvExactSavings != null) tvExactSavings.setText(StorageStatsHelper.formatBytes(savings));
            if (activeTab == 0) renderActiveTab();
        });

        viewModel.getSimilarGroups().observe(getViewLifecycleOwner(), groups -> {
            int count = groups != null ? groups.size() : 0;
            if (tvSimilarCount != null) tvSimilarCount.setText(String.valueOf(count));
            if (activeTab == 1) renderActiveTab();
        });

        viewModel.getScanHistory().observe(getViewLifecycleOwner(), history -> {
            historyAdapter.setHistory(history);
            if (activeTab == 2) renderActiveTab();
        });

        viewModel.getIsScanning().observe(getViewLifecycleOwner(), scanning -> {
            boolean active = Boolean.TRUE.equals(scanning);
            if (progressScan != null) {
                progressScan.setVisibility(active ? View.VISIBLE : View.GONE);
                if (active) progressScan.setIndeterminate(true);
            }
            if (btnTriggerScan != null) {
                btnTriggerScan.setEnabled(!active);
                btnTriggerScan.setVisibility(active ? View.GONE : View.VISIBLE);
            }
            if (btnConfigureScan != null) btnConfigureScan.setEnabled(!active);
            if (btnCancelScan != null) btnCancelScan.setVisibility(active ? View.VISIBLE : View.GONE);
        });

        viewModel.getProgress().observe(getViewLifecycleOwner(), pct -> {
            if (progressScan != null && pct != null) {
                if (pct > 0) {
                    progressScan.setIndeterminate(false);
                    progressScan.setProgress(pct);
                }
            }
        });

        viewModel.getScanProgressDetail().observe(getViewLifecycleOwner(), detail -> {
            if (tvMetrics == null || detail == null) return;
            if (Boolean.TRUE.equals(viewModel.getIsScanning().getValue())) {
                tvMetrics.setVisibility(View.VISIBLE);
                String text = "Discovered: " + detail.getDiscoveredCount()
                        + " • Processed: " + detail.getProcessedCount()
                        + (detail.getTotalToProcess() > 0 ? "/" + detail.getTotalToProcess() : "")
                        + " • Groups: " + (detail.getExactGroupsFound() + detail.getSimilarGroupsFound())
                        + " • " + detail.getPercent() + "%";
                tvMetrics.setText(text);
            }
        });

        viewModel.getScanNotes().observe(getViewLifecycleOwner(), note -> {
            if (tvMetrics == null || note == null || note.isEmpty()) return;
            if (!Boolean.TRUE.equals(viewModel.getIsScanning().getValue())) {
                tvMetrics.setVisibility(View.VISIBLE);
                tvMetrics.setText(note);
            }
        });

        viewModel.getHasStaleResults().observe(getViewLifecycleOwner(), stale -> {
            if (tvStaleWarning != null) {
                tvStaleWarning.setVisibility(Boolean.TRUE.equals(stale) ? View.VISIBLE : View.GONE);
            }
        });

        viewModel.getScanStatus().observe(getViewLifecycleOwner(), status -> {
            if (tvStatusText != null && status != null) tvStatusText.setText(status);
        });
    }

    private void renderActiveTab() {
        if (activeTab == 2) {
            List<ScanHistoryItem> history = viewModel.getScanHistory().getValue();
            boolean empty = history == null || history.isEmpty();
            if (rvGroups != null) rvGroups.setVisibility(View.GONE);
            if (rvHistory != null) rvHistory.setVisibility(empty ? View.GONE : View.VISIBLE);
            if (layoutEmpty != null) layoutEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        } else {
            List<DuplicateGroup> list = activeTab == 0
                    ? viewModel.getExactGroups().getValue()
                    : viewModel.getSimilarGroups().getValue();
            groupAdapter.setGroups(list);
            boolean empty = list == null || list.isEmpty();
            if (rvHistory != null) rvHistory.setVisibility(View.GONE);
            if (rvGroups != null) rvGroups.setVisibility(empty ? View.GONE : View.VISIBLE);
            if (layoutEmpty != null) layoutEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        }
    }

    private void showFileActionsDialog(FileItem item) {
        if (item == null || getContext() == null) return;
        String[] actions = new String[]{"Open File", "Open Containing Folder", "File Details"};
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(item.getName())
                .setItems(actions, (dialog, which) -> {
                    if (which == 0) {
                        if (!FileOperationService.openFile(requireContext(), item)) {
                            Toast.makeText(requireContext(), "No compatible app found to open this file.", Toast.LENGTH_SHORT).show();
                        }
                    } else if (which == 1) {
                        openContainingFolder(item);
                    } else if (which == 2) {
                        showSingleFileDetails(item);
                    }
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void openContainingFolder(FileItem item) {
        String folderPath = null;
        if (item.getPath() != null && item.getPath().startsWith("/")) {
            File parent = new File(item.getPath()).getParentFile();
            if (parent != null && parent.exists() && parent.isDirectory()) {
                folderPath = parent.getAbsolutePath();
            }
        }
        if (folderPath == null) {
            Toast.makeText(requireContext(), "Containing folder is not directly browseable.", Toast.LENGTH_SHORT).show();
            return;
        }
        FileBrowserFragment browser = FileBrowserFragment.newInstance(
                FileBrowserMode.BROWSE, "", folderPath, null
        );
        getParentFragmentManager().beginTransaction()
                .replace(R.id.fragment_container, browser, "DUP_CONTAINING_FOLDER")
                .addToBackStack("DUP_CONTAINING_FOLDER")
                .commit();
    }

    private void showSingleFileDetails(FileItem item) {
        String details = "Path:\n" + (item.getPath() != null ? item.getPath() : String.valueOf(item.getUri()))
                + "\n\nSize: " + item.getFormattedSize()
                + "\nType: " + (item.getMimeType() != null ? item.getMimeType() : "Unknown")
                + "\nModified: " + item.getFormattedLastModified()
                + (item.isUnavailable()
                ? "\nStatus: Unavailable (access denied, permission revoked, or volume unmounted)"
                : "\nStatus: Accessible");
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(item.getName())
                .setMessage(details)
                .setPositiveButton("OK", null)
                .show();
    }

    private void showCompareGroupDialog(DuplicateGroup group) {
        if (group == null || getContext() == null) return;
        StringBuilder sb = new StringBuilder();
        boolean isExact = "EXACT".equalsIgnoreCase(group.getGroupType());
        sb.append("Type: ").append(isExact ? "Exact Duplicate" : "Similar Files").append("\n");
        sb.append("Method: ").append(group.getComparisonMethod()).append("\n");
        if (isExact) {
            sb.append("SHA-256: ").append(group.getGroupHash()).append("\n");
        } else {
            sb.append("Threshold: ").append((int) group.getSimilarityThreshold()).append("%\n");
            sb.append("Group Match: ").append(String.format(Locale.getDefault(), "%.1f%%", group.getSimilarityScore())).append("\n");
        }
        sb.append("\nFiles:\n");
        for (int i = 0; i < group.getFiles().size(); i++) {
            FileItem f = group.getFiles().get(i);
            sb.append("\n").append(i + 1).append(". ").append(f.getName())
                    .append("\n   Path: ").append(f.getPath() != null ? f.getPath() : f.getUri())
                    .append("\n   Size: ").append(f.getFormattedSize())
                    .append(" • Modified: ").append(f.getFormattedLastModified());
            if (!isExact) {
                sb.append(" • Match: ").append(String.format(Locale.getDefault(), "%.1f%%", f.getSimilarityScore()));
            }
            sb.append("\n");
        }

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Compare Group Files")
                .setMessage(sb.toString())
                .setPositiveButton("OK", null)
                .show();
    }

    private void confirmMoveToRecycleBin(DuplicateGroup group, List<FileItem> selectedFiles) {
        if (getContext() == null || group == null) return;

        if (selectedFiles == null || selectedFiles.isEmpty()) {
            Toast.makeText(requireContext(), "Select at least one duplicate file to move to Recycle Bin.", Toast.LENGTH_SHORT).show();
            return;
        }

        if (selectedFiles.size() >= group.getFiles().size()) {
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle("Keep At Least One File")
                    .setMessage("To protect your data, FileGuard requires keeping at least one file in each duplicate group. Deselect one file and try again.")
                    .setPositiveButton("OK", null)
                    .show();
            return;
        }

        long totalBytes = 0;
        for (FileItem f : selectedFiles) {
            totalBytes += f.getSize();
        }

        String msg = "Move " + selectedFiles.size() + " selected file(s) ("
                + StorageStatsHelper.formatBytes(totalBytes)
                + ") to FileGuard's Recycle Bin?\n\n"
                + "• Each file is SHA-256 verified inside the Recycle Bin before the original is removed.\n"
                + "• At least " + (group.getFiles().size() - selectedFiles.size()) + " file(s) will remain untouched in this group.\n"
                + "• Permanent deletion remains a separate action inside Recycle Bin.";

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Move to Recycle Bin?")
                .setMessage(msg)
                .setPositiveButton("Move to Bin", (dialog, which) ->
                        viewModel.deleteSelectedFilesToRecycleBin(group, selectedFiles, summary -> {
                            if (getActivity() == null) return;
                            getActivity().runOnUiThread(() -> {
                                if (!isAdded() || getContext() == null) return;
                                String resultMsg;
                                if (summary.getFailedCount() == 0) {
                                    resultMsg = "Moved " + summary.getSucceededCount() + " file(s) to Recycle Bin.";
                                } else {
                                    resultMsg = "Moved " + summary.getSucceededCount()
                                            + ", failed " + summary.getFailedCount()
                                            + (summary.getFirstError().isEmpty() ? "" : ": " + summary.getFirstError());
                                }
                                Toast.makeText(getContext(), resultMsg, Toast.LENGTH_LONG).show();
                            });
                        }))
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }
}
