package com.fileguard.app.services;

import android.content.Context;
import android.net.Uri;

import com.fileguard.app.models.FileItem;
import com.fileguard.app.models.SimilarityResult;
import com.fileguard.app.utils.AppLogger;

import java.io.InputStream;

/**
 * Byte-chunk and rolling block similarity analyzer for binary files.
 * Compares content sampling chunks across non-text binary files.
 */
public class BinarySimilarityAnalyzer {

    private static final String TAG = "BinarySimilarityAnalyzer";
    private static final int CHUNK_SIZE = 8192; // 8 KB block sampling

    public static SimilarityResult compareBinaryFiles(Context context, FileItem item1, FileItem item2) {
        if (context == null || item1 == null || item2 == null) {
            return new SimilarityResult(item1, item2, 0.0, "Byte-Chunk Sampling", "Invalid input files");
        }

        if (item1.getSize() <= 0 || item2.getSize() <= 0) {
            return new SimilarityResult(item1, item2, 0.0, "Byte-Chunk Sampling", "Empty file candidate");
        }

        // If file sizes differ by more than 50%, similarity is low
        long maxLen = Math.max(item1.getSize(), item2.getSize());
        long minLen = Math.min(item1.getSize(), item2.getSize());
        if (((double) minLen / maxLen) < 0.5) {
            return new SimilarityResult(item1, item2, ((double) minLen / maxLen) * 50.0, "Byte-Chunk Sampling", "Significant file length variance");
        }

        double score = computeChunkSimilarity(context, item1.getUri(), item2.getUri(), minLen);
        return new SimilarityResult(item1, item2, score, "Byte-Chunk Sampling", "Sampled 8KB block byte matching");
    }

    private static double computeChunkSimilarity(Context context, Uri uri1, Uri uri2, long totalBytesToRead) {
        try (InputStream in1 = context.getContentResolver().openInputStream(uri1);
             InputStream in2 = context.getContentResolver().openInputStream(uri2)) {

            if (in1 == null || in2 == null) return 0.0;

            byte[] buf1 = new byte[CHUNK_SIZE];
            byte[] buf2 = new byte[CHUNK_SIZE];

            long bytesProcessed = 0;
            long matchingBytes = 0;
            int read1, read2;

            while ((read1 = in1.read(buf1)) != -1 && (read2 = in2.read(buf2)) != -1 && bytesProcessed < 1024 * 1024) { // Sample max 1MB
                int limit = Math.min(read1, read2);
                for (int i = 0; i < limit; i++) {
                    if (buf1[i] == buf2[i]) {
                        matchingBytes++;
                    }
                }
                bytesProcessed += limit;
            }

            if (bytesProcessed == 0) return 0.0;
            return ((double) matchingBytes / bytesProcessed) * 100.0;
        } catch (Exception e) {
            AppLogger.e(TAG, "Error computing binary chunk similarity", e);
            return 0.0;
        }
    }
}
