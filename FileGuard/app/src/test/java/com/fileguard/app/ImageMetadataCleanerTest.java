package com.fileguard.app;

import com.fileguard.app.metadata.ImageMetadataResult;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

/**
 * Unit tests verifying image metadata privacy risk level calculations and inspection logic.
 */
public class ImageMetadataCleanerTest {

    @Test
    public void testHighPrivacyRiskLevelWhenGpsPresent() {
        ImageMetadataResult result = new ImageMetadataResult(
                null, "JPEG", 1920, 1080,
                true, 37.7749, -122.4194, 15.0,
                true, "Google", "Pixel 8", "Android 15",
                true, "2026:12:19 12:00:00", "1/100", "1.8", "100", "4.5mm", 1
        );

        assertNotNull(result);
        assertEquals("HIGH", result.getPrivacyRiskLevel());
    }

    @Test
    public void testMediumPrivacyRiskLevelWhenCameraPresentWithoutGps() {
        ImageMetadataResult result = new ImageMetadataResult(
                null, "JPEG", 1920, 1080,
                false, 0.0, 0.0, 0.0,
                true, "Google", "Pixel 8", "Android 15",
                true, "2026:12:19 12:00:00", "1/100", "1.8", "100", "4.5mm", 1
        );

        assertNotNull(result);
        assertEquals("MEDIUM", result.getPrivacyRiskLevel());
    }

    @Test
    public void testLowPrivacyRiskLevelWhenNoGpsOrCamera() {
        ImageMetadataResult result = new ImageMetadataResult(
                null, "PNG", 1920, 1080,
                false, 0.0, 0.0, 0.0,
                false, "", "", "",
                false, "", "", "", "", "", 1
        );

        assertNotNull(result);
        assertEquals("LOW", result.getPrivacyRiskLevel());
    }
}
