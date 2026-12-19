package com.fileguard.app.sharing;

/**
 * Domain model representing a recorded file share operation log entry.
 */
public class FileShareRecord {

    private final long id;
    private final String fileReference;
    private final String sharedFileReference;
    private final String sharingMode;
    private final String mimeType;
    private final boolean encryptionEnabled;
    private final String operationStatus;
    private final long createdAt;
    private final long expiresAt;

    public FileShareRecord(long id, String fileReference, String sharedFileReference,
                           String sharingMode, String mimeType, boolean encryptionEnabled,
                           String operationStatus, long createdAt, long expiresAt) {
        this.id = id;
        this.fileReference = fileReference != null ? fileReference : "";
        this.sharedFileReference = sharedFileReference != null ? sharedFileReference : "";
        this.sharingMode = sharingMode != null ? sharingMode : "STANDARD";
        this.mimeType = mimeType != null ? mimeType : "application/octet-stream";
        this.encryptionEnabled = encryptionEnabled;
        this.operationStatus = operationStatus != null ? operationStatus : "SHARED";
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
    }

    public long getId() {
        return id;
    }

    public String getFileReference() {
        return fileReference;
    }

    public String getSharedFileReference() {
        return sharedFileReference;
    }

    public String getSharingMode() {
        return sharingMode;
    }

    public String getMimeType() {
        return mimeType;
    }

    public boolean isEncryptionEnabled() {
        return encryptionEnabled;
    }

    public String getOperationStatus() {
        return operationStatus;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public long getExpiresAt() {
        return expiresAt;
    }
}
