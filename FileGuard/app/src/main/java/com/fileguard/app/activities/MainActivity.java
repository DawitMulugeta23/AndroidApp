package com.fileguard.app.activities;

import android.os.Bundle;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.FragmentManager;

import com.fileguard.app.R;
import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.navigation.AppNavigator;
import com.fileguard.app.navigation.NavigationDestination;
import com.fileguard.app.security.KeyStoreManager;
import com.fileguard.app.storage.StorageAccessManager;
import com.fileguard.app.utils.AppLogger;
import com.google.android.material.bottomnavigation.BottomNavigationView;

/**
 * Main application launcher Activity hosting persistent bottom navigation,
 * fragment container transitions, and application navigation routing.
 */
public class MainActivity extends AppCompatActivity {

    private static final String TAG = "MainActivity";

    private AppNavigator navigator;
    private BottomNavigationView bottomNavigationView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        AppLogger.i(TAG, "MainActivity initialized.");

        // Initialize Navigation Controller
        navigator = new AppNavigator(getSupportFragmentManager(), R.id.fragment_container);

        // Setup Bottom Navigation View
        setupBottomNavigation();

        // Verify architecture components initialization
        initArchitectureFoundation();

        // Initial default destination launch
        if (savedInstanceState == null) {
            navigator.navigateTo(NavigationDestination.HOME);
        }
    }

    private void setupBottomNavigation() {
        bottomNavigationView = findViewById(R.id.bottom_navigation);
        if (bottomNavigationView == null) return;

        bottomNavigationView.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.nav_home) {
                navigator.navigateTo(NavigationDestination.HOME);
                return true;
            } else if (itemId == R.id.nav_files) {
                navigator.navigateTo(NavigationDestination.FILES);
                return true;
            } else if (itemId == R.id.nav_duplicates) {
                navigator.navigateTo(NavigationDestination.DUPLICATES);
                return true;
            } else if (itemId == R.id.nav_passwords) {
                navigator.navigateTo(NavigationDestination.PASSWORD_HOUSE);
                return true;
            } else if (itemId == R.id.nav_security) {
                navigator.navigateTo(NavigationDestination.SECURITY);
                return true;
            }
            return false;
        });
    }

    public AppNavigator getNavigator() {
        return navigator;
    }

    private void initArchitectureFoundation() {
        DatabaseHelper.getInstance(this);
        KeyStoreManager keyStoreManager = new KeyStoreManager();
        keyStoreManager.getOrCreateMasterKey();
        StorageAccessManager storageManager = new StorageAccessManager(this);
        AppLogger.d(TAG, "Storage manager initialized: " + storageManager.getClass().getSimpleName());
    }

    @Override
    public void onBackPressed() {
        FragmentManager fm = getSupportFragmentManager();
        if (fm.getBackStackEntryCount() > 0) {
            fm.popBackStack();
        } else {
            super.onBackPressed();
        }
    }
}
