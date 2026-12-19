package com.fileguard.app.repositories;

import com.fileguard.app.database.dao.FileOperationHistoryDao;
import com.fileguard.app.database.entities.FileOperationEntity;
import com.fileguard.app.domain.repository.FileRepository;
import com.fileguard.app.models.FileItem;

import java.util.ArrayList;
import java.util.List;

/**
 * Data layer implementation connecting DAO file operations to Domain Layer.
 */
public class FileRepositoryImpl implements FileRepository {

    private final FileOperationHistoryDao operationHistoryDao;

    public FileRepositoryImpl(FileOperationHistoryDao operationHistoryDao) {
        this.operationHistoryDao = operationHistoryDao;
    }

    @Override
    public List<FileItem> getScannedFiles() {
        // Foundational implementation return list
        return new ArrayList<>();
    }

    @Override
    public void logOperation(String operationType, String sourceUri, String destinationUri, boolean success) {
        FileOperationEntity entity = new FileOperationEntity(
                0,
                operationType,
                sourceUri,
                destinationUri,
                System.currentTimeMillis(),
                success
        );
        operationHistoryDao.insert(entity);
    }
}
