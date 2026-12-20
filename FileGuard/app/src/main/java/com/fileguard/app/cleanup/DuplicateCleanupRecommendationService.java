package com.fileguard.app.cleanup;

import com.fileguard.app.models.DuplicateGroup;
import com.fileguard.app.models.FileItem;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Service providing safe, rule-based cleanup recommendations for exact duplicate groups.
 * Recommends which copy to keep and which copies are safe to remove.
 */
public class DuplicateCleanupRecommendationService {

    public static class CleanupRecommendation {
        private final DuplicateGroup group;
        private final FileItem recommendedKeeper;
        private final List<FileItem> removableCopies;
        private final long estimatedReclaimableBytes;
        private final String recommendationReason;

        public CleanupRecommendation(DuplicateGroup group, FileItem recommendedKeeper,
                                     List<FileItem> removableCopies, long estimatedReclaimableBytes,
                                     String recommendationReason) {
            this.group = group;
            this.recommendedKeeper = recommendedKeeper;
            this.removableCopies = removableCopies != null ? removableCopies : new ArrayList<>();
            this.estimatedReclaimableBytes = estimatedReclaimableBytes;
            this.recommendationReason = recommendationReason != null ? recommendationReason : "";
        }

        public DuplicateGroup getGroup() {
            return group;
        }

        public FileItem getRecommendedKeeper() {
            return recommendedKeeper;
        }

        public List<FileItem> getRemovableCopies() {
            return removableCopies;
        }

        public long getEstimatedReclaimableBytes() {
            return estimatedReclaimableBytes;
        }

        public String getRecommendationReason() {
            return recommendationReason;
        }
    }

    public static CleanupRecommendation generateRecommendation(DuplicateGroup group) {
        if (group == null || group.getFiles() == null || group.getFiles().size() < 2) {
            return null;
        }

        List<FileItem> files = new ArrayList<>(group.getFiles());

        // Sort files to determine the best copy to keep.
        // Priority 1: Keep the oldest file (original)
        // Priority 2: Keep the file with the shortest path (likely in a primary folder)
        files.sort(Comparator.comparingLong(FileItem::getLastModified)
                .thenComparingInt(f -> f.getPath() != null ? f.getPath().length() : Integer.MAX_VALUE));

        FileItem keeper = files.get(0);
        List<FileItem> removables = new ArrayList<>();
        for (int i = 1; i < files.size(); i++) {
            removables.add(files.get(i));
        }

        long reclaimable = 0;
        for (FileItem f : removables) {
            reclaimable += f.getSize();
        }

        String reason = "Keeping the oldest original file. " + removables.size() + " redundant copies selected for removal.";

        return new CleanupRecommendation(group, keeper, removables, reclaimable, reason);
    }
}
