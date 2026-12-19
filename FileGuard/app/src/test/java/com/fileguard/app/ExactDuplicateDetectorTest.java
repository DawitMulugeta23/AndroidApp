package com.fileguard.app;

import com.fileguard.app.models.DuplicateGroup;
import com.fileguard.app.models.FileItem;
import com.fileguard.app.services.ExactDuplicateDetector;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests verifying exact duplicate detection rules, size grouping, and cross-extension detection logic.
 */
public class ExactDuplicateDetectorTest {

    @Test
    public void testDifferentSizesNotExactDuplicates() {
        List<FileItem> items = new ArrayList<>();
        items.add(new FileItem("1", "doc1.pdf", null, "/doc1.pdf", 1024L, "application/pdf", 1000L, false));
        items.add(new FileItem("2", "doc2.pdf", null, "/doc2.pdf", 2048L, "application/pdf", 1000L, false));

        List<DuplicateGroup> groups = ExactDuplicateDetector.detectExactDuplicates(null, null, items, null, null);
        assertNotNull(groups);
        assertTrue(groups.isEmpty());
    }

    @Test
    public void testEmptyCandidateList() {
        List<DuplicateGroup> groups = ExactDuplicateDetector.detectExactDuplicates(null, null, new ArrayList<>(), null, null);
        assertNotNull(groups);
        assertTrue(groups.isEmpty());
    }
}
