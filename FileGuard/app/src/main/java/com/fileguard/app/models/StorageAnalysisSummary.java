package com.fileguard.app.models;

import com.fileguard.app.storage.StorageStatsHelper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Encapsulates complete Advanced Storage Analyzer summary data including
 * StatFs physical volume capacity, system RAM Info, category bytes breakdown,
 * large files, duplicate storage estimates, and cleanup recommendations.
 */
public class StorageAnalysisSummary {

    private final StorageStatsHelper.StorageInfo storageInfo;
    private final DeviceRamInfo ramInfo;
    private final int totalIndexedFiles;
    private final long totalIndexedBytes;
    private final Map<String, Long> categoryBytesMap;
    private final List<FileItem> largeFiles;
    private final long reclaimableDuplicatesBytes;
    private final int exactDuplicatesCount;
    private final String storageHealthStatus; // "NORMAL", "WARNING", "LOW", "CRITICAL"
    private final List<StorageCleanupRecommendation> recommendations;

    public StorageAnalysisSummary(StorageStatsHelper.StorageInfo storageInfo, DeviceRamInfo ramInfo,
                                  int totalIndexedFiles, long totalIndexedBytes,
                                  Map<String, Long> categoryBytesMap, List<FileItem> largeFiles,
                                  long reclaimableDuplicatesBytes, int exactDuplicatesCount,
                                  List<StorageCleanupRecommendation> recommendations) {
        this.storageInfo = storageInfo;
        this.ramInfo = ramInfo;
        this.totalIndexedFiles = totalIndexedFiles;
        this.totalIndexedBytes = totalIndexedBytes;
        this.categoryBytesMap = categoryBytesMap != null ? categoryBytesMap : new HashMap<>();
        this.largeFiles = largeFiles != null ? largeFiles : new ArrayList<>();
        this.reclaimableDuplicatesBytes = reclaimableDuplicatesBytes;
        this.exactDuplicatesCount = exactDuplicatesCount;
        this.recommendations = recommendations != null ? recommendations : new ArrayList<>();

        int pct = storageInfo != null ? storageInfo.usedPercentage : 0;
        if (pct >= 95) {
            this.storageHealthStatus = "CRITICAL";
        } else if (pct >= 90) {
            this.storageHealthStatus = "LOW";
        } else if (pct >= 80) {
            this.storageHealthStatus = "WARNING";
        } else {
            this.storageHealthStatus = "NORMAL";
        }
    }

    public StorageStatsHelper.StorageInfo getStorageInfo() {
        return storageInfo;
    }

    public DeviceRamInfo getRamInfo() {
        return ramInfo;
    }

    public int getTotalIndexedFiles() {
        return totalIndexedFiles;
    }

    public long getTotalIndexedBytes() {
        return totalIndexedBytes;
    }

    public Map<String, Long> getCategoryBytesMap() {
        return categoryBytesMap;
    }

    public List<FileItem> getLargeFiles() {
        return largeFiles;
    }

    public long getReclaimableDuplicatesBytes() {
        return reclaimableDuplicatesBytes;
    }

    public int getExactDuplicatesCount() {
        return exactDuplicatesCount;
    }

    public String getStorageHealthStatus() {
        return storageHealthStatus;
    }

    public List<StorageCleanupRecommendation> getRecommendations() {
        return recommendations;
    }
}
