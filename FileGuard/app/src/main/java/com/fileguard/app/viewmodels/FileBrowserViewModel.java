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
import com.fileguard.app.storage.StorageDeviceDetector;
import com.fileguard.app.utils.AppLogger;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * ViewModel managing direct, on-demand filesystem and SAF directory browsing.
 * Supports browsing, single source file selection, and destination folder selection
 * with breadcrumb path tracking, storage volume switching, search, and no extension filtering.
 */
public class FileBrowserViewModel extends AndroidViewModel {

    private static final String TAG = "FileBrowserViewModel";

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

    private final List<FileItem> rawFiles = new ArrayList<>();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private FileFilter currentFilter = FileFilter.ALL;
    private FileSortOption currentSort = FileSortOption.NAME_ASC;
    private String searchQuery = "";
    private File currentDirectory;
    private File rootDirectory;
    private String currentVolumeLabel = "Internal Storage";
    private boolean forceShowAllFiles = false;
    private boolean singleSelectionMode = false;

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

    public void setSingleSelectionMode(boolean singleSelection) {
        this.singleSelectionMode = singleSelection;
        if (singleSelection) {
            isMultiSelectMode.setValue(false);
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
        if (forceShowAllFiles) {
            this.currentFilter = FileFilter.ALL;
        } else {
            this.currentFilter = filter;
        }
        applyFilterAndSort();
    }

    public void setSort(FileSortOption sort) {
        this.currentSort = sort;
        applyFilterAndSort();
    }

    public void setSearchQuery(String query) {
        this.searchQuery = query != null ? query.trim().toLowerCase(Locale.getDefault()) : "";
        applyFilterAndSort();
    }

    public void loadDefaultMediaFiles() {
        File extDir = Environment.getExternalStorageDirectory();
        this.rootDirectory = extDir;
        this.currentVolumeLabel = "Internal Storage";
        loadDirectory(extDir);
    }

    public List<StorageDeviceDetector.StorageDeviceRecord> getAvailableStorageVolumes() {
        return StorageDeviceDetector.detectStorageDevices(getApplication());
    }

    public void switchStorageVolume(StorageDeviceDetector.StorageDeviceRecord volume) {
        if (volume == null) return;
        if (!volume.isMounted() || !volume.isBrowseable() || volume.getMountPath().isEmpty()) {
            errorMessage.setValue("'" + volume.getVolumeName() + "' is unavailable or restricted (" + volume.getAvailabilityStatus() + ").");
            return;
        }
        File target = new File(volume.getMountPath());
        if (!target.exists() || !target.canRead()) {
            errorMessage.setValue("Access to '" + volume.getVolumeName() + "' is restricted.");
            return;
        }
        this.rootDirectory = target;
        this.currentVolumeLabel = volume.getVolumeName();
        clearSingleSelection();
        loadDirectory(target);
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
        if (!directory.canRead()) {
            errorMessage.setValue("Access to '" + directory.getName() + "' is restricted by the system.");
            return;
        }

        isLoading.setValue(true);
        currentDirectory = directory;
        currentDirectoryLive.setValue(directory);

        String folderTitle;
        if (rootDirectory != null && directory.equals(rootDirectory)) {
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
                List<FileItem> result = new ArrayList<>();
                File[] children = targetDir.listFiles();
                if (children == null) {
                    errorMessage.postValue("Cannot list contents of '" + targetDir.getName() + "'. Location may be restricted.");
                } else {
                    for (File child : children) {
                        if (child == null) continue;
                        Uri uri = Uri.fromFile(child);
                        String mime = resolveMimeType(child);
                        FileItem item = new FileItem(
                                uri.toString(),
                                child.getName(),
                                uri,
                                Uri.fromFile(targetDir),
                                child.getAbsolutePath(),
                                child.isDirectory() ? 0 : child.length(),
                                mime,
                                child.lastModified(),
                                child.isDirectory()
                        );
                        if (selectedId != null && selectedId.equals(item.getId())) {
                            item.setSelected(true);
                        }
                        result.add(item);
                    }
                }

                synchronized (rawFiles) {
                    rawFiles.clear();
                    rawFiles.addAll(result);
                }

                applyFilterAndSort();
            } catch (SecurityException se) {
                AppLogger.e(TAG, "Access restricted for directory: " + targetDir.getAbsolutePath(), se);
                errorMessage.postValue("Access restricted for this folder.");
            } catch (Exception e) {
                AppLogger.e(TAG, "Error directly listing directory: " + targetDir.getAbsolutePath(), e);
                errorMessage.postValue("Unable to open folder: " + e.getMessage());
            } finally {
                isLoading.postValue(false);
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
            errorMessage.setValue("Cannot create folder here. Location is read-only or restricted.");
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

    public void loadTreeFolder(Uri treeUri) {
        if (treeUri == null) return;
        if ("file".equalsIgnoreCase(treeUri.getScheme()) && treeUri.getPath() != null) {
            loadDirectory(new File(treeUri.getPath()));
            return;
        }

        isLoading.setValue(true);
        currentDirectory = null;
        currentDirectoryLive.setValue(null);
        currentFolderUri.setValue(treeUri);

        executor.execute(() -> {
            try {
                List<FileItem> result = new ArrayList<>();
                DocumentFile documentFile = DocumentFile.fromTreeUri(getApplication(), treeUri);
                if (documentFile == null) {
                    documentFile = DocumentFile.fromSingleUri(getApplication(), treeUri);
                }

                if (documentFile != null) {
                    currentFolderName.postValue(documentFile.getName() != null ? documentFile.getName() : "Folder");

                    DocumentFile[] docFiles = documentFile.listFiles();
                    if (docFiles != null && docFiles.length > 0) {
                        for (DocumentFile doc : docFiles) {
                            if (doc == null) continue;
                            String mime = doc.getType();
                            if (mime == null || mime.isEmpty()) {
                                mime = doc.isDirectory() ? "inode/directory" : "application/octet-stream";
                            }
                            result.add(new FileItem(
                                    doc.getUri().toString(),
                                    doc.getName() != null ? doc.getName() : "Unknown",
                                    doc.getUri(),
                                    treeUri,
                                    doc.getUri().getPath(),
                                    doc.length(),
                                    mime,
                                    doc.lastModified(),
                                    doc.isDirectory()
                            ));
                        }
                    } else {
                        // DocumentsContract fallback for SAF content provider directories
                        try {
                            String docId = DocumentsContract.getDocumentId(treeUri);
                            Uri childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId);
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
                                        String childDocId = idCol != -1 ? cursor.getString(idCol) : "";
                                        String name = nameCol != -1 ? cursor.getString(nameCol) : "Unknown";
                                        String mime = mimeCol != -1 ? cursor.getString(mimeCol) : "application/octet-stream";
                                        long size = sizeCol != -1 ? cursor.getLong(sizeCol) : 0;
                                        long mod = modCol != -1 ? cursor.getLong(modCol) : System.currentTimeMillis();

                                        boolean isDir = "vnd.android.document/directory".equals(mime);
                                        Uri childUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childDocId);

                                        result.add(new FileItem(
                                                childUri.toString(),
                                                name,
                                                childUri,
                                                treeUri,
                                                childUri.getPath(),
                                                isDir ? 0 : size,
                                                isDir ? "inode/directory" : mime,
                                                mod,
                                                isDir
                                        ));
                                    } while (cursor.moveToNext());
                                }
                            }
                        } catch (Exception innerE) {
                            AppLogger.e(TAG, "DocumentsContract children query fallback failed", innerE);
                        }
                    }
                }

                synchronized (rawFiles) {
                    rawFiles.clear();
                    rawFiles.addAll(result);
                }

                applyFilterAndSort();
            } catch (Exception e) {
                AppLogger.e(TAG, "Error loading SAF tree folder: " + treeUri, e);
                errorMessage.postValue("Unable to access folder: " + e.getMessage());
            } finally {
                isLoading.postValue(false);
            }
        });
    }

    public List<File> getBreadcrumbs() {
        List<File> crumbs = new ArrayList<>();
        if (currentDirectory == null) return crumbs;

        File cursor = currentDirectory;
        File stop = rootDirectory;
        int safety = 0;
        while (cursor != null && safety < 64) {
            crumbs.add(cursor);
            if (stop != null && cursor.equals(stop)) {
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
        } else if (currentFolderUri.getValue() != null) {
            loadTreeFolder(currentFolderUri.getValue());
        } else {
            loadDefaultMediaFiles();
        }
    }

    private String resolveMimeType(File file) {
        if (file.isDirectory()) return "inode/directory";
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
        }
    }

    public boolean canNavigateUp() {
        if (currentDirectory == null) return false;
        File boundary = rootDirectory != null ? rootDirectory : Environment.getExternalStorageDirectory();
        return !currentDirectory.equals(boundary) && currentDirectory.getParentFile() != null;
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
        executor.execute(() -> {
            List<FileItem> filtered = new ArrayList<>();
            synchronized (rawFiles) {
                for (FileItem item : rawFiles) {
                    if (matchesFilter(item) && matchesSearch(item)) {
                        filtered.add(item);
                    }
                }
            }

            Collections.sort(filtered, getComparator(currentSort));
            files.postValue(filtered);
        });
    }

    private boolean matchesFilter(FileItem item) {
        if (forceShowAllFiles || currentFilter == FileFilter.ALL) return true;
        if (currentFilter == FileFilter.FOLDERS) return item.isDirectory();
        if (item.isDirectory()) return false;

        String mime = item.getMimeType() != null ? item.getMimeType().toLowerCase(Locale.getDefault()) : "";
        String ext = item.getExtension();

        switch (currentFilter) {
            case IMAGES:
                return mime.startsWith("image/") || ext.equals("jpg") || ext.equals("jpeg") || ext.equals("png") || ext.equals("webp") || ext.equals("gif") || ext.equals("bmp") || ext.equals("svg") || ext.equals("heic");
            case VIDEOS:
                return mime.startsWith("video/") || ext.equals("mp4") || ext.equals("mkv") || ext.equals("mov") || ext.equals("avi") || ext.equals("3gp") || ext.equals("m4v") || ext.equals("webm");
            case AUDIO:
                return mime.startsWith("audio/") || ext.equals("mp3") || ext.equals("wav") || ext.equals("m4a") || ext.equals("aac") || ext.equals("flac") || ext.equals("ogg") || ext.equals("opus");
            case DOCUMENTS:
                return mime.startsWith("text/") || mime.contains("pdf") || mime.contains("document") || mime.contains("msword") || mime.contains("sheet") || ext.equals("pdf") || ext.equals("txt") || ext.equals("docx") || ext.equals("xlsx") || ext.equals("pptx") || ext.equals("csv") || ext.equals("rtf") || ext.equals("odt") || ext.equals("epub");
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

            switch (sortOption) {
                case NAME_DESC:
                    return o2.getName().compareToIgnoreCase(o1.getName());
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
                    return o1.getName().compareToIgnoreCase(o2.getName());
            }
        };
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        executor.shutdown();
    }
}
