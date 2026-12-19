package com.fileguard.app.models;

/**
 * Encapsulates search and multi-filtering parameters.
 */
public class SearchCriteria {

    private String query;
    private String extension;
    private String mimeType;
    private FileCategory category;
    private long minSizeBytes;
    private long maxSizeBytes;
    private long minDateModified;
    private long maxDateModified;

    public SearchCriteria() {
        this.query = "";
        this.extension = "";
        this.mimeType = "";
        this.category = null;
        this.minSizeBytes = 0;
        this.maxSizeBytes = Long.MAX_VALUE;
        this.minDateModified = 0;
        this.maxDateModified = Long.MAX_VALUE;
    }

    public String getQuery() {
        return query;
    }

    public void setQuery(String query) {
        this.query = query != null ? query.trim() : "";
    }

    public String getExtension() {
        return extension;
    }

    public void setExtension(String extension) {
        this.extension = extension != null ? extension.trim() : "";
    }

    public String getMimeType() {
        return mimeType;
    }

    public void setMimeType(String mimeType) {
        this.mimeType = mimeType != null ? mimeType.trim() : "";
    }

    public FileCategory getCategory() {
        return category;
    }

    public void setCategory(FileCategory category) {
        this.category = category;
    }

    public long getMinSizeBytes() {
        return minSizeBytes;
    }

    public void setMinSizeBytes(long minSizeBytes) {
        this.minSizeBytes = minSizeBytes;
    }

    public long getMaxSizeBytes() {
        return maxSizeBytes;
    }

    public void setMaxSizeBytes(long maxSizeBytes) {
        this.maxSizeBytes = maxSizeBytes > 0 ? maxSizeBytes : Long.MAX_VALUE;
    }

    public long getMinDateModified() {
        return minDateModified;
    }

    public void setMinDateModified(long minDateModified) {
        this.minDateModified = minDateModified;
    }

    public long getMaxDateModified() {
        return maxDateModified;
    }

    public void setMaxDateModified(long maxDateModified) {
        this.maxDateModified = maxDateModified > 0 ? maxDateModified : Long.MAX_VALUE;
    }

    public boolean hasActiveFilters() {
        return !query.isEmpty() || !extension.isEmpty() || !mimeType.isEmpty() ||
                category != null || minSizeBytes > 0 || maxSizeBytes < Long.MAX_VALUE ||
                minDateModified > 0 || maxDateModified < Long.MAX_VALUE;
    }

    public void reset() {
        query = "";
        extension = "";
        mimeType = "";
        category = null;
        minSizeBytes = 0;
        maxSizeBytes = Long.MAX_VALUE;
        minDateModified = 0;
        maxDateModified = Long.MAX_VALUE;
    }
}
