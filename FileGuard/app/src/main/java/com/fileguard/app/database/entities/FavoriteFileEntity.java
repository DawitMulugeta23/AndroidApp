package com.fileguard.app.database.entities;

/**
 * SQLite Entity mapping for favorite_files table.
 */
public class FavoriteFileEntity {

    private final long id;
    private final String contentUri;
    private final String fileName;
    private final String mimeType;
    private final long fileSize;
    private final long addedAt;

    public FavoriteFileEntity(long id, String contentUri, String fileName, String mimeType, long fileSize, long addedAt) {
        this.id = id;
        this.contentUri = contentUri;
        this.fileName = fileName;
        this.mimeType = mimeType;
        this.fileSize = fileSize;
        this.addedAt = addedAt;
    }

    public long getId() {
        return id;
    }

    public String getContentUri() {
        return contentUri;
    }

    public String getFileName() {
        return fileName;
    }

    public String getMimeType() {
        return mimeType;
    }

    public long getFileSize() {
        return fileSize;
    }

    public long getAddedAt() {
        return addedAt;
    }
}
