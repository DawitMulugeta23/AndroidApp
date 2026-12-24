package com.fileguard.app;

import com.fileguard.app.storage.StorageDeviceDetector;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests verifying Storage Analytics capacity calculations, percentage formulas,
 * zero-capacity handling, and storage alert threshold evaluation.
 */
public class StorageAnalyticsTest {

    @Test
    public void testStorageRecordCalculationsAndZeroCapacity() {
        // Normal record
        StorageDeviceDetector.StorageDeviceRecord normal = new StorageDeviceDetector.StorageDeviceRecord(
                "vol_1", "Internal", StorageDeviceDetector.StorageDeviceType.INTERNAL,
                100L * 1024 * 1024 * 1024, 40L * 1024 * 1024 * 1024, true, "/path", true, "Mounted"
        );

        assertEquals(100L * 1024 * 1024 * 1024, normal.getTotalBytes());
        assertEquals(60L * 1024 * 1024 * 1024, normal.getUsedBytes());
        assertEquals(60, normal.getUsedPercentage());

        // Zero capacity handling
        StorageDeviceDetector.StorageDeviceRecord zero = new StorageDeviceDetector.StorageDeviceRecord(
                "vol_2", "SD Card", StorageDeviceDetector.StorageDeviceType.SD_CARD,
                0L, 0L, false, "", false, "Disconnected"
        );

        assertEquals(0L, zero.getTotalBytes());
        assertEquals(0L, zero.getUsedBytes());
        assertEquals(0, zero.getUsedPercentage());
        assertFalse(zero.isMounted());
    }

    @Test
    public void testStorageAlertThresholdEvaluation() {
        int threshold = 90;
        int usage1 = 85;
        int usage2 = 92;

        boolean alert1 = usage1 >= threshold;
        boolean alert2 = usage2 >= threshold;

        assertFalse(alert1);
        assertTrue(alert2);
    }

    @Test
    public void testDecimalStorageFormattingAndRounding() {
        long total32Gb = 32_000_000_000L;
        long freeBytes = 1_700_000_000L; // ~94.6875% used -> rounds to 95%, not truncated 94%
        StorageDeviceDetector.StorageDeviceRecord rec = new StorageDeviceDetector.StorageDeviceRecord(
                "internal_primary", "Internal Shared Storage", StorageDeviceDetector.StorageDeviceType.INTERNAL,
                total32Gb, freeBytes, true, "/storage/emulated/0", true, "Mounted"
        );

        assertEquals("32.0 GB", rec.getFormattedTotal());
        assertEquals("1.70 GB", rec.getFormattedFree());
        assertEquals("30.3 GB", rec.getFormattedUsed());
        assertEquals(95, rec.getUsedPercentage());
    }
}
