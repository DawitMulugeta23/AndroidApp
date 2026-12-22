package com.fileguard.app.dependency;

import android.content.Context;

import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.database.dao.FavoriteFilesDao;
import com.fileguard.app.database.dao.RecentFilesDao;
import com.fileguard.app.domain.repository.DuplicateRepository;
import com.fileguard.app.integrity.FileIntegrityRepository;
import com.fileguard.app.integrity.FileIntegrityRepositoryImpl;
import com.fileguard.app.monitoring.FileChangeRepository;
import com.fileguard.app.monitoring.FileChangeRepositoryImpl;
import com.fileguard.app.repositories.DuplicateRepositoryImpl;
import com.fileguard.app.repositories.FavoriteRepositoryImpl;
import com.fileguard.app.repositories.RecentFilesRepositoryImpl;
import com.fileguard.app.security.passwordhouse.PasswordRepository;
import com.fileguard.app.security.passwordhouse.PasswordRepositoryImpl;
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
    private PasswordRepository passwordRepository;
    private FavoriteRepositoryImpl favoriteRepository;
    private RecentFilesRepositoryImpl recentFilesRepository;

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

    public synchronized PasswordRepository getPasswordRepository() {
        if (passwordRepository == null) {
            passwordRepository = new PasswordRepositoryImpl(databaseHelper);
        }
        return passwordRepository;
    }

    public synchronized FavoriteRepositoryImpl getFavoriteRepository() {
        if (favoriteRepository == null) {
            favoriteRepository = new FavoriteRepositoryImpl(new FavoriteFilesDao(databaseHelper));
        }
        return favoriteRepository;
    }

    public synchronized RecentFilesRepositoryImpl getRecentFilesRepository() {
        if (recentFilesRepository == null) {
            recentFilesRepository = new RecentFilesRepositoryImpl(new RecentFilesDao(databaseHelper));
        }
        return recentFilesRepository;
    }
}
