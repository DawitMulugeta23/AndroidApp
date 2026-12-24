package com.fileguard.app.services;

import android.content.Context;

import com.fileguard.app.models.DuplicateGroup;
import com.fileguard.app.models.FileItem;
import com.fileguard.app.utils.AppLogger;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Optimized similarity detection engine:
 *   - Images: 64-bit dHash perceptual hash with 4x16-bit band bucketing to avoid O(N^2) comparisons.
 *   - Text: normalized Levenshtein similarity with length-ratio upper-bound pruning and
 *     trigram candidate filtering.
 *   - Excludes exact-duplicate pairs (when provided) so identical files are never mislabeled SIMILAR.
 *   - Reports monotonic progress and tracks unsupported file counts honestly.
 */
public class SimilarityDetectionService {

    private static final String TAG = "SimilarityDetectionService";

    public interface ScanProgressListener {
        void onProgress(int current, int total, String currentFileName);
    }

    public static final class SimilarityScanOutput {
        private final List<DuplicateGroup> groups;
        private final int unsupportedCount;

        public SimilarityScanOutput(List<DuplicateGroup> groups, int unsupportedCount) {
            this.groups = groups != null ? groups : new ArrayList<>();
            this.unsupportedCount = unsupportedCount;
        }

        public List<DuplicateGroup> getGroups() {
            return groups;
        }

        public int getUnsupportedCount() {
            return unsupportedCount;
        }
    }

    public static List<DuplicateGroup> detectSimilarFiles(Context context, List<FileItem> candidateFiles,
                                                          double threshold, AtomicBoolean cancelFlag,
                                                          ScanProgressListener listener) {
        return detectSimilarFilesWithStats(context, candidateFiles, threshold, Collections.emptyMap(), cancelFlag, listener).getGroups();
    }

    public static SimilarityScanOutput detectSimilarFilesWithStats(Context context,
                                                                   List<FileItem> candidateFiles,
                                                                   double threshold,
                                                                   Map<String, String> exactFileHashByUri,
                                                                   AtomicBoolean cancelFlag,
                                                                   ScanProgressListener listener) {
        List<DuplicateGroup> similarGroups = new ArrayList<>();
        if (candidateFiles == null || candidateFiles.isEmpty()) {
            return new SimilarityScanOutput(similarGroups, 0);
        }

        double safeThreshold = Math.max(50.0, Math.min(100.0, threshold));
        Map<String, String> exactMap = exactFileHashByUri != null ? exactFileHashByUri : Collections.emptyMap();

        List<FileItem> imageCandidates = new ArrayList<>();
        List<FileItem> textCandidates = new ArrayList<>();
        int unsupported = 0;

        for (FileItem item : candidateFiles) {
            if (isCancelled(cancelFlag)) {
                AppLogger.w(TAG, "Similarity detection cancelled during category filtering.");
                return new SimilarityScanOutput(similarGroups, unsupported);
            }
            if (item == null || item.isDirectory()) continue;
            if (isImageCandidate(item)) {
                imageCandidates.add(item);
            } else if (isTextCandidate(item)) {
                textCandidates.add(item);
            } else {
                unsupported++;
            }
        }

        int totalWork = (imageCandidates.size() >= 2 ? imageCandidates.size() : 0)
                + (textCandidates.size() >= 2 ? textCandidates.size() : 0);
        AtomicInteger done = new AtomicInteger(0);

        if (imageCandidates.size() >= 2 && context != null) {
            similarGroups.addAll(detectImageSimilarity(context, imageCandidates, safeThreshold, exactMap, cancelFlag, done, totalWork, listener));
        }

        if (textCandidates.size() >= 2 && !isCancelled(cancelFlag)) {
            similarGroups.addAll(detectTextSimilarity(context, textCandidates, safeThreshold, exactMap, cancelFlag, done, totalWork, listener));
        }

        return new SimilarityScanOutput(similarGroups, unsupported);
    }

    public static boolean isImageCandidate(FileItem item) {
        if (item == null) return false;
        String mime = item.getMimeType() != null ? item.getMimeType().toLowerCase(Locale.ROOT) : "";
        String ext = item.getExtension();
        return mime.startsWith("image/")
                || ext.equals("jpg") || ext.equals("jpeg") || ext.equals("png")
                || ext.equals("webp") || ext.equals("bmp") || ext.equals("gif");
    }

    public static boolean isTextCandidate(FileItem item) {
        if (item == null) return false;
        String mime = item.getMimeType() != null ? item.getMimeType().toLowerCase(Locale.ROOT) : "";
        String ext = item.getExtension();
        return mime.startsWith("text/") || mime.contains("json") || mime.contains("xml")
                || ext.equals("txt") || ext.equals("md") || ext.equals("csv")
                || ext.equals("log") || ext.equals("json") || ext.equals("xml");
    }

