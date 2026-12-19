package com.fileguard.app.domain.repository;

import com.fileguard.app.models.AppSettings;

/**
 * Domain interface for application settings persistence.
 */
public interface SettingsRepository {
    String getSetting(String key, String defaultValue);
    void saveSetting(AppSettings setting);
}
