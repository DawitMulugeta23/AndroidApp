package com.fileguard.app.services;

import android.content.Context;

/**
 * Service layer abstraction for metadata backup and recovery.
 */
public class BackupRecoveryService {

    private final Context context;

    public BackupRecoveryService(Context context) {
        this.context = context.getApplicationContext();
    }

    public boolean createBackup() {
        // Foundation stub
        return true;
    }
}
