package com.fileguard.app.models;

import android.net.Uri;

/**
 * Detailed metadata model for file inspection.
 */
public class FileMetadata {

    private final String fileName;
    private final String extension;
    private final String mimeType;
    private final Uri uri;
    private final String formattedLocation;
    private final long sizeBytes;
    private final String formattedSize;
    private final long lastModifiedTimestamp;
    private final String formattedLastModified;
    private final boolean canRead;
    private final boolean canWrite;
    private final int imageWidth;
    private final int imageHeight;
    private final String providerName;

    public FileMetadata(String fileName, String extension, String mimeType, Uri uri, String formattedLocation,
                        long sizeBytes, String formattedSize, long lastModifiedTimestamp, String formattedLastModified,
                        boolean canRead, boolean canWrite, int imageWidth, int imageHeight, String providerName) {
        this.fileName = fileName;
        this.extension = extension;
        this.mimeType = mimeType;
        this.uri = uri;
        this.formattedLocation = formattedLocation;
        this.sizeBytes = sizeBytes;
        this.formattedSize = formattedSize;
        this.lastModifiedTimestamp = lastModifiedTimestamp;
        this.formattedLastModified = formattedLastModified;
        this.canRead = canRead;
        this.canWrite = canWrite;
        this.imageWidth = imageWidth;
        this.imageHeight = imageHeight;
        this.providerName = providerName;
    }

    public String getFileName() {
        return fileName;
    }

    public String getExtension() {
        return extension;
    }

    public String getMimeType() {
        return mimeType;
    }

    public Uri getUri() {
        return uri;
    }

    public String getFormattedLocation() {
        return formattedLocation;
    }

    public long getSizeBytes() {
        return sizeBytes;
    }

    public String getFormattedSize() {
        return formattedSize;
    }

    public long getLastModifiedTimestamp() {
        return lastModifiedTimestamp;
    }

    public String getFormattedLastModified() {
        return formattedLastModified;
    }

    public boolean isCanRead() {
        return canRead;
    }

    public boolean isCanWrite() {
        return canWrite;
    }

    public int getImageWidth() {
        return imageWidth;
    }

    public int getImageHeight() {
        return imageHeight;
    }

    public String getProviderName() {
        return providerName;
    }
}
