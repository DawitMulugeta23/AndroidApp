package com.fileguard.app.vault;

import com.fileguard.app.storage.StorageStatsHelper;

/**
 * Domain model representing a protected, encrypted file stored in Private Vault.
 */
public class VaultFile {

    private final long id;
    private final String originalDisplayName;
    private final String encryptedStorageIdentifier;
    private final String mimeType;
    private final long originalSizeBytes;
    private final long encryptedSizeBytes;
    private final byte[] encryptionNonce;
    private final int encryptionVersion;
    private final String categoryId;
    private final long vaultFolderId;
    private final long importedAt;
    private final long modifiedAt;

    public VaultFile(long id, String originalDisplayName, String encryptedStorageIdentifier,
                     String mimeType, long originalSizeBytes, long encryptedSizeBytes,
                     byte[] encryptionNonce, int encryptionVersion, String categoryId,
                     long vaultFolderId, long importedAt, long modifiedAt) {
        this.id = id;
        this.originalDisplayName = originalDisplayName != null ? originalDisplayName : "Unknown";
        this.encryptedStorageIdentifier = encryptedStorageIdentifier != null ? encryptedStorageIdentifier : "";
        this.mimeType = mimeType != null ? mimeType : "application/octet-stream";
        this.originalSizeBytes = originalSizeBytes;
        this.encryptedSizeBytes = encryptedSizeBytes;
        this.encryptionNonce = encryptionNonce;
        this.encryptionVersion = encryptionVersion;
        this.categoryId = categoryId != null ? categoryId : "General";
        this.vaultFolderId = vaultFolderId;
        this.importedAt = importedAt;
        this.modifiedAt = modifiedAt;
    }

    public long getId() {
        return id;
    }

    public String getOriginalDisplayName() {
        return originalDisplayName;
    }

    public String getEncryptedStorageIdentifier() {
        return encryptedStorageIdentifier;
    }

    public String getMimeType() {
        return mimeType;
    }

    public long getOriginalSizeBytes() {
        return originalSizeBytes;
    }

    public String getFormattedSize() {
        return StorageStatsHelper.formatBytes(originalSizeBytes);
    }

    public long getEncryptedSizeBytes() {
        return encryptedSizeBytes;
    }

    public byte[] getEncryptionNonce() {
        return encryptionNonce;
    }

    public int getEncryptionVersion() {
        return encryptionVersion;
    }

    public String getCategoryId() {
        return categoryId;
    }

    public long getVaultFolderId() {
        return vaultFolderId;
    }

    public long getImportedAt() {
        return importedAt;
    }

    public long getModifiedAt() {
        return modifiedAt;
    }

    public String getExtension() {
        if (originalDisplayName == null) return "";
        int dotIndex = originalDisplayName.lastIndexOf('.');
        if (dotIndex > 0 && dotIndex < originalDisplayName.length() - 1) {
            return originalDisplayName.substring(dotIndex + 1);
        }
        return "";
    }
}
