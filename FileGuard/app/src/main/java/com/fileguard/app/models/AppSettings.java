package com.fileguard.app.models;

/**
 * Domain model representing application settings and security preferences.
 */
public class AppSettings {

    private final String key;
    private final String value;
    private final String category;
    private final long updatedAt;

    public AppSettings(String key, String value, String category, long updatedAt) {
        this.key = key;
        this.value = value;
        this.category = category;
        this.updatedAt = updatedAt;
    }

    public String getKey() {
        return key;
    }

    public String getValue() {
        return value;
    }

    public String getCategory() {
        return category;
    }

    public long getUpdatedAt() {
        return updatedAt;
    }
}
