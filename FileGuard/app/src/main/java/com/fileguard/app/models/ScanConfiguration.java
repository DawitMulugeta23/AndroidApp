package com.fileguard.app.models;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import java.util.HashSet;
import java.util.Set;

/**
 * Options configuration for Duplicate and Similarity scanning,
 * with SharedPreferences persistence and validation.
 */
public class ScanConfiguration {

    public static final String PREFS_NAME = "fileguard_scan_config";
    private static final String KEY_ENABLE_EXACT = "enable_exact_scan";
    private static final String KEY_ENABLE_SIMILARITY = "enable_similarity_scan";
    private static final String KEY_SIMILARITY_THRESHOLD = "similarity_threshold";
    private static final String KEY_MIN_SIZE_BYTES = "min_size_bytes";
    private static final String KEY_MAX_SIZE_BYTES = "max_size_bytes";
    private static final String KEY_TREE_URI = "scan_tree_uri";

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

    public ScanConfiguration copy() {
        ScanConfiguration c = new ScanConfiguration();
        c.scanTreeUri = this.scanTreeUri;
        c.minSizeBytes = this.minSizeBytes;
        c.maxSizeBytes = this.maxSizeBytes;
        c.enabledCategories = new HashSet<>(this.enabledCategories);
        c.enableExactScan = this.enableExactScan;
        c.enableSimilarityScan = this.enableSimilarityScan;
        c.similarityThreshold = this.similarityThreshold;
        return c;
    }

    /**
     * Validates configuration before saving or running a scan.
     * Returns an empty string if valid, or a clear user-facing error message.
     */
    public String validate() {
        if (!enableExactScan && !enableSimilarityScan) {
            return "Enable at least one scan mode (Exact or Similarity).";
        }
        if (minSizeBytes < 0) {
            return "Minimum file size cannot be negative.";
        }
        if (maxSizeBytes < 0) {
            return "Maximum file size cannot be negative.";
        }
        if (maxSizeBytes < minSizeBytes) {
            return "Maximum file size must be greater than or equal to minimum file size.";
        }
        if (Double.isNaN(similarityThreshold) || similarityThreshold < 50.0 || similarityThreshold > 100.0) {
            return "Similarity threshold must be between 50% and 100%.";
        }
        return "";
    }

    public void saveToPrefs(Context context) {
        if (context == null) return;
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        SharedPreferences.Editor editor = prefs.edit()
                .putBoolean(KEY_ENABLE_EXACT, enableExactScan)
                .putBoolean(KEY_ENABLE_SIMILARITY, enableSimilarityScan)
                .putFloat(KEY_SIMILARITY_THRESHOLD, (float) similarityThreshold)
                .putLong(KEY_MIN_SIZE_BYTES, minSizeBytes)
                .putLong(KEY_MAX_SIZE_BYTES, maxSizeBytes);
        if (scanTreeUri != null) {
            editor.putString(KEY_TREE_URI, scanTreeUri.toString());
        } else {
            editor.remove(KEY_TREE_URI);
        }
        editor.apply();
    }

    public static ScanConfiguration loadFromPrefs(Context context) {
        ScanConfiguration config = new ScanConfiguration();
        if (context == null) return config;
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        config.setEnableExactScan(prefs.getBoolean(KEY_ENABLE_EXACT, true));
        config.setEnableSimilarityScan(prefs.getBoolean(KEY_ENABLE_SIMILARITY, true));
        config.setSimilarityThreshold(prefs.getFloat(KEY_SIMILARITY_THRESHOLD, 90.0f));
        config.setMinSizeBytes(Math.max(0L, prefs.getLong(KEY_MIN_SIZE_BYTES, 1024L)));
        long max = prefs.getLong(KEY_MAX_SIZE_BYTES, Long.MAX_VALUE);
        config.setMaxSizeBytes(max > 0 ? max : Long.MAX_VALUE);
        String tree = prefs.getString(KEY_TREE_URI, null);
        if (tree != null && !tree.isEmpty()) {
            try {
                config.setScanTreeUri(Uri.parse(tree));
            } catch (Exception ignored) {
            }
        }
        return config;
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
        this.minSizeBytes = Math.max(0L, minSizeBytes);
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
