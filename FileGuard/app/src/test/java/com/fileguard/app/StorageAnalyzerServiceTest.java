package com.fileguard.app;

import com.fileguard.app.models.DeviceRamInfo;
import com.fileguard.app.models.StorageAnalysisSummary;
import com.fileguard.app.models.StorageCleanupRecommendation;
import com.fileguard.app.storage.StorageStatsHelper;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests verifying Storage Analysis capacity calculations, system RAM Info,
 * health status warnings, and cleanup recommendations.
 */
public class StorageAnalyzerServiceTest {

    @Test
    public void testDeviceRamInfoCalculations() {
        long totalRam = 8L * 1024 * 1024 * 1024; // 8 GB
        long availRam = 2L * 1024 * 1024 * 1024; // 2 GB

        DeviceRamInfo ramInfo = new DeviceRamInfo(totalRam, availRam, false);

        assertNotNull(ramInfo);
        assertEquals(totalRam, ramInfo.getTotalRamBytes());
        assertEquals(availRam, ramInfo.getAvailableRamBytes());
        assertEquals(75, ramInfo.getUsedPercentage());
    }

    @Test
    public void testStorageHealthStatus() {
        StorageStatsHelper.StorageInfo normalInfo = new StorageStatsHelper.StorageInfo(100, 50); // 50%
        StorageAnalysisSummary normalSummary = new StorageAnalysisSummary(normalInfo, null, 0, 0, null, null, 0, 0, null);
        assertEquals("NORMAL", normalSummary.getStorageHealthStatus());

        StorageStatsHelper.StorageInfo warningInfo = new StorageStatsHelper.StorageInfo(100, 15); // 85%
        StorageAnalysisSummary warningSummary = new StorageAnalysisSummary(warningInfo, null, 0, 0, null, null, 0, 0, null);
        assertEquals("WARNING", warningSummary.getStorageHealthStatus());

        StorageStatsHelper.StorageInfo criticalInfo = new StorageStatsHelper.StorageInfo(100, 3); // 97%
        StorageAnalysisSummary criticalSummary = new StorageAnalysisSummary(criticalInfo, null, 0, 0, null, null, 0, 0, null);
        assertEquals("CRITICAL", criticalSummary.getStorageHealthStatus());
    }

    @Test
    public void testCleanupRecommendation() {
        StorageCleanupRecommendation rec = new StorageCleanupRecommendation(
                "DUPLICATES", "Review Duplicates", "Exact duplicates found", 5, 1024 * 1024 * 50L
        );

        assertNotNull(rec);
        assertEquals("DUPLICATES", rec.getType());
        assertEquals(5, rec.getAffectedFileCount());
        assertTrue(rec.getFormattedReclaimableBytes().contains("MB"));
    }
}
