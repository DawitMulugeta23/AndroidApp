package com.fileguard.app.fragments;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.fileguard.app.R;
import com.fileguard.app.adapters.FileChangeEventAdapter;
import com.fileguard.app.adapters.FileSignatureResultAdapter;
import com.fileguard.app.models.FileItem;
import com.fileguard.app.storage.MediaStoreManager;
import com.fileguard.app.utils.AppLogger;
import com.fileguard.app.viewmodels.FileMonitoringViewModel;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.tabs.TabLayout;

import java.util.List;

/**
 * Fragment orchestrating real-time ContentObserver filesystem change monitoring events,
 * WorkManager periodic reconciliation, and binary magic bytes extension mismatch detection.
 */
public class FileMonitoringFragment extends BaseFragment {

    private static final String TAG = "FileMonitoringFragment";

    private FileMonitoringViewModel viewModel;
    private FileChangeEventAdapter eventsAdapter;
    private FileSignatureResultAdapter signatureAdapter;

    private TextView tvMismatches;
    private TextView tvEvents;
    private TextView tvStatus;
    private LinearProgressIndicator progressMonitoring;
    private View btnAnalyzeSignatures;
    private View layoutEmpty;

    private RecyclerView rvList;
    private TabLayout tabLayout;
    private int selectedTab = 0; // 0 = Signature Results, 1 = Change Events Log

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_file_monitoring, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        viewModel = new ViewModelProvider(this).get(FileMonitoringViewModel.class);

        initViews(view);
        setupTabs();
        setupActions();
        observeViewModel();

        viewModel.loadMonitoringData();
    }

    private void initViews(View view) {
        MaterialToolbar toolbar = view.findViewById(R.id.monitoring_toolbar);
        if (toolbar != null) {
            toolbar.setNavigationIcon(R.drawable.ic_check_circle);
        }

        tvMismatches = view.findViewById(R.id.tv_stat_mismatches);
        tvEvents = view.findViewById(R.id.tv_stat_events);
        tvStatus = view.findViewById(R.id.tv_monitoring_status);
        progressMonitoring = view.findViewById(R.id.progress_monitoring);
        btnAnalyzeSignatures = view.findViewById(R.id.btn_run_signature_check);
        layoutEmpty = view.findViewById(R.id.layout_monitoring_empty);

        tabLayout = view.findViewById(R.id.tab_layout_monitoring);
        rvList = view.findViewById(R.id.rv_monitoring_list);

        eventsAdapter = new FileChangeEventAdapter();
        signatureAdapter = new FileSignatureResultAdapter();

        if (rvList != null) {
            rvList.setLayoutManager(new LinearLayoutManager(requireContext()));
            rvList.setAdapter(signatureAdapter);
        }
    }

    private void setupTabs() {
        if (tabLayout == null) return;
        tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                selectedTab = tab.getPosition();
                updateListVisibility();
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {}

            @Override
            public void onTabReselected(TabLayout.Tab tab) {}
        });
    }

    private void setupActions() {
        if (btnAnalyzeSignatures != null) {
            btnAnalyzeSignatures.setOnClickListener(v -> {
                new Thread(() -> {
                    try {
                        MediaStoreManager manager = new MediaStoreManager(requireContext());
                        List<FileItem> candidateFiles = manager.queryAllDeviceFiles();
                        viewModel.runSignatureDetection(candidateFiles);
                    } catch (Exception e) {
                        AppLogger.e(TAG, "Error executing signature scan", e);
                    }
                }).start();
            });
        }
    }

    private void observeViewModel() {
        viewModel.getMismatchCount().observe(getViewLifecycleOwner(), count -> {
            if (tvMismatches != null) tvMismatches.setText(String.valueOf(count));
        });

        viewModel.getChangeEventsList().observe(getViewLifecycleOwner(), events -> {
            if (tvEvents != null && events != null) tvEvents.setText(String.valueOf(events.size()));
            eventsAdapter.setEvents(events);
            updateListVisibility();
        });

        viewModel.getSignatureResultsList().observe(getViewLifecycleOwner(), results -> {
            signatureAdapter.setResults(results);
            updateListVisibility();
        });

        viewModel.getIsAnalyzing().observe(getViewLifecycleOwner(), analyzing -> {
            boolean active = Boolean.TRUE.equals(analyzing);
            if (progressMonitoring != null) progressMonitoring.setVisibility(active ? View.VISIBLE : View.GONE);
            if (btnAnalyzeSignatures != null) btnAnalyzeSignatures.setEnabled(!active);
        });

        viewModel.getStatusText().observe(getViewLifecycleOwner(), status -> {
            if (tvStatus != null) tvStatus.setText(status);
        });
    }

    private void updateListVisibility() {
        if (selectedTab == 0) { // Signature Results
            rvList.setAdapter(signatureAdapter);
            boolean empty = signatureAdapter.getItemCount() == 0;
            if (layoutEmpty != null) layoutEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        } else { // Change Events Log
            rvList.setAdapter(eventsAdapter);
            boolean empty = eventsAdapter.getItemCount() == 0;
            if (layoutEmpty != null) layoutEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        }
    }
}
