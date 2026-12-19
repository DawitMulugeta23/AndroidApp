package com.fileguard.app.services;

import com.fileguard.app.models.FileItem;
import com.fileguard.app.models.SearchCriteria;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Service evaluating multi-criteria search filters against a dataset of FileItems.
 */
public class AdvancedSearchService {

    public static List<FileItem> search(List<FileItem> inputList, SearchCriteria criteria) {
        List<FileItem> results = new ArrayList<>();
        if (inputList == null || criteria == null) return results;

        String query = criteria.getQuery().toLowerCase(Locale.getDefault());
        String extFilter = criteria.getExtension().toLowerCase(Locale.getDefault());
        String mimeFilter = criteria.getMimeType().toLowerCase(Locale.getDefault());

        for (FileItem item : inputList) {
            if (item == null) continue;

            // 1. Partial Filename matching (case-insensitive)
            if (!query.isEmpty()) {
                String name = item.getName() != null ? item.getName().toLowerCase(Locale.getDefault()) : "";
                if (!name.contains(query)) continue;
            }

            // 2. Extension filter
            if (!extFilter.isEmpty()) {
                String ext = item.getExtension().toLowerCase(Locale.getDefault());
                if (!ext.equals(extFilter) && !ext.equals("." + extFilter)) continue;
            }

            // 3. MIME type filter
            if (!mimeFilter.isEmpty()) {
                String mime = item.getMimeType() != null ? item.getMimeType().toLowerCase(Locale.getDefault()) : "";
                if (!mime.contains(mimeFilter)) continue;
            }

            // 4. File Category filter
            if (criteria.getCategory() != null) {
                if (FileCategorizerService.categorize(item) != criteria.getCategory()) continue;
            }

            // 5. Size Range filter
            long size = item.getSize();
            if (size < criteria.getMinSizeBytes() || size > criteria.getMaxSizeBytes()) continue;

            // 6. Modification Date Range filter
            long modified = item.getLastModified();
            if (modified > 0) {
                if (modified < criteria.getMinDateModified() || modified > criteria.getMaxDateModified()) continue;
            }

            results.add(item);
        }

        return results;
    }
}
