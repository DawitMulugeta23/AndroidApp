package com.fileguard.app.integrity;

import com.fileguard.app.models.IntegrityStatus;

/**
 * Domain model representing a verification execution check record for a file baseline.
 */
public class FileIntegrityCheck {

    private final long id;
    private final long baselineId;
    private final String fileReference;
    private final String observedSha256;
    private final long observedFileSize;
    private final IntegrityStatus verificationStatus;
    private final long verificationDurationMs;
    private final String errorMessage;
    private final long checkedAt;

    public FileIntegrityCheck(long id, long baselineId, String fileReference, String observedSha256,
                              long observedFileSize, IntegrityStatus verificationStatus,
                              long verificationDurationMs, String errorMessage, long checkedAt) {
        this.id = id;
        this.baselineId = baselineId;
        this.fileReference = fileReference != null ? fileReference : "";
        this.observedSha256 = observedSha256 != null ? observedSha256.toLowerCase() : "";
        this.observedFileSize = observedFileSize;
        this.verificationStatus = verificationStatus != null ? verificationStatus : IntegrityStatus.ERROR;
        this.verificationDurationMs = verificationDurationMs;
        this.errorMessage = errorMessage != null ? errorMessage : "";
        this.checkedAt = checkedAt;
    }

    public long getId() {
        return id;
    }

    public long getBaselineId() {
        return baselineId;
    }

    public String getFileReference() {
        return fileReference;
    }

    public String getObservedSha256() {
        return observedSha256;
    }

    public long getObservedFileSize() {
        return observedFileSize;
    }

    public IntegrityStatus getVerificationStatus() {
        return verificationStatus;
    }

    public long getVerificationDurationMs() {
        return verificationDurationMs;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public long getCheckedAt() {
        return checkedAt;
    }
}
