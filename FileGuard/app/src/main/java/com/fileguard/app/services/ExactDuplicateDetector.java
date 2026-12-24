package com.fileguard.app.services;

import android.content.Context;

import com.fileguard.app.domain.repository.DuplicateRepository;
import com.fileguard.app.models.DuplicateGroup;
import com.fileguard.app.models.FileItem;
import com.fileguard.app.utils.AppLogger;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Optimized exact duplicate detector:
 *   1. Excludes directories, inaccessible/disappeared files, and duplicates of the same URI/path.
 *   2. Groups files by exact byte size.
 *   3. Prunes non-matching size groups using a fast 4 KB head + 4 KB tail partial signature.
 *   4. Computes streaming SHA-256 digests with bounded concurrency and cancellation.
 *   5. Groups strictly by matching SHA-256 digest (never filename alone).
 */
public class ExactDuplicateDetector {

    private static final String TAG = "ExactDuplicateDetector";
    private static final int MAX_HASH_THREADS = 4;

    public interface ScanProgressListener {
        void onProgress(int current, int total, String currentFileName);
    }

    public static List<DuplicateGroup> detectExactDuplicates(Context context, DuplicateRepository repository,
                                                             List<FileItem> candidateFiles, AtomicBoolean cancelFlag,
                                                             ScanProgressListener listener) {
        return detectExactDuplicates(context, repository, candidateFiles, 0L, Long.MAX_VALUE, cancelFlag, listener);
    }

