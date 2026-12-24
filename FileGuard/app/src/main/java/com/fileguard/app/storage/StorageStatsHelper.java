package com.fileguard.app.storage;

import android.app.usage.StorageStatsManager;
import android.content.Context;
import android.os.Environment;
import android.os.StatFs;
import android.os.storage.StorageManager;

import java.io.File;
import java.util.Locale;

/**
 * Queries hardware storage statistics using StorageStatsManager (matching Android System Settings
 * total physical capacity and available bytes) with StatFs fallback.
 */
public class StorageStatsHelper {

    public static class StorageInfo {
        public final long totalBytes;
        public final long freeBytes;
        public final long usedBytes;
        public final int usedPercentage;

        public StorageInfo(long totalBytes, long freeBytes) {
            this.totalBytes = Math.max(0, totalBytes);
            this.freeBytes = Math.max(0, Math.min(freeBytes, this.totalBytes));
            this.usedBytes = Math.max(0, this.totalBytes - this.freeBytes);
            if (this.totalBytes > 0) {
                this.usedPercentage = (int) Math.min(100, Math.round((this.usedBytes * 100.0) / this.totalBytes));
            } else {
                this.usedPercentage = 0;
            }
        }
    }

    /**
     * Returns device storage metrics matching Android Settings (StorageStatsManager UUID_DEFAULT),
     * falling back to StatFs if the platform service is unavailable.
     */
    public static StorageInfo getDeviceStorageInfo(Context context) {
        if (context != null) {
            try {
                StorageStatsManager statsManager =
                        (StorageStatsManager) context.getSystemService(Context.STORAGE_STATS_SERVICE);
                if (statsManager != null) {
                    long totalBytes = statsManager.getTotalBytes(StorageManager.UUID_DEFAULT);
                    long freeBytes = statsManager.getFreeBytes(StorageManager.UUID_DEFAULT);
                    if (totalBytes > 0) {
                        return new StorageInfo(totalBytes, freeBytes);
                    }
                }
            } catch (Exception ignored) {
                // Fall through to StatFs
            }
        }
        return getDeviceStorageInfo();
    }

    public static StorageInfo getDeviceStorageInfo() {
        try {
            File path = Environment.getExternalStorageDirectory();
            if (path == null || !path.exists()) {
                path = Environment.getDataDirectory();
            }
            StatFs stat = new StatFs(path.getPath());
            long totalBytes = stat.getTotalBytes();
            long freeBytes = stat.getAvailableBytes();

            return new StorageInfo(totalBytes, freeBytes);
        } catch (Exception e) {
            return new StorageInfo(0, 0);
        }
    }

    /**
     * Binary (base-1024) formatting for file sizes.
     */
    public static String formatBytes(long bytes) {
        if (bytes <= 0) return "0 B";
        final String[] units = new String[]{"B", "KB", "MB", "GB", "TB"};
        int digitGroups = (int) (Math.log10(bytes) / Math.log10(1024));
        digitGroups = Math.min(digitGroups, units.length - 1);
        return String.format(Locale.getDefault(), "%.1f %s", bytes / Math.pow(1024, digitGroups), units[digitGroups]);
    }

    /**
     * Decimal SI (base-1000) formatting matching Android System Settings Storage display.
     */
    public static String formatStorageBytes(long bytes) {
        if (bytes <= 0) return "0 B";
        final String[] units = new String[]{"B", "KB", "MB", "GB", "TB"};
        int digitGroups = (int) (Math.log10(bytes) / Math.log10(1000));
        digitGroups = Math.min(digitGroups, units.length - 1);
        double value = bytes / Math.pow(1000, digitGroups);
        String pattern = (digitGroups >= 3 && value < 10.0) ? "%.2f %s" : "%.1f %s";
        return String.format(Locale.getDefault(), pattern, value, units[digitGroups]);
    }
}
