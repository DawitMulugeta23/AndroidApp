package com.fileguard.app.models;

/**
 * Encapsulates comparison metrics between two analyzed files.
 */
public class SimilarityResult {

    private final FileItem file1;
    private final FileItem file2;
    private final double similarityScore; // 0.0 to 100.0
    private final String comparisonMethod; // e.g., "dHash Perceptual", "Text Levenshtein", "Byte-Chunk"
    private final String details;

    public SimilarityResult(FileItem file1, FileItem file2, double similarityScore, String comparisonMethod, String details) {
        this.file1 = file1;
        this.file2 = file2;
        this.similarityScore = similarityScore;
        this.comparisonMethod = comparisonMethod;
        this.details = details != null ? details : "";
    }

    public FileItem getFile1() {
        return file1;
    }

    public FileItem getFile2() {
        return file2;
    }

    public double getSimilarityScore() {
        return similarityScore;
    }

    public String getComparisonMethod() {
        return comparisonMethod;
    }

    public String getDetails() {
        return details;
    }
}
