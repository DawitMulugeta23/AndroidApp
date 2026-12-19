package com.fileguard.app.models;

import com.fileguard.app.storage.StorageStatsHelper;

/**
 * Value object holding hardware device RAM capacity, available RAM, and memory pressure state.
 * Strictly separates system RAM from physical disk storage.
 */
public class DeviceRamInfo {

    private final long totalRamBytes;
    private final long availableRamBytes;
    private final long usedRamBytes;
    private final int usedPercentage;
    private final boolean lowMemory;

    public DeviceRamInfo(long totalRamBytes, long availableRamBytes, boolean lowMemory) {
        this.totalRamBytes = totalRamBytes;
        this.availableRamBytes = availableRamBytes;
        this.usedRamBytes = Math.max(0, totalRamBytes - availableRamBytes);
        this.usedPercentage = totalRamBytes > 0 ? (int) ((usedRamBytes * 100.0) / totalRamBytes) : 0;
        this.lowMemory = lowMemory;
    }

    public long getTotalRamBytes() {
        return totalRamBytes;
    }

    public String getFormattedTotalRam() {
        return StorageStatsHelper.formatBytes(totalRamBytes);
    }

    public long getAvailableRamBytes() {
        return availableRamBytes;
    }

    public String getFormattedAvailableRam() {
        return StorageStatsHelper.formatBytes(availableRamBytes);
    }

    public long getUsedRamBytes() {
        return usedRamBytes;
    }

    public String getFormattedUsedRam() {
        return StorageStatsHelper.formatBytes(usedRamBytes);
    }

    public int getUsedPercentage() {
        return usedPercentage;
    }

    public boolean isLowMemory() {
        return lowMemory;
    }
}
