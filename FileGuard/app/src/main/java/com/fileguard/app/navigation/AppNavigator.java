package com.fileguard.app.navigation;

import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import com.fileguard.app.fragments.BaseFragment;
import com.fileguard.app.fragments.DuplicateDetectionFragment;
import com.fileguard.app.fragments.FavoritesFragment;
import com.fileguard.app.fragments.FileBrowserFragment;
import com.fileguard.app.fragments.FileEncryptionFragment;
import com.fileguard.app.fragments.HomeFragment;
import com.fileguard.app.fragments.IntegrityCheckerFragment;
import com.fileguard.app.fragments.PasswordHouseFragment;
import com.fileguard.app.fragments.PrivateVaultFragment;
import com.fileguard.app.fragments.RecentFilesFragment;
import com.fileguard.app.fragments.RecycleBinFragment;
import com.fileguard.app.fragments.SavedPasswordsFragment;
import com.fileguard.app.fragments.SettingsFragment;
import com.fileguard.app.fragments.MeFragment;
import com.fileguard.app.fragments.StorageAnalyticsFragment;
import com.fileguard.app.fragments.StorageAnalyzerFragment;
import com.fileguard.app.security.fileencryption.CryptoOperationMode;
import com.fileguard.app.utils.AppLogger;

/**
 * Centralized navigation controller managing Activity-to-Fragment transactions,
 * stack maintenance, and destination routing across FileGuard modules.
 */
public class AppNavigator {

    private static final String TAG = "AppNavigator";
    private final FragmentManager fragmentManager;
    private final int containerId;

    public AppNavigator(FragmentManager fragmentManager, int containerId) {
        this.fragmentManager = fragmentManager;
        this.containerId = containerId;
    }

    public void navigateTo(NavigationDestination destination) {
        if (fragmentManager == null || destination == null) return;

        String tag = destination.name();
        Fragment fragment = createFragmentForDestination(destination);

        AppLogger.d(TAG, "Navigating to destination: " + tag);

        boolean isTopLevel = isTopLevelDestination(destination);

        if (isTopLevel) {
            // Clear backstack for top level switches
            fragmentManager.popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE);
            fragmentManager.beginTransaction()
                    .replace(containerId, fragment, tag)
                    .commit();
        } else {
            fragmentManager.beginTransaction()
                    .replace(containerId, fragment, tag)
                    .addToBackStack(tag)
                    .commit();
        }
    }

    private boolean isTopLevelDestination(NavigationDestination destination) {
        return destination == NavigationDestination.HOME ||
               destination == NavigationDestination.FILES ||
               destination == NavigationDestination.DUPLICATES ||
               destination == NavigationDestination.SECURITY ||
               destination == NavigationDestination.ME ||
               destination == NavigationDestination.PASSWORD_HOUSE;
    }

    private BaseFragment createFragmentForDestination(NavigationDestination destination) {
        switch (destination) {
            case HOME:
                return new HomeFragment();
            case FILES:
                return new FileBrowserFragment();
            case DUPLICATES:
                return new DuplicateDetectionFragment();
            case SECURITY:
                return FileEncryptionFragment.newInstance(CryptoOperationMode.ENCRYPT, "", "", "", "", 0L, "");
            case ME:
                return new MeFragment();
            case SAVED_PASSWORDS:
                return new SavedPasswordsFragment();
            case PASSWORD_HOUSE:
                return new PasswordHouseFragment();
            case STORAGE_ANALYZER:
                return new StorageAnalyzerFragment();
            case STORAGE_ANALYTICS:
                return new StorageAnalyticsFragment();
            case PRIVATE_VAULT:
                return new PrivateVaultFragment();
            case FILE_ENCRYPTION:
                return FileEncryptionFragment.newInstance(CryptoOperationMode.ENCRYPT, "", "", "", "", 0L, "");
            case FILE_DECRYPTION:
                return FileEncryptionFragment.newInstance(CryptoOperationMode.DECRYPT, "", "", "", "", 0L, "");
            case INTEGRITY_CHECKER:
                return new IntegrityCheckerFragment();
            case RECYCLE_BIN:
                return new RecycleBinFragment();
            case FAVORITES:
                return new FavoritesFragment();
            case RECENT_FILES:
                return new RecentFilesFragment();
            case SETTINGS:
                return new SettingsFragment();
            default:
                return new HomeFragment();
        }
    }
}
