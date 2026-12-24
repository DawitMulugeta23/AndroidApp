package com.fileguard.app.models;

import android.net.Uri;

import com.fileguard.app.storage.StorageStatsHelper;

import java.text.SimpleDateFormat;

import java.util.Date;
import java.util.Locale;

/**
 * Domain model representing a file or folder within FileGuard.
 * Uses content URIs as primary storage references.
 */
public class FileItem {

    private final String id;
    private final String name;
    private final Uri uri;
    private final Uri parentUri;
    private final String path;
    private final long size;
    private final String mimeType;
    private final long lastModified;
    private final boolean isDirectory;
    private boolean isSelected;
    private boolean unavailable;
    private double similarityScore = 100.0;

    public FileItem(String id, String name, Uri uri, Uri parentUri, String path, long size, String mimeType, long lastModified, boolean isDirectory) {
        this.id = id;
        this.name = name;
        this.uri = uri;
        this.parentUri = parentUri;
        this.path = path;
        this.size = size;
        this.mimeType = mimeType;
        this.lastModified = lastModified;
        this.isDirectory = isDirectory;
        this.isSelected = false;
    }

    public FileItem(String id, String name, Uri uri, String path, long size, String mimeType, long lastModified, boolean isDirectory) {
        this(id, name, uri, null, path, size, mimeType, lastModified, isDirectory);
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public Uri getUri() {
        return uri;
    }

    public Uri getParentUri() {
        return parentUri;
    }

    public String getPath() {
        return path;
    }

    public long getSize() {
        return size;
    }

    public String getFormattedSize() {
        if (isDirectory) return "Folder";
        return StorageStatsHelper.formatBytes(size);
    }

    public String getMimeType() {
        return mimeType;
    }

    public long getLastModified() {
        return lastModified;
    }

    public String getFormattedLastModified() {
        if (lastModified <= 0) return "Unknown";
        SimpleDateFormat sdf = new SimpleDateFormat("MMM dd, yyyy", Locale.getDefault());
        return sdf.format(new Date(lastModified * (lastModified < 10000000000L ? 1000L : 1L)));
    }

    public boolean isDirectory() {
        return isDirectory;
    }

    public boolean isSelected() {
        return isSelected;
    }

    public void setSelected(boolean selected) {
        isSelected = selected;
    }

    public boolean isUnavailable() {
        return unavailable;
    }

    public void setUnavailable(boolean unavailable) {
        this.unavailable = unavailable;
    }

    public double getSimilarityScore() {
        return similarityScore;
    }

    public void setSimilarityScore(double similarityScore) {
        this.similarityScore = similarityScore;
    }

    public String getExtension() {
        if (isDirectory || name == null) return "";
        int dotIndex = name.lastIndexOf('.');
        if (dotIndex > 0 && dotIndex < name.length() - 1) {
            return name.substring(dotIndex + 1).toLowerCase(Locale.getDefault());
        }
        return "";
    }
}
