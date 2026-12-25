package com.fileguard.app.fragments;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;

import com.fileguard.app.R;
import com.fileguard.app.activities.MainActivity;
import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.models.DashboardData;
import com.fileguard.app.navigation.NavigationDestination;
import com.fileguard.app.security.IntrusionCaptureManager;
import com.fileguard.app.storage.StorageHistoryRepository;
import com.fileguard.app.storage.StorageStatsHelper;
import com.fileguard.app.ui.StorageAnalyticsLineChart;
import com.fileguard.app.utils.AppLogger;
import com.fileguard.app.viewmodels.DashboardViewModel;
import com.google.android.material.progressindicator.CircularProgressIndicator;

import java.util.concurrent.Executors;

/**
 * Primary Main Dashboard Fragment presenting live storage capacity, security status,
 * quick access shortcuts for all core modules (including Encryption and Decryption),
 * and real repository statistics.
 */
public class HomeFragment extends BaseFragment {

    private static final String TAG = "HomeFragment";
    private static final int LOW_STORAGE_THRESHOLD_PCT = 85;
    private static final int CRITICAL_STORAGE_THRESHOLD_PCT = 95;

    private DashboardViewModel viewModel;

    private TextView tvStoragePercent;
    private TextView tvStorageUsed;
    private TextView tvStorageFree;
    private CircularProgressIndicator progressStorage;
    private View layoutStorageWarning;
    private ImageView ivStorageWarning;
    private TextView tvStorageWarning;

    private TextView tvStatIndexed;
    private TextView tvStatDuplicates;
    private TextView tvStatSimilar;
    private TextView tvStatEncrypted;
    private TextView tvCategoryDocuments;
    private TextView tvCategoryImages;
    private TextView tvCategoryAudio;
    private TextView tvCategoryOther;
    private ImageButton btnNotifications;
    private TextView tvNotificationsBadge;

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
        updateNotificationBadge();

        getParentFragmentManager().setFragmentResultListener(
                NotificationsBottomSheet.RESULT_NOTIFICATIONS_UPDATED,
                getViewLifecycleOwner(),
                (key, bundle) -> updateNotificationBadge()
        );

