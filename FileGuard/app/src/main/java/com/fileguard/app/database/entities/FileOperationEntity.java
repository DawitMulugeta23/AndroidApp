package com.fileguard.app.database.entities;

/**
 * SQLite Entity mapping for file_operation_history table.
 */
public class FileOperationEntity {

    private final long id;
    private final String operationType;
    private final String sourceUri;
    private final String destinationUri;
    private final long timestamp;
    private final boolean success;

    public FileOperationEntity(long id, String operationType, String sourceUri, String destinationUri, long timestamp, boolean success) {
        this.id = id;
        this.operationType = operationType;
        this.sourceUri = sourceUri;
        this.destinationUri = destinationUri;
        this.timestamp = timestamp;
        this.success = success;
    }

    public long getId() {
        return id;
    }

    public String getOperationType() {
        return operationType;
    }

    public String getSourceUri() {
        return sourceUri;
    }

    public String getDestinationUri() {
        return destinationUri;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public boolean isSuccess() {
        return success;
    }
}
