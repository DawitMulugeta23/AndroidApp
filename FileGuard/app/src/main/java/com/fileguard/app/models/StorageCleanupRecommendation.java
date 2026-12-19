package com.fileguard.app.models;

import com.fileguard.app.storage.StorageStatsHelper;

/**
 * Value object representing an evidence-based storage cleanup recommendation.
 */
public class StorageCleanupRecommendation {

    private final String type;
    private final String title;
    private final String description;
    private final int affectedFileCount;
    private final long estimatedReclaimableBytes;

    public StorageCleanupRecommendation(String type, String title, String description,
                                        int affectedFileCount, long estimatedReclaimableBytes) {
        this.type = type != null ? type : "RECOMMENDATION";
        this.title = title != null ? title : "";
        this.description = description != null ? description : "";
        this.affectedFileCount = affectedFileCount;
        this.estimatedReclaimableBytes = estimatedReclaimableBytes;
    }

    public String getType() {
        return type;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public int getAffectedFileCount() {
        return affectedFileCount;
    }

    public long getEstimatedReclaimableBytes() {
        return estimatedReclaimableBytes;
    }

    public String getFormattedReclaimableBytes() {
        return StorageStatsHelper.formatBytes(estimatedReclaimableBytes);
    }
}
