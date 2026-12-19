package com.fileguard.app.services;

import android.content.Context;

import com.fileguard.app.models.DuplicateGroup;
import com.fileguard.app.models.FileItem;
import com.fileguard.app.utils.AppLogger;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Exact duplicate detector grouping files by size and comparing streaming SHA-256 hashes.
 */
public class ExactDuplicateDetector {

    private static final String TAG = "ExactDuplicateDetector";

    public interface ScanProgressListener {
        void onProgress(int current, int total, String currentFileName);
    }

    public static List<DuplicateGroup> detectExactDuplicates(Context context, List<FileItem> candidateFiles, ScanProgressListener listener) {
        List<DuplicateGroup> duplicateGroups = new ArrayList<>();
        if (context == null || candidateFiles == null || candidateFiles.isEmpty()) return duplicateGroups;

        AppLogger.i(TAG, "Starting exact duplicate detection on " + candidateFiles.size() + " files.");

        // 1. Group candidate files by size
        Map<Long, List<FileItem>> sizeGroups = new HashMap<>();
        for (FileItem item : candidateFiles) {
            if (item == null || item.isDirectory() || item.getSize() <= 0) continue;
            long size = item.getSize();
            if (!sizeGroups.containsKey(size)) {
                sizeGroups.put(size, new ArrayList<>());
            }
            sizeGroups.get(size).add(item);
        }

        // 2. Filter candidate size groups (must have at least 2 files)
        List<FileItem> hashCandidates = new ArrayList<>();
        for (Map.Entry<Long, List<FileItem>> entry : sizeGroups.entrySet()) {
            if (entry.getValue().size() >= 2) {
                hashCandidates.addAll(entry.getValue());
            }
        }

        AppLogger.i(TAG, "Candidate files for SHA-256 hashing: " + hashCandidates.size());

        // 3. Compute SHA-256 for candidate files and group by SHA-256 hash
        Map<String, List<FileItem>> hashMap = new HashMap<>();
        int total = hashCandidates.size();

        for (int i = 0; i < total; i++) {
            FileItem fileItem = hashCandidates.get(i);
            if (listener != null) {
                listener.onProgress(i + 1, total, fileItem.getName());
            }

            String sha256 = FileHashService.calculateSHA256(context, fileItem.getUri());
            if (sha256 != null && !sha256.isEmpty()) {
                if (!hashMap.containsKey(sha256)) {
                    hashMap.put(sha256, new ArrayList<>());
                }
                hashMap.get(sha256).add(fileItem);
            }
        }

        // 4. Construct Exact Duplicate Groups
        long groupId = 1;
        for (Map.Entry<String, List<FileItem>> entry : hashMap.entrySet()) {
            List<FileItem> groupFiles = entry.getValue();
            if (groupFiles.size() >= 2) {
                DuplicateGroup group = new DuplicateGroup(
                        groupId++,
                        entry.getKey(),
                        "EXACT",
                        "SHA-256",
                        100.0,
                        100.0,
                        groupFiles
                );
                duplicateGroups.add(group);
            }
        }

        AppLogger.i(TAG, "Exact duplicate detection complete. Found " + duplicateGroups.size() + " exact duplicate groups.");
        return duplicateGroups;
    }
}
