package com.fileguard.app.activities;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.FragmentManager;

import com.fileguard.app.R;
import com.fileguard.app.fragments.NotificationsBottomSheet;
import com.fileguard.app.security.AppLockManager;
import com.fileguard.app.security.IntrusionCaptureManager;
import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.navigation.AppNavigator;
import com.fileguard.app.navigation.NavigationDestination;
import com.fileguard.app.security.KeyStoreManager;
import com.fileguard.app.storage.StorageAccessManager;
import com.fileguard.app.utils.AppLogger;
import com.fileguard.app.utils.PermissionManager;
import com.google.android.material.bottomnavigation.BottomNavigationView;

/**
 * Main application launcher Activity hosting persistent bottom navigation,
 * fragment container transitions, permission onboarding, and application routing.
 */
public class MainActivity extends AppCompatActivity {

    private static final String TAG = "MainActivity";

    private AppNavigator navigator;
    private BottomNavigationView bottomNavigationView;
    private OnBackPressedCallback mainBackCallback;
    private ActivityResultLauncher<String[]> storagePermissionLauncher;
    private boolean appLockActive;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppLockManager lockManager = new AppLockManager(this);
        if (lockManager.isEnabled() && (savedInstanceState == null || lockManager.shouldLockOnResume())) {
            appLockActive = true;
            startActivity(new Intent(this, AppLockActivity.class));
        }
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, 0);
            return insets;
        });

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.bottom_navigation), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(0, 0, 0, systemBars.bottom);
            return insets;
        });

        AppLogger.i(TAG, "MainActivity initialized.");

        setupPermissionLauncher();

        // Initialize Navigation Controller
        navigator = new AppNavigator(getSupportFragmentManager(), R.id.fragment_container);

        // Setup Bottom Navigation View
        setupBottomNavigation();

        // Setup system / gesture back navigation (no on-screen back button required)
        setupBackNavigation();

        // Verify architecture components initialization
        initArchitectureFoundation();

        // Check & request automatic filesystem access permissions
        checkAndRequestStoragePermissions();

        // Initial default destination launch
        if (savedInstanceState == null) {
            navigator.navigateTo(NavigationDestination.HOME);
        }
        updateBackCallbackState();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        AppLockManager lockManager = new AppLockManager(this);
        if (!lockManager.isEnabled() || !lockManager.shouldLockOnResume()) {
            maybeOpenPendingNotifications();
        }
    }

    private void maybeOpenPendingNotifications() {
        Intent intent = getIntent();
        boolean fromIntent = intent != null && intent.getBooleanExtra("extra_open_notifications", false);
        if (fromIntent) {
            intent.removeExtra("extra_open_notifications");
        }
        boolean fromIntrusion = IntrusionCaptureManager.consumePendingOpenNotifications(this);
        if ((fromIntent || fromIntrusion)
                && !getSupportFragmentManager().isStateSaved()
                && getSupportFragmentManager().findFragmentByTag("NotificationsBottomSheet") == null) {
            NotificationsBottomSheet bottomSheet = new NotificationsBottomSheet();
            bottomSheet.show(getSupportFragmentManager(), "NotificationsBottomSheet");
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        AppLockManager lockManager = new AppLockManager(this);
        if (lockManager.isEnabled() && lockManager.shouldLockOnResume()) {
            if (!appLockActive) {
                appLockActive = true;
                startActivity(new Intent(this, AppLockActivity.class));
            }
            return;
        }
        appLockActive = false;
        maybeOpenPendingNotifications();
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (!appLockActive) {
            new AppLockManager(this).markBackgrounded();
        }
    }

    private void setupBackNavigation() {
        mainBackCallback = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                FragmentManager fm = getSupportFragmentManager();
                if (fm.getBackStackEntryCount() > 0) {
                    fm.popBackStack();
                    return;
                }
                if (bottomNavigationView != null && bottomNavigationView.getSelectedItemId() != R.id.nav_home) {
                    bottomNavigationView.setSelectedItemId(R.id.nav_home);
                    return;
                }
                setEnabled(false);
                getOnBackPressedDispatcher().onBackPressed();
            }
        };
        getOnBackPressedDispatcher().addCallback(this, mainBackCallback);
        getSupportFragmentManager().addOnBackStackChangedListener(this::updateBackCallbackState);
    }

    private void updateBackCallbackState() {
        if (mainBackCallback == null) return;
        boolean hasBackStack = getSupportFragmentManager().getBackStackEntryCount() > 0;
        boolean notOnHome = bottomNavigationView != null
                && bottomNavigationView.getSelectedItemId() != R.id.nav_home;
        mainBackCallback.setEnabled(hasBackStack || notOnHome);
    }

    private void setupPermissionLauncher() {
        storagePermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(),
                permissions -> {
                    boolean granted = PermissionManager.hasStoragePermissions(this);
                    boolean fullAccess = PermissionManager.hasFullFileAccess(this);
                    if (fullAccess) {
                        AppLogger.i(TAG, "Full storage access granted by user.");
                        Toast.makeText(this, "All Files Access granted. Local storage and SD card ready.", Toast.LENGTH_SHORT).show();
                    } else if (granted) {
                        AppLogger.i(TAG, "Media permissions granted; MANAGE_EXTERNAL_STORAGE not yet granted.");
                        Toast.makeText(this, "Media access granted. Enable All Files Access in Files to view all folders and files.", Toast.LENGTH_LONG).show();
                    } else {
                        AppLogger.w(TAG, "Storage permissions denied or partially granted.");
                        Toast.makeText(this, "Storage permission restricted. Grant All Files Access in Files to browse all folders.", Toast.LENGTH_LONG).show();
                    }
                }
        );
    }

    private void checkAndRequestStoragePermissions() {
        if (!PermissionManager.hasStoragePermissions(this)) {
            AppLogger.i(TAG, "Requesting storage permissions for automatic device filesystem discovery.");
            storagePermissionLauncher.launch(PermissionManager.getRequiredStoragePermissions());
        }
    }

    private void setupBottomNavigation() {
        bottomNavigationView = findViewById(R.id.bottom_navigation);
        if (bottomNavigationView == null) return;

        bottomNavigationView.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();
            boolean handled = false;
            if (itemId == R.id.nav_home) {
                navigator.navigateTo(NavigationDestination.HOME);
                handled = true;
            } else if (itemId == R.id.nav_files) {
                navigator.navigateTo(NavigationDestination.FILES);
                handled = true;
            } else if (itemId == R.id.nav_duplicates) {
                navigator.navigateTo(NavigationDestination.DUPLICATES);
                handled = true;
            } else if (itemId == R.id.nav_security) {
                navigator.navigateTo(NavigationDestination.SECURITY);
                handled = true;
            } else if (itemId == R.id.nav_me) {
                navigator.navigateTo(NavigationDestination.ME);
                handled = true;
            }
            if (handled && mainBackCallback != null) {
                mainBackCallback.setEnabled(itemId != R.id.nav_home);
            }
            return handled;
        });
    }

    public AppNavigator getNavigator() {
        return navigator;
    }

    public void selectBottomNavDestination(NavigationDestination destination) {
        if (bottomNavigationView == null || destination == null) return;
        int targetId = -1;
        switch (destination) {
            case HOME:
                targetId = R.id.nav_home;
                break;
            case FILES:
                targetId = R.id.nav_files;
                break;
            case DUPLICATES:
                targetId = R.id.nav_duplicates;
                break;
            case SECURITY:
                targetId = R.id.nav_security;
                break;
            case ME:
                targetId = R.id.nav_me;
                break;
            default:
                return;
        }
        if (bottomNavigationView.getSelectedItemId() != targetId) {
            bottomNavigationView.setSelectedItemId(targetId);
        } else {
            navigator.navigateTo(destination);
        }
    }

    private void initArchitectureFoundation() {
        DatabaseHelper.getInstance(this);
        KeyStoreManager keyStoreManager = new KeyStoreManager();
        keyStoreManager.getOrCreateMasterKey();
        StorageAccessManager storageManager = new StorageAccessManager(this);
        AppLogger.d(TAG, "Storage manager initialized: " + storageManager.getClass().getSimpleName());
    }
}
