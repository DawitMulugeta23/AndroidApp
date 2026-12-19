package com.fileguard.app;

import com.fileguard.app.services.ChecksumManifestService;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

/**
 * Unit tests verifying path traversal prevention and manifest sanitization.
 */
public class ChecksumManifestServiceTest {

    @Test
    public void testPathTraversalSanitization() {
        String raw1 = "../../../etc/passwd";
        String sanitized1 = ChecksumManifestService.sanitizePath(raw1);
        assertFalse(sanitized1.contains(".."));

        String raw2 = "/Documents/sub/../report.pdf";
        String sanitized2 = ChecksumManifestService.sanitizePath(raw2);
        assertFalse(sanitized2.startsWith("/"));
    }

    @Test
    public void testFormatNameAndVersion() {
        assertEquals("FileGuardChecksumManifest", ChecksumManifestService.FORMAT_NAME);
        assertEquals(1, ChecksumManifestService.FORMAT_VERSION);
    }
}
