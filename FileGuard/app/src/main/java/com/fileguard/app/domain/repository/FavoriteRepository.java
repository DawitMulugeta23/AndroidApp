package com.fileguard.app.domain.repository;

import com.fileguard.app.models.FileItem;
import java.util.List;

/**
 * Domain interface for persistent favorites management.
 */
public interface FavoriteRepository {
    List<FileItem> getFavorites();
    boolean isFavorite(String uri);
    void addFavorite(FileItem fileItem);
    void removeFavorite(String uri);
}