    public static List<DuplicateGroup> detectExactDuplicates(Context context, DuplicateRepository repository,
                                                             List<FileItem> candidateFiles,
                                                             long minSizeBytes, long maxSizeBytes,
                                                             AtomicBoolean cancelFlag,
                                                             ScanProgressListener listener) {
        List<DuplicateGroup> duplicateGroups = new ArrayList<>();
        if (candidateFiles == null || candidateFiles.isEmpty()) return duplicateGroups;

        AppLogger.i(TAG, "Starting exact duplicate detection on " + candidateFiles.size() + " files.");

        // 1. Deduplicate file identity and group accessible files by exact byte size
        Map<Long, List<FileItem>> sizeGroups = new HashMap<>();
        Set<String> seenKeys = new HashSet<>();

        for (FileItem item : candidateFiles) {
            if (isCancelled(cancelFlag)) {
                AppLogger.w(TAG, "Exact duplicate detection cancelled during size grouping.");
                return duplicateGroups;
            }
            if (item == null || item.isDirectory()) continue;

            long size = item.getSize();
            File localFile = FileHashService.resolveLocalFile(item);
            if (localFile != null) {
                if (!localFile.exists() || !localFile.isFile() || !localFile.canRead()) {
                    continue;
                }
                size = localFile.length();
            } else if (item.getUri() == null && (item.getPath() == null || item.getPath().isEmpty())) {
                continue;
            }

            if (size < minSizeBytes || size > maxSizeBytes) continue;

            String identity = buildIdentityKey(item, localFile);
            if (!seenKeys.add(identity)) continue;

            sizeGroups.computeIfAbsent(size, k -> new ArrayList<>()).add(item);
        }

        // 2. Collect size-colliding candidates
        List<FileItem> sizeCandidates = new ArrayList<>();
        for (Map.Entry<Long, List<FileItem>> entry : sizeGroups.entrySet()) {
            if (entry.getValue().size() >= 2) {
                sizeCandidates.addAll(entry.getValue());
            }
        }

        if (sizeCandidates.isEmpty()) {
            AppLogger.i(TAG, "No size-colliding candidates found.");
            return duplicateGroups;
        }

        // 3. Fast preliminary partial signature (head 4 KB + tail 4 KB) for files > 4 KB
        List<FileItem> hashCandidates = new ArrayList<>();
        Map<Long, List<FileItem>> smallSizeGroups = new HashMap<>();
        Map<Long, List<FileItem>> largeSizeGroups = new HashMap<>();

        for (FileItem item : sizeCandidates) {
            if (isCancelled(cancelFlag)) return duplicateGroups;
            long sz = getEffectiveSize(item);
            if (sz > FileHashService.PARTIAL_SAMPLE_BYTES) {
                largeSizeGroups.computeIfAbsent(sz, k -> new ArrayList<>()).add(item);
            } else {
                smallSizeGroups.computeIfAbsent(sz, k -> new ArrayList<>()).add(item);
            }
        }

        for (List<FileItem> group : smallSizeGroups.values()) {
            if (group.size() >= 2) hashCandidates.addAll(group);
        }

        for (List<FileItem> group : largeSizeGroups.values()) {
            if (isCancelled(cancelFlag)) return duplicateGroups;
            Map<String, List<FileItem>> partialBuckets = new HashMap<>();
            for (FileItem item : group) {
                if (isCancelled(cancelFlag)) return duplicateGroups;
                String sig = FileHashService.calculatePartialSignature(context, item, cancelFlag);
                if (sig != null) {
                    partialBuckets.computeIfAbsent(sig, k -> new ArrayList<>()).add(item);
                }
            }
            for (List<FileItem> bucket : partialBuckets.values()) {
                if (bucket.size() >= 2) {
                    hashCandidates.addAll(bucket);
                }
            }
        }

        AppLogger.i(TAG, "Candidate files for full SHA-256 hashing: " + hashCandidates.size() + " (pruned from " + sizeCandidates.size() + ")");
        if (hashCandidates.isEmpty()) return duplicateGroups;

        // 4. Streaming SHA-256 hashing with bounded concurrency
        Map<String, List<FileItem>> hashMap = new ConcurrentHashMap<>();
        int total = hashCandidates.size();
        AtomicInteger completed = new AtomicInteger(0);

        int threads = Math.min(MAX_HASH_THREADS, Math.max(1, Math.min(total, Runtime.getRuntime().availableProcessors())));
        if (threads <= 1) {
            for (FileItem fileItem : hashCandidates) {
                if (isCancelled(cancelFlag)) return duplicateGroups;
                hashAndCollect(context, repository, fileItem, cancelFlag, hashMap);
                int done = completed.incrementAndGet();
                if (listener != null) listener.onProgress(done, total, fileItem.getName());
            }
        } else {
            ExecutorService pool = Executors.newFixedThreadPool(threads);
            List<Future<?>> futures = new ArrayList<>(total);
            try {
                for (FileItem fileItem : hashCandidates) {
                    futures.add(pool.submit(() -> {
                        if (isCancelled(cancelFlag)) return;
                        hashAndCollect(context, repository, fileItem, cancelFlag, hashMap);
                        int done = completed.incrementAndGet();
                        if (listener != null) listener.onProgress(done, total, fileItem.getName());
                    }));
                }
                for (Future<?> f : futures) {
                    if (isCancelled(cancelFlag)) {
                        pool.shutdownNow();
                        return duplicateGroups;
                    }
                    try {
                        f.get();
                    } catch (Exception ignored) {
                    }
                }
            } finally {
                pool.shutdownNow();
            }
        }

        if (isCancelled(cancelFlag)) {
            return duplicateGroups;
        }

        // 5. Build exact duplicate groups sorted deterministically
        List<String> sortedHashes = new ArrayList<>(hashMap.keySet());
        Collections.sort(sortedHashes);

        long groupId = 1;
        for (String digest : sortedHashes) {
            List<FileItem> groupFiles = hashMap.get(digest);
            if (groupFiles == null || groupFiles.size() < 2) continue;

            // Keep insertion/path order deterministic without assuming oldest or newest is the "real" original
            groupFiles.sort((a, b) -> safeStr(a.getPath()).compareToIgnoreCase(safeStr(b.getPath())));
            DuplicateGroup group = new DuplicateGroup(
                    groupId++,
                    digest,
                    "EXACT",
                    "SHA-256",
                    100.0,
                    100.0,
                    new ArrayList<>(groupFiles)
            );
            duplicateGroups.add(group);
        }

        AppLogger.i(TAG, "Exact duplicate detection complete. Found " + duplicateGroups.size() + " exact duplicate groups.");
        return duplicateGroups;
    }

    private static void hashAndCollect(Context context, DuplicateRepository repository, FileItem fileItem,
                                       AtomicBoolean cancelFlag, Map<String, List<FileItem>> hashMap) {
        String sha256 = FileHashService.getOrCalculateSHA256(context, repository, fileItem, cancelFlag);
        if (sha256 != null && !sha256.isEmpty() && !isCancelled(cancelFlag)) {
            fileItem.setSimilarityScore(100.0);
            hashMap.computeIfAbsent(sha256, k -> Collections.synchronizedList(new ArrayList<>())).add(fileItem);
        }
    }

    private static long getEffectiveSize(FileItem item) {
        File local = FileHashService.resolveLocalFile(item);
        return local != null ? local.length() : item.getSize();
    }

    private static String buildIdentityKey(FileItem item, File localFile) {
        if (localFile != null) {
            try {
                return "path:" + localFile.getCanonicalPath();
            } catch (Exception ignored) {
                return "path:" + localFile.getAbsolutePath();
            }
        }
        if (item.getUri() != null) {
            return "uri:" + item.getUri().toString();
        }
        return "raw:" + safeStr(item.getPath());
    }

    private static boolean isCancelled(AtomicBoolean cancelFlag) {
        return cancelFlag != null && cancelFlag.get();
    }

    private static String safeStr(String s) {
        return s != null ? s : "";
    }
}
