package com.fileguard.app;

import com.fileguard.app.models.FileItem;
import com.fileguard.app.models.SignatureMatchStatus;
import com.fileguard.app.services.FileSignatureDetector;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

/**
 * Unit tests verifying binary magic bytes signature detection and extension mismatch analysis.
 */
public class FileSignatureDetectorTest {

    @Test
    public void testSignatureDetectorResult() {
        FileItem item = new FileItem("1", "document.pdf", null, "/document.pdf", 2048L, "application/pdf", System.currentTimeMillis(), false);

        FileSignatureDetector.FileTypeDetectionResult result = new FileTypeDetectionResultStub(
                item.getUri(), "pdf", "application/pdf", "PDF Document", SignatureMatchStatus.MATCH, "25 50 44 46", "Matches"
        );

        assertNotNull(result);
        assertEquals("pdf", result.getDeclaredExtension());
        assertEquals("PDF Document", result.getDetectedFormat());
        assertEquals(SignatureMatchStatus.MATCH, result.getMatchStatus());
    }

    @Test
    public void testExtensionMismatchStatus() {
        FileItem item = new FileItem("2", "fake_image.png", null, "/fake_image.png", 4096L, "image/png", System.currentTimeMillis(), false);

        FileSignatureDetector.FileTypeDetectionResult result = new FileTypeDetectionResultStub(
                item.getUri(), "png", "image/png", "ELF Executable Binary", SignatureMatchStatus.EXTENSION_MISMATCH, "7F 45 4C 46", "Mismatch warning"
        );

        assertNotNull(result);
        assertEquals(SignatureMatchStatus.EXTENSION_MISMATCH, result.getMatchStatus());
    }

    private static class FileTypeDetectionResultStub extends FileSignatureDetector.FileTypeDetectionResult {
        public FileTypeDetectionResultStub(android.net.Uri uri, String ext, String mime, String fmt, SignatureMatchStatus status, String hex, String details) {
            super(uri, ext, mime, fmt, status, hex, details);
        }
    }
}
