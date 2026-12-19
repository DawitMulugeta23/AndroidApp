package com.fileguard.app;

import com.fileguard.app.services.PerceptualHashEngine;
import com.fileguard.app.services.TextSimilarityAnalyzer;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests verifying text similarity Levenshtein distance and perceptual hash hamming distance calculations.
 */
public class SimilarityDetectorTest {

    @Test
    public void testIdenticalText100PercentSimilarity() {
        String text1 = "hello world fileguard security";
        String text2 = "hello world fileguard security";
        double sim = TextSimilarityAnalyzer.computeTextSimilarity(text1, text2);
        assertEquals(100.0, sim, 0.001);
    }

    @Test
    public void testSlightlyModifiedTextSimilarity() {
        String text1 = "The quick brown fox jumps over the lazy dog";
        String text2 = "The quick brown fox jumps over a lazy dog";
        double sim = TextSimilarityAnalyzer.computeTextSimilarity(text1, text2);
        assertTrue(sim > 90.0);
    }

    @Test
    public void testPerceptualHashIdenticalHashes() {
        long hash1 = 0x123456789ABCDEF0L;
        long hash2 = 0x123456789ABCDEF0L;
        double sim = PerceptualHashEngine.computeSimilarityPercentage(hash1, hash2);
        assertEquals(100.0, sim, 0.001);
    }

    @Test
    public void testPerceptualHashHammingDistance() {
        long hash1 = 0x0L;
        long hash2 = 0xFL; // 4 bits set
        int distance = PerceptualHashEngine.computeHammingDistance(hash1, hash2);
        assertEquals(4, distance);
    }
}
