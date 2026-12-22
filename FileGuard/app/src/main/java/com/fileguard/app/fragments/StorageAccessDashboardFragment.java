package com.fileguard.app.fragments;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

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

    @Override
    public void onResume() {
        super.onResume();
        // Check permission status when application / fragment resumes
        if (viewModel != null) {
            viewModel.loadDashboardStatus();
        }
    }

    private void initViews(View view) {
        MaterialToolbar toolbar = view.findViewById(R.id.dashboard_toolbar);
        if (toolbar != null) {
            toolbar.setNavigationIcon(R.drawable.ic_storage);
        }

        tvAccessMode = view.findViewById(R.id.tv_access_mode);
        tvPermissionsStatus = view.findViewById(R.id.tv_permissions_status);
        if (tvPermissionsStatus != null) {
            tvPermissionsStatus.setOnClickListener(v -> {
                if (!com.fileguard.app.utils.PermissionManager.hasManageExternalStoragePermission()) {
                    new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                            .setTitle("Special Storage Access Required")
                            .setMessage("FileGuard needs 'All Files Access' (MANAGE_EXTERNAL_STORAGE) on Android 11+ to browse and manage all accessible files across internal storage, SD cards, and USB OTG drives directly within the app.\n\nTap 'Proceed' to open Android Settings where you can grant this permission.")
                            .setPositiveButton("Proceed", (dialog, which) -> {
                                android.content.Intent intent = com.fileguard.app.utils.PermissionManager.getManageExternalStorageIntent(requireContext());
                                if (intent != null) {
                                    startActivity(intent);
                                }
                            })
                            .setNegativeButton("Cancel", null)
                            .show();
                } else {
                    android.widget.Toast.makeText(requireContext(), "Storage permissions are fully granted.", android.widget.Toast.LENGTH_SHORT).show();
                }
            });
        }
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

            ViewGroup devicesContainer = requireView().findViewById(R.id.layout_storage_devices_container);
            if (devicesContainer != null) {
                devicesContainer.removeAllViews();
                List<StorageDeviceDetector.StorageDeviceRecord> devices = status.getConnectedDevices();
                for (StorageDeviceDetector.StorageDeviceRecord d : devices) {
                    com.google.android.material.card.MaterialCardView card = new com.google.android.material.card.MaterialCardView(requireContext());
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                    lp.setMargins(0, 0, 0, 16);
                    card.setLayoutParams(lp);
                    card.setCardElevation(2f);
                    card.setRadius(12f);
                    card.setClickable(true);
                    card.setFocusable(true);

                    LinearLayout inner = new LinearLayout(requireContext());
                    inner.setOrientation(LinearLayout.VERTICAL);
                    inner.setPadding(24, 24, 24, 24);

                    TextView tvTitle = new TextView(requireContext());
                    tvTitle.setText(d.getVolumeName() + " (" + d.getDeviceType().getLabel() + ")");
                    tvTitle.setTextAppearance(com.google.android.material.R.style.TextAppearance_MaterialComponents_Subtitle1);
                    tvTitle.setTextColor(getResources().getColor(R.color.text_primary, null));

                    TextView tvMeta = new TextView(requireContext());
                    tvMeta.setText("Status: " + d.getAvailabilityStatus() + "\nCapacity: " + d.getFormattedUsed() + " / " + d.getFormattedTotal() + " (" + d.getUsedPercentage() + "% used)");
                    tvMeta.setTextAppearance(com.google.android.material.R.style.TextAppearance_MaterialComponents_Body2);
                    tvMeta.setTextColor(getResources().getColor(R.color.text_secondary, null));
                    tvMeta.setPadding(0, 8, 0, 0);

                    inner.addView(tvTitle);
                    inner.addView(tvMeta);
                    card.addView(inner);

                    card.setOnClickListener(v -> {
                        if (d.isBrowseable() && !d.getMountPath().isEmpty()) {
                            FileBrowserFragment browserFragment = new FileBrowserFragment();
                            Bundle b = new Bundle();
                            b.putString("target_dir", d.getMountPath());
                            browserFragment.setArguments(b);
                            requireActivity().getSupportFragmentManager().beginTransaction()
                                    .replace(R.id.fragment_container, browserFragment, "FILES")
                                    .addToBackStack("FILES")
                                    .commit();
                        } else {
                            new MaterialAlertDialogBuilder(requireContext())
                                    .setTitle("Volume Unavailable")
                                    .setMessage("Storage volume '" + d.getVolumeName() + "' is currently unavailable or restricted.\nStatus: " + d.getAvailabilityStatus())
                                    .setPositiveButton("OK", null)
                                    .show();
                        }
                    });

                    devicesContainer.addView(card);
                }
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
