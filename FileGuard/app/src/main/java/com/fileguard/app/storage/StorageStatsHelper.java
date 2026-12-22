package com.fileguard.app.storage;

import android.os.Environment;
import android.os.StatFs;

import java.io.File;
import java.util.Locale;

/**
 * Queries hardware storage statistics using StatFs API on primary external storage directory.
 * Provides accurate total, used, and free storage byte calculations matching system settings.
 */
public class StorageStatsHelper {

    public static class StorageInfo {
        public final long totalBytes;
        public final long freeBytes;
        public final long usedBytes;
        public final int usedPercentage;

        public StorageInfo(long totalBytes, long freeBytes) {
            this.totalBytes = totalBytes;
            this.freeBytes = freeBytes;
            this.usedBytes = Math.max(0, totalBytes - freeBytes);
            if (totalBytes > 0) {
                this.usedPercentage = (int) ((usedBytes * 100) / totalBytes);
            } else {
                this.usedPercentage = 0;
            }
        }
    }

    public static StorageInfo getDeviceStorageInfo() {
        try {
            File path = Environment.getExternalStorageDirectory();
            if (path == null || !path.exists()) {
                path = Environment.getDataDirectory();
            }
            StatFs stat = new StatFs(path.getPath());
            long blockSize = stat.getBlockSizeLong();
            long totalBlocks = stat.getBlockCountLong();
            long availableBlocks = stat.getAvailableBlocksLong();

            long totalBytes = totalBlocks * blockSize;
            long freeBytes = availableBlocks * blockSize;

            return new StorageInfo(totalBytes, freeBytes);
        } catch (Exception e) {
            // Default fallback if storage access fails
            return new StorageInfo(0, 0);
        }
    }

    public static String formatBytes(long bytes) {
        if (bytes <= 0) return "0 B";
        final String[] units = new String[]{"B", "KB", "MB", "GB", "TB"};
        int digitGroups = (int) (Math.log10(bytes) / Math.log10(1024));
        digitGroups = Math.min(digitGroups, units.length - 1);
        return String.format(Locale.getDefault(), "%.1f %s", bytes / Math.pow(1024, digitGroups), units[digitGroups]);
    }
}
