package com.fileguard.app.security.fileencryption;

import android.net.Uri;

/**
 * Encapsulates output statistics and status for a completed file encryption operation.
 */
public class EncryptionResult {

    private final boolean success;
    private final Uri destinationUri;
    private final String destinationName;
    private final long encryptedSizeBytes;
    private final long durationMillis;
    private final String errorMessage;

    public EncryptionResult(boolean success, Uri destinationUri, String destinationName,
                            long encryptedSizeBytes, long durationMillis, String errorMessage) {
        this.success = success;
        this.destinationUri = destinationUri;
        this.destinationName = destinationName != null ? destinationName : "";
        this.encryptedSizeBytes = encryptedSizeBytes;
        this.durationMillis = durationMillis;
        this.errorMessage = errorMessage != null ? errorMessage : "";
    }

    public boolean isSuccess() {
        return success;
    }

    public Uri getDestinationUri() {
        return destinationUri;
    }

    public String getDestinationName() {
        return destinationName;
    }

    public long getEncryptedSizeBytes() {
        return encryptedSizeBytes;
    }

    public long getDurationMillis() {
        return durationMillis;
    }

    public String getErrorMessage() {
        return errorMessage;
    }
}
