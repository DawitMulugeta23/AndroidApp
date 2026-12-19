package com.fileguard.app.vault;

/**
 * Domain model representing a user-created virtual folder inside Private Vault.
 */
public class VaultFolder {

    private final long id;
    private final String folderName;
    private final long parentFolderId;
    private final long createdAt;

    public VaultFolder(long id, String folderName, long parentFolderId, long createdAt) {
        this.id = id;
        this.folderName = folderName != null ? folderName.trim() : "Folder";
        this.parentFolderId = parentFolderId;
        this.createdAt = createdAt;
    }

    public long getId() {
        return id;
    }

    public String getFolderName() {
        return folderName;
    }

    public long getParentFolderId() {
        return parentFolderId;
    }

    public long getCreatedAt() {
        return createdAt;
    }
}
