package com.fileguard.app.security.fileencryption;

/**
 * Domain model representing a recorded file encryption/decryption operation log entry.
 */
public class FileEncryptionHistoryItem {

    private final long id;
    private final String sourceDisplayName;
    private final String destinationDisplayName;
    private final String operationType; // "ENCRYPT" or "DECRYPT"
    private final long fileSizeBytes;
    private final String encryptionAlgorithm;
    private final int formatVersion;
    private final String operationStatus; // "SUCCESS", "FAILED", "CANCELLED"
    private final long startedAt;
    private final long completedAt;
    private final String errorCode;
    private final String destinationUri;

    public FileEncryptionHistoryItem(long id, String sourceDisplayName, String destinationDisplayName,
                                      String operationType, long fileSizeBytes, String encryptionAlgorithm,
                                      int formatVersion, String operationStatus, long startedAt,
                                      long completedAt, String errorCode) {
        this(id, sourceDisplayName, destinationDisplayName, operationType, fileSizeBytes,
                encryptionAlgorithm, formatVersion, operationStatus, startedAt, completedAt, errorCode, "");
    }

    public FileEncryptionHistoryItem(long id, String sourceDisplayName, String destinationDisplayName,
                                      String operationType, long fileSizeBytes, String encryptionAlgorithm,
                                      int formatVersion, String operationStatus, long startedAt,
                                      long completedAt, String errorCode, String destinationUri) {
        this.id = id;
        this.sourceDisplayName = sourceDisplayName;
        this.destinationDisplayName = destinationDisplayName;
        this.operationType = operationType;
        this.fileSizeBytes = fileSizeBytes;
        this.encryptionAlgorithm = encryptionAlgorithm;
        this.formatVersion = formatVersion;
        this.operationStatus = operationStatus;
        this.startedAt = startedAt;
        this.completedAt = completedAt;
        this.errorCode = errorCode != null ? errorCode : "";
        this.destinationUri = destinationUri != null ? destinationUri : "";
    }

    public long getId() {
        return id;
    }

    public String getSourceDisplayName() {
        return sourceDisplayName;
    }

    public String getDestinationDisplayName() {
        return destinationDisplayName;
    }

    public String getOperationType() {
        return operationType;
    }

    public long getFileSizeBytes() {
        return fileSizeBytes;
    }

    public String getEncryptionAlgorithm() {
        return encryptionAlgorithm;
    }

    public int getFormatVersion() {
        return formatVersion;
    }

    public String getOperationStatus() {
        return operationStatus;
    }

    public long getStartedAt() {
        return startedAt;
    }

    public long getCompletedAt() {
        return completedAt;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getDestinationUri() {
        return destinationUri;
    }

    public String getEffectiveDisplayName() {
        if (destinationDisplayName != null && !destinationDisplayName.trim().isEmpty()) {
            return destinationDisplayName.trim();
        }
        return sourceDisplayName != null && !sourceDisplayName.trim().isEmpty()
                ? sourceDisplayName.trim()
                : "File";
    }
}
