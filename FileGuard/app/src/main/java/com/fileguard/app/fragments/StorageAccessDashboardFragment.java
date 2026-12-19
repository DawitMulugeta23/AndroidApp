package com.fileguard.app.fragments;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.fileguard.app.R;
import com.fileguard.app.storage.StorageAccessDashboardStatus;
import com.fileguard.app.storage.StorageDeviceDetector;
import com.fileguard.app.viewmodels.StorageAccessViewModel;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.util.List;

/**
 * Fragment presenting the Storage Access Dashboard: access mode, granted/denied permissions,
 * connected storage volumes, SAF tree grants, and indexing coverage.
 */
public class StorageAccessDashboardFragment extends BaseFragment {

    private StorageAccessViewModel viewModel;

    private TextView tvAccessMode;
    private TextView tvPermissionsStatus;
    private TextView tvDevicesSummary;
    private TextView tvIndexingSummary;
    private TextView tvScanStatus;
    private LinearProgressIndicator progressDashboard;
    private View btnTriggerScan;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_storage_access_dashboard, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        viewModel = new ViewModelProvider(this).get(StorageAccessViewModel.class);

        initViews(view);
        setupActions();
        observeViewModel();

        viewModel.loadDashboardStatus();
    }

    private void initViews(View view) {
        MaterialToolbar toolbar = view.findViewById(R.id.dashboard_toolbar);
        if (toolbar != null) {
            toolbar.setNavigationIcon(R.drawable.ic_storage);
        }

        tvAccessMode = view.findViewById(R.id.tv_access_mode);
        tvPermissionsStatus = view.findViewById(R.id.tv_permissions_status);
        tvDevicesSummary = view.findViewById(R.id.tv_devices_summary);
        tvIndexingSummary = view.findViewById(R.id.tv_indexing_summary);
        tvScanStatus = view.findViewById(R.id.tv_scan_status);
        progressDashboard = view.findViewById(R.id.progress_dashboard);
        btnTriggerScan = view.findViewById(R.id.btn_trigger_scan);
    }

    private void setupActions() {
        if (btnTriggerScan != null) {
            btnTriggerScan.setOnClickListener(v -> viewModel.triggerManualScan());
        }
    }

    private void observeViewModel() {
        viewModel.getDashboardStatus().observe(getViewLifecycleOwner(), status -> {
            if (status == null) return;

            if (tvAccessMode != null) tvAccessMode.setText(status.getAccessMode());

            if (tvPermissionsStatus != null) {
                tvPermissionsStatus.setText("Images: " + (status.isReadImagesGranted() ? "Granted" : "Denied") +
                        " • Video: " + (status.isReadVideoGranted() ? "Granted" : "Denied") +
                        " • Audio: " + (status.isReadAudioGranted() ? "Granted" : "Denied") +
                        " • Manage Storage: " + (status.isManageExternalStorageGranted() ? "Granted" : "Denied"));
            }

            if (tvDevicesSummary != null) {
                List<StorageDeviceDetector.StorageDeviceRecord> devices = status.getConnectedDevices();
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < devices.size(); i++) {
                    StorageDeviceDetector.StorageDeviceRecord d = devices.get(i);
                    sb.append(d.getVolumeName()).append(" (").append(d.getDeviceType().getLabel()).append("): ")
                            .append(d.isMounted() ? "Mounted" : "Unmounted");
                    if (i < devices.size() - 1) sb.append(" • ");
                }
                tvDevicesSummary.setText(sb.toString());
            }

            if (tvIndexingSummary != null) {
                tvIndexingSummary.setText("Indexed Files: " + status.getIndexedFileCount() +
                        " • Skipped Locations: " + status.getSkippedLocationCount() +
                        " • Persisted SAF Trees: " + status.getPersistedSafTreesCount());
            }
        });

        viewModel.getIsScanning().observe(getViewLifecycleOwner(), scanning -> {
            boolean active = Boolean.TRUE.equals(scanning);
            if (progressDashboard != null) progressDashboard.setVisibility(active ? View.VISIBLE : View.GONE);
            if (btnTriggerScan != null) btnTriggerScan.setEnabled(!active);
        });

        viewModel.getStatusText().observe(getViewLifecycleOwner(), status -> {
            if (tvScanStatus != null) tvScanStatus.setText(status);
        });
    }
}
