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
 * Provider class measuring real-time storage metrics (Internal Storage, SD Card, USB OTG)
 * using StorageManager, StorageVolume, Environment, and StatFs.
 */
public class StorageMeasurementProvider {

    private static final String TAG = "StorageMeasurementProvider";
    private final Context context;

    public StorageMeasurementProvider(Context context) {
        this.context = context.getApplicationContext();
    }

    public List<StorageDeviceDetector.StorageDeviceRecord> getStorageMeasurements() {
        List<StorageDeviceDetector.StorageDeviceRecord> measurements = new ArrayList<>();
        if (context == null) return measurements;

        // 1. Internal Shared Storage (Always visible — matches Android System Settings via StorageStatsManager)
        try {
            File internalFile = Environment.getExternalStorageDirectory();
            StorageStatsHelper.StorageInfo internalInfo = StorageStatsHelper.getDeviceStorageInfo(context);
            long total = internalInfo.totalBytes;
            long free = internalInfo.freeBytes;

            measurements.add(new StorageDeviceDetector.StorageDeviceRecord(
                    "internal_primary",
                    "Internal Shared Storage",
                    StorageDeviceDetector.StorageDeviceType.INTERNAL,
                    total,
                    free,
                    total > 0,
                    internalFile != null ? internalFile.getAbsolutePath() : "",
                    total > 0,
                    total > 0 ? "Mounted and Accessible" : "Unavailable"
            ));
        } catch (Exception e) {
            AppLogger.e(TAG, "Error measuring internal storage", e);
            measurements.add(new StorageDeviceRecordUnknown(
                    "internal_primary",
                    "Internal Shared Storage",
                    StorageDeviceDetector.StorageDeviceType.INTERNAL
            ));
        }

        // 2. Detect Removable SD Cards & USB OTG via StorageManager
        boolean foundSdCard = false;
        boolean foundUsbOtg = false;

        try {
            StorageManager sm = (StorageManager) context.getSystemService(Context.STORAGE_SERVICE);
            if (sm != null) {
                List<StorageVolume> volumes = sm.getStorageVolumes();
                for (StorageVolume vol : volumes) {
                    if (vol == null || vol.isPrimary()) continue;

                    String name = vol.getDescription(context);
                    String id = vol.getUuid() != null ? vol.getUuid() : "ext_vol_" + measurements.size();
                    String state = vol.getState();
                    boolean isMounted = Environment.MEDIA_MOUNTED.equals(state);

                    StorageDeviceDetector.StorageDeviceType type = StorageDeviceDetector.StorageDeviceType.SD_CARD;
                    if (name != null && (name.toLowerCase().contains("usb") || name.toLowerCase().contains("otg"))) {
                        type = StorageDeviceDetector.StorageDeviceType.USB_OTG;
                    }

                    if (type == StorageDeviceDetector.StorageDeviceType.SD_CARD) foundSdCard = true;
                    if (type == StorageDeviceDetector.StorageDeviceType.USB_OTG) foundUsbOtg = true;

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
                        availability = "Unavailable / Disconnected";
                    }

                    measurements.add(new StorageDeviceDetector.StorageDeviceRecord(
                            id,
                            name != null ? name : (type == StorageDeviceDetector.StorageDeviceType.USB_OTG ? "USB OTG Storage" : "Removable SD Card"),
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
        } catch (Exception e) {
            AppLogger.e(TAG, "Error querying storage volumes", e);
        }

        // 3. Ensure SD Card and USB OTG are always visible even if not currently connected/detected
        if (!foundSdCard) {
            measurements.add(new StorageDeviceRecordUnknown(
                    "sd_card_placeholder",
                    "SD Card",
                    StorageDeviceDetector.StorageDeviceType.SD_CARD
            ));
        }
        if (!foundUsbOtg) {
            measurements.add(new StorageDeviceRecordUnknown(
                    "usb_otg_placeholder",
                    "USB OTG Drive",
                    StorageDeviceDetector.StorageDeviceType.USB_OTG
            ));
        }

        return measurements;
    }

    private static class StorageDeviceRecordUnknown extends StorageDeviceDetector.StorageDeviceRecord {
        public StorageDeviceRecordUnknown(String volumeId, String volumeName, StorageDeviceDetector.StorageDeviceType deviceType) {
            super(volumeId, volumeName, deviceType, 0, 0, false, "", false, "Disconnected / Unavailable");
        }
    }
}
