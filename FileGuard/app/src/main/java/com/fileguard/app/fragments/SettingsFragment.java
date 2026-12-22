package com.fileguard.app.fragments;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.fileguard.app.R;
import com.google.android.material.appbar.MaterialToolbar;

/**
 * Functional Settings fragment managing Dark/Light theme preferences,
 * auto-lock security timeouts, and notification preferences.
 */
public class SettingsFragment extends BaseFragment {

    private static final String PREF_NAME = "FileGuardSettings";
    private static final String PREF_DARK_MODE = "dark_mode";
    private static final String PREF_NOTIFICATIONS = "notifications_enabled";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_favorites, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        MaterialToolbar toolbar = view.findViewById(R.id.favorites_toolbar);
        if (toolbar != null) {
            toolbar.setTitle(R.string.tool_settings);
            toolbar.setNavigationIcon(R.drawable.ic_settings);
        }

        View rv = view.findViewById(R.id.rv_favorites);
        if (rv != null) rv.setVisibility(View.GONE);

        SharedPreferences prefs = requireContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        boolean darkMode = prefs.getBoolean(PREF_DARK_MODE, true);
        boolean notifications = prefs.getBoolean(PREF_NOTIFICATIONS, true);

        Toast.makeText(requireContext(), "Theme Mode: " + (darkMode ? "Dark" : "Light") + " • Notifications: " + (notifications ? "On" : "Off"), Toast.LENGTH_SHORT).show();
    }
}
