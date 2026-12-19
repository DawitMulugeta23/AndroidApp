package com.fileguard.app.domain.repository;

import com.fileguard.app.models.DuplicateGroup;
import com.fileguard.app.models.ScanHistoryItem;

import java.util.List;

/**
 * Domain interface for Duplicate and Similarity data storage.
 */
public interface DuplicateRepository {
    void saveScanResults(List<DuplicateGroup> exactGroups, List<DuplicateGroup> similarGroups, int totalFilesExamined);
    List<DuplicateGroup> getGroupsByType(String groupType);
    List<ScanHistoryItem> getScanHistory();
    void clearAllGroups();
    void deleteFileRecord(String documentUri);
    String getCachedHash(String documentUri, long fileSize, long lastModified);
    void cacheFileHash(String documentUri, String fileName, String mimeType, String extension, long fileSize, String sha256Hash, long lastModified);
}
