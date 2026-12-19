package com.fileguard.app.vault;

import java.util.List;

/**
 * Domain repository interface for Private Vault SQLite data operations.
 */
public interface PrivateVaultRepository {
    long insertFile(VaultFile file);
    boolean updateFile(VaultFile file);
    boolean deleteFile(long fileId);
    VaultFile getFileById(long fileId);
    List<VaultFile> getFilesByFolder(long folderId);
    List<VaultFile> getAllFiles();
    long getTotalEncryptedBytes();
    int getTotalFilesCount();

    long createFolder(String name, long parentFolderId);
    List<VaultFolder> getFoldersByParent(long parentFolderId);
    boolean deleteFolder(long folderId);
    void logOperation(String operationType, long fileId, String status);
}
