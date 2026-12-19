package com.fileguard.app.security.passwordhouse;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.fileguard.app.utils.AppLogger;

/**
 * Vault Lock Manager executing activity timeout monitoring and auto-lock policies.
 */
public class VaultLockManager {

    private static final String TAG = "VaultLockManager";
    private static VaultLockManager instance;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable lockRunnable;
    private long timeoutMillis = 300000; // 5 minutes default

    private VaultLockManager() {}

    public static synchronized VaultLockManager getInstance() {
        if (instance == null) {
            instance = new VaultLockManager();
        }
        return instance;
    }

    public void setTimeoutSeconds(int seconds) {
        if (seconds <= 0) {
            this.timeoutMillis = -1; // Never auto-lock
        } else {
            this.timeoutMillis = seconds * 1000L;
        }
    }

    public void userActivityDetected(Context context) {
        if (context == null || timeoutMillis <= 0) return;

        if (lockRunnable != null) {
            handler.removeCallbacks(lockRunnable);
        }

        lockRunnable = () -> {
            AppLogger.i(TAG, "Auto-locking vault due to inactivity timeout.");
            MasterPasswordManager.getInstance(context).lockVault();
        };

        handler.postDelayed(lockRunnable, timeoutMillis);
    }

    public void onAppBackgrounded(Context context) {
        if (context != null) {
            AppLogger.i(TAG, "Locking vault on app backgrounding.");
            MasterPasswordManager.getInstance(context).lockVault();
        }
    }
}
