package com.fileguard.app.viewmodels;

import android.app.Application;
import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.os.Environment;
import android.provider.DocumentsContract;
import android.webkit.MimeTypeMap;

import androidx.annotation.NonNull;
import androidx.documentfile.provider.DocumentFile;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.fileguard.app.models.FileFilter;
import com.fileguard.app.models.FileItem;
import com.fileguard.app.models.FileSortOption;
import com.fileguard.app.storage.StorageAccessManager;
import com.fileguard.app.storage.StorageDeviceDetector;
import com.fileguard.app.utils.AppLogger;
import com.fileguard.app.utils.PermissionManager;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * ViewModel managing direct, on-demand filesystem and SAF directory browsing.
 * Supports browsing, single source file selection, and destination folder selection
 * with breadcrumb path tracking for both local/SD volumes and SAF document trees,
 * storage volume switching, search, and no extension filtering.
 */
public class FileBrowserViewModel extends AndroidViewModel {

    private static final String TAG = "FileBrowserViewModel";

    public static final String RESTRICTION_ALL_FILES_PERMISSION = "ALL_FILES_PERMISSION";
    public static final String RESTRICTION_ANDROID_RESTRICTED_DIR = "ANDROID_RESTRICTED_DIR";
    public static final String RESTRICTION_UNREADABLE = "UNREADABLE";

    public static final class SafBreadcrumb {
        private final String documentId;
        private final String displayName;
        private final Uri documentUri;

        public SafBreadcrumb(String documentId, String displayName, Uri documentUri) {
            this.documentId = documentId;
            this.displayName = displayName != null && !displayName.isEmpty() ? displayName : "Folder";
            this.documentUri = documentUri;
        }

        public String getDocumentId() {
            return documentId;
        }

        public String getDisplayName() {
            return displayName;
        }

        public Uri getDocumentUri() {
            return documentUri;
        }
    }

    private final MutableLiveData<List<FileItem>> files = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<String> currentFolderName = new MutableLiveData<>("Internal Storage");
    private final MutableLiveData<Uri> currentFolderUri = new MutableLiveData<>(null);
    private final MutableLiveData<File> currentDirectoryLive = new MutableLiveData<>(null);
    private final MutableLiveData<Boolean> isLoading = new MutableLiveData<>(false);
    private final MutableLiveData<Boolean> isMultiSelectMode = new MutableLiveData<>(false);
    private final MutableLiveData<Integer> selectedCount = new MutableLiveData<>(0);
    private final MutableLiveData<Boolean> isGridView = new MutableLiveData<>(false);
    private final MutableLiveData<FileItem> singleSelectedFile = new MutableLiveData<>(null);
    private final MutableLiveData<String> errorMessage = new MutableLiveData<>(null);
    private final MutableLiveData<String> restrictionState = new MutableLiveData<>(null);
    private final MutableLiveData<Integer> safBreadcrumbVersion = new MutableLiveData<>(0);
    private final MutableLiveData<FileFilter> currentFilterLive = new MutableLiveData<>(FileFilter.ALL);
    private final MutableLiveData<List<FileItem>> multiSelectedFilesLive = new MutableLiveData<>(new ArrayList<>());

    private final List<FileItem> rawFiles = new ArrayList<>();
    private final List<SafBreadcrumb> safBreadcrumbs = new ArrayList<>();
    private final java.util.Map<String, FileItem> multiSelectedFilesMap = new java.util.LinkedHashMap<>();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final AtomicInteger loadGeneration = new AtomicInteger(0);

    private FileFilter currentFilter = FileFilter.ALL;
    private FileSortOption currentSort = FileSortOption.NAME_ASC;
    private String searchQuery = "";
    private File currentDirectory;
    private File rootDirectory;
    private String currentVolumeLabel = "Internal Shared Storage";
    private Uri safTreeRootUri;
    private boolean forceShowAllFiles = false;
    private boolean singleSelectionMode = false;
    private boolean multiFileSelectionMode = false;

    public FileBrowserViewModel(@NonNull Application application) {
        super(application);
        File extDir = Environment.getExternalStorageDirectory();
        this.rootDirectory = extDir;
        this.currentDirectory = extDir;
    }

    public LiveData<List<FileItem>> getFiles() {
        return files;
    }

    public LiveData<String> getCurrentFolderName() {
        return currentFolderName;
    }

    public LiveData<Uri> getCurrentFolderUri() {
        return currentFolderUri;
    }

    public LiveData<File> getCurrentDirectory() {
        return currentDirectoryLive;
    }

    public File getRootDirectory() {
        return rootDirectory;
    }

    public String getCurrentVolumeLabel() {
        return currentVolumeLabel;
    }

    public Uri getSafTreeRootUri() {
        return safTreeRootUri;
    }

    public boolean isSafMode() {
        return safTreeRootUri != null && currentDirectory == null;
    }

    public LiveData<Boolean> getIsLoading() {
        return isLoading;
    }

    public LiveData<Boolean> getIsMultiSelectMode() {
        return isMultiSelectMode;
    }

    public LiveData<Integer> getSelectedCount() {
        return selectedCount;
    }

