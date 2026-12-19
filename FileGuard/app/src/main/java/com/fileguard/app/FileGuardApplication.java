package com.fileguard.app;

import android.app.Application;

import androidx.appcompat.app.AppCompatDelegate;

import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.utils.AppLogger;

/**
 * FileGuard Application class initializing global application context,
 * default security theme, and foundational database instance.
 */
public class FileGuardApplication extends Application {

    private static FileGuardApplication instance;

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        AppLogger.i("FileGuardApplication", "FileGuard Application initializing...");

        // Default to FileGuard Dark Security Theme
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);

        // Initialize SQLite database instance eagerly
        DatabaseHelper.getInstance(this);
        AppLogger.i("FileGuardApplication", "SQLite database fileguard.db initialized.");
    }

    public static FileGuardApplication getInstance() {
        return instance;
    }
}
