package com.fileguard.app.services;

import android.content.Context;
import android.net.Uri;
import android.provider.MediaStore;
import android.webkit.MimeTypeMap;

import androidx.documentfile.provider.DocumentFile;

import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.models.DuplicateGroup;
import com.fileguard.app.models.FileItem;
import com.fileguard.app.models.ScanConfiguration;
import com.fileguard.app.repositories.DuplicateRepositoryImpl;
import com.fileguard.app.storage.MediaStoreManager;
import com.fileguard.app.storage.StorageAccessManager;
import com.fileguard.app.storage.StorageDeviceDetector;
import com.fileguard.app.utils.AppLogger;

import java.io.File;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Core duplicate detection orchestrator:
 *   - Discovers accessible files across Internal Storage, SD Card, USB OTG, MediaStore, and SAF trees.
 *   - Skips restricted Android/data & Android/obb directories and deduplicates overlapping references.
 *   - Honors every ScanConfiguration field (exact toggle, similarity toggle, threshold, min/max size).
 *   - Throttles progress updates, supports responsive cancellation, never records cancelled scans as COMPLETED,
 *     and passes exact-duplicate hashes to similarity detection so exact duplicates are not mislabeled SIMILAR.
 */
public class DuplicateDetectionService {

    private static final String TAG = "DuplicateDetectionService";
    private static final int MAX_TRAVERSAL_DEPTH = 32;
    private static final int MAX_SAF_FILES = 20000;
    private static final long PROGRESS_THROTTLE_MS = 100L;

    public static final class ScanProgress {
        private final String statusText;
        private final int discoveredCount;
        private final int processedCount;
        private final int totalToProcess;
        private final int exactGroupsFound;
        private final int similarGroupsFound;
        private final int unsupportedCount;
        private final int unreadableCount;
        private final int percent;

        public ScanProgress(String statusText, int discoveredCount, int processedCount, int totalToProcess,
                            int exactGroupsFound, int similarGroupsFound, int unsupportedCount,
                            int unreadableCount, int percent) {
            this.statusText = statusText != null ? statusText : "";
            this.discoveredCount = discoveredCount;
            this.processedCount = processedCount;
            this.totalToProcess = totalToProcess;
            this.exactGroupsFound = exactGroupsFound;
            this.similarGroupsFound = similarGroupsFound;
            this.unsupportedCount = unsupportedCount;
            this.unreadableCount = unreadableCount;
            this.percent = Math.max(0, Math.min(100, percent));
        }

        public String getStatusText() { return statusText; }
        public int getDiscoveredCount() { return discoveredCount; }
        public int getProcessedCount() { return processedCount; }
        public int getTotalToProcess() { return totalToProcess; }
        public int getExactGroupsFound() { return exactGroupsFound; }
        public int getSimilarGroupsFound() { return similarGroupsFound; }
        public int getUnsupportedCount() { return unsupportedCount; }
        public int getUnreadableCount() { return unreadableCount; }
        public int getPercent() { return percent; }
    }

    public interface ScanListener {
        void onStatusUpdate(String statusText);
        void onProgress(int current, int total);
        void onComplete(List<DuplicateGroup> exactGroups, List<DuplicateGroup> similarGroups, long reclaimableBytes);
        void onError(String errorMsg);

        default void onDetailedProgress(ScanProgress progress) {
            onStatusUpdate(progress.getStatusText());
            if (progress.getTotalToProcess() > 0) {
                onProgress(progress.getProcessedCount(), progress.getTotalToProcess());
            }
        }

        default void onCancelled(String message) {
            onStatusUpdate(message);
        }

        default void onScanStats(int discovered, int examined, int unsupportedCount, int unreadableCount) {
        }
    }

