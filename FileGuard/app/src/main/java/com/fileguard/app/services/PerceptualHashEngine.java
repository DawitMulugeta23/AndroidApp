package com.fileguard.app.services;

import android.graphics.Bitmap;
import android.graphics.Color;

/**
 * Difference Hash (dHash) perceptual image fingerprinting engine.
 * Downsamples image to 9x8 grayscale and computes 64-bit gradient fingerprint.
 */
public class PerceptualHashEngine {

    public static long computeDHash(Bitmap bitmap) {
        if (bitmap == null) return 0L;

        // 1. Resize to 9x8 pixels
        Bitmap resized = Bitmap.createScaledBitmap(bitmap, 9, 8, true);
        long hash = 0L;

        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 8; x++) {
                int pixelLeft = resized.getPixel(x, y);
                int pixelRight = resized.getPixel(x + 1, y);

                int grayLeft = toGrayscale(pixelLeft);
                int grayRight = toGrayscale(pixelRight);

                if (grayLeft > grayRight) {
                    hash |= (1L << (y * 8 + x));
                }
            }
        }

        if (resized != bitmap && !resized.isRecycled()) {
            resized.recycle();
        }

        return hash;
    }

    public static int computeHammingDistance(long hash1, long hash2) {
        return Long.bitCount(hash1 ^ hash2);
    }

    public static double computeSimilarityPercentage(long hash1, long hash2) {
        int distance = computeHammingDistance(hash1, hash2);
        return ((64.0 - distance) / 64.0) * 100.0;
    }

    private static int toGrayscale(int color) {
        int r = Color.red(color);
        int g = Color.green(color);
        int b = Color.blue(color);
        return (int) (0.299 * r + 0.587 * g + 0.114 * b);
    }
}
