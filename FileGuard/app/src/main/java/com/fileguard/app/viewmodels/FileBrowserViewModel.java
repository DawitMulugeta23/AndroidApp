package com.fileguard.app.viewmodels;

import android.app.Application;
import android.net.Uri;
import android.provider.MediaStore;

import androidx.annotation.NonNull;
import androidx.documentfile.provider.DocumentFile;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.fileguard.app.models.FileFilter;
import com.fileguard.app.models.FileItem;
import com.fileguard.app.models.FileSortOption;
import com.fileguard.app.storage.MediaStoreManager;
import com.fileguard.app.utils.AppLogger;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * ViewModel managing File Browser presentation state, directory navigation,
 * list/grid view mode, multi-selection, searching, and sorting/filtering.
 */
public class FileBrowserViewModel extends AndroidViewModel {

    private static final String TAG = "FileBrowserViewModel";

    private final MutableLiveData<List<FileItem>> files = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<String> currentFolderName = new MutableLiveData<>("Shared Media Files");
    private final MutableLiveData<Uri> currentFolderUri = new MutableLiveData<>(null);
    private final MutableLiveData<Boolean> isLoading = new MutableLiveData<>(false);
    private final MutableLiveData<Boolean> isMultiSelectMode = new MutableLiveData<>(false);
    private final MutableLiveData<Integer> selectedCount = new MutableLiveData<>(0);
    private final MutableLiveData<Boolean> isGridView = new MutableLiveData<>(false);

    private final List<FileItem> rawFiles = new ArrayList<>();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private FileFilter currentFilter = FileFilter.ALL;
    private FileSortOption currentSort = FileSortOption.NAME_ASC;
    private String searchQuery = "";

    public FileBrowserViewModel(@NonNull Application application) {
        super(application);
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

    public void setGridView(boolean gridView) {
        isGridView.setValue(gridView);
    }

    public void toggleViewMode() {
        Boolean current = isGridView.getValue();
        isGridView.setValue(current == null || !current);
    }

    public void setFilter(FileFilter filter) {
        this.currentFilter = filter;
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
        isLoading.setValue(true);
        currentFolderName.setValue("Shared Media Files");
        currentFolderUri.setValue(null);

        executor.execute(() -> {
            try {
                MediaStoreManager mediaStoreManager = new MediaStoreManager(getApplication());
                List<FileItem> result = new ArrayList<>();

                // Query Images
                result.addAll(mediaStoreManager.queryMediaFiles(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, null, null));
                // Query Video
                result.addAll(mediaStoreManager.queryMediaFiles(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, null, null));
                // Query Audio
                result.addAll(mediaStoreManager.queryMediaFiles(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, null, null));

                synchronized (rawFiles) {
                    rawFiles.clear();
                    rawFiles.addAll(result);
                }

                applyFilterAndSort();
            } catch (Exception e) {
                AppLogger.e(TAG, "Error loading media files", e);
            } finally {
                isLoading.postValue(false);
            }
        });
    }

    public void loadTreeFolder(Uri treeUri) {
        if (treeUri == null) return;
        isLoading.setValue(true);
        currentFolderUri.setValue(treeUri);

        executor.execute(() -> {
            try {
                DocumentFile documentFile = DocumentFile.fromTreeUri(getApplication(), treeUri);
                if (documentFile != null) {
                    currentFolderName.postValue(documentFile.getName() != null ? documentFile.getName() : "Folder");
                    DocumentFile[] docFiles = documentFile.listFiles();
                    List<FileItem> result = new ArrayList<>();

                    for (DocumentFile doc : docFiles) {
                        result.add(new FileItem(
                                doc.getUri().toString(),
                                doc.getName() != null ? doc.getName() : "Unknown",
                                doc.getUri(),
                                treeUri,
                                doc.getUri().getPath(),
                                doc.length(),
                                doc.getType(),
                                doc.lastModified(),
                                doc.isDirectory()
                        ));
                    }

                    synchronized (rawFiles) {
                        rawFiles.clear();
                        rawFiles.addAll(result);
                    }

                    applyFilterAndSort();
                }
            } catch (Exception e) {
                AppLogger.e(TAG, "Error loading tree folder: " + treeUri, e);
            } finally {
                isLoading.postValue(false);
            }
        });
    }

    public void toggleSelection(FileItem item) {
        if (item == null) return;
        item.setSelected(!item.isSelected());

        int count = 0;
        synchronized (rawFiles) {
            for (FileItem f : rawFiles) {
                if (f.isSelected()) count++;
            }
        }

        selectedCount.setValue(count);
        isMultiSelectMode.setValue(count > 0);
        files.setValue(new ArrayList<>(files.getValue() != null ? files.getValue() : new ArrayList<>()));
    }

    public void selectAll(boolean select) {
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
        selectAll(false);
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

            // Sort items
            Collections.sort(filtered, getComparator(currentSort));
            files.postValue(filtered);
        });
    }

    private boolean matchesFilter(FileItem item) {
        if (currentFilter == FileFilter.ALL) return true;
        if (currentFilter == FileFilter.FOLDERS) return item.isDirectory();
        if (item.isDirectory()) return false;

        String mime = item.getMimeType() != null ? item.getMimeType().toLowerCase(Locale.getDefault()) : "";
        String ext = item.getExtension();

        switch (currentFilter) {
            case IMAGES:
                return mime.startsWith("image/");
            case VIDEOS:
                return mime.startsWith("video/");
            case AUDIO:
                return mime.startsWith("audio/");
            case DOCUMENTS:
                return mime.startsWith("text/") || mime.contains("pdf") || mime.contains("word") || mime.contains("excel") || ext.equals("pdf") || ext.equals("txt") || ext.equals("docx") || ext.equals("xlsx");
            case ARCHIVES:
                return mime.contains("zip") || mime.contains("rar") || mime.contains("tar") || ext.equals("zip") || ext.equals("rar") || ext.equals("7z");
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
            // Folders always appear first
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
