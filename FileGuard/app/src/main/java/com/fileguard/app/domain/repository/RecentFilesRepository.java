package com.fileguard.app.domain.repository;

import com.fileguard.app.models.FileItem;
import java.util.List;

/**
 * Domain interface for tracking user-initiated recent file operations.
 */
public interface RecentFilesRepository {
    List<FileItem> getRecentFiles();
    void recordRecentAccess(FileItem fileItem, String operationType);
    void clearRecents();
    void removeRecent(String uri);
}
