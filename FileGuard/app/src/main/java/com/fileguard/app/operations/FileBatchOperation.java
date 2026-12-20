package com.fileguard.app.operations;

import android.net.Uri;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Domain model representing a multi-file batch operation record in the centralized operation queue.
 */
public class FileBatchOperation {

    private final String operationId;
    private final String operationType; // "COPY", "MOVE", "DELETE", "RENAME", "ORGANIZE", "RESTORE"
    private final List<Uri> sourceUris;
    private final Uri destFolderUri;
    private String status; // "QUEUED", "IN_PROGRESS", "PAUSED", "COMPLETED", "FAILED", "CANCELLED"
    private int processedCount;
    private int progressPercent;
    private final List<String> errorList;
    private final long createdAt;
    private long updatedAt;

    public FileBatchOperation(String operationType, List<Uri> sourceUris, Uri destFolderUri) {
        this.operationId = UUID.randomUUID().toString();
        this.operationType = operationType != null ? operationType : "OPERATION";
        this.sourceUris = sourceUris != null ? new ArrayList<>(sourceUris) : new ArrayList<>();
        this.destFolderUri = destFolderUri;
        this.status = "QUEUED";
        this.processedCount = 0;
        this.progressPercent = 0;
        this.errorList = new ArrayList<>();
        long now = System.currentTimeMillis();
        this.createdAt = now;
        this.updatedAt = now;
    }

    public String getOperationId() {
        return operationId;
    }

    public String getOperationType() {
        return operationType;
    }

    public List<Uri> getSourceUris() {
        return sourceUris;
    }

    public Uri getDestFolderUri() {
        return destFolderUri;
    }

    public synchronized String getStatus() {
        return status;
    }

    public synchronized void setStatus(String status) {
        this.status = status;
        this.updatedAt = System.currentTimeMillis();
    }

    public int getTotalCount() {
        return sourceUris.size();
    }

    public synchronized int getProcessedCount() {
        return processedCount;
    }

    public synchronized void setProcessedCount(int count) {
        this.processedCount = count;
        int total = getTotalCount();
        this.progressPercent = total > 0 ? (int) ((count * 100.0) / total) : 0;
        this.updatedAt = System.currentTimeMillis();
    }

    public synchronized int getProgressPercent() {
        return progressPercent;
    }

    public synchronized List<String> getErrorList() {
        return new ArrayList<>(errorList);
    }

    public synchronized void addError(String error) {
        if (error != null) errorList.add(error);
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public synchronized long getUpdatedAt() {
        return updatedAt;
    }
}