    public static void executeScan(Context context, ScanConfiguration config, AtomicBoolean cancelFlag, ScanListener listener) {
        if (context == null) {
            if (listener != null) listener.onError("Invalid context.");
            return;
        }

        ScanConfiguration effectiveConfig = config != null ? config : new ScanConfiguration();
        String validationError = effectiveConfig.validate();
        if (!validationError.isEmpty()) {
            if (listener != null) listener.onError(validationError);
            return;
        }

        long startedAt = System.currentTimeMillis();
        long[] lastEmit = new long[]{0L};

        try {
            emitProgress(listener, lastEmit, true, new ScanProgress(
                    "Discovering accessible files...", 0, 0, 0, 0, 0, 0, 0, 0));

            List<FileItem> rawDiscovered = new ArrayList<>();
            int[] unreadableCounter = new int[]{0};

            discoverCandidates(context, effectiveConfig, rawDiscovered, unreadableCounter, cancelFlag, listener, lastEmit);

            if (isCancelled(cancelFlag)) {
                emitCancelled(listener);
                return;
            }

            // Deduplicate and filter by size constraints
            long minSize = effectiveConfig.getMinSizeBytes();
            long maxSize = effectiveConfig.getMaxSizeBytes();
            Set<String> seenKeys = new HashSet<>();
            List<FileItem> filteredCandidates = new ArrayList<>();

            for (FileItem item : rawDiscovered) {
                if (isCancelled(cancelFlag)) {
                    emitCancelled(listener);
                    return;
                }
                if (item == null || item.isDirectory()) continue;

                long size = item.getSize();
                File local = FileHashService.resolveLocalFile(item);
                if (local != null) {
                    if (!local.exists() || !local.isFile() || !local.canRead()) {
                        unreadableCounter[0]++;
                        continue;
                    }
                    size = local.length();
                }

                if (size < minSize || size > maxSize) continue;

                String identity = buildIdentityKey(item, local);
                if (seenKeys.add(identity)) {
                    filteredCandidates.add(item);
                }
            }

            int discovered = rawDiscovered.size();
            int examined = filteredCandidates.size();
            AppLogger.i(TAG, "Discovered " + discovered + " files; examining " + examined + " candidates (unreadable=" + unreadableCounter[0] + ").");

            if (examined == 0) {
                if (listener != null) {
                    listener.onScanStats(discovered, 0, 0, unreadableCounter[0]);
                    listener.onComplete(new ArrayList<>(), new ArrayList<>(), 0L);
                }
                return;
            }

            DatabaseHelper dbHelper = DatabaseHelper.getInstance(context);
            DuplicateRepositoryImpl repository = new DuplicateRepositoryImpl(dbHelper);

            List<DuplicateGroup> exactGroups = new ArrayList<>();
            List<DuplicateGroup> similarGroups = new ArrayList<>();
            Map<String, String> exactHashByUri = new HashMap<>();
            int unsupportedCount = 0;

            boolean runExact = effectiveConfig.isEnableExactScan();
            boolean runSimilar = effectiveConfig.isEnableSimilarityScan();

            // 1. Exact Duplicate Detection
            if (runExact) {
                if (isCancelled(cancelFlag)) {
                    emitCancelled(listener);
                    return;
                }
                emitProgress(listener, lastEmit, true, new ScanProgress(
                        "Checking exact duplicates (size, partial hash, SHA-256)...",
                        discovered, 0, examined, 0, 0, 0, unreadableCounter[0], 0));

                exactGroups = ExactDuplicateDetector.detectExactDuplicates(
                        context, repository, filteredCandidates, minSize, maxSize, cancelFlag,
                        (current, total, fileName) -> {
                            int pct = total > 0 ? (int) ((current * (runSimilar ? 60.0 : 100.0)) / total) : 0;
                            emitProgress(listener, lastEmit, current == total, new ScanProgress(
                                    "Hashing: " + fileName,
                                    discovered, current, total, 0, 0, 0, unreadableCounter[0], pct));
                        }
                );

                if (isCancelled(cancelFlag)) {
                    emitCancelled(listener);
                    return;
                }

                for (DuplicateGroup g : exactGroups) {
                    String h = g.getGroupHash();
                    for (FileItem fi : g.getFiles()) {
                        if (fi != null && fi.getUri() != null) {
                            exactHashByUri.put(fi.getUri().toString(), h);
                        }
                    }
                }
            }

            // 2. Similarity Detection
            if (runSimilar) {
                if (isCancelled(cancelFlag)) {
                    emitCancelled(listener);
                    return;
                }
                int exactFound = exactGroups.size();
                int basePct = runExact ? 60 : 0;
                int spanPct = runExact ? 40 : 100;

                emitProgress(listener, lastEmit, true, new ScanProgress(
                        "Analyzing image & text similarity (≥" + (int) effectiveConfig.getSimilarityThreshold() + "%)...",
                        discovered, 0, examined, exactFound, 0, 0, unreadableCounter[0], basePct));

                SimilarityDetectionService.SimilarityScanOutput simOut =
                        SimilarityDetectionService.detectSimilarFilesWithStats(
                                context, filteredCandidates, effectiveConfig.getSimilarityThreshold(),
                                exactHashByUri, cancelFlag,
                                (current, total, fileName) -> {
                                    int pct = basePct + (total > 0 ? (int) ((current * (double) spanPct) / total) : 0);
                                    emitProgress(listener, lastEmit, current == total, new ScanProgress(
                                            "Comparing: " + fileName,
                                            discovered, current, total, exactFound, 0, 0, unreadableCounter[0], pct));
                                }
                        );

                if (isCancelled(cancelFlag)) {
                    emitCancelled(listener);
                    return;
                }

                similarGroups = simOut.getGroups();
                unsupportedCount = simOut.getUnsupportedCount();
            }

            if (isCancelled(cancelFlag)) {
                emitCancelled(listener);
                return;
            }

            // 3. Persist completed results cleanly (never saves cancelled scans!)
            long completedAt = System.currentTimeMillis();
            try {
                repository.saveScanResults(exactGroups, similarGroups, examined, startedAt, completedAt);
            } catch (Exception saveError) {
                AppLogger.e(TAG, "Failed saving duplicate scan results", saveError);
                if (listener != null) {
                    String msg = saveError.getMessage() != null && !saveError.getMessage().isEmpty()
                            ? saveError.getMessage()
                            : saveError.getClass().getSimpleName();
                    listener.onError("Scan completed, but failed to save results. Previous results preserved. (" + msg + ")");
                }
                return;
            }

            long totalReclaimable = 0;
            for (DuplicateGroup g : exactGroups) {
                totalReclaimable += g.getReclaimableBytes();
            }

            if (listener != null) {
                emitProgress(listener, lastEmit, true, new ScanProgress(
                        "Scan Completed", discovered, examined, examined,
                        exactGroups.size(), similarGroups.size(), unsupportedCount, unreadableCounter[0], 100));
                listener.onScanStats(discovered, examined, unsupportedCount, unreadableCounter[0]);
                listener.onComplete(exactGroups, similarGroups, totalReclaimable);
            }

        } catch (OutOfMemoryError oom) {
            AppLogger.e(TAG, "Out of memory during duplicate scan", oom);
            if (listener != null) listener.onError("Insufficient memory to complete scan. Try raising minimum file size.");
        } catch (Exception e) {
            AppLogger.e(TAG, "Error executing duplicate scan", e);
            if (listener != null) {
                String msg = e.getMessage() != null && !e.getMessage().isEmpty()
                        ? e.getClass().getSimpleName() + ": " + e.getMessage()
                        : e.getClass().getSimpleName();
                listener.onError("Scan error: " + msg);
            }
        }
    }

