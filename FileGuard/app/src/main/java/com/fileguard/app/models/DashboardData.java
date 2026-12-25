package com.fileguard.app.models;

import com.fileguard.app.database.entities.FileOperationEntity;
import com.fileguard.app.storage.StorageStatsHelper;

import java.util.List;

/**
 * Data presentation model holding real-time storage info, file statistics,
 * recent activity records, and security status for Dashboard presentation.
 */
public class DashboardData {

    private final StorageStatsHelper.StorageInfo storageInfo;
    private final int indexedFilesCount;
    private final int exactDuplicatesCount;
    private final int similarFilesCount;
    private final int encryptedFilesCount;
    private final List<FileOperationEntity> recentOperations;
    private final boolean isKeyStoreActive;
    private final int documentCount;
    private final int imageCount;
    private final int audioCount;
    private final int otherCount;

    public DashboardData(StorageStatsHelper.StorageInfo storageInfo,
                         int indexedFilesCount,
                         int exactDuplicatesCount,
                         int similarFilesCount,
                         int encryptedFilesCount,
                         List<FileOperationEntity> recentOperations,
                         boolean isKeyStoreActive,
                         int documentCount,
                         int imageCount,
                         int audioCount,
                         int otherCount) {
        this.storageInfo = storageInfo;
        this.indexedFilesCount = indexedFilesCount;
        this.exactDuplicatesCount = exactDuplicatesCount;
        this.similarFilesCount = similarFilesCount;
        this.encryptedFilesCount = encryptedFilesCount;
        this.recentOperations = recentOperations;
        this.isKeyStoreActive = isKeyStoreActive;
        this.documentCount = documentCount;
        this.imageCount = imageCount;
        this.audioCount = audioCount;
        this.otherCount = otherCount;
    }

    public StorageStatsHelper.StorageInfo getStorageInfo() {
        return storageInfo;
    }

    public int getIndexedFilesCount() {
        return indexedFilesCount;
    }

    public int getExactDuplicatesCount() {
        return exactDuplicatesCount;
    }

    public int getSimilarFilesCount() {
        return similarFilesCount;
    }

    public int getEncryptedFilesCount() {
        return encryptedFilesCount;
    }

    public List<FileOperationEntity> getRecentOperations() {
        return recentOperations;
    }

    public boolean isKeyStoreActive() {
        return isKeyStoreActive;
    }

    public int getDocumentCount() { return documentCount; }
    public int getImageCount() { return imageCount; }
    public int getAudioCount() { return audioCount; }
    public int getOtherCount() { return otherCount; }
}
