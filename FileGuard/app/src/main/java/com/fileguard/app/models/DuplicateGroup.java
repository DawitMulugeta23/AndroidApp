package com.fileguard.app.models;

import java.util.ArrayList;
import java.util.List;

/**
 * Domain model representing an exact or similarity-based duplicate file group.
 */
public class DuplicateGroup {

    private final long id;
    private final String groupHash;
    private final String groupType; // "EXACT" or "SIMILAR"
    private final String comparisonMethod; // "SHA-256", "dHash", "Text Levenshtein"
    private final double similarityThreshold;
    private final List<FileItem> files;
    private final double similarityScore; // Average or group score

    public DuplicateGroup(long id, String groupHash, String groupType, String comparisonMethod,
                          double similarityThreshold, double similarityScore, List<FileItem> files) {
        this.id = id;
        this.groupHash = groupHash;
        this.groupType = groupType;
        this.comparisonMethod = comparisonMethod;
        this.similarityThreshold = similarityThreshold;
        this.similarityScore = similarityScore;
        this.files = files != null ? files : new ArrayList<>();
    }

    public long getId() {
        return id;
    }

    public String getGroupHash() {
        return groupHash;
    }

    public String getGroupType() {
        return groupType;
    }

    public String getComparisonMethod() {
        return comparisonMethod;
    }

    public double getSimilarityThreshold() {
        return similarityThreshold;
    }

    public double getSimilarityScore() {
        return similarityScore;
    }

    public List<FileItem> getFiles() {
        return files;
    }

    public long getReclaimableBytes() {
        if (files.size() <= 1) return 0;
        long total = 0;
        for (int i = 1; i < files.size(); i++) {
            total += files.get(i).getSize();
        }
        return total;
    }
}
