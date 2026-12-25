package com.fileguard.app.viewmodels;

import android.app.Application;
import android.content.Context;
import android.net.Uri;
import android.webkit.MimeTypeMap;

import androidx.annotation.NonNull;
import androidx.documentfile.provider.DocumentFile;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.database.dao.FileOperationHistoryDao;
import com.fileguard.app.database.entities.FileOperationEntity;
import com.fileguard.app.models.DashboardData;
import com.fileguard.app.models.DuplicateGroup;
import com.fileguard.app.models.FileItem;
import com.fileguard.app.repositories.DuplicateRepositoryImpl;
import com.fileguard.app.security.KeyStoreManager;
import com.fileguard.app.services.DashboardStatsCalculator;
import com.fileguard.app.storage.MediaStoreManager;
import com.fileguard.app.storage.StorageAccessManager;
import com.fileguard.app.storage.StorageDeviceDetector;
import com.fileguard.app.storage.StorageStatsHelper;
import com.fileguard.app.utils.AppLogger;
import com.fileguard.app.utils.PermissionManager;
import com.fileguard.app.vault.LockedItemsStore;

import java.io.File;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * ViewModel managing dashboard presentation state and background retrieval
 * of real hardware storage metrics, live accessible file counts/categories,
 * validated duplicate counts, and active locked files count.
 */
public class DashboardViewModel extends AndroidViewModel {

    private static final String TAG = "DashboardViewModel";
    private static final int MAX_TRAVERSAL_DEPTH = 32;
    private static final int MAX_SAF_FILES = 20000;

    private final MutableLiveData<DashboardData> dashboardData = new MutableLiveData<>();
    private final MutableLiveData<Boolean> isLoading = new MutableLiveData<>(true);
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final AtomicInteger loadGeneration = new AtomicInteger(0);

    public DashboardViewModel(@NonNull Application application) {
        super(application);
    }

    public LiveData<DashboardData> getDashboardData() {
        return dashboardData;
    }

    public LiveData<Boolean> getIsLoading() {
        return isLoading;
    }

    public void loadDashboardData() {
        final int generation = loadGeneration.incrementAndGet();
        isLoading.postValue(true);
        executor.execute(() -> {
            if (generation != loadGeneration.get()) return;
            try {
                Application app = getApplication();

                // 1. Real hardware storage metrics (matching Android System Settings)
                StorageStatsHelper.StorageInfo storageInfo = StorageStatsHelper.getDeviceStorageInfo(app);

                // 2. Real accessible device files and categories (deduplicated, folders excluded)
                DashboardStatsCalculator.CategoryCounts counts = scanDeviceFileCounts(app);

                // 3. Validated duplicate & similar file counts from saved scan groups
                DatabaseHelper dbHelper = DatabaseHelper.getInstance(app);
                DuplicateRepositoryImpl duplicateRepo = new DuplicateRepositoryImpl(dbHelper);
                int exactDuplicates = countValidExactDuplicates(app, duplicateRepo);
                int similarFiles = countValidSimilarFiles(app, duplicateRepo);

                // 4. Active locked files count ("Encrypted Files" represents locked vault items)
                int lockedFiles = countActiveLockedItems(app);

                // 5. Recent file operations
                FileOperationHistoryDao historyDao = new FileOperationHistoryDao(dbHelper);
                List<FileOperationEntity> operations = historyDao.getAll();

                // 6. Verify KeyStore security status
                boolean keyStoreActive = false;
                try {
                    KeyStoreManager keyStoreManager = new KeyStoreManager();
                    keyStoreActive = keyStoreManager.getOrCreateMasterKey() != null;
                } catch (Exception e) {
                    AppLogger.w(TAG, "Keystore check unavailable: " + e.getMessage());
                }

                if (generation != loadGeneration.get()) return;

                DashboardData data = new DashboardData(
                        storageInfo,
                        counts.totalFiles,
                        exactDuplicates,
                        similarFiles,
                        lockedFiles,
                        operations,
                        keyStoreActive,
                        counts.documents,
                        counts.images,
                        counts.audio,
                        counts.other
                );

                dashboardData.postValue(data);
            } catch (Exception e) {
                AppLogger.e(TAG, "Error loading dashboard metrics", e);
            } finally {
                if (generation == loadGeneration.get()) {
                    isLoading.postValue(false);
                }
            }
        });
    }

