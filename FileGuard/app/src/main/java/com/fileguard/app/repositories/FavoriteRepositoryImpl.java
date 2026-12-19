package com.fileguard.app.repositories;

import android.net.Uri;

import com.fileguard.app.database.dao.FavoriteFilesDao;
import com.fileguard.app.database.entities.FavoriteFileEntity;
import com.fileguard.app.domain.repository.FavoriteRepository;
import com.fileguard.app.models.FileItem;

import java.util.ArrayList;
import java.util.List;

/**
 * Data layer repository connecting FavoriteFilesDao with FavoriteRepository domain interface.
 */
public class FavoriteRepositoryImpl implements FavoriteRepository {

    private final FavoriteFilesDao dao;

    public FavoriteRepositoryImpl(FavoriteFilesDao dao) {
        this.dao = dao;
    }

    @Override
    public List<FileItem> getFavorites() {
        List<FavoriteFileEntity> entities = dao.getAll();
        List<FileItem> items = new ArrayList<>();
        for (FavoriteFileEntity entity : entities) {
            items.add(new FileItem(
                    String.valueOf(entity.getId()),
                    entity.getFileName(),
                    Uri.parse(entity.getContentUri()),
                    entity.getContentUri(),
                    entity.getFileSize(),
                    entity.getMimeType(),
                    entity.getAddedAt(),
                    false
            ));
        }
        return items;
    }

    @Override
    public boolean isFavorite(String uri) {
        return dao.isFavorite(uri);
    }

    @Override
    public void addFavorite(FileItem fileItem) {
        if (fileItem == null || fileItem.getUri() == null) return;
        FavoriteFileEntity entity = new FavoriteFileEntity(
                0,
                fileItem.getUri().toString(),
                fileItem.getName(),
                fileItem.getMimeType(),
                fileItem.getSize(),
                System.currentTimeMillis()
        );
        dao.insert(entity);
    }

    @Override
    public void removeFavorite(String uri) {
        dao.removeFavoriteByUri(uri);
    }
}
