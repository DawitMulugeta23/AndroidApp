package com.fileguard.app.services;

import android.content.Context;

/**
 * Service layer abstraction for storage breakdown and analysis.
 */
public class StorageAnalyzerService {

    private final Context context;

    public StorageAnalyzerService(Context context) {
        this.context = context.getApplicationContext();
    }

    public long getFreeStorageBytes() {
        // Foundation stub
        return 0L;
    }
}
