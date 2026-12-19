package com.fileguard.app.monitoring;

import com.fileguard.app.models.FileChangeType;

/**
 * Domain model representing a detected filesystem change event.
 */
public class FileChangeEvent {

    private final long id;
    private final String fileReference;
    private final String previousPath;
    private final String currentPath;
    private final FileChangeType eventType;
    private final long previousFileSize;
    private final long currentFileSize;
    private final long previousModifiedAt;
    private final long currentModifiedAt;
    private final String detectionSource;
    private final String processingStatus;
    private final long detectedAt;

    public FileChangeEvent(long id, String fileReference, String previousPath, String currentPath,
                           FileChangeType eventType, long previousFileSize, long currentFileSize,
                           long previousModifiedAt, long currentModifiedAt, String detectionSource,
                           String processingStatus, long detectedAt) {
        this.id = id;
        this.fileReference = fileReference != null ? fileReference : "";
        this.previousPath = previousPath != null ? previousPath : "";
        this.currentPath = currentPath != null ? currentPath : "";
        this.eventType = eventType != null ? eventType : FileChangeType.UNKNOWN_CHANGE;
        this.previousFileSize = previousFileSize;
        this.currentFileSize = currentFileSize;
        this.previousModifiedAt = previousModifiedAt;
        this.currentModifiedAt = currentModifiedAt;
        this.detectionSource = detectionSource != null ? detectionSource : "ContentObserver";
        this.processingStatus = processingStatus != null ? processingStatus : "UNPROCESSED";
        this.detectedAt = detectedAt;
    }

    public long getId() {
        return id;
    }

    public String getFileReference() {
        return fileReference;
    }

    public String getPreviousPath() {
        return previousPath;
    }

    public String getCurrentPath() {
        return currentPath;
    }

    public FileChangeType getEventType() {
        return eventType;
    }

    public long getPreviousFileSize() {
        return previousFileSize;
    }

    public long getCurrentFileSize() {
        return currentFileSize;
    }

    public long getPreviousModifiedAt() {
        return previousModifiedAt;
    }

    public long getCurrentModifiedAt() {
        return currentModifiedAt;
    }

    public String getDetectionSource() {
        return detectionSource;
    }

    public String getProcessingStatus() {
        return processingStatus;
    }

    public long getDetectedAt() {
        return detectedAt;
    }
}
