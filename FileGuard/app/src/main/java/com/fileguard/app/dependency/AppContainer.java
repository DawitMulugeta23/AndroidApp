package com.fileguard.app.dependency;

import android.content.Context;

import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.integrity.FileIntegrityRepository;
import com.fileguard.app.integrity.FileIntegrityRepositoryImpl;
import com.fileguard.app.monitoring.FileChangeRepository;
import com.fileguard.app.monitoring.FileChangeRepositoryImpl;
import com.fileguard.app.repositories.DuplicateRepository;
import com.fileguard.app.repositories.DuplicateRepositoryImpl;
import com.fileguard.app.repositories.PasswordVaultRepository;
import com.fileguard.app.repositories.PasswordVaultRepositoryImpl;
import com.fileguard.app.utils.AppLogger;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Manual Dependency Injection container providing application-scoped singletons
 * for database instances, repositories, and background executors.
 */
public class AppContainer {

    private static final String TAG = "AppContainer";

    private final Context context;
    private final DatabaseHelper databaseHelper;
    private final ExecutorService executorService;

    private FileIntegrityRepository fileIntegrityRepository;
    private FileChangeRepository fileChangeRepository;
    private DuplicateRepository duplicateRepository;
    private PasswordVaultRepository passwordVaultRepository;

    public AppContainer(Context context) {
        this.context = context.getApplicationContext();
        this.databaseHelper = DatabaseHelper.getInstance(this.context);
        this.executorService = Executors.newFixedThreadPool(4);
        AppLogger.i(TAG, "AppContainer initialized with thread pool and DatabaseHelper.");
    }

    public Context getContext() {
        return context;
    }

    public DatabaseHelper getDatabaseHelper() {
        return databaseHelper;
    }

    public ExecutorService getExecutorService() {
        return executorService;
    }

    public synchronized FileIntegrityRepository getFileIntegrityRepository() {
        if (fileIntegrityRepository == null) {
            fileIntegrityRepository = new FileIntegrityRepositoryImpl(databaseHelper);
        }
        return fileIntegrityRepository;
    }

    public synchronized FileChangeRepository getFileChangeRepository() {
        if (fileChangeRepository == null) {
            fileChangeRepository = new FileChangeRepositoryImpl(databaseHelper);
        }
        return fileChangeRepository;
    }

    public synchronized DuplicateRepository getDuplicateRepository() {
        if (duplicateRepository == null) {
            duplicateRepository = new DuplicateRepositoryImpl(databaseHelper);
        }
        return duplicateRepository;
    }

    public synchronized PasswordVaultRepository getPasswordVaultRepository() {
        if (passwordVaultRepository == null) {
            passwordVaultRepository = new PasswordVaultRepositoryImpl(context);
        }
        return passwordVaultRepository;
    }
}
