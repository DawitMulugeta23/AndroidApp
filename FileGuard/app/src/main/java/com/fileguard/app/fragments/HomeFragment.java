package com.fileguard.app.fragments;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.fileguard.app.R;
import com.fileguard.app.activities.MainActivity;
import com.fileguard.app.models.DashboardData;
import com.fileguard.app.navigation.NavigationDestination;
import com.fileguard.app.storage.StorageStatsHelper;
import com.fileguard.app.utils.AppLogger;
import com.fileguard.app.viewmodels.DashboardViewModel;
import com.google.android.material.progressindicator.LinearProgressIndicator;

/**
 * Primary Main Dashboard Fragment presenting storage summary, quick access shortcuts,
 * file statistics, security status, and activity overview.
 */
public class HomeFragment extends BaseFragment {

    private static final String TAG = "HomeFragment";

    private DashboardViewModel viewModel;

    private TextView tvStoragePercent;
    private TextView tvStorageUsed;
    private TextView tvStorageFree;
    private LinearProgressIndicator progressStorage;

    private TextView tvStatIndexed;
    private TextView tvStatDuplicates;
    private TextView tvStatSimilar;
    private TextView tvStatEncrypted;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_home, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        initViews(view);
        setupListeners(view);

        viewModel = new ViewModelProvider(this).get(DashboardViewModel.class);
        observeViewModel();
        viewModel.loadDashboardData();
    }

    private void initViews(View view) {
        tvStoragePercent = view.findViewById(R.id.tv_storage_percent);
        tvStorageUsed = view.findViewById(R.id.tv_storage_used);
        tvStorageFree = view.findViewById(R.id.tv_storage_free);
        progressStorage = view.findViewById(R.id.progress_storage);

        tvStatIndexed = view.findViewById(R.id.tv_stat_indexed);
        tvStatDuplicates = view.findViewById(R.id.tv_stat_duplicates);
        tvStatSimilar = view.findViewById(R.id.tv_stat_similar);
        tvStatEncrypted = view.findViewById(R.id.tv_stat_encrypted);
    }

    private void setupListeners(View view) {
        // Toolbar Notifications & Settings buttons
        ImageButton btnNotifications = view.findViewById(R.id.btn_notifications);
        ImageButton btnSettings = view.findViewById(R.id.btn_settings);

        if (btnNotifications != null) {
            btnNotifications.setOnClickListener(v -> showNotificationsBottomSheet());
        }

        if (btnSettings != null) {
            btnSettings.setOnClickListener(v -> navigateTo(NavigationDestination.SETTINGS));
        }

        // Quick Access Cards
        setupCardClickListener(view, R.id.card_qa_browse, NavigationDestination.FILES);
        setupCardClickListener(view, R.id.card_qa_duplicates, NavigationDestination.DUPLICATES);
        setupCardClickListener(view, R.id.card_qa_passwords, NavigationDestination.PASSWORD_HOUSE);
        setupCardClickListener(view, R.id.card_qa_encryption, NavigationDestination.FILE_ENCRYPTION);
        setupCardClickListener(view, R.id.card_qa_vault, NavigationDestination.PRIVATE_VAULT);
        setupCardClickListener(view, R.id.card_qa_integrity, NavigationDestination.INTEGRITY_CHECKER);

        // Additional Tools Buttons
        View btnAnalyzer = view.findViewById(R.id.btn_tool_analyzer);
        View btnRecycleBin = view.findViewById(R.id.btn_tool_recycle_bin);

        if (btnAnalyzer != null) {
            btnAnalyzer.setOnClickListener(v -> navigateTo(NavigationDestination.STORAGE_ANALYZER));
        }

        if (btnRecycleBin != null) {
            btnRecycleBin.setOnClickListener(v -> navigateTo(NavigationDestination.RECYCLE_BIN));
        }
    }

    private void setupCardClickListener(View rootView, int cardId, NavigationDestination destination) {
        View card = rootView.findViewById(cardId);
        if (card != null) {
            card.setOnClickListener(v -> navigateTo(destination));
        }
    }

    private void navigateTo(NavigationDestination destination) {
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).getNavigator().navigateTo(destination);
        }
    }

    private void showNotificationsBottomSheet() {
        NotificationsBottomSheet bottomSheet = new NotificationsBottomSheet();
        bottomSheet.show(getParentFragmentManager(), "NotificationsBottomSheet");
    }

    private void observeViewModel() {
        viewModel.getDashboardData().observe(getViewLifecycleOwner(), this::updateDashboardUI);
    }

    private void updateDashboardUI(DashboardData data) {
        if (data == null) return;

        // 1. Update Hardware Storage UI
        StorageStatsHelper.StorageInfo storage = data.getStorageInfo();
        if (storage != null && storage.totalBytes > 0) {
            tvStoragePercent.setText(getString(R.string.storage_percentage_fmt, storage.usedPercentage));
            progressStorage.setProgress(storage.usedPercentage);

            String usedFormatted = StorageStatsHelper.formatBytes(storage.usedBytes);
            String totalFormatted = StorageStatsHelper.formatBytes(storage.totalBytes);
            String freeFormatted = StorageStatsHelper.formatBytes(storage.freeBytes);

            tvStorageUsed.setText(getString(R.string.storage_used_fmt, usedFormatted, totalFormatted));
            tvStorageFree.setText(getString(R.string.storage_free_fmt, freeFormatted));
        }

        // 2. Update File Statistics UI
        tvStatIndexed.setText(String.valueOf(data.getIndexedFilesCount()));
        tvStatDuplicates.setText(String.valueOf(data.getExactDuplicatesCount()));
        tvStatSimilar.setText(String.valueOf(data.getSimilarFilesCount()));
        tvStatEncrypted.setText(String.valueOf(data.getEncryptedFilesCount()));

        AppLogger.d(TAG, "Dashboard UI updated with live hardware & database metrics.");
    }
}
