package com.fileguard.app.domain.repository;

import com.fileguard.app.models.FileItem;
import java.util.List;

/**
 * Domain interface for accessing and logging file operations.
 */
public interface FileRepository {
    List<FileItem> getScannedFiles();
    void logOperation(String operationType, String sourceUri, String destinationUri, boolean success);
}