    private DashboardStatsCalculator.CategoryCounts scanDeviceFileCounts(Context context) {
        Set<String> seenKeys = new HashSet<>();
        int[] buckets = new int[4]; // 0=DOC, 1=IMG, 2=AUDIO, 3=OTHER
        boolean hasFullFileAccess = PermissionManager.hasFullFileAccess(context);

        // 1. Direct traversal of mounted & browseable volumes (real-time accuracy, zero MediaStore lag)
        try {
            List<StorageDeviceDetector.StorageDeviceRecord> volumes =
                    StorageDeviceDetector.detectStorageDevices(context);
            for (StorageDeviceDetector.StorageDeviceRecord vol : volumes) {
                if (vol == null || !vol.isMounted() || !vol.isBrowseable() || vol.getMountPath().isEmpty()) {
                    continue;
                }
                File root = new File(vol.getMountPath());
                if (root.exists() && root.isDirectory() && root.canRead()) {
                    traverseLocalDirectory(root, seenKeys, buckets);
                }
            }
        } catch (Exception e) {
            AppLogger.w(TAG, "Volume traversal error: " + e.getMessage());
        }

        // 2. MediaStore fallback/merge (covers Android 11+ scoped storage without All Files Access)
        try {
            MediaStoreManager mediaStoreManager = new MediaStoreManager(context);
            List<FileItem> mediaFiles = mediaStoreManager.queryAllDeviceFiles();
            for (FileItem item : mediaFiles) {
                if (item == null || item.isDirectory()) continue;

                String path = item.getPath();
                if (DashboardStatsCalculator.isRestrictedOrTrashPath(path)) continue;

                if (path != null && path.startsWith("/")) {
                    File local = new File(path);
                    if (local.isDirectory()) continue;
                    if (hasFullFileAccess && (!local.exists() || !local.isFile())) {
                        // Skip stale MediaStore entries for deleted or locked files
                        continue;
                    }
                }

                String key = buildIdentityKey(item);
                if (seenKeys.add(key)) {
                    incrementCategory(buckets, item.getName(), item.getMimeType());
                }
            }
        } catch (Exception e) {
            AppLogger.w(TAG, "MediaStore count error: " + e.getMessage());
        }

        // 3. Persisted SAF trees (SD card / USB OTG granted via SAF)
        try {
            StorageAccessManager storageAccessManager = new StorageAccessManager(context);
            for (Uri treeUri : storageAccessManager.getPersistedTreeUris()) {
                traverseSafTree(context, treeUri, seenKeys, buckets);
            }
        } catch (Exception e) {
            AppLogger.w(TAG, "SAF tree count error: " + e.getMessage());
        }

        int total = buckets[0] + buckets[1] + buckets[2] + buckets[3];
        return new DashboardStatsCalculator.CategoryCounts(total, buckets[0], buckets[1], buckets[2], buckets[3]);
    }

    private void traverseLocalDirectory(File root, Set<String> seenKeys, int[] buckets) {
        Deque<FileDepth> stack = new ArrayDeque<>();
        Set<String> visitedDirs = new HashSet<>();
        stack.push(new FileDepth(root, 0));

        while (!stack.isEmpty()) {
            FileDepth current = stack.pop();
            if (current.depth > MAX_TRAVERSAL_DEPTH) continue;

            File dir = current.file;
            if (DashboardStatsCalculator.isRestrictedOrTrashPath(dir.getAbsolutePath())) continue;

            String canonical;
            try {
                canonical = dir.getCanonicalPath();
            } catch (Exception e) {
                continue;
            }
            if (!visitedDirs.add(canonical)) continue;

            File[] children;
            try {
                children = dir.listFiles();
            } catch (SecurityException se) {
                continue;
            }
            if (children == null) continue;

            for (File child : children) {
                if (child == null) continue;
                String name = child.getName();
                if (name.startsWith(".trash")) continue;

                if (child.isDirectory()) {
                    if (!DashboardStatsCalculator.isRestrictedOrTrashPath(child.getAbsolutePath()) && child.canRead()) {
                        stack.push(new FileDepth(child, current.depth + 1));
                    }
                } else if (child.isFile() && child.canRead()) {
                    String key = "path:" + child.getAbsolutePath();
                    if (seenKeys.add(key)) {
                        incrementCategory(buckets, name, resolveMimeType(name));
                    }
                }
            }
        }
    }

    private void traverseSafTree(Context context, Uri treeUri, Set<String> seenKeys, int[] buckets) {
        if (treeUri == null) return;
        try {
            DocumentFile root = DocumentFile.fromTreeUri(context, treeUri);
            if (root == null || !root.isDirectory()) return;

            Deque<DocDepth> stack = new ArrayDeque<>();
            Set<String> visited = new HashSet<>();
            stack.push(new DocDepth(root, 0));
            int safCount = 0;

            while (!stack.isEmpty() && safCount < MAX_SAF_FILES) {
                DocDepth current = stack.pop();
                if (current.depth > MAX_TRAVERSAL_DEPTH) continue;

                String dirKey = current.doc.getUri().toString();
                if (!visited.add(dirKey)) continue;

                DocumentFile[] children;
                try {
                    children = current.doc.listFiles();
                } catch (Exception e) {
                    continue;
                }
                if (children == null) continue;

                for (DocumentFile doc : children) {
                    if (safCount >= MAX_SAF_FILES) return;
                    if (doc == null) continue;
                    String name = doc.getName() != null ? doc.getName() : "";
                    if (name.startsWith(".trash")) continue;
                    if (doc.isDirectory()) {
                        stack.push(new DocDepth(doc, current.depth + 1));
                    } else if (doc.isFile()) {
                        safCount++;
                        String key = "uri:" + doc.getUri().toString();
                        if (seenKeys.add(key)) {
                            String mime = doc.getType() != null ? doc.getType() : resolveMimeType(name);
                            incrementCategory(buckets, name, mime);
                        }
                    }
                }
            }
        } catch (Exception e) {
            AppLogger.w(TAG, "Unable to traverse SAF tree for dashboard: " + e.getMessage());
        }
    }