    private static List<DuplicateGroup> detectImageSimilarity(Context context, List<FileItem> images,
                                                              double threshold, Map<String, String> exactMap,
                                                              AtomicBoolean cancelFlag, AtomicInteger done,
                                                              int totalWork, ScanProgressListener listener) {
        List<DuplicateGroup> groups = new ArrayList<>();
        List<FileItem> validItems = new ArrayList<>();
        List<Long> hashes = new ArrayList<>();

        for (FileItem item : images) {
            if (isCancelled(cancelFlag)) return groups;
            Long hash = ImageSimilarityAnalyzer.generateImageFingerprintOrNull(context, item.getUri());
            if (hash != null) {
                validItems.add(item);
                hashes.add(hash);
            }
            int cur = done.incrementAndGet();
            if (listener != null) listener.onProgress(cur, Math.max(1, totalWork), item.getName());
        }

        int n = validItems.size();
        if (n < 2) return groups;

        // Multi-index bucketing (4 x 16-bit bands) to prune pairs when n is large
        boolean useBands = n > 20 && threshold >= 75.0;
        Map<Integer, List<Integer>>[] bands = useBands ? buildHashBands(hashes) : null;

        boolean[] grouped = new boolean[n];
        long groupId = 1000;

        for (int i = 0; i < n; i++) {
            if (isCancelled(cancelFlag)) return groups;
            if (grouped[i]) continue;

            FileItem base = validItems.get(i);
            long baseHash = hashes.get(i);
            Set<Integer> candidates = useBands
                    ? collectBandCandidates(bands, baseHash, i, n)
                    : null;

            List<FileItem> matchGroup = new ArrayList<>();
            matchGroup.add(copyWithScore(base, 100.0));
            double sumScore = 0.0;
            int matchCount = 0;

            int start = i + 1;
            if (candidates != null) {
                for (int j : candidates) {
                    if (j <= i || grouped[j] || isCancelled(cancelFlag)) continue;
                    FileItem other = validItems.get(j);
                    if (areKnownExactDuplicates(base, other, exactMap)) continue;
                    double sim = ImageSimilarityAnalyzer.compareImageSimilarity(baseHash, hashes.get(j));
                    if (sim >= threshold) {
                        matchGroup.add(copyWithScore(other, sim));
                        grouped[j] = true;
                        sumScore += sim;
                        matchCount++;
                    }
                }
            } else {
                for (int j = start; j < n; j++) {
                    if (grouped[j] || isCancelled(cancelFlag)) continue;
                    FileItem other = validItems.get(j);
                    if (areKnownExactDuplicates(base, other, exactMap)) continue;
                    double sim = ImageSimilarityAnalyzer.compareImageSimilarity(baseHash, hashes.get(j));
                    if (sim >= threshold) {
                        matchGroup.add(copyWithScore(other, sim));
                        grouped[j] = true;
                        sumScore += sim;
                        matchCount++;
                    }
                }
            }

            if (matchGroup.size() >= 2) {
                grouped[i] = true;
                double avgScore = matchCount > 0 ? (sumScore / matchCount) : threshold;
                groups.add(new DuplicateGroup(
                        groupId++,
                        "img_sim_" + Long.toHexString(baseHash),
                        "SIMILAR",
                        "dHash Perceptual",
                        threshold,
                        avgScore,
                        matchGroup
                ));
            }
        }

        return groups;
    }

    @SuppressWarnings("unchecked")
    private static Map<Integer, List<Integer>>[] buildHashBands(List<Long> hashes) {
        Map<Integer, List<Integer>>[] bands = new Map[4];
        for (int b = 0; b < 4; b++) bands[b] = new HashMap<>();
        for (int idx = 0; idx < hashes.size(); idx++) {
            long h = hashes.get(idx);
            for (int b = 0; b < 4; b++) {
                int bandKey = (int) ((h >>> (b * 16)) & 0xFFFFL);
                bands[b].computeIfAbsent(bandKey, k -> new ArrayList<>()).add(idx);
            }
        }
        return bands;
    }

    private static Set<Integer> collectBandCandidates(Map<Integer, List<Integer>>[] bands, long h, int selfIdx, int n) {
        Set<Integer> result = new HashSet<>();
        for (int b = 0; b < 4; b++) {
            int bandKey = (int) ((h >>> (b * 16)) & 0xFFFFL);
            List<Integer> bucket = bands[b].get(bandKey);
            if (bucket != null) {
                for (int idx : bucket) {
                    if (idx > selfIdx) result.add(idx);
                }
            }
        }
        return result;
    }

