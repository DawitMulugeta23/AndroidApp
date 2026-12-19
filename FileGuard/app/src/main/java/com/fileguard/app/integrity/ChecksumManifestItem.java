package com.fileguard.app.integrity;

import com.fileguard.app.models.IntegrityStatus;

/**
 * Domain model representing an individual file record inside a Checksum Manifest.
 */
public class ChecksumManifestItem {

    private final long id;
    private final long manifestId;
    private final String relativePath;
    private final String expectedSha256;
    private final long expectedFileSize;
    private String mappedFileReference;
    private IntegrityStatus verificationStatus;
    private long lastVerifiedAt;

    public ChecksumManifestItem(long id, long manifestId, String relativePath, String expectedSha256,
                                long expectedFileSize, String mappedFileReference,
                                IntegrityStatus verificationStatus, long lastVerifiedAt) {
        this.id = id;
        this.manifestId = manifestId;
        this.relativePath = relativePath != null ? relativePath : "";
        this.expectedSha256 = expectedSha256 != null ? expectedSha256.toLowerCase() : "";
        this.expectedFileSize = expectedFileSize;
        this.mappedFileReference = mappedFileReference != null ? mappedFileReference : "";
        this.verificationStatus = verificationStatus != null ? verificationStatus : IntegrityStatus.PENDING;
        this.lastVerifiedAt = lastVerifiedAt;
    }

    public long getId() {
        return id;
    }

    public long getManifestId() {
        return manifestId;
    }

    public String getRelativePath() {
        return relativePath;
    }

    public String getExpectedSha256() {
        return expectedSha256;
    }

    public long getExpectedFileSize() {
        return expectedFileSize;
    }

    public String getMappedFileReference() {
        return mappedFileReference;
    }

    public void setMappedFileReference(String mappedFileReference) {
        this.mappedFileReference = mappedFileReference != null ? mappedFileReference : "";
    }

    public IntegrityStatus getVerificationStatus() {
        return verificationStatus;
    }

    public void setVerificationStatus(IntegrityStatus verificationStatus) {
        this.verificationStatus = verificationStatus != null ? verificationStatus : IntegrityStatus.PENDING;
    }

    public long getLastVerifiedAt() {
        return lastVerifiedAt;
    }

    public void setLastVerifiedAt(long lastVerifiedAt) {
        this.lastVerifiedAt = lastVerifiedAt;
    }
}
