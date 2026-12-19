package com.fileguard.app.viewmodels;

import android.app.Application;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.fileguard.app.models.FileItem;
import com.fileguard.app.storage.MediaStoreManager;
import com.fileguard.app.storage.StorageAccessDashboardStatus;
import com.fileguard.app.storage.StorageAccessManager;
import com.fileguard.app.storage.StorageDeviceDetector;
import com.fileguard.app.utils.AppLogger;
import com.fileguard.app.utils.PermissionManager;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * ViewModel managing Storage Access Dashboard state, device volume detection,
 * storage permission monitoring, and manual file discovery scans.
 */
public class StorageAccessViewModel extends AndroidViewModel {

    private static final String TAG = "StorageAccessViewModel";

    private final MutableLiveData<StorageAccessDashboardStatus> dashboardStatus = new MutableLiveData<>(null);
    private final MutableLiveData<Boolean> isScanning = new MutableLiveData<>(false);
    private final MutableLiveData<String> statusText = new MutableLiveData<>("Ready");

    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    public StorageAccessViewModel(@NonNull Application application) {
        super(application);
    }

    public LiveData<StorageAccessDashboardStatus> getDashboardStatus() {
        return dashboardStatus;
    }

    public LiveData<Boolean> getIsScanning() {
        return isScanning;
    }

    public LiveData<String> getStatusText() {
        return statusText;
    }

    public void loadDashboardStatus() {
        executor.execute(() -> {
            try {
                boolean readImages = PermissionManager.hasPermission(getApplication(), "android.permission.READ_MEDIA_IMAGES");
                boolean readVideo = PermissionManager.hasPermission(getApplication(), "android.permission.READ_MEDIA_VIDEO");
                boolean readAudio = PermissionManager.hasPermission(getApplication(), "android.permission.READ_MEDIA_AUDIO");
                boolean manageStorage = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager();

                StorageAccessManager safManager = new StorageAccessManager(getApplication());
                List<Uri> safTrees = safManager.getPersistedTreeUris();

                List<StorageDeviceDetector.StorageDeviceRecord> devices = StorageDeviceDetector.detectStorageDevices(getApplication());

                MediaStoreManager mediaStoreManager = new MediaStoreManager(getApplication());
                List<FileItem> indexedFiles = mediaStoreManager.queryAllDeviceFiles();

                String accessMode = manageStorage ? "Full Storage Management (All Files)" :
                        "Scoped Storage + MediaStore + SAF Tree Grants";

                StorageAccessDashboardStatus status = new StorageAccessDashboardStatus(
                        accessMode,
                        readImages,
                        readVideo,
                        readAudio,
                        manageStorage,
                        safTrees.size(),
                        devices,
                        indexedFiles.size(),
                        0, // Skipped protected locations count
                        System.currentTimeMillis(),
                        Boolean.TRUE.equals(isScanning.getValue())
                );

                dashboardStatus.postValue(status);

            } catch (Exception e) {
                AppLogger.e(TAG, "Error loading storage dashboard status", e);
            }
        });
    }

    public void triggerManualScan() {
        if (Boolean.TRUE.equals(isScanning.getValue())) return;

        isScanning.setValue(true);
        statusText.setValue("Scanning storage volumes for accessible files...");

        executor.execute(() -> {
            try {
                MediaStoreManager manager = new MediaStoreManager(getApplication());
                List<FileItem> items = manager.queryAllDeviceFiles();
                statusText.postValue("Scan complete (" + items.size() + " files indexed)");
                loadDashboardStatus();
            } catch (Exception e) {
                AppLogger.e(TAG, "Error performing manual scan", e);
                statusText.postValue("Scan Error");
            } finally {
                isScanning.postValue(false);
            }
        });
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        executor.shutdown();
    }
}
