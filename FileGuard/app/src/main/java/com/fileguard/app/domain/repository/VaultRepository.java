package com.fileguard.app.domain.repository;

import com.fileguard.app.models.PasswordEntry;
import com.fileguard.app.models.VaultItem;
import java.util.List;

/**
 * Domain interface for secure vault and password storage operations.
 */
public interface VaultRepository {
    List<VaultItem> getVaultItems();
    long addVaultItem(VaultItem item);
    List<PasswordEntry> getPasswordEntries();
    long addPasswordEntry(PasswordEntry entry);
}
