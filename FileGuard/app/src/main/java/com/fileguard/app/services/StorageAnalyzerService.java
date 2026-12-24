package com.fileguard.app.services;

import android.app.ActivityManager;
import android.content.ContentValues;
import android.content.Context;
import android.database.sqlite.SQLiteDatabase;

import com.fileguard.app.database.DatabaseContract;
import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.models.DeviceRamInfo;
import com.fileguard.app.models.DuplicateGroup;
import com.fileguard.app.models.FileItem;
import com.fileguard.app.models.StorageAnalysisSummary;
import com.fileguard.app.models.StorageCleanupRecommendation;
import com.fileguard.app.repositories.DuplicateRepositoryImpl;
import com.fileguard.app.storage.MediaStoreManager;
import com.fileguard.app.storage.StorageStatsHelper;
import com.fileguard.app.utils.AppLogger;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Service performing Advanced Storage Analysis using StatFs physical volume capacity,
 * ActivityManager system RAM monitoring, category file size breakdowns, large file discovery,
 * duplicate storage savings integration, and evidence-based cleanup recommendations.
 */
public class StorageAnalyzerService {

    private static final String TAG = "StorageAnalyzerService";
    private final Context context;

    public StorageAnalyzerService(Context context) {
        this.context = context.getApplicationContext();
    }

    public DeviceRamInfo getDeviceRamInfo() {
        try {
            ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                return new DeviceRamInfo(mi.totalMem, mi.availMem, mi.lowMemory);
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Error fetching RAM info", e);
        }
        return new DeviceRamInfo(0, 0, false);
    }

    public StorageStatsHelper.StorageInfo getStorageInfo() {
        return StorageStatsHelper.getDeviceStorageInfo(context);
    }

    public StorageAnalysisSummary performFullStorageAnalysis(long minLargeFileSizeBytes) {
        long startTime = System.currentTimeMillis();
        StorageStatsHelper.StorageInfo storageInfo = getStorageInfo();
        DeviceRamInfo ramInfo = getDeviceRamInfo();

        MediaStoreManager mediaStoreManager = new MediaStoreManager(context);
        List<FileItem> allFiles = mediaStoreManager.queryAllDeviceFiles();

        int totalFiles = allFiles.size();
        long totalBytes = 0;
        Map<String, Long> categoryBytesMap = new HashMap<>();
        List<FileItem> largeFiles = new ArrayList<>();

        long safeLargeThreshold = minLargeFileSizeBytes > 0 ? minLargeFileSizeBytes : 100 * 1024 * 1024L; // 100 MB default

        for (FileItem item : allFiles) {
            if (item == null || item.isDirectory()) continue;
            long size = item.getSize();
            totalBytes += size;

            String cat = categorizeMime(item.getMimeType(), item.getExtension());
            long currentCatBytes = categoryBytesMap.containsKey(cat) ? categoryBytesMap.get(cat) : 0L;
            categoryBytesMap.put(cat, currentCatBytes + size);

            if (size >= safeLargeThreshold) {
                largeFiles.add(item);
            }
        }

        // Fetch duplicate storage statistics from DuplicateRepositoryImpl
        DuplicateRepositoryImpl dupRepo = new DuplicateRepositoryImpl(DatabaseHelper.getInstance(context));
        List<DuplicateGroup> exactGroups = dupRepo.getGroupsByType("EXACT");

        long reclaimableDupBytes = 0;
        int dupCount = 0;
        if (exactGroups != null) {
            for (DuplicateGroup g : exactGroups) {
                reclaimableDupBytes += g.getReclaimableBytes();
                dupCount += Math.max(0, g.getFiles().size() - 1);
            }
        }

        // Generate evidence-based cleanup recommendations
        List<StorageCleanupRecommendation> recommendations = new ArrayList<>();
        if (reclaimableDupBytes > 0 && dupCount > 0) {
            recommendations.add(new StorageCleanupRecommendation(
                    "DUPLICATES",
                    "Review Exact Duplicate Files",
                    "Found " + dupCount + " redundant duplicate copies that can be safely reclaimed.",
                    dupCount,
                    reclaimableDupBytes
            ));
        }

        if (!largeFiles.isEmpty()) {
            long largeTotalBytes = 0;
            for (FileItem f : largeFiles) largeTotalBytes += f.getSize();
            recommendations.add(new StorageCleanupRecommendation(
                    "LARGE_FILES",
                    "Review Large Storage Files",
                    "Found " + largeFiles.size() + " large files exceeding threshold (" + StorageStatsHelper.formatBytes(safeLargeThreshold) + ").",
                    largeFiles.size(),
                    largeTotalBytes
            ));
        }

        // Add Smart Cleanup Evidence Recommendations
        recommendations.addAll(com.fileguard.app.cleanup.SmartCleanupRecommendationEngine.generateRecommendations(context, allFiles));

        // Record historical snapshots to SQLite
        saveSnapshots(DatabaseHelper.getInstance(context), storageInfo, ramInfo);

        AppLogger.i(TAG, "Completed Advanced Storage Analysis in " + (System.currentTimeMillis() - startTime) + "ms. Total Indexed: " + totalFiles + " files (" + StorageStatsHelper.formatBytes(totalBytes) + ")");

        return new StorageAnalysisSummary(
                storageInfo, ramInfo, totalFiles, totalBytes, categoryBytesMap,
                largeFiles, reclaimableDupBytes, exactGroups != null ? exactGroups.size() : 0, recommendations
        );
    }

