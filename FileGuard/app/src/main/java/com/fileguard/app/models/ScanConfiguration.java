package com.fileguard.app.models;

import android.net.Uri;

import java.util.HashSet;
import java.util.Set;

/**
 * Options configuration for Duplicate and Similarity scanning.
 */
public class ScanConfiguration {

    private Uri scanTreeUri;
    private long minSizeBytes;
    private long maxSizeBytes;
    private Set<FileCategory> enabledCategories;
    private boolean enableExactScan;
    private boolean enableSimilarityScan;
    private double similarityThreshold; // 50.0 to 100.0 (default 90.0)

    public ScanConfiguration() {
        this.scanTreeUri = null;
        this.minSizeBytes = 1024; // 1 KB min default
        this.maxSizeBytes = Long.MAX_VALUE;
        this.enabledCategories = new HashSet<>();
        this.enableExactScan = true;
        this.enableSimilarityScan = true;
        this.similarityThreshold = 90.0;
    }

    public Uri getScanTreeUri() {
        return scanTreeUri;
    }

    public void setScanTreeUri(Uri scanTreeUri) {
        this.scanTreeUri = scanTreeUri;
    }

    public long getMinSizeBytes() {
        return minSizeBytes;
    }

    public void setMinSizeBytes(long minSizeBytes) {
        this.minSizeBytes = minSizeBytes;
    }

    public long getMaxSizeBytes() {
        return maxSizeBytes;
    }

    public void setMaxSizeBytes(long maxSizeBytes) {
        this.maxSizeBytes = maxSizeBytes > 0 ? maxSizeBytes : Long.MAX_VALUE;
    }

    public Set<FileCategory> getEnabledCategories() {
        return enabledCategories;
    }

    public void setEnabledCategories(Set<FileCategory> enabledCategories) {
        this.enabledCategories = enabledCategories != null ? enabledCategories : new HashSet<>();
    }

    public boolean isEnableExactScan() {
        return enableExactScan;
    }

    public void setEnableExactScan(boolean enableExactScan) {
        this.enableExactScan = enableExactScan;
    }

    public boolean isEnableSimilarityScan() {
        return enableSimilarityScan;
    }

    public void setEnableSimilarityScan(boolean enableSimilarityScan) {
        this.enableSimilarityScan = enableSimilarityScan;
    }

    public double getSimilarityThreshold() {
        return similarityThreshold;
    }

    public void setSimilarityThreshold(double similarityThreshold) {
        this.similarityThreshold = Math.max(50.0, Math.min(100.0, similarityThreshold));
    }
}
