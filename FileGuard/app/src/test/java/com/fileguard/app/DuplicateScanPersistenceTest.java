package com.fileguard.app;

import com.fileguard.app.domain.repository.DuplicateRepository;
import com.fileguard.app.models.DuplicateGroup;
import com.fileguard.app.models.FileItem;
import com.fileguard.app.models.ScanHistoryItem;
import com.fileguard.app.repositories.DuplicateRepositoryImpl;
import com.fileguard.app.viewmodels.DuplicateViewModel;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * Unit tests verifying duplicate scan persistence across reload,
 * removal only on confirmed missing/changed files, preservation & marking of
 * unavailable (inaccessible/unmounted) files, and propagation of failed saves.
 */
public class DuplicateScanPersistenceTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void testReloadAfterRestartPreservesGroupsAndTimestamp() {
        InMemoryPersistenceRepo repo = new InMemoryPersistenceRepo();
        FileItem a = fileItem("1", "/storage/emulated/0/a.jpg", 4096);
        FileItem b = fileItem("2", "/storage/emulated/0/b.jpg", 4096);
        DuplicateGroup exact = new DuplicateGroup(10L, "hash1", "EXACT", "SHA-256", 100.0, 100.0,
                Arrays.asList(a, b));
        FileItem c = fileItem("3", "/storage/emulated/0/c.jpg", 8192);
        FileItem d = fileItem("4", "/storage/emulated/0/d.jpg", 8200);
        DuplicateGroup similar = new DuplicateGroup(11L, "sim1", "SIMILAR", "dHash", 90.0, 95.0,
                Arrays.asList(c, d));

        long completedAt = 1766560000000L;
        repo.saveScanWithTimestamp(Collections.singletonList(exact), Collections.singletonList(similar), 4,
                completedAt - 1500L, completedAt);

        // Simulate reopening screen / app restart: revalidate all files as VALID without rescanning
        DuplicateRepositoryImpl.RevalidationResult reval =
                DuplicateRepositoryImpl.revalidateGroupsWithValidator(
                        repo, null, (ctx, item) -> DuplicateRepositoryImpl.FileValidationState.VALID);

