package com.fileguard.app.database.entities;

/**
 * SQLite Entity mapping for app_settings table.
 */
public class AppSettingsEntity {

    private final String key;
    private final String value;
    private final String category;
    private final long updatedAt;

    public AppSettingsEntity(String key, String value, String category, long updatedAt) {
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
