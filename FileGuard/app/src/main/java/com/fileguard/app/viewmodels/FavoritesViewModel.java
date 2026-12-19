package com.fileguard.app.viewmodels;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.database.dao.FavoriteFilesDao;
import com.fileguard.app.models.FileItem;
import com.fileguard.app.repositories.FavoriteRepositoryImpl;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * ViewModel managing persistent favorites state, item removal, and search filtering.
 */
public class FavoritesViewModel extends AndroidViewModel {

    private final MutableLiveData<List<FileItem>> favorites = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<Boolean> isLoading = new MutableLiveData<>(false);

    private final FavoriteRepositoryImpl repository;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    public FavoritesViewModel(@NonNull Application application) {
        super(application);
        DatabaseHelper dbHelper = DatabaseHelper.getInstance(application);
        FavoriteFilesDao dao = new FavoriteFilesDao(dbHelper);
        this.repository = new FavoriteRepositoryImpl(dao);
    }

    public LiveData<List<FileItem>> getFavorites() {
        return favorites;
    }

    public LiveData<Boolean> getIsLoading() {
        return isLoading;
    }

    public void loadFavorites() {
        isLoading.setValue(true);
        executor.execute(() -> {
            try {
                List<FileItem> list = repository.getFavorites();
                favorites.postValue(list);
            } finally {
                isLoading.postValue(false);
            }
        });
    }

    public void removeFavorite(FileItem item) {
        if (item == null || item.getUri() == null) return;
        executor.execute(() -> {
            repository.removeFavorite(item.getUri().toString());
            loadFavorites();
        });
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        executor.shutdown();
    }
}
