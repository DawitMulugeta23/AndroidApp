package com.fileguard.app.services;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;

import com.fileguard.app.utils.AppLogger;

import java.io.InputStream;

/**
 * Image similarity analyzer using Difference Hash (dHash) perceptual fingerprinting.
 */
public class ImageSimilarityAnalyzer {

    private static final String TAG = "ImageSimilarityAnalyzer";

    public static long generateImageFingerprint(Context context, Uri imageUri) {
        if (context == null || imageUri == null) return 0L;

        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = 4; // Downsample for memory efficiency

        try (InputStream in = context.getContentResolver().openInputStream(imageUri)) {
            if (in == null) return 0L;
            Bitmap bitmap = BitmapFactory.decodeStream(in, null, options);
            if (bitmap == null) return 0L;

            long hash = PerceptualHashEngine.computeDHash(bitmap);
            if (!bitmap.isRecycled()) bitmap.recycle();
            return hash;
        } catch (Exception e) {
            AppLogger.e(TAG, "Failed to compute image fingerprint: " + imageUri, e);
            return 0L;
        }
    }

    public static double compareImageSimilarity(long hash1, long hash2) {
        if (hash1 == 0L || hash2 == 0L) return 0.0;
        return PerceptualHashEngine.computeSimilarityPercentage(hash1, hash2);
    }
}