    private String categorizeMime(String mimeType, String extension) {
        if (mimeType != null) {
            String mime = mimeType.toLowerCase(Locale.getDefault());
            if (mime.startsWith("image/")) return "Images";
            if (mime.startsWith("video/")) return "Videos";
            if (mime.startsWith("audio/")) return "Audio";
            if (mime.startsWith("text/") || mime.contains("pdf") || mime.contains("word") || mime.contains("excel")) return "Documents";
            if (mime.contains("zip") || mime.contains("rar") || mime.contains("tar")) return "Archives";
            if (mime.contains("android.package-archive")) return "APKs & Apps";
        }
        String ext = extension != null ? extension.toLowerCase(Locale.getDefault()) : "";
        if (ext.equals("pdf") || ext.equals("txt") || ext.equals("docx") || ext.equals("xlsx")) return "Documents";
        if (ext.equals("zip") || ext.equals("rar") || ext.equals("7z")) return "Archives";
        if (ext.equals("apk")) return "APKs & Apps";
        return "Others";
    }

    private void saveSnapshots(DatabaseHelper dbHelper, StorageStatsHelper.StorageInfo storageInfo, DeviceRamInfo ramInfo) {
        try {
            SQLiteDatabase db = dbHelper.getWritableDatabase();
            long now = System.currentTimeMillis();

            if (storageInfo != null) {
                ContentValues v = new ContentValues();
                v.put(DatabaseContract.StorageVolumeSnapshotsTable.COLUMN_VOLUME_ID, "internal_0");
                v.put(DatabaseContract.StorageVolumeSnapshotsTable.COLUMN_VOLUME_NAME, "Internal Shared Storage");
                v.put(DatabaseContract.StorageVolumeSnapshotsTable.COLUMN_STORAGE_TYPE, "PRIMARY_INTERNAL");
                v.put(DatabaseContract.StorageVolumeSnapshotsTable.COLUMN_TOTAL_BYTES, storageInfo.totalBytes);
                v.put(DatabaseContract.StorageVolumeSnapshotsTable.COLUMN_USED_BYTES, storageInfo.usedBytes);
                v.put(DatabaseContract.StorageVolumeSnapshotsTable.COLUMN_AVAILABLE_BYTES, storageInfo.freeBytes);
                v.put(DatabaseContract.StorageVolumeSnapshotsTable.COLUMN_USED_PERCENTAGE, storageInfo.usedPercentage);
                v.put(DatabaseContract.StorageVolumeSnapshotsTable.COLUMN_AVAILABLE_PERCENTAGE, 100 - storageInfo.usedPercentage);
                v.put(DatabaseContract.StorageVolumeSnapshotsTable.COLUMN_VOLUME_AVAILABLE, 1);
                v.put(DatabaseContract.StorageVolumeSnapshotsTable.COLUMN_SNAPSHOT_TIMESTAMP, now);
                db.insert(DatabaseContract.StorageVolumeSnapshotsTable.TABLE_NAME, null, v);
            }

            if (ramInfo != null) {
                ContentValues r = new ContentValues();
                r.put(DatabaseContract.DeviceRamSnapshotsTable.COLUMN_TOTAL_RAM_BYTES, ramInfo.getTotalRamBytes());
                r.put(DatabaseContract.DeviceRamSnapshotsTable.COLUMN_AVAILABLE_RAM_BYTES, ramInfo.getAvailableRamBytes());
                r.put(DatabaseContract.DeviceRamSnapshotsTable.COLUMN_LOW_MEMORY, ramInfo.isLowMemory() ? 1 : 0);
                r.put(DatabaseContract.DeviceRamSnapshotsTable.COLUMN_CAPTURED_AT, now);
                db.insert(DatabaseContract.DeviceRamSnapshotsTable.TABLE_NAME, null, r);
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Error saving storage snapshots to DB", e);
        }
    }
}
