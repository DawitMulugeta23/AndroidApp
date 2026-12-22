package com.fileguard.app.fragments;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.fileguard.app.R;
import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.integrity.FileIntegrityRepositoryImpl;
import com.fileguard.app.monitoring.FileChangeRepositoryImpl;
import com.google.android.material.appbar.MaterialToolbar;

/**
 * Functional Security Center fragment summarizing File Integrity Baselines,
 * Filesystem Change Monitoring events, and Binary Magic Bytes Extension Mismatches.
 */
public class SecurityCenterFragment extends BaseFragment {

    private TextView tvBaselinesCount;
    private TextView tvEventsCount;
    private TextView tvMismatchesCount;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_integrity_checker, container, false); // Reuse integrity dashboard layout
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        MaterialToolbar toolbar = view.findViewById(R.id.integrity_toolbar);
        if (toolbar != null) {
            toolbar.setTitle(R.string.nav_security);
            toolbar.setNavigationIcon(R.drawable.ic_security);
        }

        tvBaselinesCount = view.findViewById(R.id.tv_stat_verified);
        tvEventsCount = view.findViewById(R.id.tv_stat_modified);
        tvMismatchesCount = view.findViewById(R.id.tv_stat_missing);

        loadSecurityMetrics();
    }

    private void loadSecurityMetrics() {
        try {
            DatabaseHelper dbHelper = DatabaseHelper.getInstance(requireContext());
            FileIntegrityRepositoryImpl integrityRepo = new FileIntegrityRepositoryImpl(dbHelper);
            FileChangeRepositoryImpl changeRepo = new FileChangeRepositoryImpl(dbHelper);

            int baselines = integrityRepo.getActiveBaselines().size();
            int events = changeRepo.getAllChangeEvents().size();
            int mismatches = changeRepo.getAllSignatureResults().size();

            if (tvBaselinesCount != null) tvBaselinesCount.setText(String.valueOf(baselines));
            if (tvEventsCount != null) tvEventsCount.setText(String.valueOf(events));
            if (tvMismatchesCount != null) tvMismatchesCount.setText(String.valueOf(mismatches));
        } catch (Exception ignored) {
        }
    }
}
