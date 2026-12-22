package com.fileguard.app.storage;

import android.content.Context;
import android.os.Environment;
import android.os.StatFs;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;

import com.fileguard.app.utils.AppLogger;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Platform integration service detecting Internal Shared Storage, Removable SD Cards,
 * and USB OTG storage devices with StatFs capacity monitoring and volume state tracking.
 */
public class StorageDeviceDetector {

    private static final String TAG = "StorageDeviceDetector";

    public enum StorageDeviceType {
        INTERNAL("Internal Storage"),
        SD_CARD("SD Card"),
        USB_OTG("USB OTG Drive");

        private final String label;

        StorageDeviceType(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    public static class StorageDeviceRecord {
        private final String volumeId;
        private final String volumeName;
        private final StorageDeviceType deviceType;
        private final long totalBytes;
        private final long freeBytes;
        private final long usedBytes;
        private final int usedPercentage;
        private final boolean mounted;
        private final String mountPath;
        private final boolean browseable;
        private final String availabilityStatus;

        public StorageDeviceRecord(String volumeId, String volumeName, StorageDeviceType deviceType,
                                   long totalBytes, long freeBytes, boolean mounted, String mountPath,
                                   boolean browseable, String availabilityStatus) {
            this.volumeId = volumeId != null ? volumeId : "vol_unknown";
            this.volumeName = volumeName != null ? volumeName : "Storage";
            this.deviceType = deviceType != null ? deviceType : StorageDeviceType.INTERNAL;
            this.totalBytes = Math.max(0, totalBytes);
            this.freeBytes = Math.max(0, freeBytes);
            this.usedBytes = Math.max(0, totalBytes - freeBytes);
            this.usedPercentage = totalBytes > 0 ? (int) ((usedBytes * 100) / totalBytes) : 0;
            this.mounted = mounted;
            this.mountPath = mountPath != null ? mountPath : "";
            this.browseable = browseable;
            this.availabilityStatus = availabilityStatus != null ? availabilityStatus : (mounted ? "Mounted and Accessible" : "Unmounted or Disconnected");
        }

        public String getVolumeId() {
            return volumeId;
        }

        public String getVolumeName() {
            return volumeName;
        }

        public StorageDeviceType getDeviceType() {
            return deviceType;
        }

        public long getTotalBytes() {
            return totalBytes;
        }

        public long getFreeBytes() {
            return freeBytes;
        }

        public long getUsedBytes() {
            return usedBytes;
        }

        public int getUsedPercentage() {
            return usedPercentage;
        }

        public boolean isMounted() {
            return mounted;
        }

        public String getMountPath() {
            return mountPath;
        }

        public boolean isBrowseable() {
            return browseable;
        }

        public String getAvailabilityStatus() {
            return availabilityStatus;
        }

        public String getFormattedTotal() {
            return StorageStatsHelper.formatBytes(totalBytes);
        }

        public String getFormattedFree() {
            return StorageStatsHelper.formatBytes(freeBytes);
        }

        public String getFormattedUsed() {
            return StorageStatsHelper.formatBytes(usedBytes);
        }
    }

    public static List<StorageDeviceRecord> detectStorageDevices(Context context) {
        List<StorageDeviceRecord> devices = new ArrayList<>();
        if (context == null) return devices;

        // 1. Detect Primary Internal Shared Storage
        try {
            File internalFile = Environment.getExternalStorageDirectory();
            StatFs stat = new StatFs(internalFile.getPath());
            long total = stat.getTotalBytes();
            long free = stat.getAvailableBytes();

            devices.add(new StorageDeviceRecord(
                    "internal_primary",
                    "Internal Shared Storage",
                    StorageDeviceType.INTERNAL,
                    total,
                    free,
                    true,
                    internalFile.getAbsolutePath(),
                    true,
                    "Mounted and Accessible"
            ));
        } catch (Exception e) {
            AppLogger.e(TAG, "Error detecting internal storage", e);
        }

        // 2. Detect Removable SD Cards & USB OTG via StorageManager / getExternalFilesDirs
        try {
            StorageManager sm = (StorageManager) context.getSystemService(Context.STORAGE_SERVICE);
            if (sm != null) {
                List<StorageVolume> volumes = sm.getStorageVolumes();
                for (StorageVolume vol : volumes) {
                    if (vol == null) continue;

                    boolean isPrimary = vol.isPrimary();
                    String state = vol.getState();
                    boolean isMounted = Environment.MEDIA_MOUNTED.equals(state);

                    if (!isPrimary) {
                        String name = vol.getDescription(context);
                        String id = vol.getUuid() != null ? vol.getUuid() : "ext_vol_" + devices.size();

                        StorageDeviceType type = StorageDeviceType.SD_CARD;
                        if (name != null && (name.toLowerCase().contains("usb") || name.toLowerCase().contains("otg"))) {
                            type = StorageDeviceType.USB_OTG;
                        }

                        long total = 0, free = 0;
                        String mountPath = "";
                        boolean browseable = false;
                        String availability = isMounted ? "Mounted and Accessible" : "Unmounted or Disconnected";

                        try {
                            File directory = vol.getDirectory();
                            if (directory != null) {
                                mountPath = directory.getAbsolutePath();
                                if (isMounted) {
                                    if (directory.exists() && directory.canRead()) {
                                        browseable = true;
                                        StatFs stat = new StatFs(directory.getPath());
                                        total = stat.getTotalBytes();
                                        free = stat.getAvailableBytes();
                                    } else {
                                        availability = "Mounted but Access Restricted";
                                    }
                                }
                            }
                        } catch (Exception ignored) {
                            availability = "Unavailable / Error reading volume";
                        }

                        devices.add(new StorageDeviceRecord(
                                id,
                                name != null ? name : (type == StorageDeviceType.USB_OTG ? "USB OTG Storage" : "Removable SD Card"),
                                type,
                                total,
                                free,
                                isMounted,
                                mountPath,
                                browseable,
                                availability
                        ));
                    }
                }
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Error detecting external storage volumes", e);
        }

        AppLogger.i(TAG, "Detected " + devices.size() + " storage volumes.");
        return devices;
    }
}