    private void incrementCategory(int[] buckets, String name, String mimeType) {
        DashboardStatsCalculator.HomeCategory category =
                DashboardStatsCalculator.classifyCategory(name, mimeType);
        switch (category) {
            case DOCUMENT:
                buckets[0]++;
                break;
            case IMAGE:
                buckets[1]++;
                break;
            case AUDIO:
                buckets[2]++;
                break;
            default:
                buckets[3]++;
                break;
        }
    }

    private int countValidExactDuplicates(Context context, DuplicateRepositoryImpl duplicateRepo) {
        List<DuplicateGroup> groups = duplicateRepo.getGroupsByType("EXACT");
        List<Integer> validSizes = new ArrayList<>();
        for (DuplicateGroup group : groups) {
            if (group == null || group.getFiles() == null) continue;
            int validCount = 0;
            for (FileItem item : group.getFiles()) {
                if (item == null) continue;
                DuplicateRepositoryImpl.FileValidationState state =
                        DuplicateRepositoryImpl.validateFileState(context, item);
                if (state != DuplicateRepositoryImpl.FileValidationState.MISSING_OR_CHANGED) {
                    validCount++;
                }
            }
            validSizes.add(validCount);
        }
        return DashboardStatsCalculator.countExactDuplicateCopies(validSizes);
    }

    private int countValidSimilarFiles(Context context, DuplicateRepositoryImpl duplicateRepo) {
        List<DuplicateGroup> groups = duplicateRepo.getGroupsByType("SIMILAR");
        List<List<String>> validGroupKeys = new ArrayList<>();
        for (DuplicateGroup group : groups) {
            if (group == null || group.getFiles() == null) continue;
            List<String> keys = new ArrayList<>();
            for (FileItem item : group.getFiles()) {
                if (item == null) continue;
                DuplicateRepositoryImpl.FileValidationState state =
                        DuplicateRepositoryImpl.validateFileState(context, item);
                if (state != DuplicateRepositoryImpl.FileValidationState.MISSING_OR_CHANGED) {
                    keys.add(buildIdentityKey(item));
                }
            }
            validGroupKeys.add(keys);
        }
        return DashboardStatsCalculator.countUniqueSimilarFiles(validGroupKeys);
    }

    private int countActiveLockedItems(Context context) {
        int count = 0;
        try {
            LockedItemsStore lockedItemsStore = new LockedItemsStore(context);
            List<LockedItemsStore.LockedItem> items = lockedItemsStore.getItems();
            for (LockedItemsStore.LockedItem item : items) {
                if (item == null) continue;
                boolean quarantineExists = item.quarantinePath != null
                        && !item.quarantinePath.trim().isEmpty()
                        && new File(item.quarantinePath).exists();
                if (DashboardStatsCalculator.isLockedEntryActive(item.quarantinePath, quarantineExists)) {
                    count++;
                }
            }
        } catch (Exception e) {
            AppLogger.w(TAG, "Error counting locked files: " + e.getMessage());
        }
        return count;
    }

    private String buildIdentityKey(FileItem item) {
        String path = item.getPath();
        if (path != null && path.startsWith("/")) {
            return "path:" + path;
        }
        if (item.getUri() != null) {
            return "uri:" + item.getUri().toString();
        }
        return "raw:" + (item.getName() != null ? item.getName() : "") + ":" + item.getSize();
    }

    private String resolveMimeType(String fileName) {
        if (fileName == null) return "application/octet-stream";
        String ext = DashboardStatsCalculator.extractExtension(fileName);
        if (!ext.isEmpty()) {
            try {
                String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
                if (mime != null && !mime.isEmpty()) return mime;
            } catch (Exception ignored) {
            }
        }
        return "application/octet-stream";
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        executor.shutdown();
    }

    private static final class FileDepth {
        final File file;
        final int depth;

        FileDepth(File file, int depth) {
            this.file = file;
            this.depth = depth;
        }
    }

    private static final class DocDepth {
        final DocumentFile doc;
        final int depth;

        DocDepth(DocumentFile doc, int depth) {
            this.doc = doc;
            this.depth = depth;
        }
    }
}