    private static void discoverCandidates(Context context, ScanConfiguration config,
                                           List<FileItem> out, int[] unreadableCounter,
                                           AtomicBoolean cancelFlag, ScanListener listener, long[] lastEmit) {
        if (config.getScanTreeUri() != null) {
            Uri treeUri = config.getScanTreeUri();
            if ("file".equalsIgnoreCase(treeUri.getScheme()) && treeUri.getPath() != null) {
                traverseLocalDirectory(new File(treeUri.getPath()), out, unreadableCounter, cancelFlag, listener, lastEmit);
            } else {
                traverseSafTree(context, treeUri, out, unreadableCounter, cancelFlag, listener, lastEmit);
            }
            return;
        }

        // 1. Direct traversal of accessible Internal Storage, SD Card, and USB OTG volumes
        List<StorageDeviceDetector.StorageDeviceRecord> volumes = StorageDeviceDetector.detectStorageDevices(context);
        for (StorageDeviceDetector.StorageDeviceRecord vol : volumes) {
            if (isCancelled(cancelFlag)) return;
            if (vol == null || !vol.isMounted() || !vol.isBrowseable() || vol.getMountPath().isEmpty()) continue;
            File root = new File(vol.getMountPath());
            if (root.exists() && root.isDirectory() && root.canRead()) {
                traverseLocalDirectory(root, out, unreadableCounter, cancelFlag, listener, lastEmit);
            }
        }

        // 2. MediaStore fallback (covers Android 11+ scoped storage when All Files Access isn't granted)
        if (!isCancelled(cancelFlag)) {
            MediaStoreManager mediaStoreManager = new MediaStoreManager(context);
            out.addAll(mediaStoreManager.queryAllDeviceFiles());
        }

        // 3. Persisted SAF trees (SD card / USB OTG granted via SAF)
        if (!isCancelled(cancelFlag)) {
            StorageAccessManager storageAccessManager = new StorageAccessManager(context);
            for (Uri treeUri : storageAccessManager.getPersistedTreeUris()) {
                if (isCancelled(cancelFlag)) return;
                traverseSafTree(context, treeUri, out, unreadableCounter, cancelFlag, listener, lastEmit);
            }
        }
    }

