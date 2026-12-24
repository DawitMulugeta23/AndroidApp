package com.fileguard.app;

import com.fileguard.app.domain.repository.DuplicateRepository;
import com.fileguard.app.models.DuplicateGroup;
import com.fileguard.app.models.FileItem;
import com.fileguard.app.models.ScanConfiguration;
import com.fileguard.app.models.ScanHistoryItem;
import com.fileguard.app.recyclebin.RecycleBinService;
import com.fileguard.app.services.ExactDuplicateDetector;
import com.fileguard.app.services.FileHashService;
import com.fileguard.app.services.PerceptualHashEngine;
import com.fileguard.app.services.SimilarityDetectionService;
import com.fileguard.app.services.TextSimilarityAnalyzer;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Comprehensive unit tests covering exact duplicate detection, partial hashing,
 * caching & stale invalidation, similarity thresholds, configuration validation,
 * cancellation, unreadable/missing files, multi-selection, and Recycle Bin integrity.
 */
public class DuplicateDetectionComprehensiveTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    private File writeBytes(File parent, String name, byte[] content) throws Exception {
        File f = new File(parent, name);
        f.getParentFile().mkdirs();
        try (FileOutputStream out = new FileOutputStream(f)) {
            out.write(content);
        }
        return f;
    }

    private FileItem itemFor(File f, String mime) {
        return new FileItem(
                f.getAbsolutePath(), f.getName(), null, null,
                f.getAbsolutePath(), f.length(), mime, f.lastModified(), false
        );
    }

    private static final class InMemoryDuplicateRepo implements DuplicateRepository {
        final Map<String, String> hashByKey = new HashMap<>();
        final Map<String, Long> sizeByKey = new HashMap<>();
        final Map<String, Long> modByKey = new HashMap<>();
        final AtomicInteger cacheHits = new AtomicInteger(0);
        final AtomicInteger cacheWrites = new AtomicInteger(0);

        @Override
        public void saveScanResults(List<DuplicateGroup> exact, List<DuplicateGroup> similar, int total) {}
        @Override
        public List<DuplicateGroup> getGroupsByType(String groupType) { return Collections.emptyList(); }
        @Override
        public List<ScanHistoryItem> getScanHistory() { return Collections.emptyList(); }
        @Override
        public void clearAllGroups() {}
        @Override
        public void deleteFileRecord(String documentUri) {
            hashByKey.remove(documentUri);
            sizeByKey.remove(documentUri);
            modByKey.remove(documentUri);
        }
        @Override
        public String getCachedHash(String key, long fileSize, long lastModified) {
            String h = hashByKey.get(key);
            if (h != null && Long.valueOf(fileSize).equals(sizeByKey.get(key))
                    && Long.valueOf(lastModified).equals(modByKey.get(key))) {
                cacheHits.incrementAndGet();
                return h;
            }
            return null;
        }
        @Override
        public void cacheFileHash(String key, String name, String mime, String ext, long size, String hash, long mod) {
            hashByKey.put(key, hash);
            sizeByKey.put(key, size);
            modByKey.put(key, mod);
            cacheWrites.incrementAndGet();
        }
    }

    // 1. Identical files with different filenames
    @Test
    public void testIdenticalFilesDifferentFilenames() throws Exception {
        byte[] data = "FileGuard duplicate test content — identical payload!".getBytes(StandardCharsets.UTF_8);
        File a = writeBytes(tempFolder.getRoot(), "alpha.txt", data);
        File b = writeBytes(tempFolder.getRoot(), "beta.bin", data);

        List<DuplicateGroup> groups = ExactDuplicateDetector.detectExactDuplicates(
                null, new InMemoryDuplicateRepo(),
                Arrays.asList(itemFor(a, "text/plain"), itemFor(b, "application/octet-stream")),
                0L, Long.MAX_VALUE, new AtomicBoolean(false), null
        );
        assertEquals(1, groups.size());
        assertEquals("EXACT", groups.get(0).getGroupType());
        assertEquals("SHA-256", groups.get(0).getComparisonMethod());
        assertEquals(2, groups.get(0).getFiles().size());
        assertEquals(data.length, groups.get(0).getReclaimableBytes());
    }

    // 2. Identical files in different directories
    @Test
    public void testIdenticalFilesDifferentDirectories() throws Exception {
        byte[] data = "Cross-directory identical content 1234567890".getBytes(StandardCharsets.UTF_8);
        File d1 = new File(tempFolder.getRoot(), "dirA/sub1");
        File d2 = new File(tempFolder.getRoot(), "dirB/sub2");
        File a = writeBytes(d1, "doc.txt", data);
        File b = writeBytes(d2, "doc.txt", data);

        List<DuplicateGroup> groups = ExactDuplicateDetector.detectExactDuplicates(
                null, null,
                Arrays.asList(itemFor(a, "text/plain"), itemFor(b, "text/plain")),
                0L, Long.MAX_VALUE, new AtomicBoolean(false), null
        );
        assertEquals(1, groups.size());
        assertEquals(2, groups.get(0).getFiles().size());
    }

    // 3. Same filename & same size but different content MUST NOT be duplicates
    @Test
    public void testSameFilenameDifferentContentNotDuplicate() throws Exception {
        File d1 = new File(tempFolder.getRoot(), "one");
        File d2 = new File(tempFolder.getRoot(), "two");
        File a = writeBytes(d1, "report.txt", "AAAAAA_CONTENT".getBytes(StandardCharsets.UTF_8));
        File b = writeBytes(d2, "report.txt", "BBBBBB_CONTENT".getBytes(StandardCharsets.UTF_8));

        List<DuplicateGroup> groups = ExactDuplicateDetector.detectExactDuplicates(
                null, null,
                Arrays.asList(itemFor(a, "text/plain"), itemFor(b, "text/plain")),
                0L, Long.MAX_VALUE, new AtomicBoolean(false), null
        );
        assertTrue(groups.isEmpty());
    }

    // 4. Different sizes pruned before hashing
    @Test
    public void testDifferentSizesNeverExactDuplicates() throws Exception {
        File a = writeBytes(tempFolder.getRoot(), "small.txt", "hello".getBytes(StandardCharsets.UTF_8));
        File b = writeBytes(tempFolder.getRoot(), "larger.txt", "hello world!".getBytes(StandardCharsets.UTF_8));

        InMemoryDuplicateRepo repo = new InMemoryDuplicateRepo();
        List<DuplicateGroup> groups = ExactDuplicateDetector.detectExactDuplicates(
                null, repo,
                Arrays.asList(itemFor(a, "text/plain"), itemFor(b, "text/plain")),
                0L, Long.MAX_VALUE, new AtomicBoolean(false), null
        );
        assertTrue(groups.isEmpty());
        assertEquals(0, repo.cacheWrites.get());
    }

    // 5. Large files (2 MB) — identical & non-identical with differing middle byte
    @Test
    public void testLargeFilesStreamingAndPartialSignature() throws Exception {
        int size = 2 * 1024 * 1024;
        byte[] bufA = new byte[size];
        byte[] bufB = new byte[size];
        byte[] bufC = new byte[size];
        for (int i = 0; i < size; i++) {
            byte val = (byte) (i % 251);
            bufA[i] = val;
            bufB[i] = val;
            bufC[i] = val;
        }
        bufC[size / 2] ^= 0x55; // Same size, same head/tail, different middle!

        File a = writeBytes(tempFolder.getRoot(), "big_a.bin", bufA);
        File b = writeBytes(tempFolder.getRoot(), "big_b.bin", bufB);
        File c = writeBytes(tempFolder.getRoot(), "big_c.bin", bufC);

        List<DuplicateGroup> groups = ExactDuplicateDetector.detectExactDuplicates(
                null, null,
                Arrays.asList(itemFor(a, "application/octet-stream"), itemFor(b, "application/octet-stream"), itemFor(c, "application/octet-stream")),
                0L, Long.MAX_VALUE, new AtomicBoolean(false), null
        );
        assertEquals(1, groups.size());
        assertEquals(2, groups.get(0).getFiles().size());
        assertFalse(groups.get(0).getFiles().stream().anyMatch(fi -> fi.getName().equals("big_c.bin")));
    }

    // 6. Empty files — excluded when minSize > 0, grouped cleanly when minSize == 0
    @Test
    public void testEmptyFilesRespectMinSizeSetting() throws Exception {
        File a = writeBytes(tempFolder.getRoot(), "empty1.txt", new byte[0]);
        File b = writeBytes(tempFolder.getRoot(), "empty2.txt", new byte[0]);
        List<FileItem> items = Arrays.asList(itemFor(a, "text/plain"), itemFor(b, "text/plain"));

        List<DuplicateGroup> excluded = ExactDuplicateDetector.detectExactDuplicates(
                null, null, items, 1024L, Long.MAX_VALUE, new AtomicBoolean(false), null);
        assertTrue(excluded.isEmpty());

        List<DuplicateGroup> included = ExactDuplicateDetector.detectExactDuplicates(
                null, null, items, 0L, Long.MAX_VALUE, new AtomicBoolean(false), null);
        assertEquals(1, included.size());
        assertEquals(2, included.get(0).getFiles().size());
        assertEquals(0L, included.get(0).getReclaimableBytes());
    }

    // 7 & 8. Similar text detection & threshold behavior
    @Test
    public void testTextSimilarityAndThreshold() {
        String s1 = "FileGuard protects personal files using strong authenticated AES-256-GCM encryption on Android.";
        String s2 = "FileGuard protects personal files using strong authenticated AES-256-GCM encryption on android!";
        String s3 = "Completely unrelated recipe for chocolate chip cookies with butter and sugar.";

        double simClose = TextSimilarityAnalyzer.computeTextSimilarity(s1, s2);
        double simDiff = TextSimilarityAnalyzer.computeTextSimilarity(s1, s3);

        assertTrue(simClose >= 95.0 && simClose < 100.0);
        assertTrue(simDiff < 50.0);
        assertTrue(TextSimilarityAnalyzer.canMeetThresholdByLength(s1, s2, 90.0));
        assertFalse(TextSimilarityAnalyzer.canMeetThresholdByLength("short", s3, 80.0));

        Set<Integer> t1 = TextSimilarityAnalyzer.buildTrigramSet(s1.toLowerCase());
        Set<Integer> t2 = TextSimilarityAnalyzer.buildTrigramSet(s2.toLowerCase());
        assertTrue(!t1.isEmpty() && !t2.isEmpty());
    }

    // 9, 10, 11, 12. ScanConfiguration validation & bounds
    @Test
    public void testScanConfigurationValidation() {
        ScanConfiguration cfg = new ScanConfiguration();
        assertEquals("", cfg.validate());

        // Exact disabled, similarity enabled -> valid
        cfg.setEnableExactScan(false);
        cfg.setEnableSimilarityScan(true);
        assertEquals("", cfg.validate());

        // Similarity disabled, exact enabled -> valid
        cfg.setEnableExactScan(true);
        cfg.setEnableSimilarityScan(false);
        assertEquals("", cfg.validate());

        // Both disabled -> invalid
        cfg.setEnableExactScan(false);
        cfg.setEnableSimilarityScan(false);
        assertFalse(cfg.validate().isEmpty());

        // Both enabled, invalid max < min -> invalid
        cfg.setEnableExactScan(true);
        cfg.setEnableSimilarityScan(true);
        cfg.setMinSizeBytes(10 * 1024);
        cfg.setMaxSizeBytes(2 * 1024);
        assertFalse(cfg.validate().isEmpty());

        // Valid size range
        cfg.setMaxSizeBytes(1024 * 1024);
        assertEquals("", cfg.validate());
    }

    // 13 & 14. Missing / disappeared files do not crash scan
    @Test
    public void testMissingAndDisappearedFilesHandledSafely() throws Exception {
        byte[] data = "Persistent duplicate content value".getBytes(StandardCharsets.UTF_8);
        File a = writeBytes(tempFolder.getRoot(), "keep1.txt", data);
        File b = writeBytes(tempFolder.getRoot(), "keep2.txt", data);
        File gone = new File(tempFolder.getRoot(), "deleted_before_hash.txt");

        List<FileItem> items = Arrays.asList(
                itemFor(a, "text/plain"),
                itemFor(b, "text/plain"),
                new FileItem("gone", "deleted_before_hash.txt", null, null,
                        gone.getAbsolutePath(), data.length, "text/plain", System.currentTimeMillis(), false)
        );
        List<DuplicateGroup> groups = ExactDuplicateDetector.detectExactDuplicates(
                null, null, items, 0L, Long.MAX_VALUE, new AtomicBoolean(false), null);
        assertEquals(1, groups.size());
        assertEquals(2, groups.get(0).getFiles().size());
    }

    // 15. Cancellation stops processing cleanly
    @Test
    public void testCancellationStopsExactDetection() throws Exception {
        byte[] data = "Cancellation test payload 9876543210".getBytes(StandardCharsets.UTF_8);
        File a = writeBytes(tempFolder.getRoot(), "c1.txt", data);
        File b = writeBytes(tempFolder.getRoot(), "c2.txt", data);

        AtomicBoolean cancelled = new AtomicBoolean(true);
        List<DuplicateGroup> groups = ExactDuplicateDetector.detectExactDuplicates(
                null, null,
                Arrays.asList(itemFor(a, "text/plain"), itemFor(b, "text/plain")),
                0L, Long.MAX_VALUE, cancelled, null
        );
        assertTrue(groups.isEmpty());
    }

    // 16 & 17. Grouping deduplicates same physical path & supports multi-selection while keeping 1 copy
    @Test
    public void testDuplicatePathDeduplicationAndMultiSelection() throws Exception {
        byte[] data = "Unique content checked twice".getBytes(StandardCharsets.UTF_8);
        File a = writeBytes(tempFolder.getRoot(), "single.txt", data);
        FileItem ref1 = itemFor(a, "text/plain");
        FileItem ref2 = itemFor(a, "text/plain");

        List<DuplicateGroup> selfCheck = ExactDuplicateDetector.detectExactDuplicates(
                null, null, Arrays.asList(ref1, ref2), 0L, Long.MAX_VALUE, new AtomicBoolean(false), null);
        assertTrue("Same physical file must never duplicate itself", selfCheck.isEmpty());

        File b = writeBytes(tempFolder.getRoot(), "copy1.txt", data);
        File c = writeBytes(tempFolder.getRoot(), "copy2.txt", data);
        List<DuplicateGroup> groups = ExactDuplicateDetector.detectExactDuplicates(
                null, null, Arrays.asList(ref1, itemFor(b, "text/plain"), itemFor(c, "text/plain")),
                0L, Long.MAX_VALUE, new AtomicBoolean(false), null);
        assertEquals(1, groups.size());
        List<FileItem> files = groups.get(0).getFiles();
        assertEquals(3, files.size());

        // Select extra copies (indices 1..n-1), preserve index 0
        for (int i = 0; i < files.size(); i++) files.get(i).setSelected(i > 0);
        long selectedCount = files.stream().filter(FileItem::isSelected).count();
        assertEquals(2, selectedCount);
        assertFalse(files.get(0).isSelected());
    }

    // 18. Recycle Bin verified copy-and-delete preserves exact content and removes original
    @Test
    public void testRecycleBinVerifiedCopyDelete() throws Exception {
        byte[] data = "Important backup copy verified via SHA-256!".getBytes(StandardCharsets.UTF_8);
        File src = writeBytes(tempFolder.getRoot(), "dup_to_recycle.txt", data);
        File binDir = tempFolder.newFolder("recycle_bin");

        String originalHash = FileHashService.calculateSHA256(src, null);
        RecycleBinService.RecycleResult res = RecycleBinService.moveLocalFileToRecycleDir(src, binDir);

        assertTrue(res.isSuccess());
        assertFalse("Original should be removed only after verified copy", src.exists());
        assertNotNull(res.getRecycledFile());
        assertTrue(res.getRecycledFile().exists());
        assertEquals(originalHash, FileHashService.calculateSHA256(res.getRecycledFile(), null));
    }

    // 19 & 20. Hash cache hit & stale cache invalidation on modification
    @Test
    public void testHashCacheReuseAndStaleInvalidation() throws Exception {
        File f = writeBytes(tempFolder.getRoot(), "cached.txt", "Initial content v1".getBytes(StandardCharsets.UTF_8));
        InMemoryDuplicateRepo repo = new InMemoryDuplicateRepo();
        FileItem item = itemFor(f, "text/plain");

        String h1 = FileHashService.getOrCalculateSHA256(null, repo, item, null);
        assertNotNull(h1);
        assertEquals(0, repo.cacheHits.get());
        assertEquals(1, repo.cacheWrites.get());

        // Second lookup with unchanged size & lastModified hits cache
        String h2 = FileHashService.getOrCalculateSHA256(null, repo, item, null);
        assertEquals(h1, h2);
        assertEquals(1, repo.cacheHits.get());

        // Modify file -> cache MUST invalidate and recompute a different digest
        writeBytes(tempFolder.getRoot(), "cached.txt", "Modified content v2 with different length!".getBytes(StandardCharsets.UTF_8));
        FileItem modifiedItem = itemFor(f, "text/plain");
        String h3 = FileHashService.getOrCalculateSHA256(null, repo, modifiedItem, null);
        assertNotEquals(h1, h3);
        assertEquals(2, repo.cacheWrites.get());
    }

    // Extra: Perceptual hash flat image 0L handling & similarity check
    @Test
    public void testPerceptualHashZeroHandledAsValid() {
        double simZero = PerceptualHashEngine.computeSimilarityPercentage(0L, 0L);
        assertEquals(100.0, simZero, 0.001);
        double simOneBit = PerceptualHashEngine.computeSimilarityPercentage(0L, 1L);
        assertEquals((63.0 / 64.0) * 100.0, simOneBit, 0.001);
    }

    // Extra: SimilarityDetectionService excludes unsupported binary files honestly
    @Test
    public void testSimilarityServiceTracksUnsupportedTypes() throws Exception {
        File pdf = writeBytes(tempFolder.getRoot(), "manual.pdf", "%PDF-1.4 fake".getBytes(StandardCharsets.UTF_8));
        File bin = writeBytes(tempFolder.getRoot(), "data.fgenc", new byte[]{0x46, 0x47, 0x45, 0x4E, 0x43});

        SimilarityDetectionService.SimilarityScanOutput out =
                SimilarityDetectionService.detectSimilarFilesWithStats(
                        null,
                        Arrays.asList(itemFor(pdf, "application/pdf"), itemFor(bin, "application/octet-stream")),
                        90.0, Collections.emptyMap(), new AtomicBoolean(false), null
                );
        assertTrue(out.getGroups().isEmpty());
        assertEquals(2, out.getUnsupportedCount());
    }
}
