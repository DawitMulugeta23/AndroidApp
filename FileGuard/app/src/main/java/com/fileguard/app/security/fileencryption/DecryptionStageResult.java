package com.fileguard.app.security.fileencryption;

import java.io.File;

/**
 * Result of Stage 1 decryption authentication. Holds the verified plaintext in
 * a private temporary staging file until the user confirms a destination folder.
 */
public class DecryptionStageResult {

    private final boolean success;
    private final boolean cancelled;
    private final File stagedFile;
    private final String sourceName;
    private final long sourceSizeBytes;
    private final String originalFilename;
    private final String originalMimeType;
    private final long decryptedSizeBytes;
    private final long durationMillis;
    private final String errorMessage;

    public DecryptionStageResult(boolean success, boolean cancelled, File stagedFile,
                                 String sourceName, long sourceSizeBytes,
                                 String originalFilename, String originalMimeType,
                                 long decryptedSizeBytes, long durationMillis, String errorMessage) {
        this.success = success;
        this.cancelled = cancelled;
        this.stagedFile = stagedFile;
        this.sourceName = sourceName != null ? sourceName : "";
        this.sourceSizeBytes = Math.max(0L, sourceSizeBytes);
        this.originalFilename = originalFilename != null ? originalFilename : "";
        this.originalMimeType = originalMimeType != null ? originalMimeType : "application/octet-stream";
        this.decryptedSizeBytes = Math.max(0L, decryptedSizeBytes);
        this.durationMillis = durationMillis;
        this.errorMessage = errorMessage != null ? errorMessage : "";
    }

    public boolean isSuccess() {
        return success;
    }

    public boolean isCancelled() {
        return cancelled;
    }

    public File getStagedFile() {
        return stagedFile;
    }

    public String getSourceName() {
        return sourceName;
    }

    public long getSourceSizeBytes() {
        return sourceSizeBytes;
    }

    public String getOriginalFilename() {
        return originalFilename;
    }

    public String getOriginalMimeType() {
        return originalMimeType;
    }

    public long getDecryptedSizeBytes() {
        return decryptedSizeBytes;
    }

    public long getDurationMillis() {
        return durationMillis;
    }

    public String getErrorMessage() {
        return errorMessage;
    }
}
