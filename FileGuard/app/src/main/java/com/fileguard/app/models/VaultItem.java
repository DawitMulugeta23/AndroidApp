package com.fileguard.app.models;

import android.net.Uri;

/**
 * Domain model representing an encrypted file item stored in the secure vault.
 */
public class VaultItem {

    private final long id;
    private final String originalName;
    private final Uri encryptedUri;
    private final String mimeType;
    private final long fileSize;
    private final long createdAt;

    public VaultItem(long id, String originalName, Uri encryptedUri, String mimeType, long fileSize, long createdAt) {
        this.id = id;
        this.originalName = originalName;
        this.encryptedUri = encryptedUri;
        this.mimeType = mimeType;
        this.fileSize = fileSize;
        this.createdAt = createdAt;
    }

    public long getId() {
        return id;
    }

    public String getOriginalName() {
        return originalName;
    }

    public Uri getEncryptedUri() {
        return encryptedUri;
    }

    public String getMimeType() {
        return mimeType;
    }

    public long getFileSize() {
        return fileSize;
    }

    public long getCreatedAt() {
        return createdAt;
    }
}
