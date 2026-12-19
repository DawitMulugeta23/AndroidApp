package com.fileguard.app.services;

import android.content.Context;
import android.net.Uri;

/**
 * Service layer abstraction for file integrity hashing (SHA-256).
 */
public class IntegrityVerificationService {

    private final Context context;

    public IntegrityVerificationService(Context context) {
        this.context = context.getApplicationContext();
    }

    public String computeChecksum(Uri fileUri) {
        // Foundation stub for checksum calculation
        return "";
    }
}
