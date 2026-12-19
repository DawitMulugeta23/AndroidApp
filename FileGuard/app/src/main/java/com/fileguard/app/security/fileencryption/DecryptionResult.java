package com.fileguard.app.security.fileencryption;

import android.net.Uri;

/**
 * Encapsulates output statistics and status for a completed file decryption operation.
 */
public class DecryptionResult {

    private final boolean success;
    private final Uri destinationUri;
    private final String originalFilename;
    private final String originalMimeType;
    private final long decryptedSizeBytes;
    private final long durationMillis;
    private final String errorMessage;

    public DecryptionResult(boolean success, Uri destinationUri, String originalFilename,
                            String originalMimeType, long decryptedSizeBytes, long durationMillis, String errorMessage) {
        this.success = success;
        this.destinationUri = destinationUri;
        this.originalFilename = originalFilename != null ? originalFilename : "";
        this.originalMimeType = originalMimeType != null ? originalMimeType : "";
        this.decryptedSizeBytes = decryptedSizeBytes;
        this.durationMillis = durationMillis;
        this.errorMessage = errorMessage != null ? errorMessage : "";
    }

    public boolean isSuccess() {
        return success;
    }

    public Uri getDestinationUri() {
        return destinationUri;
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
