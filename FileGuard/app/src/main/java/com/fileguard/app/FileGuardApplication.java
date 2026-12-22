package com.fileguard.app;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;

import androidx.appcompat.app.AppCompatDelegate;

import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.dependency.AppContainer;
import com.fileguard.app.utils.AppLogger;

/**
 * FileGuard Application class initializing global application context,
 * manual dependency injection container (AppContainer), user theme preference
 * (defaulting to Dark Navy & Teal Security Theme), and SQLite database.
 */
public class FileGuardApplication extends Application {

    public static final String PREF_SETTINGS = "FileGuardSettings";
    public static final String KEY_DARK_MODE = "dark_mode";

    private static FileGuardApplication instance;
    private AppContainer appContainer;

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        AppLogger.i("FileGuardApplication", "FileGuard Application initializing...");

        // Apply saved theme preference, defaulting to FileGuard Dark Navy & Teal Security Theme
        SharedPreferences prefs = getSharedPreferences(PREF_SETTINGS, Context.MODE_PRIVATE);
        boolean darkMode = prefs.getBoolean(KEY_DARK_MODE, true);
        AppCompatDelegate.setDefaultNightMode(
                darkMode ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO
        );

        // Initialize SQLite database instance eagerly
        DatabaseHelper.getInstance(this);

        // Initialize Manual Dependency Injection Container
        this.appContainer = new AppContainer(this);
        AppLogger.i("FileGuardApplication", "AppContainer & SQLite database initialized.");
    }

    public static FileGuardApplication getInstance() {
        return instance;
    }

    public AppContainer getAppContainer() {
        return appContainer;
    }
}