    public LiveData<Boolean> getIsGridView() {
        return isGridView;
    }

    public LiveData<FileItem> getSingleSelectedFile() {
        return singleSelectedFile;
    }

    public LiveData<String> getErrorMessage() {
        return errorMessage;
    }

    public LiveData<String> getRestrictionState() {
        return restrictionState;
    }

    public LiveData<Integer> getSafBreadcrumbVersion() {
        return safBreadcrumbVersion;
    }

    public LiveData<FileFilter> getCurrentFilter() {
        return currentFilterLive;
    }

    public void clearErrorMessage() {
        errorMessage.setValue(null);
    }

    public void setForceShowAllFiles(boolean forceShowAll) {
        this.forceShowAllFiles = forceShowAll;
        if (forceShowAll) {
            this.currentFilter = FileFilter.ALL;
        }
        applyFilterAndSort();
    }

    public LiveData<List<FileItem>> getMultiSelectedFiles() {
        return multiSelectedFilesLive;
    }

    public void setSingleSelectionMode(boolean singleSelection) {
        this.singleSelectionMode = singleSelection;
        if (singleSelection) {
            this.multiFileSelectionMode = false;
            isMultiSelectMode.setValue(false);
        }
    }

    public void setMultiFileSelectionMode(boolean multiFileSelection) {
        this.multiFileSelectionMode = multiFileSelection;
        if (multiFileSelection) {
            this.singleSelectionMode = false;
            isMultiSelectMode.setValue(false);
        }
    }

    public void toggleMultiFileSelection(FileItem item) {
        if (item == null || item.isDirectory() || item.getId() == null) {
            errorMessage.setValue("Folders cannot be selected. Please choose files.");
            return;
        }
        String id = item.getId();
        boolean nowSelected;
        synchronized (multiSelectedFilesMap) {
            if (multiSelectedFilesMap.containsKey(id)) {
                multiSelectedFilesMap.remove(id);
                nowSelected = false;
            } else {
                multiSelectedFilesMap.put(id, item);
                nowSelected = true;
            }
        }
        item.setSelected(nowSelected);
        synchronized (rawFiles) {
            for (FileItem f : rawFiles) {
                if (id.equals(f.getId())) {
                    f.setSelected(nowSelected);
                }
            }
        }
        List<FileItem> list = getMultiSelectedFilesList();
        selectedCount.setValue(list.size());
        multiSelectedFilesLive.setValue(list);
        refreshVisibleSelection();
    }

    public List<FileItem> getMultiSelectedFilesList() {
        synchronized (multiSelectedFilesMap) {
            return new ArrayList<>(multiSelectedFilesMap.values());
        }
    }

    public void selectSingleFile(FileItem item) {
        if (item == null || item.isDirectory()) {
            errorMessage.setValue("Folders cannot be selected. Please choose a single file.");
            return;
        }

        synchronized (rawFiles) {
            for (FileItem f : rawFiles) {
                f.setSelected(f.getId() != null && f.getId().equals(item.getId()));
            }
        }
        item.setSelected(true);
        singleSelectedFile.setValue(item);
        selectedCount.setValue(1);
        refreshVisibleSelection();
    }

    public void clearSingleSelection() {
        synchronized (rawFiles) {
            for (FileItem f : rawFiles) {
                f.setSelected(false);
            }
        }
        singleSelectedFile.setValue(null);
        selectedCount.setValue(0);
        refreshVisibleSelection();
    }

    private void refreshVisibleSelection() {
        List<FileItem> current = files.getValue();
        files.setValue(current != null ? new ArrayList<>(current) : new ArrayList<>());
    }

    public void setGridView(boolean gridView) {
        isGridView.setValue(gridView);
    }

    public void toggleViewMode() {
        Boolean current = isGridView.getValue();
        isGridView.setValue(current == null || !current);
    }

    public void setFilter(FileFilter filter) {
        FileFilter targetFilter = (forceShowAllFiles || filter == null) ? FileFilter.ALL : filter;
        this.currentFilter = targetFilter;
        currentFilterLive.setValue(targetFilter);
        if (isRecursiveCategoryFilter(targetFilter) && currentDirectory != null) {
            loadCategoryFilesRecursively(currentDirectory, targetFilter);
        } else {
            applyFilterAndSort();
        }
    }

    private boolean isRecursiveCategoryFilter(FileFilter filter) {
        return filter == FileFilter.IMAGES
                || filter == FileFilter.VIDEOS
                || filter == FileFilter.AUDIO
                || filter == FileFilter.DOCUMENTS
                || filter == FileFilter.LARGE_FILES
                || filter == FileFilter.ARCHIVES
                || filter == FileFilter.OTHERS;
    }

