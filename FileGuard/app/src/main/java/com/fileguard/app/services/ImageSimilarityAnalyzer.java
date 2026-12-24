package com.fileguard.app.services;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;

import com.fileguard.app.utils.AppLogger;

import java.io.InputStream;

/**
 * Image similarity analyzer using Difference Hash (dHash) perceptual fingerprinting
 * with two-pass bounds decoding to avoid OutOfMemoryError on large images.
 */
public class ImageSimilarityAnalyzer {

    private static final String TAG = "ImageSimilarityAnalyzer";
    private static final int TARGET_DECODE_DIM = 128;

    public static long generateImageFingerprint(Context context, Uri imageUri) {
        Long boxed = generateImageFingerprintOrNull(context, imageUri);
        return boxed != null ? boxed : 0L;
    }

    /**
     * Returns a boxed 64-bit dHash fingerprint, or null if the image cannot be decoded.
     * Distinguishes a valid 0L hash (uniform/flat image) from decode failure.
     */
    public static Long generateImageFingerprintOrNull(Context context, Uri imageUri) {
        if (context == null || imageUri == null) return null;

        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream boundsIn = context.getContentResolver().openInputStream(imageUri)) {
                if (boundsIn == null) return null;
                BitmapFactory.decodeStream(boundsIn, null, bounds);
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return null;
            }

            int sampleSize = 1;
            int maxDim = Math.max(bounds.outWidth, bounds.outHeight);
            while (maxDim / sampleSize > TARGET_DECODE_DIM) {
                sampleSize *= 2;
            }

            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sampleSize;
            options.inPreferredConfig = Bitmap.Config.RGB_565;

            try (InputStream in = context.getContentResolver().openInputStream(imageUri)) {
                if (in == null) return null;
                Bitmap bitmap = BitmapFactory.decodeStream(in, null, options);
                if (bitmap == null) return null;

                long hash = PerceptualHashEngine.computeDHash(bitmap);
                if (!bitmap.isRecycled()) bitmap.recycle();
                return hash;
            }
        } catch (OutOfMemoryError oom) {
            AppLogger.e(TAG, "Out of memory decoding image fingerprint: " + imageUri, oom);
            return null;
        } catch (Exception e) {
            AppLogger.w(TAG, "Failed to compute image fingerprint: " + imageUri + " (" + e.getClass().getSimpleName() + ")");
            return null;
        }
    }

    public static double compareImageSimilarity(long hash1, long hash2) {
        return PerceptualHashEngine.computeSimilarityPercentage(hash1, hash2);
    }
}
