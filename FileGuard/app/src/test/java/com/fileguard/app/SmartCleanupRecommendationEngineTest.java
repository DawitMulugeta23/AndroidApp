package com.fileguard.app;

import com.fileguard.app.cleanup.SmartCleanupRecommendationEngine;
import com.fileguard.app.models.FileItem;
import com.fileguard.app.models.StorageCleanupRecommendation;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests verifying evidence-based smart cleanup recommendations for old files and large files.
 */
public class SmartCleanupRecommendationEngineTest {

    @Test
    public void testOldLargeFileRecommendation() {
        List<FileItem> items = new ArrayList<>();
        long now = System.currentTimeMillis();
        long eightMonthsAgo = now - (240L * 24 * 60 * 60 * 1000);
        long sixtyMB = 60L * 1024 * 1024;

        items.add(new FileItem("1", "old_video.mp4", null, "/movies/old_video.mp4", sixtyMB, "video/mp4", eightMonthsAgo, false));
        items.add(new FileItem("2", "recent_video.mp4", null, "/movies/recent_video.mp4", sixtyMB, "video/mp4", now, false)); // Should be ignored (too new)
        items.add(new FileItem("3", "old_small.txt", null, "/docs/old_small.txt", 1024L, "text/plain", eightMonthsAgo, false)); // Should be ignored (too small)

        List<StorageCleanupRecommendation> recommendations = SmartCleanupRecommendationEngine.generateRecommendations(null, items);

        assertNotNull(recommendations);
        assertEquals(1, recommendations.size());
        assertEquals("OLD_LARGE_FILES", recommendations.get(0).getType());
        assertEquals(1, recommendations.get(0).getAffectedFileCount());
        assertEquals(sixtyMB, recommendations.get(0).getEstimatedReclaimableBytes());
    }

    @Test
    public void testOldDownloadsRecommendation() {
        List<FileItem> items = new ArrayList<>();
        long now = System.currentTimeMillis();
        long eightMonthsAgo = now - (240L * 24 * 60 * 60 * 1000);

        items.add(new FileItem("1", "installer.apk", null, "/Download/installer.apk", 15L * 1024 * 1024, "application/vnd.android.package-archive", eightMonthsAgo, false));
        items.add(new FileItem("2", "recent_download.pdf", null, "/Download/recent_download.pdf", 2L * 1024 * 1024, "application/pdf", now, false)); // Ignored (too new)
        items.add(new FileItem("3", "old_doc.pdf", null, "/Documents/old_doc.pdf", 2L * 1024 * 1024, "application/pdf", eightMonthsAgo, false)); // Ignored (not in Downloads)

        List<StorageCleanupRecommendation> recommendations = SmartCleanupRecommendationEngine.generateRecommendations(null, items);

        assertNotNull(recommendations);
        boolean foundDownloads = false;
        for (StorageCleanupRecommendation rec : recommendations) {
            if ("OLD_DOWNLOADS".equals(rec.getType())) {
                foundDownloads = true;
                assertEquals(1, rec.getAffectedFileCount());
            }
        }
        assertTrue("Expected OLD_DOWNLOADS recommendation", foundDownloads);
    }
}
