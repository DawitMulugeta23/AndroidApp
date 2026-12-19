package com.fileguard.app.database.entities;

/**
 * SQLite Entity mapping for recent_files table.
 */
public class RecentFileEntity {

    private final long id;
    private final String documentUri;
    private final String displayName;
    private final String mimeType;
    private final long fileSize;
    private final long accessedAt;
    private final String operationType;

    public RecentFileEntity(long id, String documentUri, String displayName, String mimeType, long fileSize, long accessedAt, String operationType) {
        this.id = id;
        this.documentUri = documentUri;
        this.displayName = displayName;
        this.mimeType = mimeType;
        this.fileSize = fileSize;
        this.accessedAt = accessedAt;
        this.operationType = operationType;
    }

    public long getId() {
        return id;
    }

    public String getDocumentUri() {
        return documentUri;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getMimeType() {
        return mimeType;
    }

    public long getFileSize() {
        return fileSize;
    }

    public long getAccessedAt() {
        return accessedAt;
    }

    public String getOperationType() {
        return operationType;
    }
}
