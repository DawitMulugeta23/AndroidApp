package com.fileguard.app.fragments;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;

import com.fileguard.app.FileGuardApplication;
import com.fileguard.app.R;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.materialswitch.MaterialSwitch;

/**
 * Settings fragment managing Dark/Light theme preferences, notification toggle,
 * storage access dashboard navigation, and application security metadata.
 */
public class SettingsFragment extends BaseFragment {

    private static final String PREF_NOTIFICATIONS = "notifications_enabled";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_settings, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        MaterialToolbar toolbar = view.findViewById(R.id.settings_toolbar);
        if (toolbar != null) {
            toolbar.setNavigationOnClickListener(v -> getParentFragmentManager().popBackStack());
        }

        SharedPreferences prefs = requireContext().getSharedPreferences(
                FileGuardApplication.PREF_SETTINGS, Context.MODE_PRIVATE
        );

        MaterialSwitch switchDark = view.findViewById(R.id.switch_dark_mode);
        if (switchDark != null) {
            boolean darkMode = prefs.getBoolean(FileGuardApplication.KEY_DARK_MODE, true);
            switchDark.setChecked(darkMode);
            switchDark.setOnCheckedChangeListener((buttonView, isChecked) -> {
                prefs.edit().putBoolean(FileGuardApplication.KEY_DARK_MODE, isChecked).apply();
                AppCompatDelegate.setDefaultNightMode(
                        isChecked ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO
                );
            });
        }

        MaterialSwitch switchNotifications = view.findViewById(R.id.switch_notifications);
        if (switchNotifications != null) {
            boolean enabled = prefs.getBoolean(PREF_NOTIFICATIONS, true);
            switchNotifications.setChecked(enabled);
            switchNotifications.setOnCheckedChangeListener((buttonView, isChecked) ->
                    prefs.edit().putBoolean(PREF_NOTIFICATIONS, isChecked).apply());
        }

        View rowStorageAccess = view.findViewById(R.id.row_storage_access);
        if (rowStorageAccess != null) {
            rowStorageAccess.setOnClickListener(v ->
                    getParentFragmentManager().beginTransaction()
                            .replace(R.id.fragment_container, new StorageAccessDashboardFragment(), "STORAGE_ACCESS")
                            .addToBackStack("STORAGE_ACCESS")
                            .commit());
        }

        TextView tvVersion = view.findViewById(R.id.tv_app_version);
        if (tvVersion != null) {
            String versionName = "1.0";
            try {
                PackageInfo info = requireContext().getPackageManager()
                        .getPackageInfo(requireContext().getPackageName(), 0);
                if (info.versionName != null) versionName = info.versionName;
            } catch (Exception ignored) {
            }
            tvVersion.setText(getString(R.string.app_version_fmt, versionName));
        }
    }
}
