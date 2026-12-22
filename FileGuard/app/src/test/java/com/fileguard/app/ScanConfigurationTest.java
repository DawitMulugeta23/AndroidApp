package com.fileguard.app;

import com.fileguard.app.models.ScanConfiguration;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests verifying scan configuration threshold clamping and options bounds.
 */
public class ScanConfigurationTest {

    @Test
    public void testDefaultThresholdIs90Percent() {
        ScanConfiguration config = new ScanConfiguration();
        assertEquals(90.0, config.getSimilarityThreshold(), 0.001);
    }

    @Test
    public void testThresholdClampingLowerBound() {
        ScanConfiguration config = new ScanConfiguration();
        config.setSimilarityThreshold(30.0); // should clamp to 50.0
        assertEquals(50.0, config.getSimilarityThreshold(), 0.001);
    }

    @Test
    public void testThresholdClampingUpperBound() {
        ScanConfiguration config = new ScanConfiguration();
        config.setSimilarityThreshold(120.0); // should clamp to 100.0
        assertEquals(100.0, config.getSimilarityThreshold(), 0.001);
    }

    @Test
    public void testScanTogglesDefaultTrue() {
        ScanConfiguration config = new ScanConfiguration();
        assertTrue(config.isEnableExactScan());
        assertTrue(config.isEnableSimilarityScan());
    }

    @Test
    public void testScanConfigurationCustomization() {
        ScanConfiguration config = new ScanConfiguration();
        config.setEnableExactScan(false);
        config.setEnableSimilarityScan(true);
        config.setSimilarityThreshold(85.0);

        assertFalse(config.isEnableExactScan());
        assertTrue(config.isEnableSimilarityScan());
        assertEquals(85.0, config.getSimilarityThreshold(), 0.001);
    }
}
