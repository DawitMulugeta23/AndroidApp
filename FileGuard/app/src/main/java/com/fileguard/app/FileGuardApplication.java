package com.fileguard.app;

import android.app.Application;

import androidx.appcompat.app.AppCompatDelegate;

import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.dependency.AppContainer;
import com.fileguard.app.utils.AppLogger;

/**
 * FileGuard Application class initializing global application context,
 * manual dependency injection container (AppContainer), default security theme,
 * and foundational database instance.
 */
public class FileGuardApplication extends Application {

    private static FileGuardApplication instance;
    private AppContainer appContainer;

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        AppLogger.i("FileGuardApplication", "FileGuard Application initializing...");

        // Default to FileGuard Dark Security Theme
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);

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