        viewModel = new ViewModelProvider(this).get(DashboardViewModel.class);
        observeViewModel();
    }

    @Override
    public void onResume() {
        super.onResume();
        updateNotificationBadge();
        if (viewModel != null) {
            viewModel.loadDashboardData();
        }
    }

    private void updateNotificationBadge() {
        if (getContext() == null) return;
        int count = IntrusionCaptureManager.getNotificationCount(getContext());
        if (tvNotificationsBadge != null) {
            if (count > 0) {
                tvNotificationsBadge.setText(count > 99 ? "99+" : String.valueOf(count));
                tvNotificationsBadge.setVisibility(View.VISIBLE);
            } else {
                tvNotificationsBadge.setVisibility(View.GONE);
            }
        }
        if (btnNotifications != null) {
            String desc = count > 0
                    ? getString(R.string.cd_notifications) + ", " + count
                    : getString(R.string.cd_notifications);
            btnNotifications.setContentDescription(desc);
        }
    }

    private void initViews(View view) {
        tvStoragePercent = view.findViewById(R.id.tv_storage_percent);
        tvStorageUsed = view.findViewById(R.id.tv_storage_used);
        tvStorageFree = view.findViewById(R.id.tv_storage_free);
        progressStorage = view.findViewById(R.id.progress_storage);
        layoutStorageWarning = view.findViewById(R.id.layout_storage_warning);
        ivStorageWarning = view.findViewById(R.id.iv_storage_warning);
        tvStorageWarning = view.findViewById(R.id.tv_storage_warning);

        tvStatIndexed = view.findViewById(R.id.tv_stat_indexed);
        tvStatDuplicates = view.findViewById(R.id.tv_stat_duplicates);
        tvStatSimilar = view.findViewById(R.id.tv_stat_similar);
        tvStatEncrypted = view.findViewById(R.id.tv_stat_encrypted);
        tvCategoryDocuments = view.findViewById(R.id.tv_category_documents);
        tvCategoryImages = view.findViewById(R.id.tv_category_images);
        tvCategoryAudio = view.findViewById(R.id.tv_category_audio);
        tvCategoryOther = view.findViewById(R.id.tv_category_other);
        btnNotifications = view.findViewById(R.id.btn_notifications);
        tvNotificationsBadge = view.findViewById(R.id.tv_notifications_badge);
    }

    private void setupListeners(View view) {
        ImageButton btnSettings = view.findViewById(R.id.btn_settings);

        if (btnNotifications != null) {
            btnNotifications.setOnClickListener(v -> showNotificationsBottomSheet());
        }

        if (btnSettings != null) {
            btnSettings.setOnClickListener(v -> navigateTo(NavigationDestination.SETTINGS));
        }

        // Storage Overview opens Storage Analytics
        setupCardClickListener(view, R.id.card_storage_overview, NavigationDestination.STORAGE_ANALYTICS);

        // Quick Access Cards (including both Encryption and Decryption)
        setupCardClickListener(view, R.id.card_qa_browse, NavigationDestination.FILES);
        setupCardClickListener(view, R.id.card_qa_duplicates, NavigationDestination.DUPLICATES);
        setupCardClickListener(view, R.id.card_qa_encryption, NavigationDestination.FILE_ENCRYPTION);
        setupCardClickListener(view, R.id.card_qa_decryption, NavigationDestination.FILE_DECRYPTION);
        setupCardClickListener(view, R.id.card_qa_passwords, NavigationDestination.PASSWORD_HOUSE);
        setupCardClickListener(view, R.id.card_qa_vault, NavigationDestination.PRIVATE_VAULT);
        setupCardClickListener(view, R.id.card_qa_integrity, NavigationDestination.INTEGRITY_CHECKER);
        setupCardClickListener(view, R.id.card_qa_analytics, NavigationDestination.STORAGE_ANALYTICS);

        View fileManager = view.findViewById(R.id.btn_home_file_manager);
        View storageAnalytics = view.findViewById(R.id.btn_home_storage_analytics);
        if (fileManager != null) {
            fileManager.setOnClickListener(v -> navigateTo(NavigationDestination.FILES));
        }
        if (storageAnalytics != null) {
            storageAnalytics.setOnClickListener(v -> navigateTo(NavigationDestination.STORAGE_ANALYTICS));
        }
    }

    private void setupCardClickListener(View rootView, int cardId, NavigationDestination destination) {
        View card = rootView.findViewById(cardId);
        if (card != null) {
            card.setOnClickListener(v -> navigateTo(destination));
        }
    }

    private void navigateTo(NavigationDestination destination) {
        if (!(getActivity() instanceof MainActivity)) return;
        MainActivity main = (MainActivity) getActivity();
        if (destination == NavigationDestination.FILES
                || destination == NavigationDestination.DUPLICATES) {
            main.selectBottomNavDestination(destination);
        } else {
            main.getNavigator().navigateTo(destination);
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
        if (data == null || getContext() == null) return;
        if (tvCategoryDocuments != null) tvCategoryDocuments.setText(String.valueOf(data.getDocumentCount()));
        if (tvCategoryImages != null) tvCategoryImages.setText(String.valueOf(data.getImageCount()));
        if (tvCategoryAudio != null) tvCategoryAudio.setText(String.valueOf(data.getAudioCount()));
        if (tvCategoryOther != null) tvCategoryOther.setText(String.valueOf(data.getOtherCount()));

        // 1. Update Real Hardware Storage Metrics
        StorageStatsHelper.StorageInfo storage = data.getStorageInfo();
        if (storage != null && storage.totalBytes > 0) {
            int usedPct = Math.max(0, Math.min(100, storage.usedPercentage));
            if (tvStoragePercent != null) {
                tvStoragePercent.setText(usedPct + "%");
            }
            if (progressStorage != null) {
                progressStorage.setProgress(usedPct);
                int indicatorColor;
                if (usedPct >= CRITICAL_STORAGE_THRESHOLD_PCT) {
                    indicatorColor = R.color.status_error;
                } else if (usedPct >= LOW_STORAGE_THRESHOLD_PCT) {
                    indicatorColor = R.color.status_warning;
                } else {
                    indicatorColor = R.color.accent_primary;
                }
                progressStorage.setIndicatorColor(ContextCompat.getColor(getContext(), indicatorColor));
            }

            String usedFormatted = StorageStatsHelper.formatStorageBytes(storage.usedBytes);
            String totalFormatted = StorageStatsHelper.formatStorageBytes(storage.totalBytes);
            String freeFormatted = StorageStatsHelper.formatStorageBytes(storage.freeBytes);

            if (tvStorageUsed != null) {
                tvStorageUsed.setText(getString(R.string.storage_used_fmt, usedFormatted, totalFormatted));
            }
            if (tvStorageFree != null) {
                tvStorageFree.setText(getString(R.string.storage_free_fmt, freeFormatted));
            }

            if (layoutStorageWarning != null && tvStorageWarning != null) {
                if (usedPct >= CRITICAL_STORAGE_THRESHOLD_PCT) {
                    layoutStorageWarning.setVisibility(View.VISIBLE);
                    layoutStorageWarning.setBackgroundResource(R.drawable.bg_status_chip_error);
                    tvStorageWarning.setText(R.string.storage_warning_critical);
                    int errColor = ContextCompat.getColor(getContext(), R.color.status_error);
                    tvStorageWarning.setTextColor(errColor);
                    if (ivStorageWarning != null) ivStorageWarning.setColorFilter(errColor);
                } else if (usedPct >= LOW_STORAGE_THRESHOLD_PCT) {
                    layoutStorageWarning.setVisibility(View.VISIBLE);
                    layoutStorageWarning.setBackgroundResource(R.drawable.bg_status_chip_warning);
                    tvStorageWarning.setText(R.string.storage_warning_low);
                    int warnColor = ContextCompat.getColor(getContext(), R.color.status_warning);
                    tvStorageWarning.setTextColor(warnColor);
                    if (ivStorageWarning != null) ivStorageWarning.setColorFilter(warnColor);
                } else {
                    layoutStorageWarning.setVisibility(View.GONE);
                }
            }
        }

        // 3. Update File Statistics from Real SQLite Counts
        if (tvStatIndexed != null) tvStatIndexed.setText(String.valueOf(data.getIndexedFilesCount()));
        if (tvStatDuplicates != null) tvStatDuplicates.setText(String.valueOf(data.getExactDuplicatesCount()));
        if (tvStatSimilar != null) tvStatSimilar.setText(String.valueOf(data.getSimilarFilesCount()));
        if (tvStatEncrypted != null) tvStatEncrypted.setText(String.valueOf(data.getEncryptedFilesCount()));

        AppLogger.d(TAG, "Dashboard UI updated with live hardware & database metrics.");
    }
}
