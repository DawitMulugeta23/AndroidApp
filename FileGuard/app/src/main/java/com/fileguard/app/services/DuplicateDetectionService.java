package com.fileguard.app.services;

import android.content.Context;
import android.net.Uri;
import android.provider.MediaStore;

import androidx.documentfile.provider.DocumentFile;

import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.models.DuplicateGroup;
import com.fileguard.app.models.FileItem;
import com.fileguard.app.models.ScanConfiguration;
import com.fileguard.app.repositories.DuplicateRepositoryImpl;
import com.fileguard.app.storage.MediaStoreManager;
import com.fileguard.app.storage.StorageAccessManager;
import com.fileguard.app.utils.AppLogger;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Core engine master service coordinating exact and similarity scans across candidate files,
 * status updates, cancellation, SAF tree enumeration, and SQLite database persistence.
 */
public class DuplicateDetectionService {

    private static final String TAG = "DuplicateDetectionService";

    public interface ScanListener {
        void onStatusUpdate(String statusText);
        void onProgress(int current, int total);
        void onComplete(List<DuplicateGroup> exactGroups, List<DuplicateGroup> similarGroups, long reclaimableBytes);
        void onError(String errorMsg);
    }

    public static void executeScan(Context context, ScanConfiguration config, AtomicBoolean cancelFlag, ScanListener listener) {
        if (context == null) {
            if (listener != null) listener.onError("Invalid Context");
            return;
        }

        try {
            if (listener != null) listener.onStatusUpdate("Enumerating candidate files...");

            List<FileItem> candidates = new ArrayList<>();
            MediaStoreManager mediaStoreManager = new MediaStoreManager(context);
            StorageAccessManager storageAccessManager = new StorageAccessManager(context);

            if (config != null && config.getScanTreeUri() != null) {
                // Scan specified tree URI
                DocumentFile documentFile = DocumentFile.fromTreeUri(context, config.getScanTreeUri());
                if (documentFile != null) {
                    for (DocumentFile doc : documentFile.listFiles()) {
                        if (doc.isFile()) {
                            candidates.add(new FileItem(
                                    doc.getUri().toString(),
                                    doc.getName() != null ? doc.getName() : "Unknown",
                                    doc.getUri(),
                                    config.getScanTreeUri(),
                                    doc.getUri().getPath(),
                                    doc.length(),
                                    doc.getType(),
                                    doc.lastModified(),
                                    false
                            ));
                        }
                    }
                }
            } else {
                // Automatically enumerate MediaStore collections
                candidates.addAll(mediaStoreManager.queryMediaFiles(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, null, null));
                candidates.addAll(mediaStoreManager.queryMediaFiles(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, null, null));
                candidates.addAll(mediaStoreManager.queryMediaFiles(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, null, null));
                candidates.addAll(mediaStoreManager.queryMediaFiles(MediaStore.Files.getContentUri("external"), null, null));

                // Include Persisted SAF Tree URIs
                for (Uri treeUri : storageAccessManager.getPersistedTreeUris()) {
                    try {
                        DocumentFile documentFile = DocumentFile.fromTreeUri(context, treeUri);
                        if (documentFile != null) {
                            for (DocumentFile doc : documentFile.listFiles()) {
                                if (doc.isFile()) {
                                    candidates.add(new FileItem(
                                            doc.getUri().toString(),
                                            doc.getName() != null ? doc.getName() : "Unknown",
                                            doc.getUri(),
                                            treeUri,
                                            doc.getUri().getPath(),
                                            doc.length(),
                                            doc.getType(),
                                            doc.lastModified(),
                                            false
                                    ));
                                }
                            }
                        }
                    } catch (Exception ignored) {
                    }
                }
            }

            if (cancelFlag != null && cancelFlag.get()) {
                if (listener != null) listener.onStatusUpdate("Scan Cancelled");
                return;
            }

            // Filter candidates by size constraints
            List<FileItem> filteredCandidates = new ArrayList<>();
            long minSize = config != null ? config.getMinSizeBytes() : 0;
            long maxSize = config != null ? config.getMaxSizeBytes() : Long.MAX_VALUE;

            for (FileItem item : candidates) {
                if (item != null && !item.isDirectory() && item.getSize() >= minSize && item.getSize() <= maxSize) {
                    filteredCandidates.add(item);
                }
            }

            AppLogger.i(TAG, "Scanning " + filteredCandidates.size() + " candidate files for duplicate detection.");

            List<DuplicateGroup> exactGroups = new ArrayList<>();
            List<DuplicateGroup> similarGroups = new ArrayList<>();

            DatabaseHelper dbHelper = DatabaseHelper.getInstance(context);
            DuplicateRepositoryImpl repository = new DuplicateRepositoryImpl(dbHelper);

            // 1. Exact Duplicate Scan
            if (config == null || config.isEnableExactScan()) {
                if (cancelFlag != null && cancelFlag.get()) {
                    if (listener != null) listener.onStatusUpdate("Scan Cancelled");
                    return;
                }
                if (listener != null) listener.onStatusUpdate("Running SHA-256 exact content hash analysis...");
                exactGroups = ExactDuplicateDetector.detectExactDuplicates(context, repository, filteredCandidates, cancelFlag, (current, total, fileName) -> {
                    if (listener != null) listener.onProgress(current, total);
                });
            }

            // 2. Similarity Scan
            if (config == null || config.isEnableSimilarityScan()) {
                if (cancelFlag != null && cancelFlag.get()) {
                    if (listener != null) listener.onStatusUpdate("Scan Cancelled");
                    return;
                }
                if (listener != null) listener.onStatusUpdate("Running similarity comparison engine...");
                double threshold = config != null ? config.getSimilarityThreshold() : 90.0;
                similarGroups = SimilarityDetectionService.detectSimilarFiles(context, filteredCandidates, threshold, cancelFlag, (current, total, fileName) -> {
                    if (listener != null) listener.onProgress(current, total);
                });
            }

            if (cancelFlag != null && cancelFlag.get()) {
                if (listener != null) listener.onStatusUpdate("Scan Cancelled");
                return;
            }

            // 3. Save scan results to SQLite database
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
