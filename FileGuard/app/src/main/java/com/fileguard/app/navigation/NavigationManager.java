package com.fileguard.app.navigation;

import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import com.fileguard.app.utils.AppLogger;

/**
 * Navigation Coordinator for managing Activity & Fragment transitions.
 */
public class NavigationManager {

    private static final String TAG = "NavigationManager";
    private final FragmentManager fragmentManager;
    private final int containerId;

    public NavigationManager(FragmentManager fragmentManager, int containerId) {
        this.fragmentManager = fragmentManager;
        this.containerId = containerId;
    }

    public void navigateTo(Fragment fragment, String tag, boolean addToBackStack) {
        if (fragmentManager == null || fragment == null) return;

        AppLogger.d(TAG, "Navigating to fragment: " + tag);
        var transaction = fragmentManager.beginTransaction()
                .replace(containerId, fragment, tag);

        if (addToBackStack) {
            transaction.addToBackStack(tag);
        }

        transaction.commit();
    }
}
