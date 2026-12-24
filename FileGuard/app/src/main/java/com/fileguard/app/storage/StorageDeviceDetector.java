package com.fileguard.app.storage;

import android.content.Context;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;

import com.fileguard.app.utils.AppLogger;
import com.fileguard.app.utils.PermissionManager;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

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
            this.freeBytes = Math.max(0, Math.min(freeBytes, this.totalBytes));
            this.usedBytes = Math.max(0, this.totalBytes - this.freeBytes);
            this.usedPercentage = this.totalBytes > 0
                    ? (int) Math.min(100, Math.round((this.usedBytes * 100.0) / this.totalBytes))
                    : 0;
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
            return StorageStatsHelper.formatStorageBytes(totalBytes);
        }

        public String getFormattedFree() {
            return StorageStatsHelper.formatStorageBytes(freeBytes);
        }

        public String getFormattedUsed() {
            return StorageStatsHelper.formatStorageBytes(usedBytes);
        }
    }

    public static boolean isVolumeStateMounted(String state) {
        return Environment.MEDIA_MOUNTED.equals(state)
                || Environment.MEDIA_MOUNTED_READ_ONLY.equals(state);
    }

    /**
     * Resolves a StorageVolume root directory, falling back to /storage/<uuid> when
     * OEM Android 11+ builds return null from StorageVolume.getDirectory().
     */
    public static File resolveVolumeDirectory(StorageVolume vol) {
        if (vol == null) return null;
        try {
            File dir = vol.getDirectory();
            if (dir != null) {
                return dir;
            }
        } catch (Throwable ignored) {
        }
        try {
            String uuid = vol.getUuid();
            if (uuid != null && !uuid.trim().isEmpty()) {
                File candidate = new File("/storage/" + uuid.trim());
                if (candidate.exists()) {
                    return candidate;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /**
     * Extracts the volume mount root (e.g. /storage/ABCD-1234) from an app-specific external dir
     * (e.g. /storage/ABCD-1234/Android/data/com.fileguard.app/files).
     */
    public static String extractVolumeRootPath(String appExternalDirPath) {
        if (appExternalDirPath == null || appExternalDirPath.isEmpty()) return null;
        String normalized = appExternalDirPath.replace('\\', '/');
        int markerIdx = normalized.indexOf("/Android/data/");
        if (markerIdx > 0) {
            return normalized.substring(0, markerIdx);
        }
        markerIdx = normalized.indexOf("/Android/obb/");
        if (markerIdx > 0) {
            return normalized.substring(0, markerIdx);
        }
        return null;
    }

    public static String canonicalPathOrRaw(File file) {
        if (file == null) return "";
        try {
            return file.getCanonicalPath();
        } catch (IOException e) {
            return file.getAbsolutePath();
        }
    }

    public static List<StorageDeviceRecord> detectStorageDevices(Context context) {
        List<StorageDeviceRecord> devices = new ArrayList<>();
        if (context == null) return devices;

        Set<String> seenPaths = new LinkedHashSet<>();
        boolean hasAllFilesAccess = Build.VERSION.SDK_INT < Build.VERSION_CODES.R
                || PermissionManager.hasManageExternalStoragePermission();

        // 1. Detect Primary Internal Shared Storage (matches Android System Settings via StorageStatsManager)
        try {
            File internalFile = Environment.getExternalStorageDirectory();
            StorageStatsHelper.StorageInfo internalInfo = StorageStatsHelper.getDeviceStorageInfo(context);
            long total = internalInfo.totalBytes;
            long free = internalInfo.freeBytes;
            String internalPath = internalFile != null ? internalFile.getAbsolutePath() : "";
            String internalCanonical = canonicalPathOrRaw(internalFile);
            if (!internalCanonical.isEmpty()) {
                seenPaths.add(internalCanonical);
            }
            if (!internalPath.isEmpty()) {
                seenPaths.add(internalPath);
            }

            boolean canAccessDirect = internalFile != null && internalFile.exists() && internalFile.canRead();
            boolean mounted = total > 0 || (internalFile != null && internalFile.exists());
            String status;
            if (!mounted) {
                status = "Unavailable";
            } else if (hasAllFilesAccess && canAccessDirect) {
                status = "Mounted and Accessible";
            } else if (!hasAllFilesAccess) {
                status = "All Files Access Required";
            } else {
                status = "Mounted but Access Restricted";
            }

            devices.add(new StorageDeviceRecord(
                    "internal_primary",
                    "Internal Shared Storage",
                    StorageDeviceType.INTERNAL,
                    total,
                    free,
                    mounted,
                    internalPath,
                    mounted && canAccessDirect,
                    status
            ));
        } catch (Exception e) {
            AppLogger.e(TAG, "Error detecting internal storage", e);
        }

        // 2. Detect Removable SD Cards & USB OTG via StorageManager
        try {
            StorageManager sm = (StorageManager) context.getSystemService(Context.STORAGE_SERVICE);
            if (sm != null) {
                List<StorageVolume> volumes = sm.getStorageVolumes();
                for (StorageVolume vol : volumes) {
                    if (vol == null || vol.isPrimary()) continue;

                    String state = vol.getState();
                    boolean isMounted = isVolumeStateMounted(state);
                    boolean isReadOnly = Environment.MEDIA_MOUNTED_READ_ONLY.equals(state);
                    String name = vol.getDescription(context);
                    String uuid = vol.getUuid();
                    String id = uuid != null ? uuid : "ext_vol_" + devices.size();

                    StorageDeviceType type = classifyExternalVolume(name);

                    long total = 0, free = 0;
                    String mountPath = "";
                    boolean browseable = false;
                    String availability = isMounted
                            ? (isReadOnly ? "Mounted (Read-Only)" : "Mounted and Accessible")
                            : "Unmounted or Disconnected";

                    try {
                        File directory = resolveVolumeDirectory(vol);
                        if (directory != null) {
                            mountPath = directory.getAbsolutePath();
                            String canonical = canonicalPathOrRaw(directory);
                            if (seenPaths.contains(canonical) || seenPaths.contains(mountPath)) {
                                continue;
                            }
                            seenPaths.add(canonical);
                            seenPaths.add(mountPath);

                            if (isMounted) {
                                try {
                                    StatFs stat = new StatFs(directory.getPath());
                                    total = stat.getTotalBytes();
                                    free = stat.getAvailableBytes();
                                } catch (Exception ignored) {
                                }

                                if (directory.exists() && directory.canRead()) {
                                    browseable = true;
                                    if (!hasAllFilesAccess) {
                                        availability = "All Files Access Required";
                                    }
                                } else if (!hasAllFilesAccess) {
                                    availability = "All Files Access Required";
                                } else {
                                    availability = "Mounted but Access Restricted";
                                }
                            }
                        } else if (isMounted) {
                            availability = "Mounted (Use Folder Picker)";
                        }
                    } catch (Exception ignored) {
                        availability = "Unavailable / Error reading volume";
                    }

                    devices.add(new StorageDeviceRecord(
                            id,
                            (name != null && !name.trim().isEmpty())
                                    ? name
                                    : (type == StorageDeviceType.USB_OTG ? "USB OTG Storage" : "Removable SD Card"),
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
            AppLogger.e(TAG, "Error detecting external storage volumes", e);
        }

        // 3. Fallback: Discover removable storage roots via getExternalFilesDirs(null)
        //    (covers Android 11+ OEM builds where StorageVolume.getDirectory() returns null)
        try {
            File[] extFilesDirs = context.getExternalFilesDirs(null);
            if (extFilesDirs != null) {
                for (File appDir : extFilesDirs) {
                    if (appDir == null) continue;
                    String rootPath = extractVolumeRootPath(appDir.getAbsolutePath());
                    if (rootPath == null || rootPath.isEmpty()) continue;

                    File rootDir = new File(rootPath);
                    String canonical = canonicalPathOrRaw(rootDir);
                    if (seenPaths.contains(canonical) || seenPaths.contains(rootPath)) {
                        continue;
                    }
                    seenPaths.add(canonical);
                    seenPaths.add(rootPath);

                    String lowerName = rootDir.getName().toLowerCase(Locale.getDefault());
                    StorageDeviceType type = classifyExternalVolume(lowerName);
                    String displayName = rootDir.getName().isEmpty()
                            ? type.getLabel()
                            : (type == StorageDeviceType.USB_OTG ? "USB Drive (" + rootDir.getName() + ")" : "SD Card (" + rootDir.getName() + ")");

                    long total = 0, free = 0;
                    boolean browseable = false;
                    String availability;
                    boolean exists = rootDir.exists() && rootDir.isDirectory();
                    try {
                        if (exists) {
                            StatFs stat = new StatFs(rootDir.getPath());
                            total = stat.getTotalBytes();
                            free = stat.getAvailableBytes();
                        }
                    } catch (Exception ignored) {
                    }
                    if (!exists) {
                        availability = "Unavailable or Disconnected";
                    } else if (rootDir.canRead()) {
                        browseable = true;
                        availability = hasAllFilesAccess ? "Mounted and Accessible" : "All Files Access Required";
                    } else {
                        availability = hasAllFilesAccess ? "Mounted but Access Restricted" : "All Files Access Required";
                    }

                    devices.add(new StorageDeviceRecord(
                            "fallback_" + rootDir.getName(),
                            displayName,
                            type,
                            total,
                            free,
                            exists,
                            rootPath,
                            browseable,
                            availability
                    ));
                }
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Error scanning external files dirs fallback", e);
        }

        AppLogger.i(TAG, "Detected " + devices.size() + " storage volumes.");
        return devices;
    }

    public static StorageDeviceType classifyExternalVolume(String description) {
        if (description != null) {
            String lower = description.toLowerCase(Locale.getDefault());
            if (lower.contains("usb") || lower.contains("otg")) {
                return StorageDeviceType.USB_OTG;
            }
        }
        return StorageDeviceType.SD_CARD;
    }
}
