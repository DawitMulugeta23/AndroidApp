package com.fileguard.app.services;

import android.content.Context;
import android.provider.MediaStore;

import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.models.DuplicateGroup;
import com.fileguard.app.models.FileItem;
import com.fileguard.app.models.ScanConfiguration;
import com.fileguard.app.repositories.DuplicateRepositoryImpl;
import com.fileguard.app.storage.MediaStoreManager;
import com.fileguard.app.utils.AppLogger;

import java.util.ArrayList;
import java.util.List;

/**
 * Master service coordinating exact and similarity scans across candidate files,
 * updating scan history, and persisting results into SQLite database.
 */
public class DuplicateDetectionService {

    private static final String TAG = "DuplicateDetectionService";

    public interface ScanListener {
        void onStatusUpdate(String statusText);
        void onProgress(int current, int total);
        void onComplete(List<DuplicateGroup> exactGroups, List<DuplicateGroup> similarGroups, long reclaimableBytes);
        void onError(String errorMsg);
    }

    public static void executeScan(Context context, ScanConfiguration config, ScanListener listener) {
        if (context == null) {
            if (listener != null) listener.onError("Invalid Context");
            return;
        }

        try {
            if (listener != null) listener.onStatusUpdate("Enumerating candidate files...");

            // 1. Enumerate candidate files from MediaStore or SAF folder
            List<FileItem> candidates = new ArrayList<>();
            if (config != null && config.getScanTreeUri() != null) {
                // If user selected an SAF tree folder
                // (Populated via tree loading)
            } else {
                MediaStoreManager mediaStoreManager = new MediaStoreManager(context);
                candidates.addAll(mediaStoreManager.queryMediaFiles(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, null, null));
                candidates.addAll(mediaStoreManager.queryMediaFiles(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, null, null));
                candidates.addAll(mediaStoreManager.queryMediaFiles(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, null, null));
            }

            // Filter by size constraints if configured
            List<FileItem> filteredCandidates = new ArrayList<>();
            long minSize = config != null ? config.getMinSizeBytes() : 0;
            long maxSize = config != null ? config.getMaxSizeBytes() : Long.MAX_VALUE;

            for (FileItem item : candidates) {
                if (item != null && item.getSize() >= minSize && item.getSize() <= maxSize) {
                    filteredCandidates.add(item);
                }
            }

            AppLogger.i(TAG, "Scanning " + filteredCandidates.size() + " files for duplicate detection.");

            List<DuplicateGroup> exactGroups = new ArrayList<>();
            List<DuplicateGroup> similarGroups = new ArrayList<>();

            // 2. Exact Duplicate Scan
            if (config == null || config.isEnableExactScan()) {
                if (listener != null) listener.onStatusUpdate("Running SHA-256 exact content hash analysis...");
                exactGroups = ExactDuplicateDetector.detectExactDuplicates(context, filteredCandidates, (current, total, fileName) -> {
                    if (listener != null) listener.onProgress(current, total);
                });
            }

            // 3. Similarity Scan
            if (config == null || config.isEnableSimilarityScan()) {
                if (listener != null) listener.onStatusUpdate("Running similarity comparison engine...");
                double threshold = config != null ? config.getSimilarityThreshold() : 90.0;
                similarGroups = SimilarityDetectionService.detectSimilarFiles(context, filteredCandidates, threshold, (current, total, fileName) -> {
                    if (listener != null) listener.onProgress(current, total);
                });
            }

            // 4. Save results to database
            DatabaseHelper dbHelper = DatabaseHelper.getInstance(context);
            DuplicateRepositoryImpl repository = new DuplicateRepositoryImpl(dbHelper);
            repository.saveScanResults(exactGroups, similarGroups, filteredCandidates.size());

            long totalReclaimable = 0;
            for (DuplicateGroup g : exactGroups) {
                totalReclaimable += g.getReclaimableBytes();
            }

            if (listener != null) {
                listener.onStatusUpdate("Scan Completed Successfully");
                listener.onComplete(exactGroups, similarGroups, totalReclaimable);
            }

        } catch (Exception e) {
            AppLogger.e(TAG, "Error executing scan", e);
            if (listener != null) listener.onError("Scan error: " + e.getMessage());
        }
    }
}
