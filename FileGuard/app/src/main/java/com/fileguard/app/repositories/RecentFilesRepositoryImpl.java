package com.fileguard.app.repositories;

import android.net.Uri;

import com.fileguard.app.database.dao.RecentFilesDao;
import com.fileguard.app.database.entities.RecentFileEntity;
import com.fileguard.app.domain.repository.RecentFilesRepository;
import com.fileguard.app.models.FileItem;

import java.util.ArrayList;
import java.util.List;

/**
 * Data layer repository connecting RecentFilesDao with RecentFilesRepository domain interface.
 */
public class RecentFilesRepositoryImpl implements RecentFilesRepository {

    private final RecentFilesDao dao;

    public RecentFilesRepositoryImpl(RecentFilesDao dao) {
        this.dao = dao;
    }

    @Override
    public List<FileItem> getRecentFiles() {
        List<RecentFileEntity> entities = dao.getAll();
        List<FileItem> items = new ArrayList<>();
        for (RecentFileEntity entity : entities) {
            items.add(new FileItem(
                    String.valueOf(entity.getId()),
                    entity.getDisplayName(),
                    Uri.parse(entity.getDocumentUri()),
                    entity.getDocumentUri(),
                    entity.getFileSize(),
                    entity.getMimeType(),
                    entity.getAccessedAt(),
                    false
            ));
        }
        return items;
    }

    @Override
    public void recordRecentAccess(FileItem fileItem, String operationType) {
        if (fileItem == null || fileItem.getUri() == null) return;
        RecentFileEntity entity = new RecentFileEntity(
                0,
                fileItem.getUri().toString(),
                fileItem.getName(),
                fileItem.getMimeType(),
                fileItem.getSize(),
                System.currentTimeMillis(),
                operationType != null ? operationType : "OPEN"
        );
        dao.insert(entity);
    }

    @Override
    public void clearRecents() {
        dao.clearAllRecents();
    }

    @Override
    public void removeRecent(String uri) {
        dao.deleteByUri(uri);
    }
}
