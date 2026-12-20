package com.fileguard.app;

import com.fileguard.app.models.FileItem;
import com.fileguard.app.organization.FileOrganizationEngine;
import com.fileguard.app.organization.FileOrganizationRule;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

/**
 * Unit tests verifying rule-based file organization filter matching and preview results.
 */
public class FileOrganizationEngineTest {

    @Test
    public void testFileOrganizationRuleMatching() {
        FileOrganizationRule rule = new FileOrganizationRule(
                1, "Organize PDFs", "Documents", "pdf", "PDF Documents", true
        );

        List<FileItem> candidates = new ArrayList<>();
        candidates.add(new FileItem("1", "report.pdf", null, "/report.pdf", 1024L, "application/pdf", System.currentTimeMillis(), false));
        candidates.add(new FileItem("2", "photo.jpg", null, "/photo.jpg", 2048L, "image/jpeg", System.currentTimeMillis(), false));
        candidates.add(new FileItem("3", "notes.pdf", null, "/notes.pdf", 512L, "application/pdf", System.currentTimeMillis(), false));

        FileOrganizationEngine.OrganizationResult result = FileOrganizationEngine.executeRule(null, candidates, rule, null);

        assertNotNull(result);
        assertEquals(2, result.getTotalMatched());
    }
}
