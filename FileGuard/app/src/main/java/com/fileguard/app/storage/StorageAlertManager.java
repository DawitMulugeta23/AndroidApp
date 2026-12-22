package com.fileguard.app.storage;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Manager handling configurable storage warning thresholds (80%, 90%, 95%),
 * preference persistence, and repeated alert prevention state.
 */
public class StorageAlertManager {

    private static final String PREF_NAME = "storage_alerts_prefs";
    private static final String KEY_ENABLED = "pref_alerts_enabled";
    private static final String KEY_THRESHOLD = "pref_alert_threshold";
    private static final String KEY_TRIGGERED_PREFIX = "pref_triggered_";

    private final SharedPreferences prefs;

    public StorageAlertManager(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public boolean isAlertsEnabled() {
        return prefs.getBoolean(KEY_ENABLED, true);
    }

    public void setAlertsEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply();
    }

    public int getThresholdPercentage() {
        return prefs.getInt(KEY_THRESHOLD, 90); // Default 90%
    }

    public void setThresholdPercentage(int threshold) {
        if (threshold == 80 || threshold == 90 || threshold == 95) {
            prefs.edit().putInt(KEY_THRESHOLD, threshold).apply();
        }
    }

    public void restoreDefaultThreshold() {
        prefs.edit().putInt(KEY_THRESHOLD, 90).putBoolean(KEY_ENABLED, true).apply();
    }

    public boolean evaluateAlert(String volumeId, int usedPercentage) {
        if (!isAlertsEnabled()) return false;

        int threshold = getThresholdPercentage();
        String triggerKey = KEY_TRIGGERED_PREFIX + volumeId;
        boolean alreadyTriggered = prefs.getBoolean(triggerKey, false);

        if (usedPercentage >= threshold) {
            if (!alreadyTriggered) {
                // Trigger alert for the first time since crossing threshold
                prefs.edit().putBoolean(triggerKey, true).apply();
                return true;
            }
        } else {
            // Usage dropped below threshold, reset trigger state so new warning can fire if it crosses again
            if (alreadyTriggered) {
                prefs.edit().putBoolean(triggerKey, false).apply();
            }
        }

        return false;
    }
}