    private static void traverseLocalDirectory(File root, List<FileItem> out, int[] unreadableCounter,
                                               AtomicBoolean cancelFlag, ScanListener listener, long[] lastEmit) {
        if (root == null || !root.exists() || !root.isDirectory()) return;

        Deque<FileDepth> stack = new ArrayDeque<>();
        Set<String> visitedDirs = new HashSet<>();
        stack.push(new FileDepth(root, 0));

        while (!stack.isEmpty()) {
            if (isCancelled(cancelFlag)) return;
            FileDepth current = stack.pop();
            if (current.depth > MAX_TRAVERSAL_DEPTH) continue;

            File dir = current.file;
            if (isRestrictedAndroidDirectory(dir.getAbsolutePath())) continue;

            String canonical;
            try {
                canonical = dir.getCanonicalPath();
            } catch (Exception e) {
                unreadableCounter[0]++;
                continue;
            }
            if (!visitedDirs.add(canonical)) continue;

            File[] children;
            try {
                children = dir.listFiles();
            } catch (SecurityException se) {
                unreadableCounter[0]++;
                continue;
            }
            if (children == null) {
                unreadableCounter[0]++;
                continue;
            }

            for (File child : children) {
                if (isCancelled(cancelFlag)) return;
                if (child == null) continue;
                String name = child.getName();
                if (name.startsWith(".trash")) continue;

                if (child.isDirectory()) {
                    if (!isRestrictedAndroidDirectory(child.getAbsolutePath()) && child.canRead()) {
                        stack.push(new FileDepth(child, current.depth + 1));
                    }
                } else if (child.isFile()) {
                    if (!child.canRead()) {
                        unreadableCounter[0]++;
                        continue;
                    }
                    Uri uri = Uri.fromFile(child);
                    File parent = child.getParentFile();
                    Uri parentUri = parent != null ? Uri.fromFile(parent) : null;
                    out.add(new FileItem(
                            uri.toString(),
                            name,
                            uri,
                            parentUri,
                            child.getAbsolutePath(),
                            child.length(),
                            resolveMimeType(name),
                            child.lastModified(),
                            false
                    ));
                    if (out.size() % 50 == 0) {
                        emitProgress(listener, lastEmit, false, new ScanProgress(
                                "Discovered " + out.size() + " files...", out.size(), 0, 0, 0, 0, 0, unreadableCounter[0], 0));
                    }
                }
            }
        }
    }

