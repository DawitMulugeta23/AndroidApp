package com.fileguard.app.integrity;

/**
 * Domain model representing a trusted SHA-256 integrity baseline for a file.
 */
public class FileIntegrityBaseline {

    private final long id;
    private final String fileReference;
    private final String volumeId;
    private final String logicalIdentifier;
    private final String expectedSha256;
    private final long expectedFileSize;
    private final long baselineCreatedAt;
    private final long baselineUpdatedAt;
    private final String baselineSource;
    private final boolean isActive;
    private final long createdAt;
    private final long updatedAt;

    public FileIntegrityBaseline(long id, String fileReference, String volumeId, String logicalIdentifier,
                                String expectedSha256, long expectedFileSize, long baselineCreatedAt,
                                long baselineUpdatedAt, String baselineSource, boolean isActive,
                                long createdAt, long updatedAt) {
        this.id = id;
        this.fileReference = fileReference != null ? fileReference : "";
        this.volumeId = volumeId != null ? volumeId : "Primary";
        this.logicalIdentifier = logicalIdentifier != null ? logicalIdentifier : "";
        this.expectedSha256 = expectedSha256 != null ? expectedSha256.toLowerCase() : "";
        this.expectedFileSize = expectedFileSize;
        this.baselineCreatedAt = baselineCreatedAt;
        this.baselineUpdatedAt = baselineUpdatedAt;
        this.baselineSource = baselineSource != null ? baselineSource : "Manual";
        this.isActive = isActive;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public long getId() {
        return id;
    }

    public String getFileReference() {
        return fileReference;
    }

    public String getVolumeId() {
        return volumeId;
    }

    public String getLogicalIdentifier() {
        return logicalIdentifier;
    }

    public String getExpectedSha256() {
        return expectedSha256;
    }

    public long getExpectedFileSize() {
        return expectedFileSize;
    }

    public long getBaselineCreatedAt() {
        return baselineCreatedAt;
    }

    public long getBaselineUpdatedAt() {
        return baselineUpdatedAt;
    }

    public String getBaselineSource() {
        return baselineSource;
    }

    public boolean isActive() {
        return isActive;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public long getUpdatedAt() {
        return updatedAt;
    }
}