    private void loadCategoryFilesRecursively(File root, FileFilter filter) {
        final int generation = loadGeneration.incrementAndGet();
        isLoading.setValue(true);

        executor.execute(() -> {
            List<FileItem> matches = new ArrayList<>();
            java.util.ArrayDeque<java.util.Map.Entry<File, Integer>> stack = new java.util.ArrayDeque<>();
            java.util.Set<String> visited = new java.util.HashSet<>();
            stack.push(new java.util.AbstractMap.SimpleEntry<>(root, 0));

            while (!stack.isEmpty()) {
                if (generation != loadGeneration.get()) return;
                java.util.Map.Entry<File, Integer> entry = stack.pop();
                File dir = entry.getKey();
                int depth = entry.getValue();
                if (depth > 16 || dir == null || isAndroidScopedRestrictedDirectory(dir)) continue;

                String canonical = StorageDeviceDetector.canonicalPathOrRaw(dir);
                if (!visited.add(canonical)) continue;

                File[] children;
                try {
                    children = dir.listFiles();
                } catch (SecurityException se) {
                    continue;
                }
                if (children == null) continue;

                for (File child : children) {
                    if (generation != loadGeneration.get()) return;
                    if (child == null) continue;
                    boolean isDir = child.isDirectory();
                    if (isDir) {
                        if (!isAndroidScopedRestrictedDirectory(child)) {
                            stack.push(new java.util.AbstractMap.SimpleEntry<>(child, depth + 1));
                        }
                    } else {
                        Uri uri = Uri.fromFile(child);
                        String mime = resolveMimeType(child, false);
                        File parent = child.getParentFile();
                        FileItem item = new FileItem(
                                child.getAbsolutePath(),
                                child.getName(),
                                uri,
                                parent != null ? Uri.fromFile(parent) : Uri.fromFile(dir),
                                child.getAbsolutePath(),
                                child.length(),
                                mime,
                                child.lastModified(),
                                false
                        );
                        if (matchesFilterFor(item, filter) && matchesSearch(item)) {
                            matches.add(item);
                        }
                    }
                }
            }

            if (generation != loadGeneration.get()) return;
            Collections.sort(matches, getComparator(currentSort));
            if (generation == loadGeneration.get()) {
                files.postValue(matches);
                isLoading.postValue(false);
            }
        });
    }

    public void setSort(FileSortOption sort) {
        this.currentSort = sort;
        if (isRecursiveCategoryFilter(currentFilter) && currentDirectory != null) {
            loadCategoryFilesRecursively(currentDirectory, currentFilter);
        } else {
            applyFilterAndSort();
        }
    }

    public void setSearchQuery(String query) {
        this.searchQuery = query != null ? query.trim().toLowerCase(Locale.getDefault()) : "";
        if (isRecursiveCategoryFilter(currentFilter) && currentDirectory != null) {
            loadCategoryFilesRecursively(currentDirectory, currentFilter);
        } else {
            applyFilterAndSort();
        }
    }

    public void loadDefaultMediaFiles() {
        File extDir = Environment.getExternalStorageDirectory();
        this.rootDirectory = extDir;
        this.currentVolumeLabel = "Internal Shared Storage";
        this.safTreeRootUri = null;
        clearSafBreadcrumbs();
        loadDirectory(extDir);
    }

    /**
     * Loads a directory and aligns rootDirectory/currentVolumeLabel with whichever storage volume
     * contains it (e.g., when opened from Storage Access Dashboard for an SD card path).
     */
    public void loadDirectoryAsVolume(File directory) {
        if (directory == null) {
            loadDefaultMediaFiles();
            return;
        }
        String targetCanonical = StorageDeviceDetector.canonicalPathOrRaw(directory);
        List<StorageDeviceDetector.StorageDeviceRecord> volumes = getAvailableStorageVolumes();
        for (StorageDeviceDetector.StorageDeviceRecord vol : volumes) {
            if (vol == null || vol.getMountPath().isEmpty()) continue;
            File volRoot = new File(vol.getMountPath());
            String volCanonical = StorageDeviceDetector.canonicalPathOrRaw(volRoot);
            if (!volCanonical.isEmpty() && (targetCanonical.equals(volCanonical)
                    || targetCanonical.startsWith(volCanonical + File.separator))) {
                this.rootDirectory = volRoot;
                this.currentVolumeLabel = vol.getVolumeName();
                break;
            }
        }
        this.safTreeRootUri = null;
        clearSafBreadcrumbs();
        loadDirectory(directory);
    }

    public List<StorageDeviceDetector.StorageDeviceRecord> getAvailableStorageVolumes() {
        return StorageDeviceDetector.detectStorageDevices(getApplication());
    }

    public List<Uri> getPersistedSafTrees() {
        return new StorageAccessManager(getApplication()).getPersistedTreeUris();
    }

