package com.fileguard.app.security.fileencryption;

import java.util.List;

/**
 * Domain repository interface managing SQLite storage for file encryption history logs and tracked encrypted files.
 */
public interface FileEncryptionRepository {
    void logOperation(String sourceName, String destName, String operationType, long fileSizeBytes,
                      String algorithm, int version, String status, long startedAt, long completedAt, String errorCode);

    default void logOperation(String sourceName, String destName, String operationType, long fileSizeBytes,
                              String algorithm, int version, String status, long startedAt, long completedAt,
                              String errorCode, String destinationUri) {
        logOperation(sourceName, destName, operationType, fileSizeBytes, algorithm, version, status, startedAt, completedAt, errorCode);
    }

    List<FileEncryptionHistoryItem> getHistory();
    int getEncryptedFilesCount();
}