        assertFalse(reval.isStaleRemoved());
        assertTrue(reval.getUnavailableUris().isEmpty());
        assertEquals(1, repo.getGroupsByType("EXACT").size());
        assertEquals(1, repo.getGroupsByType("SIMILAR").size());
        assertEquals(2, repo.getGroupsByType("EXACT").get(0).getFiles().size());
        assertEquals(completedAt, repo.getScanHistory().get(0).getScanCompletedAt());
    }

    @Test
    public void testMissingOrChangedFileIsRemovedAndSmallGroupPruned() {
        InMemoryPersistenceRepo repo = new InMemoryPersistenceRepo();
        FileItem a = fileItem("1", "/storage/emulated/0/keep.jpg", 4096);
        FileItem b = fileItem("2", "/storage/emulated/0/deleted.jpg", 4096);
        FileItem c = fileItem("3", "/storage/emulated/0/g2_a.txt", 2048);
        FileItem d = fileItem("4", "/storage/emulated/0/g2_b.txt", 2048);

        DuplicateGroup g1 = new DuplicateGroup(1L, "h1", "EXACT", "SHA-256", 100.0, 100.0,
                new ArrayList<>(Arrays.asList(a, b)));
        DuplicateGroup g2 = new DuplicateGroup(2L, "h2", "EXACT", "SHA-256", 100.0, 100.0,
                new ArrayList<>(Arrays.asList(c, d)));
        repo.saveScanResults(Arrays.asList(g1, g2), Collections.emptyList(), 4);

        DuplicateRepositoryImpl.RevalidationResult reval =
                DuplicateRepositoryImpl.revalidateGroupsWithValidator(repo, null, (ctx, item) ->
                        "/storage/emulated/0/deleted.jpg".equals(item.getPath())
                                ? DuplicateRepositoryImpl.FileValidationState.MISSING_OR_CHANGED
                                : DuplicateRepositoryImpl.FileValidationState.VALID);

        assertTrue(reval.isStaleRemoved());
        assertTrue(reval.getUnavailableUris().isEmpty());
        assertEquals(1, repo.getGroupsByType("EXACT").size());
        assertEquals("h2", repo.getGroupsByType("EXACT").get(0).getGroupHash());
    }

    @Test
    public void testInaccessibleFileIsKeptAndMarkedUnavailable() {
        InMemoryPersistenceRepo repo = new InMemoryPersistenceRepo();
        FileItem a = fileItem("1", "/storage/emulated/0/ok.jpg", 4096);
        FileItem b = fileItem("2", "/storage/SDCARD1/unmounted.jpg", 4096);

        DuplicateGroup g1 = new DuplicateGroup(1L, "h1", "EXACT", "SHA-256", 100.0, 100.0,
                new ArrayList<>(Arrays.asList(a, b)));
        repo.saveScanResults(Collections.singletonList(g1), Collections.emptyList(), 2);

        DuplicateRepositoryImpl.RevalidationResult reval =
                DuplicateRepositoryImpl.revalidateGroupsWithValidator(repo, null, (ctx, item) ->
                        "/storage/SDCARD1/unmounted.jpg".equals(item.getPath())
                                ? DuplicateRepositoryImpl.FileValidationState.UNAVAILABLE
                                : DuplicateRepositoryImpl.FileValidationState.VALID);

        assertFalse(reval.isStaleRemoved());
        Set<String> unavailable = reval.getUnavailableUris();
        assertEquals(1, unavailable.size());
        assertTrue(unavailable.contains("/storage/SDCARD1/unmounted.jpg"));

        // Entry must NOT have been deleted
        List<DuplicateGroup> remaining = repo.getGroupsByType("EXACT");
        assertEquals(1, remaining.size());
        assertEquals(2, remaining.get(0).getFiles().size());

        // Mark UI item unavailable as DuplicateViewModel does
        for (FileItem item : remaining.get(0).getFiles()) {
            if (unavailable.contains(item.getPath())) {
                item.setUnavailable(true);
            }
        }
        assertFalse(remaining.get(0).getFiles().get(0).isUnavailable());
        assertTrue(remaining.get(0).getFiles().get(1).isUnavailable());
    }

    @Test
    public void testFailedSavePropagatesErrorAndPreservesPreviousResults() {
        InMemoryPersistenceRepo repo = new InMemoryPersistenceRepo();
        FileItem a = fileItem("1", "/storage/emulated/0/prev_a.jpg", 1024);
        FileItem b = fileItem("2", "/storage/emulated/0/prev_b.jpg", 1024);
        DuplicateGroup prev = new DuplicateGroup(1L, "prevHash", "EXACT", "SHA-256", 100.0, 100.0,
                new ArrayList<>(Arrays.asList(a, b)));
        repo.saveScanResults(Collections.singletonList(prev), Collections.emptyList(), 2);

        // Simulate SQLite write error on subsequent scan
        repo.failNextSave = true;
        FileItem c = fileItem("3", "/storage/emulated/0/new_a.jpg", 2048);
        FileItem d = fileItem("4", "/storage/emulated/0/new_b.jpg", 2048);
        DuplicateGroup next = new DuplicateGroup(2L, "newHash", "EXACT", "SHA-256", 100.0, 100.0,
                new ArrayList<>(Arrays.asList(c, d)));

        try {
            repo.saveScanResults(Collections.singletonList(next), Collections.emptyList(), 2);
            fail("Expected failed save to throw instead of silently succeeding");
        } catch (IllegalStateException expected) {
            assertTrue(expected.getMessage().contains("Failed to save scan results"));
        }

        // Previous results must remain intact
        List<DuplicateGroup> preserved = repo.getGroupsByType("EXACT");
        assertEquals(1, preserved.size());
        assertEquals("prevHash", preserved.get(0).getGroupHash());
        assertEquals(1, repo.getScanHistory().size());
    }

    @Test
    public void testUnavailableUnselectedFileCannotBeKeptCopy() {
        FileItem keepCandidate = fileItem("1", "/storage/emulated/0/unavail_keeper.jpg", 4096);
        FileItem toRemove = fileItem("2", "/storage/emulated/0/selected_copy.jpg", 4096);
        DuplicateGroup group = new DuplicateGroup(1L, "h1", "EXACT", "SHA-256", 100.0, 100.0,
                Arrays.asList(keepCandidate, toRemove));

        boolean allowed = DuplicateViewModel.hasVerifiedUnselectedKeeper(
                null, group, Collections.singletonList(toRemove), (ctx, item) ->
                        item.getPath().equals(keepCandidate.getPath())
                                ? DuplicateRepositoryImpl.FileValidationState.UNAVAILABLE
                                : DuplicateRepositoryImpl.FileValidationState.VALID);

        assertFalse(allowed);
        assertTrue(keepCandidate.isUnavailable());
    }

    @Test
    public void testMissingUnselectedFileCannotBeKeptCopy() {
        FileItem missingKeeper = fileItem("1", "/storage/emulated/0/missing_keeper.jpg", 4096);
        FileItem toRemove = fileItem("2", "/storage/emulated/0/selected_copy.jpg", 4096);
        DuplicateGroup group = new DuplicateGroup(1L, "h1", "EXACT", "SHA-256", 100.0, 100.0,
                Arrays.asList(missingKeeper, toRemove));

        boolean allowed = DuplicateViewModel.hasVerifiedUnselectedKeeper(
                null, group, Collections.singletonList(toRemove), (ctx, item) ->
                        DuplicateRepositoryImpl.FileValidationState.MISSING_OR_CHANGED);

        assertFalse(allowed);
    }

    @Test
    public void testValidUnselectedFileAllowsRemovalEvenIfAnotherUnselectedIsUnavailable() {
        FileItem unavailableCopy = fileItem("1", "/storage/SDCARD1/unavail.jpg", 4096);
        FileItem validKeeper = fileItem("2", "/storage/emulated/0/valid_keeper.jpg", 4096);
        FileItem toRemove = fileItem("3", "/storage/emulated/0/selected_copy.jpg", 4096);
        DuplicateGroup group = new DuplicateGroup(1L, "h1", "EXACT", "SHA-256", 100.0, 100.0,
                Arrays.asList(unavailableCopy, validKeeper, toRemove));

        boolean allowed = DuplicateViewModel.hasVerifiedUnselectedKeeper(
                null, group, Collections.singletonList(toRemove), (ctx, item) -> {
                    if (item.getPath().equals(unavailableCopy.getPath())) {
                        return DuplicateRepositoryImpl.FileValidationState.UNAVAILABLE;
                    }
                    return DuplicateRepositoryImpl.FileValidationState.VALID;
                });

        assertTrue(allowed);
        assertTrue(unavailableCopy.isUnavailable());
        assertFalse(validKeeper.isUnavailable());
    }

    @Test
    public void testLocalFileWhenAllFilesAccessRevokedIsUnavailableNotMissing() {
        File nonexistentShared = new File("/storage/emulated/0/DCIM/nonexistent_without_permission.jpg");

        // All Files Access revoked on shared storage: File.exists() == false must be UNAVAILABLE
        assertEquals(DuplicateRepositoryImpl.FileValidationState.UNAVAILABLE,
                DuplicateRepositoryImpl.validateLocalFileState(nonexistentShared, 4096, false, true, true));

        // All Files Access granted on shared storage: File.exists() == false is genuinely MISSING_OR_CHANGED
        assertEquals(DuplicateRepositoryImpl.FileValidationState.MISSING_OR_CHANGED,
                DuplicateRepositoryImpl.validateLocalFileState(nonexistentShared, 4096, true, true, true));

        // App-private storage does not need All Files Access: missing is MISSING_OR_CHANGED
        assertEquals(DuplicateRepositoryImpl.FileValidationState.MISSING_OR_CHANGED,
                DuplicateRepositoryImpl.validateLocalFileState(nonexistentShared, 4096, false, false, true));

        // Unmounted volume is always UNAVAILABLE
        assertEquals(DuplicateRepositoryImpl.FileValidationState.UNAVAILABLE,
                DuplicateRepositoryImpl.validateLocalFileState(nonexistentShared, 4096, true, true, false));
    }

    @Test
    public void testExistingReadableLocalFileValidatesSize() throws Exception {
        File f = tempFolder.newFile("real_dup.bin");
        try (FileOutputStream out = new FileOutputStream(f)) {
            out.write(new byte[512]);
        }

        assertEquals(DuplicateRepositoryImpl.FileValidationState.VALID,
                DuplicateRepositoryImpl.validateLocalFileState(f, 512, false, true, true));
        assertEquals(DuplicateRepositoryImpl.FileValidationState.MISSING_OR_CHANGED,
                DuplicateRepositoryImpl.validateLocalFileState(f, 1024, false, true, true));
        assertEquals(DuplicateRepositoryImpl.FileValidationState.UNAVAILABLE,
                DuplicateRepositoryImpl.validateLocalFileState(f, 512, true, true, false));
    }

    private static FileItem fileItem(String id, String path, long size) {
        return new FileItem(id, path.substring(path.lastIndexOf('/') + 1), null, null,
                path, size, "image/jpeg", 1700000000000L, false);
    }

    private static final class InMemoryPersistenceRepo implements DuplicateRepository {
        private final List<DuplicateGroup> exact = new ArrayList<>();
        private final List<DuplicateGroup> similar = new ArrayList<>();
        private final List<ScanHistoryItem> history = new ArrayList<>();
        private final Map<String, String> hashes = new HashMap<>();
        boolean failNextSave = false;

        @Override
        public void saveScanResults(List<DuplicateGroup> exactGroups, List<DuplicateGroup> similarGroups, int totalFilesExamined) {
            long now = System.currentTimeMillis();
            saveScanWithTimestamp(exactGroups, similarGroups, totalFilesExamined, now, now);
        }

        void saveScanWithTimestamp(List<DuplicateGroup> exactGroups, List<DuplicateGroup> similarGroups,
                                   int totalFilesExamined, long startedAt, long completedAt) {
            if (failNextSave) {
                failNextSave = false;
                throw new IllegalStateException("Failed to save scan results: simulated SQLite error");
            }
            exact.clear();
            similar.clear();
            if (exactGroups != null) exact.addAll(exactGroups);
            if (similarGroups != null) similar.addAll(similarGroups);
            history.add(0, new ScanHistoryItem(history.size() + 1L, startedAt, completedAt,
                    "COMPLETED", totalFilesExamined, exact.size(), similar.size(), 0L));
        }

        @Override
        public List<DuplicateGroup> getGroupsByType(String groupType) {
            return "EXACT".equalsIgnoreCase(groupType) ? new ArrayList<>(exact) : new ArrayList<>(similar);
        }

        @Override
        public List<ScanHistoryItem> getScanHistory() {
            return new ArrayList<>(history);
        }

        @Override
        public void clearAllGroups() {
            exact.clear();
            similar.clear();
        }

        @Override
        public void deleteFileRecord(String key) {
            hashes.remove(key);
            pruneFromList(exact, key);
            pruneFromList(similar, key);
        }

        private void pruneFromList(List<DuplicateGroup> list, String key) {
            List<DuplicateGroup> keep = new ArrayList<>();
            for (DuplicateGroup g : list) {
                List<FileItem> remaining = new ArrayList<>();
                for (FileItem item : g.getFiles()) {
                    String itemKey = item.getUri() != null ? item.getUri().toString() : item.getPath();
                    if (!key.equals(itemKey)) {
                        remaining.add(item);
                    }
                }
                if (remaining.size() >= 2) {
                    keep.add(new DuplicateGroup(g.getId(), g.getGroupHash(), g.getGroupType(),
                            g.getComparisonMethod(), g.getSimilarityThreshold(), g.getSimilarityScore(), remaining));
                }
            }
            list.clear();
            list.addAll(keep);
        }

        @Override
        public String getCachedHash(String documentUri, long fileSize, long lastModified) {
            return hashes.get(documentUri);
        }

        @Override
        public void cacheFileHash(String documentUri, String fileName, String mimeType, String extension, long fileSize, String sha256Hash, long lastModified) {
            hashes.put(documentUri, sha256Hash);
        }
    }
}
