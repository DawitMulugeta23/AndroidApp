package com.fileguard.app.services;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Pure-Java calculator for Home dashboard file statistics and category counts.
 * Ensures category rules stay aligned with FileBrowserViewModel and supports JVM unit testing.
 */
public final class DashboardStatsCalculator {

    public enum HomeCategory {
        DOCUMENT,
        IMAGE,
        AUDIO,
        OTHER
    }

    public static final class CategoryCounts {
        public final int totalFiles;
        public final int documents;
        public final int images;
        public final int audio;
        public final int other;

        public CategoryCounts(int totalFiles, int documents, int images, int audio, int other) {
            this.totalFiles = totalFiles;
            this.documents = documents;
            this.images = images;
            this.audio = audio;
            this.other = other;
        }
    }

    private static final Set<String> IMAGE_EXTENSIONS = new HashSet<>(Arrays.asList(
            "jpg", "jpeg", "png", "webp", "gif", "bmp", "svg", "heic", "heif", "tif", "tiff", "raw", "dng"
    ));

    private static final Set<String> AUDIO_EXTENSIONS = new HashSet<>(Arrays.asList(
            "mp3", "wav", "m4a", "aac", "flac", "ogg", "opus", "wma", "amr", "mid", "midi"
    ));

    private static final Set<String> DOCUMENT_EXTENSIONS = new HashSet<>(Arrays.asList(
            "pdf", "txt", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "csv", "rtf",
            "odt", "ods", "odp", "epub", "html", "htm", "css", "js", "json", "xml",
            "md", "py", "java", "kt", "c", "cpp", "h", "log", "sql", "ini", "yaml", "yml"
    ));

    private DashboardStatsCalculator() {
    }

    /**
     * Classifies a file into one of the four Home dashboard categories.
     * Matches FileBrowserViewModel filter rules so counts stay consistent across screens.
     */
    public static HomeCategory classifyCategory(String fileName, String mimeType) {
        String mime = mimeType != null ? mimeType.toLowerCase(Locale.ROOT) : "";
        String ext = extractExtension(fileName);

        if (mime.startsWith("image/") || IMAGE_EXTENSIONS.contains(ext)) {
            return HomeCategory.IMAGE;
        }

        if (mime.startsWith("audio/") || AUDIO_EXTENSIONS.contains(ext)) {
            return HomeCategory.AUDIO;
        }

        if (mime.startsWith("text/")
                || mime.contains("pdf")
                || mime.contains("document")
                || mime.contains("msword")
                || mime.contains("sheet")
                || mime.contains("presentation")
                || mime.contains("word")
                || mime.contains("excel")
                || mime.contains("powerpoint")
                || DOCUMENT_EXTENSIONS.contains(ext)) {
            return HomeCategory.DOCUMENT;
        }

        return HomeCategory.OTHER;
    }

    /**
     * Returns true for restricted Android system directories or trash paths excluded from scans.
     */
    public static boolean isRestrictedOrTrashPath(String path) {
        if (path == null || path.isEmpty()) return false;
        String normalized = path.replace('\\', '/').toLowerCase(Locale.ROOT);
        if (normalized.endsWith("/android/data") || normalized.contains("/android/data/")
                || normalized.endsWith("/android/obb") || normalized.contains("/android/obb/")) {
            return true;
        }
        String[] segments = normalized.split("/");
        for (String seg : segments) {
            if (seg.startsWith(".trash")) {
                return true;
            }
        }
        return false;
    }

    /**
     * Computes redundant exact duplicate file count across valid groups (size - 1 per group with >= 2 files).
     */
    public static int countExactDuplicateCopies(List<Integer> validGroupSizes) {
        if (validGroupSizes == null) return 0;
        int duplicates = 0;
        for (Integer size : validGroupSizes) {
            if (size != null && size >= 2) {
                duplicates += (size - 1);
            }
        }
        return duplicates;
    }

    /**
     * Computes unique file count across valid similar groups (only groups with >= 2 files).
     */
    public static int countUniqueSimilarFiles(List<List<String>> validGroupsFileKeys) {
        if (validGroupsFileKeys == null) return 0;
        Set<String> uniqueKeys = new HashSet<>();
        for (List<String> group : validGroupsFileKeys) {
            if (group == null) continue;
            Set<String> groupUnique = new HashSet<>();
            for (String key : group) {
                if (key != null && !key.isEmpty()) {
                    groupUnique.add(key);
                }
            }
            if (groupUnique.size() >= 2) {
                uniqueKeys.addAll(groupUnique);
            }
        }
        return uniqueKeys.size();
    }

    /**
     * Returns true when a LockedItemsStore entry represents a currently locked item.
     * Legacy entries with an empty quarantine path are counted; quarantined entries must exist on disk.
     */
    public static boolean isLockedEntryActive(String quarantinePath, boolean quarantineExists) {
        if (quarantinePath == null || quarantinePath.trim().isEmpty()) {
            return true;
        }
        return quarantineExists;
    }

    public static String extractExtension(String fileName) {
        if (fileName == null) return "";
        int dot = fileName.lastIndexOf('.');
        if (dot > 0 && dot < fileName.length() - 1) {
            return fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
        }
        return "";
    }
}
