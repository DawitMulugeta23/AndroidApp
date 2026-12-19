package com.fileguard.app.viewmodels;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.database.dao.RecentFilesDao;
import com.fileguard.app.models.FileItem;
import com.fileguard.app.repositories.RecentFilesRepositoryImpl;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * ViewModel managing recent operations history, clearing history, and item deletion.
 */
public class RecentFilesViewModel extends AndroidViewModel {

    private final MutableLiveData<List<FileItem>> recentFiles = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<Boolean> isLoading = new MutableLiveData<>(false);

    private final RecentFilesRepositoryImpl repository;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    public RecentFilesViewModel(@NonNull Application application) {
        super(application);
        DatabaseHelper dbHelper = DatabaseHelper.getInstance(application);
        RecentFilesDao dao = new RecentFilesDao(dbHelper);
        this.repository = new RecentFilesRepositoryImpl(dao);
    }

    public LiveData<List<FileItem>> getRecentFiles() {
        return recentFiles;
    }

    public LiveData<Boolean> getIsLoading() {
        return isLoading;
    }

    public void loadRecentFiles() {
        isLoading.setValue(true);
        executor.execute(() -> {
            try {
                List<FileItem> list = repository.getRecentFiles();
                recentFiles.postValue(list);
            } finally {
                isLoading.postValue(false);
            }
        });
    }

    public void recordAccess(FileItem fileItem, String operationType) {
        if (fileItem == null) return;
        executor.execute(() -> {
            repository.recordRecentAccess(fileItem, operationType);
            loadRecentFiles();
        });
    }

    public void clearAllRecents() {
        executor.execute(() -> {
            repository.clearRecents();
            loadRecentFiles();
        });
    }

    public void removeRecentItem(FileItem item) {
        if (item == null || item.getUri() == null) return;
        executor.execute(() -> {
            repository.removeRecent(item.getUri().toString());
            loadRecentFiles();
        });
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        executor.shutdown();
    }
}
