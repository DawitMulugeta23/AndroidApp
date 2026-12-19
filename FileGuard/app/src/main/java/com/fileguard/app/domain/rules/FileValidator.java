package com.fileguard.app.domain.rules;

import com.fileguard.app.models.FileItem;

/**
 * Domain business validation rule for evaluating file security and operational constraints.
 */
public class FileValidator {

    private static final long MAX_RECOMMENDED_VAULT_FILE_SIZE = 500 * 1024 * 1024; // 500 MB limit recommendation

    public static boolean isVaultEligible(FileItem fileItem) {
        if (fileItem == null || fileItem.isDirectory()) {
            return false;
        }
        return fileItem.getSize() > 0 && fileItem.getSize() <= MAX_RECOMMENDED_VAULT_FILE_SIZE;
    }
}
