package com.fileguard.app.fragments;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.fileguard.app.R;
import com.fileguard.app.storage.StorageDeviceDetector;
import com.fileguard.app.storage.StorageStatsHelper;
import com.fileguard.app.ui.StorageAnalyticsLineChart;
import com.fileguard.app.viewmodels.StorageAnalyticsViewModel;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;

/**
 * Fragment presenting the Complete Storage Analytics Dashboard: multi-volume cards
 * (Internal Storage, SD Card, USB OTG), circular progress, 7/30/90-day history charts,
 * and configurable warning thresholds.
 */
public class StorageAnalyticsFragment extends BaseFragment {

    private StorageAnalyticsViewModel viewModel;
    private LinearLayout layoutVolumesContainer;
    private StorageAnalyticsLineChart chartHistory;
    private SwipeRefreshLayout swipeRefresh;
    private MaterialButtonToggleGroup togglePeriod;

    private int currentHistoryDays = 30;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_storage_analytics, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(StorageAnalyticsViewModel.class);

        initViews(view);
        setupActions();
        observeViewModel();

        viewModel.loadAnalytics(currentHistoryDays);
    }

    private void initViews(View view) {
        MaterialToolbar toolbar = view.findViewById(R.id.analytics_toolbar);
        if (toolbar != null) {
            toolbar.setNavigationIcon(R.drawable.ic_storage);
        }

        layoutVolumesContainer = view.findViewById(R.id.layout_volumes_container);
        chartHistory = view.findViewById(R.id.chart_storage_history);
        swipeRefresh = view.findViewById(R.id.swipe_refresh_analytics);
        togglePeriod = view.findViewById(R.id.toggle_history_period);
    }

    private void setupActions() {
        if (swipeRefresh != null) {
            swipeRefresh.setOnRefreshListener(() -> {
                viewModel.loadAnalytics(currentHistoryDays);
                swipeRefresh.setRefreshing(false);
            });
        }

        if (togglePeriod != null) {
            togglePeriod.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
                if (!isChecked) return;
                if (checkedId == R.id.btn_period_7d) {
                    currentHistoryDays = 7;
                } else if (checkedId == R.id.btn_period_30d) {
                    currentHistoryDays = 30;
                } else if (checkedId == R.id.btn_period_90d) {
                    currentHistoryDays = 90;
                }
                viewModel.loadAnalytics(currentHistoryDays);
            });
        }

        View btnConfig = getView() != null ? getView().findViewById(R.id.btn_configure_threshold) : null;
        if (btnConfig != null) {
            btnConfig.setOnClickListener(v -> showThresholdSettingsDialog());
        }
    }

    private void observeViewModel() {
        viewModel.getStorageMeasurements().observe(getViewLifecycleOwner(), this::renderVolumeCards);

        viewModel.getHistoricalRecords().observe(getViewLifecycleOwner(), records -> {
            if (chartHistory != null) {
                chartHistory.setHistoryRecords(records);
            }
        });

        viewModel.getAlertMessage().observe(getViewLifecycleOwner(), message -> {
            if (message != null && getContext() != null) {
                new MaterialAlertDialogBuilder(getContext())
                        .setTitle("Storage Capacity Warning")
                        .setMessage(message)
                        .setPositiveButton("OK", null)
                        .show();
            }
        });

        viewModel.getIsRefreshing().observe(getViewLifecycleOwner(), refreshing -> {
            if (swipeRefresh != null) {
                swipeRefresh.setRefreshing(Boolean.TRUE.equals(refreshing));
            }
        });
    }

    private void renderVolumeCards(List<StorageDeviceDetector.StorageDeviceRecord> records) {
        if (layoutVolumesContainer == null || getContext() == null) return;
        layoutVolumesContainer.removeAllViews();

        if (records == null || records.isEmpty()) return;

        for (StorageDeviceDetector.StorageDeviceRecord d : records) {
            MaterialCardView card = new MaterialCardView(requireContext());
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

            TextView tvName = new TextView(requireContext());
            tvName.setText(d.getVolumeName() + " (" + d.getDeviceType().getLabel() + ")");
            tvName.setTextAppearance(com.google.android.material.R.style.TextAppearance_MaterialComponents_Subtitle1);
            tvName.setTextColor(getResources().getColor(R.color.text_primary, null));

            TextView tvStatus = new TextView(requireContext());
            tvStatus.setText("Status: " + d.getAvailabilityStatus());
            tvStatus.setTextAppearance(com.google.android.material.R.style.TextAppearance_MaterialComponents_Body2);
            tvStatus.setTextColor(d.isMounted() ? getResources().getColor(R.color.accent_primary, null) : getResources().getColor(R.color.text_muted, null));

            ProgressBar progress = new ProgressBar(requireContext(), null, android.R.attr.progressBarStyleHorizontal);
            progress.setMax(100);
            progress.setProgress(d.getUsedPercentage());
            LinearLayout.LayoutParams progLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 24);
            progLp.setMargins(0, 16, 0, 16);
            progress.setLayoutParams(progLp);

            TextView tvDetails = new TextView(requireContext());
            tvDetails.setText("Used: " + d.getFormattedUsed() + " / " + d.getFormattedTotal() + " (" + d.getUsedPercentage() + "% used • Free: " + d.getFormattedFree() + ")");
            tvDetails.setTextAppearance(com.google.android.material.R.style.TextAppearance_MaterialComponents_Body2);
            tvDetails.setTextColor(getResources().getColor(R.color.text_secondary, null));

            inner.addView(tvName);
            inner.addView(tvStatus);
            inner.addView(progress);
            inner.addView(tvDetails);
            card.addView(inner);

            card.setOnClickListener(v -> {
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle(d.getVolumeName())
                        .setMessage("Device Type: " + d.getDeviceType().getLabel() +
                                "\nStatus: " + d.getAvailabilityStatus() +
                                "\nTotal Capacity: " + d.getFormattedTotal() +
                                "\nUsed Space: " + d.getFormattedUsed() + " (" + d.getUsedPercentage() + "%)" +
                                "\nAvailable Free: " + d.getFormattedFree() +
                                "\nMount Path: " + (d.getMountPath().isEmpty() ? "None / Unmounted" : d.getMountPath()))
                        .setPositiveButton("OK", null)
                        .show();
            });

            layoutVolumesContainer.addView(card);
        }
    }

    private void showThresholdSettingsDialog() {
        String[] options = new String[]{"80% Warning", "90% Warning (Default)", "95% Warning"};
        int current = viewModel.getAlertThreshold();
        int checked = current == 80 ? 0 : (current == 95 ? 2 : 1);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Configure Storage Warning Threshold")
                .setSingleChoiceItems(options, checked, (dialog, which) -> {
                    int thresh = which == 0 ? 80 : (which == 2 ? 95 : 90);
                    viewModel.setAlertThreshold(thresh);
                    Toast.makeText(requireContext(), "Threshold set to " + thresh + "%", Toast.LENGTH_SHORT).show();
                    dialog.dismiss();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
