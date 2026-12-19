package com.fileguard.app.viewmodels;

import android.app.Application;
import android.net.Uri;
import android.provider.MediaStore;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.fileguard.app.metadata.ImageMetadataCleaner;
import com.fileguard.app.metadata.ImageMetadataInspector;
import com.fileguard.app.metadata.ImageMetadataResult;
import com.fileguard.app.models.FileItem;
import com.fileguard.app.sharing.SecureFileSharingService;
import com.fileguard.app.storage.MediaStoreManager;
import com.fileguard.app.utils.AppLogger;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * ViewModel managing Image Metadata Inspection, EXIF Privacy Cleaning, and Secure File Sharing workflows.
 */
public class ImagePrivacyViewModel extends AndroidViewModel {

    private static final String TAG = "ImagePrivacyViewModel";

    private final MutableLiveData<Integer> scannedImagesCount = new MutableLiveData<>(0);
    private final MutableLiveData<Integer> gpsImagesCount = new MutableLiveData<>(0);
    private final MutableLiveData<Integer> cameraImagesCount = new MutableLiveData<>(0);

    private final MutableLiveData<ImageMetadataResult> selectedMetadataResult = new MutableLiveData<>(null);
    private final MutableLiveData<Boolean> isProcessing = new MutableLiveData<>(false);
    private final MutableLiveData<String> statusText = new MutableLiveData<>("Ready");
    private final MutableLiveData<String> errorMessage = new MutableLiveData<>(null);

    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    public ImagePrivacyViewModel(@NonNull Application application) {
        super(application);
    }

    public LiveData<Integer> getScannedImagesCount() {
        return scannedImagesCount;
    }

    public LiveData<Integer> getGpsImagesCount() {
        return gpsImagesCount;
    }

    public LiveData<Integer> getCameraImagesCount() {
        return cameraImagesCount;
    }

    public LiveData<ImageMetadataResult> getSelectedMetadataResult() {
        return selectedMetadataResult;
    }

    public LiveData<Boolean> getIsProcessing() {
        return isProcessing;
    }

    public LiveData<String> getStatusText() {
        return statusText;
    }

    public LiveData<String> getErrorMessage() {
        return errorMessage;
    }

    public void scanAndAnalyzeDeviceImages() {
        if (Boolean.TRUE.equals(isProcessing.getValue())) return;

        isProcessing.setValue(true);
        statusText.setValue("Scanning device images for EXIF metadata...");

        executor.execute(() -> {
            try {
                MediaStoreManager manager = new MediaStoreManager(getApplication());
                List<FileItem> images = manager.queryMediaFiles(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, null, null);

                int gpsCount = 0;
                int camCount = 0;

                for (FileItem img : images) {
                    if (img != null && img.getUri() != null) {
                        ImageMetadataResult result = ImageMetadataInspector.inspectImage(getApplication(), img.getUri());
                        if (result != null) {
                            if (result.hasGps()) gpsCount++;
                            if (result.hasCameraMetadata()) camCount++;
                        }
                    }
                }

                scannedImagesCount.postValue(images.size());
                gpsImagesCount.postValue(gpsCount);
                cameraImagesCount.postValue(camCount);
                statusText.postValue("Image metadata scan complete");

            } catch (Exception e) {
                AppLogger.e(TAG, "Error scanning image metadata", e);
                statusText.postValue("Scan error");
            } finally {
                isProcessing.postValue(false);
            }
        });
    }

    public void inspectImageMetadata(Uri imageUri) {
        if (imageUri == null) return;
        executor.execute(() -> {
            ImageMetadataResult result = ImageMetadataInspector.inspectImage(getApplication(), imageUri);
            selectedMetadataResult.postValue(result);
        });
    }

    public void cleanImageMetadata(Uri sourceUri, Uri destUri, boolean removeGps, boolean removeCamera, boolean removeTimestamp, Runnable onSuccess) {
        if (sourceUri == null || destUri == null) return;

        isProcessing.setValue(true);
        statusText.setValue("Stripping sensitive image metadata...");

        executor.execute(() -> {
            ImageMetadataCleaner.CleaningResult result = ImageMetadataCleaner.cleanMetadata(
                    getApplication(), sourceUri, destUri, removeGps, removeCamera, removeTimestamp
            );

            isProcessing.postValue(false);
            if (result.isSuccess() && result.isVerifiedClean()) {
                statusText.postValue("Image metadata stripped & verified clean");
                if (onSuccess != null) onSuccess.run();
            } else {
                errorMessage.postValue("Failed cleaning image metadata: " + result.getErrorMessage());
            }
        });
    }

    public void shareStandard(Uri fileUri, String mimeType) {
        SecureFileSharingService.shareFileStandard(getApplication(), fileUri, mimeType, "Share File");
    }

    public void shareEncrypted(Uri sourceUri, Uri destFolderUri, char[] password) {
        isProcessing.setValue(true);
        statusText.setValue("Encrypting file before sharing...");

        executor.execute(() -> {
            boolean success = SecureFileSharingService.shareFileEncrypted(getApplication(), sourceUri, destFolderUri, password, "Share Password-Protected File");
            isProcessing.postValue(false);
            if (!success) {
                errorMessage.postValue("Failed to encrypt and share file");
            }
        });
    }

    public void shareCleaned(Uri sourceImageUri, Uri destFolderUri) {
        isProcessing.setValue(true);
        statusText.setValue("Cleaning metadata before sharing image...");

        executor.execute(() -> {
            boolean success = SecureFileSharingService.shareCleanedImage(getApplication(), sourceImageUri, destFolderUri, "Share Cleaned Image");
            isProcessing.postValue(false);
            if (!success) {
                errorMessage.postValue("Failed to clean image metadata and share");
            }
        });
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        executor.shutdown();
    }
}
