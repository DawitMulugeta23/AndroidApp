package com.fileguard.app.security.passwordhouse;

import com.fileguard.app.models.PasswordEntry;

import java.util.List;

/**
 * Domain repository interface for Password House SQLite persistence.
 */
public interface PasswordRepository {
    void saveVaultConfig(PasswordVaultConfig config);
    PasswordVaultConfig getVaultConfig();
    void updateVaultConfig(PasswordVaultConfig config);
    long insertEntry(PasswordEntry entry);
    boolean updateEntry(PasswordEntry entry);
    boolean deleteEntry(long entryId);
    List<PasswordEntry> getAllEntries();
    PasswordEntry getEntryById(long entryId);
    void clearVault();
}
