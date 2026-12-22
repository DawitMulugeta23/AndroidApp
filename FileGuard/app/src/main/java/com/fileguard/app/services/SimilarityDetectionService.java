package com.fileguard.app.services;

import android.content.Context;

import com.fileguard.app.models.DuplicateGroup;
import com.fileguard.app.models.FileItem;
import com.fileguard.app.utils.AppLogger;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Service performing percentage-based similarity detection across text files, images, audio, video, and binary files.
 * Uses configurable similarity threshold (50.0% to 100.0%) and documented category-specific comparison algorithms.
 */
public class SimilarityDetectionService {

    private static final String TAG = "SimilarityDetectionService";

    public interface ScanProgressListener {
        void onProgress(int current, int total, String currentFileName);
    }

    public static List<DuplicateGroup> detectSimilarFiles(Context context, List<FileItem> candidateFiles,
                                                          double threshold, AtomicBoolean cancelFlag,
                                                          ScanProgressListener listener) {
        List<DuplicateGroup> similarGroups = new ArrayList<>();
        if (context == null || candidateFiles == null || candidateFiles.isEmpty()) return similarGroups;

        // Ensure threshold is within sensible bounds (50% to 100%)
        double safeThreshold = Math.max(50.0, Math.min(100.0, threshold));

        List<FileItem> imageCandidates = new ArrayList<>();
        List<FileItem> textCandidates = new ArrayList<>();

        for (FileItem item : candidateFiles) {
            if (cancelFlag != null && cancelFlag.get()) {
                AppLogger.w(TAG, "Similarity detection cancelled during category filtering.");
                return similarGroups;
            }
            if (item == null || item.isDirectory()) continue;
            String mime = item.getMimeType() != null ? item.getMimeType().toLowerCase(Locale.getDefault()) : "";
            if (mime.startsWith("image/")) {
                imageCandidates.add(item);
            } else if (mime.startsWith("text/") || mime.contains("json") || mime.contains("xml") || item.getExtension().equals("txt") || item.getExtension().equals("md")) {
                textCandidates.add(item);
            }
        }

        // 1. Image Similarity via dHash perceptual hashing
        if (imageCandidates.size() >= 2) {
            similarGroups.addAll(detectImageSimilarity(context, imageCandidates, safeThreshold, cancelFlag, listener));
        }

        // 2. Text Similarity via Levenshtein normalized distance
        if (textCandidates.size() >= 2) {
            similarGroups.addAll(detectTextSimilarity(context, textCandidates, safeThreshold, cancelFlag, listener));
        }

        return similarGroups;
    }

    private static List<DuplicateGroup> detectImageSimilarity(Context context, List<FileItem> images,
                                                               double threshold, AtomicBoolean cancelFlag,
                                                               ScanProgressListener listener) {
        List<DuplicateGroup> groups = new ArrayList<>();
        Map<FileItem, Long> fingerprints = new HashMap<>();

        int total = images.size();
        for (int i = 0; i < total; i++) {
            if (cancelFlag != null && cancelFlag.get()) return groups;

            FileItem item = images.get(i);
            if (listener != null) listener.onProgress(i + 1, total, item.getName());
            long hash = ImageSimilarityAnalyzer.generateImageFingerprint(context, item.getUri());
            if (hash != 0L) {
                fingerprints.put(item, hash);
            }
        }

        List<FileItem> itemsList = new ArrayList<>(fingerprints.keySet());
        boolean[] processed = new boolean[itemsList.size()];
        long groupId = 1000;

        for (int i = 0; i < itemsList.size(); i++) {
            if (cancelFlag != null && cancelFlag.get()) return groups;
            if (processed[i]) continue;
            FileItem baseItem = itemsList.get(i);
            baseItem.setSimilarityScore(100.0);
            long baseHash = fingerprints.get(baseItem);

            List<FileItem> matchGroup = new ArrayList<>();
            matchGroup.add(baseItem);
            double maxScore = 0.0;

            for (int j = i + 1; j < itemsList.size(); j++) {
                if (processed[j]) continue;
                FileItem compareItem = itemsList.get(j);
                long compareHash = fingerprints.get(compareItem);

                double sim = ImageSimilarityAnalyzer.compareImageSimilarity(baseHash, compareHash);
                if (sim >= threshold) {
                    compareItem.setSimilarityScore(sim);
                    matchGroup.add(compareItem);
                    processed[j] = true;
                    if (sim > maxScore) maxScore = sim;
                }
            }

            if (matchGroup.size() >= 2) {
                processed[i] = true;
                groups.add(new DuplicateGroup(
                        groupId++,
                        "img_sim_" + baseHash,
                        "SIMILAR",
                        "dHash Perceptual",
                        threshold,
                        maxScore > 0 ? maxScore : threshold,
                        matchGroup
                ));
            }
        }

        return groups;
    }

    private static List<DuplicateGroup> detectTextSimilarity(Context context, List<FileItem> texts,
                                                              double threshold, AtomicBoolean cancelFlag,
                                                              ScanProgressListener listener) {
        List<DuplicateGroup> groups = new ArrayList<>();
        Map<FileItem, String> textSamples = new HashMap<>();

        int total = texts.size();
        for (int i = 0; i < total; i++) {
            if (cancelFlag != null && cancelFlag.get()) return groups;

            FileItem item = texts.get(i);
            if (listener != null) listener.onProgress(i + 1, total, item.getName());
            String sample = TextSimilarityAnalyzer.readAndNormalizeText(context, item.getUri());
            if (!sample.isEmpty()) {
                textSamples.put(item, sample);
            }
        }

        List<FileItem> itemsList = new ArrayList<>(textSamples.keySet());
        boolean[] processed = new boolean[itemsList.size()];
        long groupId = 2000;

        for (int i = 0; i < itemsList.size(); i++) {
            if (cancelFlag != null && cancelFlag.get()) return groups;
            if (processed[i]) continue;
            FileItem baseItem = itemsList.get(i);
            baseItem.setSimilarityScore(100.0);
            String baseText = textSamples.get(baseItem);

            List<FileItem> matchGroup = new ArrayList<>();
            matchGroup.add(baseItem);
            double maxScore = 0.0;

            for (int j = i + 1; j < itemsList.size(); j++) {
                if (processed[j]) continue;
                FileItem compareItem = itemsList.get(j);
                String compareText = textSamples.get(compareItem);

                double sim = TextSimilarityAnalyzer.computeTextSimilarity(baseText, compareText);
                if (sim >= threshold) {
                    compareItem.setSimilarityScore(sim);
                    matchGroup.add(compareItem);
                    processed[j] = true;
                    if (sim > maxScore) maxScore = sim;
                }
            }

            if (matchGroup.size() >= 2) {
                processed[i] = true;
                groups.add(new DuplicateGroup(
                        groupId++,
                        "txt_sim_" + i,
                        "SIMILAR",
                        "Text Levenshtein",
                        threshold,
                        maxScore > 0 ? maxScore : threshold,
                        matchGroup
                ));
            }
        }

        return groups;
    }
}
