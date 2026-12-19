package com.fileguard.app.organization;

import android.content.Context;
import android.net.Uri;

import com.fileguard.app.models.FileItem;
import com.fileguard.app.services.FileOperationService;
import com.fileguard.app.utils.AppLogger;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Engine executing rule-based file organization across accessible storage.
 */
public class FileOrganizationEngine {

    private static final String TAG = "FileOrganizationEngine";

    public static class OrganizationResult {
        private final int totalMatched;
        private final int totalOrganized;
        private final List<String> errors;

        public OrganizationResult(int totalMatched, int totalOrganized, List<String> errors) {
            this.totalMatched = totalMatched;
            this.totalOrganized = totalOrganized;
            this.errors = errors != null ? errors : new ArrayList<>();
        }

        public int getTotalMatched() {
            return totalMatched;
        }

        public int getTotalOrganized() {
            return totalOrganized;
        }

        public List<String> getErrors() {
            return errors;
        }
    }

    public static OrganizationResult executeRule(Context context, List<FileItem> candidates, FileOrganizationRule rule, Uri destFolderUri) {
        if (context == null || candidates == null || rule == null || destFolderUri == null) {
            return new OrganizationResult(0, 0, List.of("Invalid input parameters"));
        }

        List<FileItem> matchedFiles = new ArrayList<>();
        String filterExt = rule.getExtensionFilter().toLowerCase(Locale.getDefault()).trim();
        if (filterExt.startsWith(".")) filterExt = filterExt.substring(1);

        for (FileItem item : candidates) {
            if (item == null || item.isDirectory() || item.getUri() == null) continue;

            boolean match = true;
            if (!filterExt.isEmpty() && !filterExt.equalsIgnoreCase(item.getExtension())) {
                match = false;
            }

            if (match) {
                matchedFiles.add(item);
            }
        }

        int organizedCount = 0;
        List<String> errors = new ArrayList<>();

        for (FileItem matched : matchedFiles) {
            try {
                boolean copied = FileOperationService.copyFile(context, matched.getUri(), destFolderUri, matched.getName());
                if (copied) {
                    FileOperationService.deleteFile(context, matched.getUri());
                    organizedCount++;
                } else {
                    errors.add("Failed copying file: " + matched.getName());
                }
            } catch (Exception e) {
                AppLogger.e(TAG, "Error organizing file: " + matched.getName(), e);
                errors.add("Error organizing " + matched.getName() + ": " + e.getMessage());
            }
        }

        AppLogger.i(TAG, "Rule '" + rule.getRuleName() + "' executed. Matched: " + matchedFiles.size() + ", Organized: " + organizedCount);
        return new OrganizationResult(matchedFiles.size(), organizedCount, errors);
    }
}
