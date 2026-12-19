package com.fileguard.app.services;

import android.content.Context;

import com.fileguard.app.models.DuplicateGroup;
import com.fileguard.app.models.FileItem;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Service performing percentage-based similarity detection across text files and images.
 */
public class SimilarityDetectionService {

    public interface ScanProgressListener {
        void onProgress(int current, int total, String currentFileName);
    }

    public static List<DuplicateGroup> detectSimilarFiles(Context context, List<FileItem> candidateFiles, double threshold, ScanProgressListener listener) {
        List<DuplicateGroup> similarGroups = new ArrayList<>();
        if (context == null || candidateFiles == null || candidateFiles.isEmpty()) return similarGroups;

        // Separate Images and Text files
        List<FileItem> imageCandidates = new ArrayList<>();
        List<FileItem> textCandidates = new ArrayList<>();

        for (FileItem item : candidateFiles) {
            if (item == null || item.isDirectory()) continue;
            String mime = item.getMimeType() != null ? item.getMimeType().toLowerCase(Locale.getDefault()) : "";
            if (mime.startsWith("image/")) {
                imageCandidates.add(item);
            } else if (mime.startsWith("text/") || mime.contains("json") || mime.contains("xml") || item.getExtension().equals("txt")) {
                textCandidates.add(item);
            }
        }

        // 1. Analyze Image Similarity via dHash
        if (imageCandidates.size() >= 2) {
            similarGroups.addAll(detectImageSimilarity(context, imageCandidates, threshold, listener));
        }

        // 2. Analyze Text Similarity via Levenshtein
        if (textCandidates.size() >= 2) {
            similarGroups.addAll(detectTextSimilarity(context, textCandidates, threshold, listener));
        }

        return similarGroups;
    }

    private static List<DuplicateGroup> detectImageSimilarity(Context context, List<FileItem> images, double threshold, ScanProgressListener listener) {
        List<DuplicateGroup> groups = new ArrayList<>();
        Map<FileItem, Long> fingerprints = new HashMap<>();

        int total = images.size();
        for (int i = 0; i < total; i++) {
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
            if (processed[i]) continue;
            FileItem baseItem = itemsList.get(i);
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

    private static List<DuplicateGroup> detectTextSimilarity(Context context, List<FileItem> texts, double threshold, ScanProgressListener listener) {
        List<DuplicateGroup> groups = new ArrayList<>();
        Map<FileItem, String> textSamples = new HashMap<>();

        int total = texts.size();
        for (int i = 0; i < total; i++) {
            FileItem item = texts.get(i);
            if (listener != null) listener.onProgress(i + 1, total, item.getName());
            String sample = TextSimilarityAnalyzer.readTextSample(context, item.getUri());
            if (!sample.isEmpty()) {
                textSamples.put(item, sample);
            }
        }

        List<FileItem> itemsList = new ArrayList<>(textSamples.keySet());
        boolean[] processed = new boolean[itemsList.size()];
        long groupId = 2000;

        for (int i = 0; i < itemsList.size(); i++) {
            if (processed[i]) continue;
            FileItem baseItem = itemsList.get(i);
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
