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

        float density = getResources().getDisplayMetrics().density;
        int cardMarginBottom = (int) (12 * density);
        int cardPadding = (int) (16 * density);
        int strokeWidth = Math.max(1, (int) density);

        for (StorageDeviceDetector.StorageDeviceRecord d : records) {
            MaterialCardView card = new MaterialCardView(requireContext());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, 0, cardMarginBottom);
            card.setLayoutParams(lp);
            card.setCardBackgroundColor(getResources().getColor(R.color.surface, null));
            card.setStrokeColor(getResources().getColor(R.color.divider, null));
            card.setStrokeWidth(strokeWidth);
            card.setCardElevation(0f);
            card.setRadius(12 * density);
            card.setClickable(true);
            card.setFocusable(true);

            LinearLayout inner = new LinearLayout(requireContext());
            inner.setOrientation(LinearLayout.VERTICAL);
            inner.setPadding(cardPadding, cardPadding, cardPadding, cardPadding);

            TextView tvName = new TextView(requireContext());
            tvName.setText(d.getVolumeName() + " (" + d.getDeviceType().getLabel() + ")");
            tvName.setTextAppearance(R.style.TextAppearance_FileGuard_CardHeading);
            tvName.setTextColor(getResources().getColor(R.color.text_primary, null));

            TextView tvStatus = new TextView(requireContext());
            tvStatus.setText(d.getAvailabilityStatus());
            tvStatus.setTextAppearance(R.style.TextAppearance_FileGuard_Caption);
            tvStatus.setPadding(0, (int) (4 * density), 0, 0);
            int statusColor = !d.isMounted()
                    ? R.color.text_muted
                    : (d.getUsedPercentage() >= 95 ? R.color.status_error
                    : (d.getUsedPercentage() >= 85 ? R.color.status_warning : R.color.accent_primary));
            tvStatus.setTextColor(getResources().getColor(statusColor, null));

            com.google.android.material.progressindicator.LinearProgressIndicator progress =
                    new com.google.android.material.progressindicator.LinearProgressIndicator(requireContext());
            progress.setMax(100);
            progress.setProgress(Math.max(0, Math.min(100, d.getUsedPercentage())));
            progress.setTrackThickness((int) (8 * density));
            progress.setTrackCornerRadius((int) (4 * density));
            progress.setTrackColor(getResources().getColor(R.color.surface_elevated, null));
            progress.setIndicatorColor(getResources().getColor(statusColor, null));
            LinearLayout.LayoutParams progLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            progLp.setMargins(0, (int) (12 * density), 0, (int) (10 * density));
            progress.setLayoutParams(progLp);

            TextView tvDetails = new TextView(requireContext());
            tvDetails.setText(d.getFormattedUsed() + " / " + d.getFormattedTotal()
                    + "  •  " + d.getUsedPercentage() + "%  •  "
                    + getString(R.string.storage_free_fmt, d.getFormattedFree()));
            tvDetails.setTextAppearance(R.style.TextAppearance_FileGuard_Supporting);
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
