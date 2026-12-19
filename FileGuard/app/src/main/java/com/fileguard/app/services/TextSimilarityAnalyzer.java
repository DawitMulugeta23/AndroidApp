package com.fileguard.app.services;

import android.content.Context;
import android.net.Uri;

import com.fileguard.app.utils.AppLogger;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Locale;

/**
 * Text similarity analyzer computing normalized Levenshtein distance on text content.
 */
public class TextSimilarityAnalyzer {

    private static final String TAG = "TextSimilarityAnalyzer";
    private static final int MAX_TEXT_BYTES = 128 * 1024; // Read max 128 KB for text comparison

    public static String readTextSample(Context context, Uri fileUri) {
        if (context == null || fileUri == null) return "";
        StringBuilder sb = new StringBuilder();
        try (InputStream in = context.getContentResolver().openInputStream(fileUri);
             BufferedReader reader = new BufferedReader(new InputStreamReader(in))) {

            if (in == null) return "";
            char[] buffer = new char[4096];
            int read;
            int total = 0;
            while ((read = reader.read(buffer)) != -1 && total < MAX_TEXT_BYTES) {
                sb.append(buffer, 0, read);
                total += read;
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Error reading text sample: " + fileUri, e);
        }
        return sb.toString().trim().replaceAll("\\r\\n|\\r", "\n").toLowerCase(Locale.getDefault());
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