    public void switchStorageVolume(StorageDeviceDetector.StorageDeviceRecord volume) {
        if (volume == null) return;
        if (!volume.isMounted()) {
            errorMessage.setValue("'" + volume.getVolumeName() + "' is unmounted or disconnected.");
            return;
        }

        String mountPath = volume.getMountPath();
        if (mountPath.isEmpty()) {
            // Try persisted SAF tree matching this volume UUID before prompting picker
            Uri matchingTree = findPersistedTreeForVolume(volume.getVolumeId());
            if (matchingTree != null) {
                openTreeRoot(matchingTree, volume.getVolumeName());
                return;
            }
            errorMessage.setValue("'" + volume.getVolumeName() + "' requires selecting its folder via the System Folder Picker.");
            return;
        }

        File target = new File(mountPath);
        if (!target.exists()) {
            errorMessage.setValue("'" + volume.getVolumeName() + "' is unavailable.");
            return;
        }

        this.rootDirectory = target;
        this.currentVolumeLabel = volume.getVolumeName();
        this.safTreeRootUri = null;
        clearSafBreadcrumbs();
        clearSingleSelection();

        // If direct read is blocked on Android 11+ and user already granted SAF tree for this volume, use it seamlessly.
        if (!target.canRead() && !PermissionManager.hasFullFileAccess(getApplication())) {
            Uri matchingTree = findPersistedTreeForVolume(volume.getVolumeId());
            if (matchingTree != null) {
                openTreeRoot(matchingTree, volume.getVolumeName());
                return;
            }
        }

        loadDirectory(target);
    }

