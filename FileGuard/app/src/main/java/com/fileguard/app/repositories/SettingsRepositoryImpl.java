package com.fileguard.app.repositories;

import com.fileguard.app.database.dao.AppSettingsDao;
import com.fileguard.app.database.entities.AppSettingsEntity;
import com.fileguard.app.domain.repository.SettingsRepository;
import com.fileguard.app.models.AppSettings;

/**
 * Repository implementation connecting AppSettingsDao with SettingsRepository domain interface.
 */
public class SettingsRepositoryImpl implements SettingsRepository {

    private final AppSettingsDao dao;

    public SettingsRepositoryImpl(AppSettingsDao dao) {
        this.dao = dao;
    }

    @Override
    public String getSetting(String key, String defaultValue) {
        return dao.getValue(key, defaultValue);
    }

    @Override
    public void saveSetting(AppSettings setting) {
        if (setting == null) return;
        AppSettingsEntity entity = new AppSettingsEntity(
                setting.getKey(),
                setting.getValue(),
                setting.getCategory(),
                setting.getUpdatedAt()
        );
        dao.insert(entity);
    }
}
