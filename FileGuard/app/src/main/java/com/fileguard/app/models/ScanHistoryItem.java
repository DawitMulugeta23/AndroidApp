package com.fileguard.app.models;

/**
 * Model representing a past duplicate scan execution history log entry.
 */
public class ScanHistoryItem {

    private final long id;
    private final long scanStartedAt;
    private final long scanCompletedAt;
    private final String scanStatus;
    private final int filesExamined;
    private final int exactGroupsFound;
    private final int similarGroupsFound;
    private final long reclaimableBytes;

    public ScanHistoryItem(long id, long scanStartedAt, long scanCompletedAt, String scanStatus,
                           int filesExamined, int exactGroupsFound, int similarGroupsFound, long reclaimableBytes) {
        this.id = id;
        this.scanStartedAt = scanStartedAt;
        this.scanCompletedAt = scanCompletedAt;
        this.scanStatus = scanStatus;
        this.filesExamined = filesExamined;
        this.exactGroupsFound = exactGroupsFound;
        this.similarGroupsFound = similarGroupsFound;
        this.reclaimableBytes = reclaimableBytes;
    }

    public long getId() {
        return id;
    }

    public long getScanStartedAt() {
        return scanStartedAt;
    }

    public long getScanCompletedAt() {
        return scanCompletedAt;
    }

    public String getScanStatus() {
        return scanStatus;
    }

    public int getFilesExamined() {
        return filesExamined;
    }

    public int getExactGroupsFound() {
        return exactGroupsFound;
    }

    public int getSimilarGroupsFound() {
        return similarGroupsFound;
    }

    public long getReclaimableBytes() {
        return reclaimableBytes;
    }
}
