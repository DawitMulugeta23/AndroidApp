package com.fileguard.app.services;

import android.content.Context;

import com.fileguard.app.domain.repository.DuplicateRepository;
import com.fileguard.app.models.DuplicateGroup;
import com.fileguard.app.models.FileItem;
import com.fileguard.app.utils.AppLogger;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Exact duplicate detector grouping files by size and comparing streaming SHA-256 hashes.
 * Ignores filename & extension differences and leverages SQLite hash caching.
 */
public class ExactDuplicateDetector {

    private static final String TAG = "ExactDuplicateDetector";

    public interface ScanProgressListener {
        void onProgress(int current, int total, String currentFileName);
    }

    public static List<DuplicateGroup> detectExactDuplicates(Context context, DuplicateRepository repository,
                                                             List<FileItem> candidateFiles, AtomicBoolean cancelFlag,
                                                             ScanProgressListener listener) {
        List<DuplicateGroup> duplicateGroups = new ArrayList<>();
        if (context == null || candidateFiles == null || candidateFiles.isEmpty()) return duplicateGroups;

        AppLogger.i(TAG, "Starting exact duplicate detection on " + candidateFiles.size() + " files.");

        // 1. Group candidate files by identical size
        Map<Long, List<FileItem>> sizeGroups = new HashMap<>();
        for (FileItem item : candidateFiles) {
            if (cancelFlag != null && cancelFlag.get()) {
                AppLogger.w(TAG, "Exact duplicate detection cancelled during size grouping.");
                return duplicateGroups;
            }
            if (item == null || item.isDirectory() || item.getSize() <= 0) continue;
            long size = item.getSize();
            if (!sizeGroups.containsKey(size)) {
                sizeGroups.put(size, new ArrayList<>());
            }
            sizeGroups.get(size).add(item);
        }

        // 2. Filter size groups (ignore groups containing only one file)
        List<FileItem> hashCandidates = new ArrayList<>();
        for (Map.Entry<Long, List<FileItem>> entry : sizeGroups.entrySet()) {
            if (entry.getValue().size() >= 2) {
                hashCandidates.addAll(entry.getValue());
            }
        }

        AppLogger.i(TAG, "Candidate files for SHA-256 hashing: " + hashCandidates.size());

        // 3. Compute/retrieve SHA-256 for candidates and group by digest
        Map<String, List<FileItem>> hashMap = new HashMap<>();
        int total = hashCandidates.size();

        for (int i = 0; i < total; i++) {
            if (cancelFlag != null && cancelFlag.get()) {
                AppLogger.w(TAG, "Exact duplicate detection cancelled during hashing phase.");
                return duplicateGroups;
            }

            FileItem fileItem = hashCandidates.get(i);
            if (listener != null) {
                listener.onProgress(i + 1, total, fileItem.getName());
            }

            String sha256 = FileHashService.getOrCalculateSHA256(context, repository, fileItem);
            if (sha256 != null && !sha256.isEmpty()) {
                if (!hashMap.containsKey(sha256)) {
                    hashMap.put(sha256, new ArrayList<>());
                }
                fileItem.setSimilarityScore(100.0);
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
