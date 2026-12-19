package com.fileguard.app.storage;

import java.util.ArrayList;
import java.util.List;

/**
 * Value object encapsulating Android storage permissions state, SAF tree grants,
 * connected devices, indexed file totals, and scan status for the Storage Access Dashboard.
 */
public class StorageAccessDashboardStatus {

    private final String accessMode;
    private final boolean readImagesGranted;
    private final boolean readVideoGranted;
    private final boolean readAudioGranted;
    private final boolean manageExternalStorageGranted;
    private final int persistedSafTreesCount;
    private final List<StorageDeviceDetector.StorageDeviceRecord> connectedDevices;
    private final int indexedFileCount;
    private final int skippedLocationCount;
    private final long lastScanTimestamp;
    private final boolean scanning;

    public StorageAccessDashboardStatus(String accessMode, boolean readImagesGranted,
                                        boolean readVideoGranted, boolean readAudioGranted,
                                        boolean manageExternalStorageGranted, int persistedSafTreesCount,
                                        List<StorageDeviceDetector.StorageDeviceRecord> connectedDevices,
                                        int indexedFileCount, int skippedLocationCount,
                                        long lastScanTimestamp, boolean scanning) {
        this.accessMode = accessMode != null ? accessMode : "Scoped Storage";
        this.readImagesGranted = readImagesGranted;
        this.readVideoGranted = readVideoGranted;
        this.readAudioGranted = readAudioGranted;
        this.manageExternalStorageGranted = manageExternalStorageGranted;
        this.persistedSafTreesCount = persistedSafTreesCount;
        this.connectedDevices = connectedDevices != null ? connectedDevices : new ArrayList<>();
        this.indexedFileCount = indexedFileCount;
        this.skippedLocationCount = skippedLocationCount;
        this.lastScanTimestamp = lastScanTimestamp;
        this.scanning = scanning;
    }

    public String getAccessMode() {
        return accessMode;
    }

    public boolean isReadImagesGranted() {
        return readImagesGranted;
    }

    public boolean isReadVideoGranted() {
        return readVideoGranted;
    }

    public boolean isReadAudioGranted() {
        return readAudioGranted;
    }

    public boolean isManageExternalStorageGranted() {
        return manageExternalStorageGranted;
    }

    public int getPersistedSafTreesCount() {
        return persistedSafTreesCount;
    }

    public List<StorageDeviceDetector.StorageDeviceRecord> getConnectedDevices() {
        return connectedDevices;
    }

    public int getIndexedFileCount() {
        return indexedFileCount;
    }

    public int getSkippedLocationCount() {
        return skippedLocationCount;
    }

    public long getLastScanTimestamp() {
        return lastScanTimestamp;
    }

    public boolean isScanning() {
        return scanning;
    }
}