    private Uri findPersistedTreeForVolume(String volumeId) {
        if (volumeId == null || volumeId.isEmpty() || "internal_primary".equals(volumeId)) {
            return null;
        }
        for (Uri uri : getPersistedSafTrees()) {
            try {
                String docId = DocumentsContract.getTreeDocumentId(uri);
                if (docId != null && docId.toLowerCase(Locale.getDefault())
                        .startsWith(volumeId.toLowerCase(Locale.getDefault()) + ":")) {
                    return uri;
                }
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    public void loadDirectory(File directory) {
        if (directory == null) {
            errorMessage.setValue("Invalid folder location.");
            return;
        }
        if (!directory.exists()) {
            errorMessage.setValue("Folder does not exist or is unavailable.");
            return;
        }
        if (!directory.isDirectory()) {
            errorMessage.setValue("Selected path is not a folder.");
            return;
        }

        final int generation = loadGeneration.incrementAndGet();
        isLoading.setValue(true);
        restrictionState.setValue(null);
        currentFilter = FileFilter.ALL;
        currentFilterLive.setValue(FileFilter.ALL);
        safTreeRootUri = null;
        clearSafBreadcrumbs();
        currentDirectory = directory;
        currentDirectoryLive.setValue(directory);

        String folderTitle;
        if (rootDirectory != null && sameDirectory(directory, rootDirectory)) {
            folderTitle = currentVolumeLabel;
        } else {
            folderTitle = directory.getName().isEmpty() ? currentVolumeLabel : directory.getName();
        }
        currentFolderName.setValue(folderTitle);
        currentFolderUri.setValue(Uri.fromFile(directory));

        // Clear transient single selection when changing folders unless user re-selects
        if (singleSelectionMode && singleSelectedFile.getValue() != null) {
            FileItem prev = singleSelectedFile.getValue();
            Uri parent = prev.getParentUri();
            if (parent == null || !parent.equals(Uri.fromFile(directory))) {
                singleSelectedFile.setValue(null);
                selectedCount.setValue(0);
            }
        }

        final File targetDir = directory;
        final String selectedId = singleSelectedFile.getValue() != null ? singleSelectedFile.getValue().getId() : null;

        executor.execute(() -> {
            try {
                boolean hasFullAccess = PermissionManager.hasFullFileAccess(getApplication());
                boolean isAndroidRestricted = isAndroidScopedRestrictedDirectory(targetDir);

                List<FileItem> result = new ArrayList<>();
                File[] children = null;
                try {
                    children = targetDir.listFiles();
                } catch (SecurityException se) {
                    AppLogger.w(TAG, "SecurityException listing directory: " + targetDir.getAbsolutePath());
                }

                if (children == null) {
                    if (generation == loadGeneration.get()) {
                        if (isAndroidRestricted) {
                            restrictionState.postValue(RESTRICTION_ANDROID_RESTRICTED_DIR);
                        } else if (!hasFullAccess) {
                            restrictionState.postValue(RESTRICTION_ALL_FILES_PERMISSION);
                        } else {
                            restrictionState.postValue(RESTRICTION_UNREADABLE);
                        }
                    }
                } else {
                    for (File child : children) {
                        if (child == null) continue;
                        boolean isDir = child.isDirectory();
                        Uri uri = Uri.fromFile(child);
                        String mime = resolveMimeType(child, isDir);
                        FileItem item = new FileItem(
                                child.getAbsolutePath(),
                                child.getName(),
                                uri,
                                Uri.fromFile(targetDir),
                                child.getAbsolutePath(),
                                isDir ? 0 : child.length(),
                                mime,
                                child.lastModified(),
                                isDir
                        );
                        if (multiFileSelectionMode) {
                            synchronized (multiSelectedFilesMap) {
                                item.setSelected(multiSelectedFilesMap.containsKey(item.getId()));
                            }
                        } else if (selectedId != null && selectedId.equals(item.getId())) {
                            item.setSelected(true);
                        }
                        result.add(item);
                    }
                    if (generation == loadGeneration.get()) {
                        if (isAndroidRestricted && result.isEmpty()) {
                            restrictionState.postValue(RESTRICTION_ANDROID_RESTRICTED_DIR);
                        } else if (!hasFullAccess) {
                            // Partial listing is expected on Android 11+ without MANAGE_EXTERNAL_STORAGE
                            restrictionState.postValue(RESTRICTION_ALL_FILES_PERMISSION);
                        } else {
                            restrictionState.postValue(null);
                        }
                    }
                }

                if (generation != loadGeneration.get()) return;

                synchronized (rawFiles) {
                    rawFiles.clear();
                    rawFiles.addAll(result);
                }

                List<FileItem> filtered = computeFilteredAndSorted();
                if (generation == loadGeneration.get()) {
                    files.postValue(filtered);
                }
            } catch (Exception e) {
                AppLogger.e(TAG, "Error directly listing directory: " + targetDir.getAbsolutePath(), e);
                if (generation == loadGeneration.get()) {
                    restrictionState.postValue(RESTRICTION_UNREADABLE);
                    errorMessage.postValue("Unable to open folder: " + e.getMessage());
                }
            } finally {
                if (generation == loadGeneration.get()) {
                    isLoading.postValue(false);
                }
            }
        });
    }

    public boolean createLocalFolder(String folderName) {
        if (currentDirectory == null || folderName == null || folderName.trim().isEmpty()) {
            return false;
        }
        String cleanName = folderName.trim();
        if (cleanName.contains("/") || cleanName.contains("\\") || ".".equals(cleanName) || "..".equals(cleanName)) {
            errorMessage.setValue("Invalid folder name.");
            return false;
        }
        if (!currentDirectory.canWrite()) {
            errorMessage.setValue("Cannot create folder here. Location is read-only or requires All Files Access.");
            return false;
        }
        File newDir = new File(currentDirectory, cleanName);
        if (newDir.exists()) {
            errorMessage.setValue("A file or folder with that name already exists.");
            return false;
        }
        boolean created = newDir.mkdir();
        if (created) {
            loadDirectory(currentDirectory);
        } else {
            errorMessage.setValue("Failed to create folder '" + cleanName + "'.");
        }
        return created;
    }

    /**
     * Opens a persisted or newly granted SAF document tree at its root directory.
     */
    public void openTreeRoot(Uri treeUri) {
        openTreeRoot(treeUri, null);
    }

    public void openTreeRoot(Uri treeUri, String customLabel) {
        if (treeUri == null) return;
        if ("file".equalsIgnoreCase(treeUri.getScheme()) && treeUri.getPath() != null) {
            loadDirectoryAsVolume(new File(treeUri.getPath()));
            return;
        }

        try {
            String rootDocId = DocumentsContract.getTreeDocumentId(treeUri);
            Uri rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId);
            String label = customLabel;
            if (label == null || label.trim().isEmpty()) {
                DocumentFile rootDoc = DocumentFile.fromTreeUri(getApplication(), treeUri);
                label = (rootDoc != null && rootDoc.getName() != null && !rootDoc.getName().isEmpty())
                        ? rootDoc.getName()
                        : formatTreeDocIdLabel(rootDocId);
            }

            this.safTreeRootUri = treeUri;
            synchronized (safBreadcrumbs) {
                safBreadcrumbs.clear();
                safBreadcrumbs.add(new SafBreadcrumb(rootDocId, label, rootDocUri));
            }
            this.currentVolumeLabel = label;
            safBreadcrumbVersion.setValue(safBreadcrumbVersion.getValue() == null ? 1 : safBreadcrumbVersion.getValue() + 1);
            loadSafDocumentById(treeUri, rootDocId, rootDocUri, label);
        } catch (Exception e) {
            AppLogger.e(TAG, "Failed to open SAF tree root: " + treeUri, e);
            errorMessage.setValue("Unable to open folder tree: " + e.getMessage());
        }
    }

    /**
     * Navigates into a child folder inside the currently open SAF tree URI.
     * Avoids the DocumentFile.fromTreeUri() trap that always resets back to the tree root.
     */
    public void loadTreeSubfolder(Uri childUri, String displayName) {
        if (childUri == null) return;
        if ("file".equalsIgnoreCase(childUri.getScheme()) && childUri.getPath() != null) {
            loadDirectory(new File(childUri.getPath()));
            return;
        }
        if (safTreeRootUri == null) {
            openTreeRoot(childUri, displayName);
            return;
        }

        try {
            String docId = DocumentsContract.getDocumentId(childUri);
            Uri normalizedDocUri = DocumentsContract.buildDocumentUriUsingTree(safTreeRootUri, docId);
            String label = (displayName != null && !displayName.trim().isEmpty())
                    ? displayName
                    : formatTreeDocIdLabel(docId);

            synchronized (safBreadcrumbs) {
                // Avoid duplicate consecutive breadcrumb entries on reload
                if (safBreadcrumbs.isEmpty() || !safBreadcrumbs.get(safBreadcrumbs.size() - 1).getDocumentId().equals(docId)) {
                    safBreadcrumbs.add(new SafBreadcrumb(docId, label, normalizedDocUri));
                }
            }
            safBreadcrumbVersion.setValue(safBreadcrumbVersion.getValue() == null ? 1 : safBreadcrumbVersion.getValue() + 1);
            loadSafDocumentById(safTreeRootUri, docId, normalizedDocUri, label);
        } catch (Exception e) {
            AppLogger.e(TAG, "Failed to open SAF subfolder: " + childUri, e);
            errorMessage.setValue("Unable to open subfolder: " + e.getMessage());
        }
    }

    public void loadTreeFolder(Uri treeUri) {
        if (treeUri == null) return;
        if ("file".equalsIgnoreCase(treeUri.getScheme()) && treeUri.getPath() != null) {
            loadDirectory(new File(treeUri.getPath()));
            return;
        }
        if (safTreeRootUri != null && DocumentsContract.isDocumentUri(getApplication(), treeUri)) {
            loadTreeSubfolder(treeUri, null);
        } else {
            openTreeRoot(treeUri);
        }
    }

    public void navigateToSafBreadcrumb(int index) {
        SafBreadcrumb target = null;
        synchronized (safBreadcrumbs) {
            if (index >= 0 && index < safBreadcrumbs.size()) {
                target = safBreadcrumbs.get(index);
                while (safBreadcrumbs.size() > index + 1) {
                    safBreadcrumbs.remove(safBreadcrumbs.size() - 1);
                }
            }
        }
        if (target != null && safTreeRootUri != null) {
            safBreadcrumbVersion.setValue(safBreadcrumbVersion.getValue() == null ? 1 : safBreadcrumbVersion.getValue() + 1);
            loadSafDocumentById(safTreeRootUri, target.getDocumentId(), target.getDocumentUri(), target.getDisplayName());
        }
    }

    private void loadSafDocumentById(Uri treeRootUri, String docId, Uri docUri, String displayName) {
        final int generation = loadGeneration.incrementAndGet();
        isLoading.setValue(true);
        restrictionState.setValue(null);
        currentDirectory = null;
        currentDirectoryLive.setValue(null);
        currentFolderUri.setValue(docUri);
        currentFolderName.setValue(displayName != null ? displayName : "Folder");

        executor.execute(() -> {
            try {
                List<FileItem> result = new ArrayList<>();
                Uri childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeRootUri, docId);
                ContentResolver resolver = getApplication().getContentResolver();
                String[] projection = new String[]{
                        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                        DocumentsContract.Document.COLUMN_MIME_TYPE,
                        DocumentsContract.Document.COLUMN_SIZE,
                        DocumentsContract.Document.COLUMN_LAST_MODIFIED
                };

                try (Cursor cursor = resolver.query(childrenUri, projection, null, null, null)) {
                    if (cursor != null && cursor.moveToFirst()) {
                        int idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID);
                        int nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME);
                        int mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE);
                        int sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE);
                        int modCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED);

                        do {
                            String childDocId = idCol != -1 && !cursor.isNull(idCol) ? cursor.getString(idCol) : "";
                            if (childDocId.isEmpty()) continue;
                            String name = nameCol != -1 && !cursor.isNull(nameCol) ? cursor.getString(nameCol) : "Unknown";
                            String mime = mimeCol != -1 && !cursor.isNull(mimeCol) ? cursor.getString(mimeCol) : "application/octet-stream";
                            long size = sizeCol != -1 && !cursor.isNull(sizeCol) ? cursor.getLong(sizeCol) : 0L;
                            long mod = modCol != -1 && !cursor.isNull(modCol) ? cursor.getLong(modCol) : 0L;

                            boolean isDir = DocumentsContract.Document.MIME_TYPE_DIR.equals(mime);
                            Uri childUri = DocumentsContract.buildDocumentUriUsingTree(treeRootUri, childDocId);

                            FileItem safItem = new FileItem(
                                    childUri.toString(),
                                    name,
                                    childUri,
                                    docUri,
                                    childUri.getPath(),
                                    isDir ? 0 : size,
                                    isDir ? "inode/directory" : mime,
                                    mod,
                                    isDir
                            );
                            if (multiFileSelectionMode) {
                                synchronized (multiSelectedFilesMap) {
                                    safItem.setSelected(multiSelectedFilesMap.containsKey(safItem.getId()));
                                }
                            }
                            result.add(safItem);
                        } while (cursor.moveToNext());
                    }
                }

