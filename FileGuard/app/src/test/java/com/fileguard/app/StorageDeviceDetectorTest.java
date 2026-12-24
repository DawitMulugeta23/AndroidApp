package com.fileguard.app;

import com.fileguard.app.storage.StorageDeviceDetector;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests verifying storage volume record calculations and storage device type classifications.
 */
public class StorageDeviceDetectorTest {

    @Test
    public void testStorageDeviceRecordCalculations() {
        long totalBytes = 64L * 1024 * 1024 * 1024; // 64 GB
        long freeBytes = 16L * 1024 * 1024 * 1024;  // 16 GB

        StorageDeviceDetector.StorageDeviceRecord record = new StorageDeviceDetector.StorageDeviceRecord(
                "vol_sd_01",
                "SanDisk SD Card",
                StorageDeviceDetector.StorageDeviceType.SD_CARD,
                totalBytes,
                freeBytes,
                true,
                "/storage/sdcard1",
                true,
                "Mounted and Accessible"
        );

        assertNotNull(record);
        assertEquals("vol_sd_01", record.getVolumeId());
        assertEquals("SanDisk SD Card", record.getVolumeName());
        assertEquals(StorageDeviceDetector.StorageDeviceType.SD_CARD, record.getDeviceType());
        assertEquals(totalBytes, record.getTotalBytes());
        assertEquals(freeBytes, record.getFreeBytes());
        assertEquals(48L * 1024 * 1024 * 1024, record.getUsedBytes());
        assertEquals(75, record.getUsedPercentage());
        assertTrue(record.isMounted());
    }

    @Test
    public void testStorageDeviceTypeLabels() {
        assertEquals("Internal Storage", StorageDeviceDetector.StorageDeviceType.INTERNAL.getLabel());
        assertEquals("SD Card", StorageDeviceDetector.StorageDeviceType.SD_CARD.getLabel());
        assertEquals("USB OTG Drive", StorageDeviceDetector.StorageDeviceType.USB_OTG.getLabel());
    }

    @Test
    public void testExtractVolumeRootPath() {
        assertEquals(
                "/storage/ABCD-1234",
                StorageDeviceDetector.extractVolumeRootPath("/storage/ABCD-1234/Android/data/com.fileguard.app/files")
        );
        assertEquals(
                "/storage/emulated/0",
                StorageDeviceDetector.extractVolumeRootPath("/storage/emulated/0/Android/obb/com.fileguard.app")
        );
        org.junit.Assert.assertNull(StorageDeviceDetector.extractVolumeRootPath("/storage/ABCD-1234/DCIM"));
        org.junit.Assert.assertNull(StorageDeviceDetector.extractVolumeRootPath(""));
    }

    @Test
    public void testIsVolumeStateMountedIncludesReadOnly() {
        assertTrue(StorageDeviceDetector.isVolumeStateMounted("mounted"));
        assertTrue(StorageDeviceDetector.isVolumeStateMounted("mounted_ro"));
        org.junit.Assert.assertFalse(StorageDeviceDetector.isVolumeStateMounted("unmounted"));
        org.junit.Assert.assertFalse(StorageDeviceDetector.isVolumeStateMounted("removed"));
    }

    @Test
    public void testClassifyExternalVolume() {
        assertEquals(StorageDeviceDetector.StorageDeviceType.USB_OTG, StorageDeviceDetector.classifyExternalVolume("SanDisk USB Drive"));
        assertEquals(StorageDeviceDetector.StorageDeviceType.USB_OTG, StorageDeviceDetector.classifyExternalVolume("OTG Storage"));
        assertEquals(StorageDeviceDetector.StorageDeviceType.SD_CARD, StorageDeviceDetector.classifyExternalVolume("SD card"));
        assertEquals(StorageDeviceDetector.StorageDeviceType.SD_CARD, StorageDeviceDetector.classifyExternalVolume(null));
    }
}
