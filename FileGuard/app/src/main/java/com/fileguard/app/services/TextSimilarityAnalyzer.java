package com.fileguard.app.services;

import android.content.Context;
import android.net.Uri;

import com.fileguard.app.utils.AppLogger;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Text similarity analyzer computing normalized edit similarity (Levenshtein distance) on text content.
 * Normalizes line endings (\r\n and \r to \n), trims whitespace, rejects binary files,
 * and provides length-ratio upper-bound pruning plus trigram fingerprinting for fast candidate lookup.
 */
public class TextSimilarityAnalyzer {

    private static final String TAG = "TextSimilarityAnalyzer";
    private static final int MAX_TEXT_BYTES = 128 * 1024; // Read max 128 KB for comparison
    private static final int MAX_COMPARE_CHARS = 2000;

    public static boolean isTextFile(Context context, Uri fileUri) {
        if (fileUri == null) return false;
        try (InputStream in = openStream(context, fileUri)) {
            if (in == null) return false;
            byte[] sample = new byte[1024];
            int read = in.read(sample);
            if (read <= 0) return true; // empty file can be text

            for (int i = 0; i < read; i++) {
                if (sample[i] == 0) return false; // binary null byte detected
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static String readAndNormalizeText(Context context, Uri fileUri) {
        return readAndNormalizeText(context, fileUri, null);
    }

    public static String readAndNormalizeText(Context context, Uri fileUri, AtomicBoolean cancelFlag) {
        if (fileUri == null || (cancelFlag != null && cancelFlag.get())) return "";
        if (!isTextFile(context, fileUri)) return "";

        StringBuilder sb = new StringBuilder();
        try (InputStream in = openStream(context, fileUri)) {
            if (in == null) return "";
            byte[] buffer = new byte[4096];
            int read;
            int total = 0;
            while ((read = in.read(buffer)) != -1 && total < MAX_TEXT_BYTES) {
                if (cancelFlag != null && cancelFlag.get()) return "";
                sb.append(new String(buffer, 0, read, StandardCharsets.UTF_8));
                total += read;
            }
        } catch (Exception e) {
            AppLogger.w(TAG, "Error reading text sample: " + fileUri + " (" + e.getClass().getSimpleName() + ")");
            return "";
        }

        // Normalize line endings (\r\n and \r to \n), trim, and lowercase
        String text = sb.toString().replace("\r\n", "\n").replace('\r', '\n');
        return text.trim().toLowerCase(Locale.getDefault());
    }

    /**
     * Quick upper-bound check: two strings whose length ratio is below threshold
     * can never reach that normalized Levenshtein similarity.
     */
    public static boolean canMeetThresholdByLength(String s1, String s2, double thresholdPercent) {
        if (s1 == null || s2 == null) return false;
        int len1 = Math.min(s1.length(), MAX_COMPARE_CHARS);
        int len2 = Math.min(s2.length(), MAX_COMPARE_CHARS);
        int maxLen = Math.max(len1, len2);
        if (maxLen == 0) return true;
        int minLen = Math.min(len1, len2);
        return ((double) minLen / maxLen) * 100.0 >= thresholdPercent;
    }

    /**
     * Builds a compact set of normalized character 3-gram hashes for fast candidate indexing.
     */
    public static Set<Integer> buildTrigramSet(String normalizedText) {
        Set<Integer> trigrams = new HashSet<>();
        if (normalizedText == null || normalizedText.length() < 3) return trigrams;
        int limit = Math.min(normalizedText.length(), MAX_COMPARE_CHARS);
        for (int i = 0; i <= limit - 3; i++) {
            int hash = (normalizedText.charAt(i) << 16)
                    ^ (normalizedText.charAt(i + 1) << 8)
                    ^ normalizedText.charAt(i + 2);
            trigrams.add(hash);
        }
        return trigrams;
    }

    public static double computeTextSimilarity(String text1, String text2) {
        if (text1 == null || text2 == null) return 0.0;
        if (text1.isEmpty() && text2.isEmpty()) return 100.0;
        if (text1.isEmpty() || text2.isEmpty()) return 0.0;

        String a = text1.length() > MAX_COMPARE_CHARS ? text1.substring(0, MAX_COMPARE_CHARS) : text1;
        String b = text2.length() > MAX_COMPARE_CHARS ? text2.substring(0, MAX_COMPARE_CHARS) : text2;
        if (a.equalsIgnoreCase(b)) {
            if (text1.equalsIgnoreCase(text2)) return 100.0;
            // Prefix matched up to compare limit, reflect length difference honestly
            int maxFull = Math.max(text1.length(), text2.length());
            int minFull = Math.min(text1.length(), text2.length());
            return ((double) minFull / maxFull) * 100.0;
        }

        int distance = computeLevenshteinDistance(a, b);
        int maxLength = Math.max(a.length(), b.length());
        if (maxLength == 0) return 100.0;

        return Math.max(0.0, ((double) (maxLength - distance) / maxLength) * 100.0);
    }

    private static int computeLevenshteinDistance(String s1, String s2) {
        int len1 = s1.length();
        int len2 = s2.length();

        int[] cost = new int[len2 + 1];
        int[] newCost = new int[len2 + 1];

        for (int i = 0; i <= len2; i++) cost[i] = i;

        for (int i = 1; i <= len1; i++) {
            newCost[0] = i;
            char c1 = s1.charAt(i - 1);
            for (int j = 1; j <= len2; j++) {
                int match = (c1 == s2.charAt(j - 1)) ? 0 : 1;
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

    private static InputStream openStream(Context context, Uri fileUri) throws Exception {
        if ("file".equalsIgnoreCase(fileUri.getScheme()) && fileUri.getPath() != null) {
            return new FileInputStream(new File(fileUri.getPath()));
        }
        if (context != null) {
            return context.getContentResolver().openInputStream(fileUri);
        }
        return null;
    }
}
