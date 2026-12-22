package com.fileguard.app.services;

import android.content.Context;
import android.net.Uri;

import com.fileguard.app.utils.AppLogger;

import java.io.InputStream;
import java.util.Locale;

/**
 * Text similarity analyzer computing normalized edit similarity (Levenshtein distance) on text content.
 * Normalizes line endings (\r\n and \r to \n), trims whitespace, and rejects binary files.
 */
public class TextSimilarityAnalyzer {

    private static final String TAG = "TextSimilarityAnalyzer";
    private static final int MAX_TEXT_BYTES = 128 * 1024; // Read max 128 KB for comparison

    public static boolean isTextFile(Context context, Uri fileUri) {
        if (context == null || fileUri == null) return false;
        try (InputStream in = context.getContentResolver().openInputStream(fileUri)) {
            if (in == null) return false;
            byte[] sample = new byte[1024];
            int read = in.read(sample);
            if (read <= 0) return true; // empty file can be text

            int nullCount = 0;
            for (int i = 0; i < read; i++) {
                if (sample[i] == 0) nullCount++;
            }
            // If more than 1% of bytes are null bytes, treat as binary
            return nullCount == 0;
        } catch (Exception e) {
            return false;
        }
    }

    public static String readAndNormalizeText(Context context, Uri fileUri) {
        if (context == null || fileUri == null) return "";
        if (!isTextFile(context, fileUri)) return "";

        StringBuilder sb = new StringBuilder();
        try (InputStream in = context.getContentResolver().openInputStream(fileUri)) {
            if (in == null) return "";
            byte[] buffer = new byte[4096];
            int read;
            int total = 0;
            while ((read = in.read(buffer)) != -1 && total < MAX_TEXT_BYTES) {
                sb.append(new String(buffer, 0, read, "UTF-8"));
                total += read;
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Error reading text sample: " + fileUri, e);
        }

        // 1. Normalize line endings (\r\n and \r to \n)
        String text = sb.toString().replaceAll("\r\n|\r", "\n");

        // 2. Normalize whitespace and lower-case
        return text.trim().toLowerCase(Locale.getDefault());
    }

    public static double computeTextSimilarity(String text1, String text2) {
        if (text1 == null || text2 == null) return 0.0;
        if (text1.equalsIgnoreCase(text2)) return 100.0;
        if (text1.isEmpty() || text2.isEmpty()) return 0.0;

        int distance = computeLevenshteinDistance(text1, text2);
        int maxLength = Math.max(text1.length(), text2.length());
        if (maxLength == 0) return 100.0;

        return ((double) (maxLength - distance) / maxLength) * 100.0;
    }

    private static int computeLevenshteinDistance(String s1, String s2) {
        int len1 = Math.min(s1.length(), 2000); // Truncate limit for performance
        int len2 = Math.min(s2.length(), 2000);

        int[] cost = new int[len2 + 1];
        int[] newCost = new int[len2 + 1];

        for (int i = 0; i <= len2; i++) cost[i] = i;

        for (int i = 1; i <= len1; i++) {
            newCost[0] = i;
            for (int j = 1; j <= len2; j++) {
                int match = (s1.charAt(i - 1) == s2.charAt(j - 1)) ? 0 : 1;
                int costReplace = cost[j - 1] + match;
                int costInsert = cost[j] + 1;
                int costDelete = newCost[j - 1] + 1;
                newCost[j] = Math.min(Math.min(costInsert, costDelete), costReplace);
            }
            int[] swap = cost;
            cost = newCost;
            newCost = swap;
        }
        return cost[len2];
    }
}