    private static void traverseSafTree(Context context, Uri treeUri, List<FileItem> out, int[] unreadableCounter,
                                        AtomicBoolean cancelFlag, ScanListener listener, long[] lastEmit) {
        try {
            DocumentFile root = DocumentFile.fromTreeUri(context, treeUri);
            if (root == null || !root.isDirectory()) return;

            Deque<DocDepth> stack = new ArrayDeque<>();
            Set<String> visited = new HashSet<>();
            stack.push(new DocDepth(root, 0));
            int safCount = 0;

            while (!stack.isEmpty() && safCount < MAX_SAF_FILES) {
                if (isCancelled(cancelFlag)) return;
                DocDepth current = stack.pop();
                if (current.depth > MAX_TRAVERSAL_DEPTH) continue;

                String dirKey = current.doc.getUri().toString();
                if (!visited.add(dirKey)) continue;

                DocumentFile[] children;
                try {
                    children = current.doc.listFiles();
                } catch (Exception e) {
                    unreadableCounter[0]++;
                    continue;
                }
                if (children == null) continue;

                for (DocumentFile doc : children) {
                    if (isCancelled(cancelFlag) || safCount >= MAX_SAF_FILES) return;
                    if (doc == null) continue;
                    if (doc.isDirectory()) {
                        stack.push(new DocDepth(doc, current.depth + 1));
                    } else if (doc.isFile()) {
                        if (!doc.canRead()) {
                            unreadableCounter[0]++;
                            continue;
                        }
                        safCount++;
                        String name = doc.getName() != null ? doc.getName() : "Unknown";
                        String mime = doc.getType() != null ? doc.getType() : resolveMimeType(name);
                        out.add(new FileItem(
                                doc.getUri().toString(),
                                name,
                                doc.getUri(),
                                current.doc.getUri(),
                                doc.getUri().getPath() != null ? doc.getUri().getPath() : doc.getUri().toString(),
                                doc.length(),
                                mime,
                                doc.lastModified(),
                                false
                        ));
                    }
                }
            }
        } catch (Exception e) {
            AppLogger.w(TAG, "Error traversing SAF tree: " + treeUri + " (" + e.getClass().getSimpleName() + ")");
            unreadableCounter[0]++;
        }
    }

    static boolean isRestrictedAndroidDirectory(String absPath) {
        if (absPath == null) return false;
        String lower = absPath.toLowerCase(Locale.ROOT);
        return lower.endsWith("/android/data") || lower.contains("/android/data/")
                || lower.endsWith("/android/obb") || lower.contains("/android/obb/");
    }

    private static String buildIdentityKey(FileItem item, File localFile) {
        if (localFile != null) {
            try {
                return "path:" + localFile.getCanonicalPath();
            } catch (Exception ignored) {
                return "path:" + localFile.getAbsolutePath();
            }
        }
        if (item.getPath() != null && item.getPath().startsWith("/")) {
            return "path:" + item.getPath();
        }
        if (item.getUri() != null) {
            return "uri:" + item.getUri().toString();
        }
        return "raw:" + item.getName() + ":" + item.getSize();
    }

    private static String resolveMimeType(String fileName) {
        if (fileName == null) return "application/octet-stream";
        int dot = fileName.lastIndexOf('.');
        if (dot >= 0 && dot < fileName.length() - 1) {
            String ext = fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
            try {
                String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
                if (mime != null && !mime.isEmpty()) return mime;
            } catch (Exception ignored) {
            }
        }
        return "application/octet-stream";
    }

    private static void emitProgress(ScanListener listener, long[] lastEmit, boolean force, ScanProgress progress) {
        if (listener == null) return;
        long now = System.currentTimeMillis();
        if (force || (now - lastEmit[0] >= PROGRESS_THROTTLE_MS)) {
            lastEmit[0] = now;
            listener.onDetailedProgress(progress);
        }
    }

    private static void emitCancelled(ScanListener listener) {
        if (listener != null) {
            listener.onCancelled("Scan cancelled");
        }
    }

    private static boolean isCancelled(AtomicBoolean cancelFlag) {
        return cancelFlag != null && cancelFlag.get();
    }

    private static final class FileDepth {
        final File file;
        final int depth;
        FileDepth(File file, int depth) { this.file = file; this.depth = depth; }
    }

    private static final class DocDepth {
        final DocumentFile doc;
        final int depth;
        DocDepth(DocumentFile doc, int depth) { this.doc = doc; this.depth = depth; }
    }
}