    private static List<DuplicateGroup> detectTextSimilarity(Context context, List<FileItem> texts,
                                                             double threshold, Map<String, String> exactMap,
                                                             AtomicBoolean cancelFlag, AtomicInteger done,
                                                             int totalWork, ScanProgressListener listener) {
        List<DuplicateGroup> groups = new ArrayList<>();
        List<FileItem> validItems = new ArrayList<>();
        List<String> samples = new ArrayList<>();
        List<Set<Integer>> trigrams = new ArrayList<>();

        for (FileItem item : texts) {
            if (isCancelled(cancelFlag)) return groups;
            String sample = TextSimilarityAnalyzer.readAndNormalizeText(context, item.getUri(), cancelFlag);
            if (!sample.isEmpty()) {
                validItems.add(item);
                samples.add(sample);
                trigrams.add(TextSimilarityAnalyzer.buildTrigramSet(sample));
            }
            int cur = done.incrementAndGet();
            if (listener != null) listener.onProgress(cur, Math.max(1, totalWork), item.getName());
        }

        int n = validItems.size();
        if (n < 2) return groups;

        boolean[] grouped = new boolean[n];
        long groupId = 2000;

        for (int i = 0; i < n; i++) {
            if (isCancelled(cancelFlag)) return groups;
            if (grouped[i]) continue;

            FileItem base = validItems.get(i);
            String baseText = samples.get(i);
            Set<Integer> baseTri = trigrams.get(i);

            List<FileItem> matchGroup = new ArrayList<>();
            matchGroup.add(copyWithScore(base, 100.0));
            double sumScore = 0.0;
            int matchCount = 0;

            for (int j = i + 1; j < n; j++) {
                if (grouped[j] || isCancelled(cancelFlag)) continue;
                FileItem other = validItems.get(j);
                if (areKnownExactDuplicates(base, other, exactMap)) continue;

                String otherText = samples.get(j);
                // Upper-bound length ratio check avoids expensive DP on unrelated files
                if (!TextSimilarityAnalyzer.canMeetThresholdByLength(baseText, otherText, threshold)) {
                    continue;
                }
                // Fast trigram overlap pre-filter for larger text samples
                if (!baseTri.isEmpty() && !trigrams.get(j).isEmpty() && !hasSufficientTrigramOverlap(baseTri, trigrams.get(j), threshold)) {
                    continue;
                }

                double sim = TextSimilarityAnalyzer.computeTextSimilarity(baseText, otherText);
                if (sim >= threshold) {
                    matchGroup.add(copyWithScore(other, sim));
                    grouped[j] = true;
                    sumScore += sim;
                    matchCount++;
                }
            }

            if (matchGroup.size() >= 2) {
                grouped[i] = true;
                double avgScore = matchCount > 0 ? (sumScore / matchCount) : threshold;
                groups.add(new DuplicateGroup(
                        groupId++,
                        "txt_sim_" + Integer.toHexString(baseText.hashCode()),
                        "SIMILAR",
                        "Text Levenshtein",
                        threshold,
                        avgScore,
                        matchGroup
                ));
            }
        }

        return groups;
    }

    private static boolean hasSufficientTrigramOverlap(Set<Integer> a, Set<Integer> b, double threshold) {
        Set<Integer> small = a.size() <= b.size() ? a : b;
        Set<Integer> large = a.size() <= b.size() ? b : a;
        int minSize = small.size();
        if (minSize < 5) return true; // skip filter on very short texts
        int overlap = 0;
        for (int g : small) {
            if (large.contains(g)) overlap++;
        }
        // Conservative lower gate (half the threshold) to avoid false negatives on Levenshtein edits
        double gate = Math.max(0.2, (threshold / 100.0) * 0.5);
        return ((double) overlap / minSize) >= gate;
    }

    private static boolean areKnownExactDuplicates(FileItem a, FileItem b, Map<String, String> exactMap) {
        if (exactMap == null || exactMap.isEmpty() || a.getUri() == null || b.getUri() == null) return false;
        String ha = exactMap.get(a.getUri().toString());
        String hb = exactMap.get(b.getUri().toString());
        return ha != null && ha.equals(hb);
    }

    private static FileItem copyWithScore(FileItem src, double score) {
        FileItem copy = new FileItem(
                src.getId(), src.getName(), src.getUri(), src.getParentUri(),
                src.getPath(), src.getSize(), src.getMimeType(), src.getLastModified(), src.isDirectory()
        );
        copy.setSimilarityScore(score);
        return copy;
    }

    private static boolean isCancelled(AtomicBoolean cancelFlag) {
        return cancelFlag != null && cancelFlag.get();
    }
}
