package com.fileguard.app.cleanup;

import android.content.Context;

import com.fileguard.app.models.FileItem;
import com.fileguard.app.models.StorageCleanupRecommendation;

import java.util.ArrayList;
import java.util.List;

/**
 * Service engine evaluating file metadata rules (old files, large unused files, unused downloads)
 * to generate evidence-based smart cleanup recommendations.
 */
public class SmartCleanupRecommendationEngine {

    private static final long OLD_FILE_THRESHOLD_MS = 180L * 24 * 60 * 60 * 1000; // 6 months
    private static final long LARGE_FILE_THRESHOLD_BYTES = 50L * 1024 * 1024; // 50 MB

    public static List<StorageCleanupRecommendation> generateRecommendations(Context context, List<FileItem> indexedFiles) {
        List<StorageCleanupRecommendation> recommendations = new ArrayList<>();
        if (indexedFiles == null || indexedFiles.isEmpty()) return recommendations;

        long now = System.currentTimeMillis();

        List<FileItem> oldLargeFiles = new ArrayList<>();
        long oldLargeBytes = 0;

        List<FileItem> oldDownloads = new ArrayList<>();
        long oldDownloadsBytes = 0;

        for (FileItem file : indexedFiles) {
            if (file == null || file.isDirectory()) continue;
            long age = now - file.getLastModified();

            // 1. Review large files that haven't been modified recently (6 months)
            if (age > OLD_FILE_THRESHOLD_MS && file.getSize() > LARGE_FILE_THRESHOLD_BYTES) {
                oldLargeFiles.add(file);
                oldLargeBytes += file.getSize();
            }

            // 2. Review old downloaded files (assuming 'Download' path mapping where reliable)
            if (age > OLD_FILE_THRESHOLD_MS && file.getPath() != null && file.getPath().toLowerCase().contains("/download")) {
                oldDownloads.add(file);
                oldDownloadsBytes += file.getSize();
            }
        }

        if (!oldLargeFiles.isEmpty()) {
            recommendations.add(new StorageCleanupRecommendation(
                    "OLD_LARGE_FILES",
                    "Review Old Large Files",
                    "Found " + oldLargeFiles.size() + " files over 50MB that haven't been modified in 6 months.",
                    oldLargeFiles.size(),
                    oldLargeBytes
            ));
        }

        if (!oldDownloads.isEmpty()) {
            recommendations.add(new StorageCleanupRecommendation(
                    "OLD_DOWNLOADS",
                    "Review Old Downloads",
                    "Found " + oldDownloads.size() + " downloaded files that haven't been modified in 6 months.",
                    oldDownloads.size(),
                    oldDownloadsBytes
            ));
        }

        return recommendations;
    }
}