                if (generation != loadGeneration.get()) return;

                synchronized (rawFiles) {
                    rawFiles.clear();
                    rawFiles.addAll(result);
                }

                List<FileItem> filtered = computeFilteredAndSorted();
                if (generation == loadGeneration.get()) {
                    files.postValue(filtered);
                }
            } catch (Exception e) {
                AppLogger.e(TAG, "Error loading SAF folder: " + docUri, e);
                if (generation == loadGeneration.get()) {
                    restrictionState.postValue(RESTRICTION_UNREADABLE);
                    errorMessage.postValue("Unable to access folder: " + e.getMessage());
                }
            } finally {
                if (generation == loadGeneration.get()) {
                    isLoading.postValue(false);
                }
            }
        });
    }

    private void clearSafBreadcrumbs() {
        synchronized (safBreadcrumbs) {
            safBreadcrumbs.clear();
        }
    }

    public List<SafBreadcrumb> getSafBreadcrumbs() {
        synchronized (safBreadcrumbs) {
            return new ArrayList<>(safBreadcrumbs);
        }
    }

    public List<File> getBreadcrumbs() {
        List<File> crumbs = new ArrayList<>();
        if (currentDirectory == null) return crumbs;

        File cursor = currentDirectory;
        File stop = rootDirectory;
        int safety = 0;
        while (cursor != null && safety < 64) {
            crumbs.add(cursor);
            if (stop != null && sameDirectory(cursor, stop)) {
                break;
            }
            cursor = cursor.getParentFile();
            safety++;
        }
        Collections.reverse(crumbs);
        return crumbs;
    }

    public void reloadCurrentFolder() {
        if (currentDirectory != null) {
            loadDirectory(currentDirectory);
        } else if (safTreeRootUri != null) {
            SafBreadcrumb current;
            synchronized (safBreadcrumbs) {
                current = safBreadcrumbs.isEmpty() ? null : safBreadcrumbs.get(safBreadcrumbs.size() - 1);
            }
            if (current != null) {
                loadSafDocumentById(safTreeRootUri, current.getDocumentId(), current.getDocumentUri(), current.getDisplayName());
            } else {
                openTreeRoot(safTreeRootUri);
            }
        } else if (currentFolderUri.getValue() != null) {
            loadTreeFolder(currentFolderUri.getValue());
        } else {
            loadDefaultMediaFiles();
        }
    }

    private String resolveMimeType(File file, boolean isDir) {
        if (isDir) return "inode/directory";
        String name = file.getName();
        int dot = name.lastIndexOf('.');
        if (dot >= 0 && dot < name.length() - 1) {
            String ext = name.substring(dot + 1).toLowerCase(Locale.getDefault());
            String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
            if (mime != null) return mime;
        }
        return "application/octet-stream";
    }

    public void navigateUp() {
        if (currentDirectory != null && canNavigateUp()) {
            File parent = currentDirectory.getParentFile();
            if (parent != null) {
                loadDirectory(parent);
            }
            return;
        }
        if (isSafMode() && canNavigateUp()) {
            int targetIndex;
            synchronized (safBreadcrumbs) {
                targetIndex = safBreadcrumbs.size() - 2;
            }
            if (targetIndex >= 0) {
                navigateToSafBreadcrumb(targetIndex);
            }
        }
    }

    public boolean canNavigateUp() {
        if (currentDirectory != null) {
            File boundary = rootDirectory != null ? rootDirectory : Environment.getExternalStorageDirectory();
            return !sameDirectory(currentDirectory, boundary) && currentDirectory.getParentFile() != null;
        }
        if (isSafMode()) {
            synchronized (safBreadcrumbs) {
                return safBreadcrumbs.size() > 1;
            }
        }
        return false;
    }

    private static boolean sameDirectory(File a, File b) {
        if (a == null || b == null) return false;
        if (a.equals(b)) return true;
        return StorageDeviceDetector.canonicalPathOrRaw(a)
                .equals(StorageDeviceDetector.canonicalPathOrRaw(b));
    }

    private static boolean isAndroidScopedRestrictedDirectory(File dir) {
        if (dir == null) return false;
        String path = StorageDeviceDetector.canonicalPathOrRaw(dir).replace('\\', '/').toLowerCase(Locale.getDefault());
        return path.endsWith("/android/data")
                || path.contains("/android/data/")
                || path.endsWith("/android/obb")
                || path.contains("/android/obb/");
    }

    public static String formatTreeDocIdLabel(String docId) {
        if (docId == null || docId.isEmpty()) return "Folder";
        int colon = docId.indexOf(':');
        if (colon >= 0) {
            String volume = docId.substring(0, colon);
            String rel = docId.substring(colon + 1);
            if (!rel.isEmpty()) {
                int slash = rel.lastIndexOf('/');
                return slash >= 0 && slash < rel.length() - 1 ? rel.substring(slash + 1) : rel;
            }
            if ("primary".equalsIgnoreCase(volume)) return "Internal Storage";
            return "SD Card (" + volume + ")";
        }
        return docId;
    }

    public void toggleSelection(FileItem item) {
        if (item == null) return;
        if (singleSelectionMode) {
            selectSingleFile(item);
            return;
        }
        item.setSelected(!item.isSelected());

        int count = 0;
        synchronized (rawFiles) {
            for (FileItem f : rawFiles) {
                if (f.isSelected()) count++;
            }
        }

        selectedCount.setValue(count);
        isMultiSelectMode.setValue(count > 0);
        refreshVisibleSelection();
    }

    public void selectAll(boolean select) {
        if (singleSelectionMode) {
            clearSingleSelection();
            return;
        }
        int count = 0;
        synchronized (rawFiles) {
            for (FileItem f : rawFiles) {
                f.setSelected(select);
                if (select) count++;
            }
        }
        selectedCount.setValue(count);
        isMultiSelectMode.setValue(select);
        applyFilterAndSort();
    }

    public void clearSelection() {
        if (singleSelectionMode) {
            clearSingleSelection();
        } else {
            selectAll(false);
        }
    }

    public List<FileItem> getSelectedItems() {
        List<FileItem> selected = new ArrayList<>();
        synchronized (rawFiles) {
            for (FileItem f : rawFiles) {
                if (f.isSelected()) selected.add(f);
            }
        }
        return selected;
    }

    private void applyFilterAndSort() {
        final int generation = loadGeneration.get();
        executor.execute(() -> {
            if (generation != loadGeneration.get()) return;
            List<FileItem> filtered = computeFilteredAndSorted();
            if (generation == loadGeneration.get()) {
                files.postValue(filtered);
            }
        });
    }

    private List<FileItem> computeFilteredAndSorted() {
        List<FileItem> filtered = new ArrayList<>();
        synchronized (rawFiles) {
            for (FileItem item : rawFiles) {
                if (matchesFilter(item) && matchesSearch(item)) {
                    filtered.add(item);
                }
            }
        }
        Collections.sort(filtered, getComparator(currentSort));
        return filtered;
    }

    private boolean matchesFilter(FileItem item) {
        return matchesFilterFor(item, forceShowAllFiles ? FileFilter.ALL : currentFilter);
    }

    private boolean matchesFilterFor(FileItem item, FileFilter filter) {
        if (filter == FileFilter.ALL) return true;
        if (filter == FileFilter.FOLDERS) return item.isDirectory();
        if (item.isDirectory()) return false;

        String mime = item.getMimeType() != null ? item.getMimeType().toLowerCase(Locale.getDefault()) : "";
        String ext = item.getExtension();

        switch (filter) {
            case IMAGES:
                return mime.startsWith("image/") || ext.equals("jpg") || ext.equals("jpeg") || ext.equals("png") || ext.equals("webp") || ext.equals("gif") || ext.equals("bmp") || ext.equals("svg") || ext.equals("heic");
            case VIDEOS:
                return mime.startsWith("video/") || ext.equals("mp4") || ext.equals("mkv") || ext.equals("mov") || ext.equals("avi") || ext.equals("3gp") || ext.equals("m4v") || ext.equals("webm");
            case AUDIO:
                return mime.startsWith("audio/") || ext.equals("mp3") || ext.equals("wav") || ext.equals("m4a") || ext.equals("aac") || ext.equals("flac") || ext.equals("ogg") || ext.equals("opus");
            case LARGE_FILES:
                return item.getSize() >= 100L * 1024 * 1024;
            case DOCUMENTS:
                return mime.startsWith("text/") || mime.contains("pdf") || mime.contains("document") || mime.contains("msword") || mime.contains("sheet")
                        || ext.equals("pdf") || ext.equals("txt") || ext.equals("docx") || ext.equals("doc") || ext.equals("xlsx") || ext.equals("xls")
                        || ext.equals("pptx") || ext.equals("ppt") || ext.equals("csv") || ext.equals("rtf") || ext.equals("odt") || ext.equals("epub")
                        || ext.equals("html") || ext.equals("htm") || ext.equals("css") || ext.equals("js") || ext.equals("json") || ext.equals("xml")
                        || ext.equals("md") || ext.equals("py") || ext.equals("java") || ext.equals("kt") || ext.equals("c") || ext.equals("cpp")
                        || ext.equals("h") || ext.equals("log") || ext.equals("sql") || ext.equals("ini") || ext.equals("yaml") || ext.equals("yml");
            case ARCHIVES:
                return mime.contains("zip") || mime.contains("rar") || ext.equals("zip") || ext.equals("rar") || ext.equals("7z") || ext.equals("tar") || ext.equals("gz") || ext.equals("apk") || ext.equals("xapk") || ext.equals("fgenc") || ext.equals("enc");
            case OTHERS:
                return !mime.startsWith("image/") && !mime.startsWith("video/") && !mime.startsWith("audio/");
            default:
                return true;
        }
    }

    private boolean matchesSearch(FileItem item) {
        if (searchQuery.isEmpty()) return true;
        return item.getName() != null && item.getName().toLowerCase(Locale.getDefault()).contains(searchQuery);
    }

    private Comparator<FileItem> getComparator(FileSortOption sortOption) {
        return (o1, o2) -> {
            if (o1.isDirectory() && !o2.isDirectory()) return -1;
            if (!o1.isDirectory() && o2.isDirectory()) return 1;

            String n1 = o1.getName() != null ? o1.getName() : "";
            String n2 = o2.getName() != null ? o2.getName() : "";

            switch (sortOption) {
                case NAME_DESC:
                    return n2.compareToIgnoreCase(n1);
                case SIZE_ASC:
                    return Long.compare(o1.getSize(), o2.getSize());
                case SIZE_DESC:
                    return Long.compare(o2.getSize(), o1.getSize());
                case DATE_ASC:
                    return Long.compare(o1.getLastModified(), o2.getLastModified());
                case DATE_DESC:
                    return Long.compare(o2.getLastModified(), o1.getLastModified());
                case TYPE:
                    return o1.getExtension().compareToIgnoreCase(o2.getExtension());
                case NAME_ASC:
                default:
                    return n1.compareToIgnoreCase(n2);
            }
        };
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        executor.shutdown();
    }
}
