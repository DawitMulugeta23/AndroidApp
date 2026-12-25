package com.fileguard.app;

import com.fileguard.app.services.DashboardStatsCalculator;
import com.fileguard.app.services.DashboardStatsCalculator.HomeCategory;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests verifying Home dashboard statistics and category classification rules.
 */
public class DashboardStatsCalculatorTest {

    @Test
    public void testCategoryClassificationByMimeAndExtension() {
        // Images (including null/octet-stream mime & SVG)
        assertEquals(HomeCategory.IMAGE, DashboardStatsCalculator.classifyCategory("photo.JPG", "application/octet-stream"));
        assertEquals(HomeCategory.IMAGE, DashboardStatsCalculator.classifyCategory("icon.svg", "image/svg+xml"));
        assertEquals(HomeCategory.IMAGE, DashboardStatsCalculator.classifyCategory("pic", "image/webp"));
        assertEquals(HomeCategory.IMAGE, DashboardStatsCalculator.classifyCategory("raw_shot.dng", null));

        // Audio
        assertEquals(HomeCategory.AUDIO, DashboardStatsCalculator.classifyCategory("song.mp3", null));
        assertEquals(HomeCategory.AUDIO, DashboardStatsCalculator.classifyCategory("voice.opus", "application/octet-stream"));
        assertEquals(HomeCategory.AUDIO, DashboardStatsCalculator.classifyCategory("track", "audio/flac"));

        // Documents (MIME + extensions previously missed by SQL LIKE query)
        assertEquals(HomeCategory.DOCUMENT, DashboardStatsCalculator.classifyCategory("report.pdf", "application/pdf"));
        assertEquals(HomeCategory.DOCUMENT, DashboardStatsCalculator.classifyCategory("notes.txt", "text/plain"));
        assertEquals(HomeCategory.DOCUMENT, DashboardStatsCalculator.classifyCategory("readme.md", null));
        assertEquals(HomeCategory.DOCUMENT, DashboardStatsCalculator.classifyCategory("data.csv", "application/octet-stream"));
        assertEquals(HomeCategory.DOCUMENT, DashboardStatsCalculator.classifyCategory("slides.pptx", null));
        assertEquals(HomeCategory.DOCUMENT, DashboardStatsCalculator.classifyCategory("config.json", "application/octet-stream"));
        assertEquals(HomeCategory.DOCUMENT, DashboardStatsCalculator.classifyCategory("book.epub", null));

        // Other (videos, archives, apks, encrypted files, unknown)
        assertEquals(HomeCategory.OTHER, DashboardStatsCalculator.classifyCategory("movie.mp4", "video/mp4"));
        assertEquals(HomeCategory.OTHER, DashboardStatsCalculator.classifyCategory("backup.zip", "application/zip"));
        assertEquals(HomeCategory.OTHER, DashboardStatsCalculator.classifyCategory("app.apk", "application/vnd.android.package-archive"));
        assertEquals(HomeCategory.OTHER, DashboardStatsCalculator.classifyCategory("secret.fgenc", "application/octet-stream"));
        assertEquals(HomeCategory.OTHER, DashboardStatsCalculator.classifyCategory("noext", null));
    }

    @Test
    public void testApkWithVndMimeIsOtherNotDocument() {
        // Note: application/vnd.android.package-archive must NOT match "document"
        assertEquals(HomeCategory.OTHER,
                DashboardStatsCalculator.classifyCategory("installer.apk", "application/vnd.android.package-archive"));
    }

    @Test
    public void testRestrictedOrTrashPaths() {
        assertTrue(DashboardStatsCalculator.isRestrictedOrTrashPath("/storage/emulated/0/Android/data"));
        assertTrue(DashboardStatsCalculator.isRestrictedOrTrashPath("/storage/emulated/0/Android/data/com.foo/files/a.txt"));
        assertTrue(DashboardStatsCalculator.isRestrictedOrTrashPath("/storage/emulated/0/Android/obb/game"));
        assertTrue(DashboardStatsCalculator.isRestrictedOrTrashPath("/storage/emulated/0/DCIM/.trash-123/photo.jpg"));
        assertFalse(DashboardStatsCalculator.isRestrictedOrTrashPath("/storage/emulated/0/Documents/report.pdf"));
        assertFalse(DashboardStatsCalculator.isRestrictedOrTrashPath("/storage/emulated/0/Download/song.mp3"));
    }

    @Test
    public void testCountExactDuplicateCopies() {
        // Group of 2 -> 1 duplicate copy, group of 4 -> 3 duplicate copies, group of 1 or 0 -> ignored
        assertEquals(4, DashboardStatsCalculator.countExactDuplicateCopies(Arrays.asList(2, 4, 1, 0)));
        assertEquals(0, DashboardStatsCalculator.countExactDuplicateCopies(Collections.singletonList(1)));
        assertEquals(0, DashboardStatsCalculator.countExactDuplicateCopies(null));
    }

    @Test
    public void testCountUniqueSimilarFiles() {
        List<List<String>> groups = Arrays.asList(
                Arrays.asList("path:/a.jpg", "path:/b.jpg"),
                Arrays.asList("path:/b.jpg", "path:/c.jpg"),
                Collections.singletonList("path:/solo.jpg") // ignored (< 2 files)
        );
        assertEquals(3, DashboardStatsCalculator.countUniqueSimilarFiles(groups));
        assertEquals(0, DashboardStatsCalculator.countUniqueSimilarFiles(null));
    }

    @Test
    public void testLockedEntryActiveCheck() {
        assertTrue(DashboardStatsCalculator.isLockedEntryActive("", false));
        assertTrue(DashboardStatsCalculator.isLockedEntryActive(null, false));
        assertTrue(DashboardStatsCalculator.isLockedEntryActive("/data/app/physical_vault/uuid", true));
        assertFalse(DashboardStatsCalculator.isLockedEntryActive("/data/app/physical_vault/missing", false));
    }
}
