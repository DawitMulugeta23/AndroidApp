package com.fileguard.app.security;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

public final class AppLockManager {
    private static boolean unlockedInCurrentProcess;
    private static final String PREFS = "fileguard_app_lock";
    private static final String ENABLED = "enabled";
    private static final String PASSWORD_SALT = "password_salt";
    private static final String PASSWORD_HASH = "password_hash";
    private static final String RECOVERY_SALT = "recovery_salt";
    private static final String RECOVERY_HASH = "recovery_hash";
    private static final String BIOMETRIC = "biometric";
    private static final String AUTO_LOCK_SECONDS = "auto_lock_seconds";
    private static final String PROFILE_URI = "profile_uri";
    private static final String LAST_UNLOCKED_AT = "last_unlocked_at";
    private static final String LAST_BACKGROUNDED_AT = "last_backgrounded_at";
    private static final String FORCE_LOCKED = "force_locked";

    private final SharedPreferences prefs;

    public AppLockManager(Context context) {
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public boolean isEnabled() { return prefs.getBoolean(ENABLED, false); }
    public boolean isBiometricEnabled() { return prefs.getBoolean(BIOMETRIC, false); }
    public int getAutoLockSeconds() { return prefs.getInt(AUTO_LOCK_SECONDS, 30); }
    public String getProfileUri() { return prefs.getString(PROFILE_URI, ""); }

    public void setEnabled(boolean enabled) { prefs.edit().putBoolean(ENABLED, enabled).apply(); }
    public void setBiometricEnabled(boolean enabled) { prefs.edit().putBoolean(BIOMETRIC, enabled).apply(); }
    public void setAutoLockSeconds(int seconds) { prefs.edit().putInt(AUTO_LOCK_SECONDS, seconds).apply(); }
    public void setProfileUri(String uri) { prefs.edit().putString(PROFILE_URI, uri).apply(); }
    public void markUnlocked() {
        unlockedInCurrentProcess = true;
        prefs.edit()
                .putBoolean(FORCE_LOCKED, false)
                .putLong(LAST_UNLOCKED_AT, System.currentTimeMillis())
                .apply();
    }
    public void markBackgrounded() {
        unlockedInCurrentProcess = false;
        prefs.edit().putLong(LAST_BACKGROUNDED_AT, System.currentTimeMillis()).apply();
    }

    public void markLockedImmediately() {
        unlockedInCurrentProcess = false;
        prefs.edit()
                .putBoolean(FORCE_LOCKED, true)
                .putLong(LAST_BACKGROUNDED_AT, 0L)
                .apply();
    }

    public boolean shouldLockOnResume() {
        if (!isEnabled()) return false;
        if (prefs.getBoolean(FORCE_LOCKED, false)) return true;
        if (unlockedInCurrentProcess) return false;
        long backgroundedAt = prefs.getLong(LAST_BACKGROUNDED_AT, 0);
        if (backgroundedAt == 0) return true;
        long elapsedSeconds = (System.currentTimeMillis() - backgroundedAt) / 1000;
        int threshold = getAutoLockSeconds();
        return threshold <= 0 || elapsedSeconds >= threshold;
    }

    public boolean setPassword(char[] password) {
        return setCredential(PASSWORD_SALT, PASSWORD_HASH, password);
    }

    public boolean setRecoveryPassword(char[] password) {
        return setCredential(RECOVERY_SALT, RECOVERY_HASH, password);
    }

    public boolean verifyPassword(char[] password) {
        return verifyCredential(PASSWORD_SALT, PASSWORD_HASH, password);
    }

    public boolean verifyRecoveryPassword(char[] password) {
        return verifyCredential(RECOVERY_SALT, RECOVERY_HASH, password);
    }

    private boolean setCredential(String saltKey, String hashKey, char[] password) {
        try {
            byte[] salt = PasswordSecurity.generateSalt();
            byte[] hash = PasswordSecurity.hashPassword(password, salt);
            prefs.edit()
                    .putString(saltKey, Base64.encodeToString(salt, Base64.NO_WRAP))
                    .putString(hashKey, Base64.encodeToString(hash, Base64.NO_WRAP))
                    .apply();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private boolean verifyCredential(String saltKey, String hashKey, char[] password) {
        try {
            String saltValue = prefs.getString(saltKey, "");
            String hashValue = prefs.getString(hashKey, "");
            if (saltValue.isEmpty() || hashValue.isEmpty()) return false;
            byte[] hash = PasswordSecurity.hashPassword(password,
                    Base64.decode(saltValue, Base64.NO_WRAP));
            byte[] stored = Base64.decode(hashValue, Base64.NO_WRAP);
            if (hash.length != stored.length) return false;
            int result = 0;
            for (int i = 0; i < hash.length; i++) result |= hash[i] ^ stored[i];
            return result == 0;
        } catch (Exception e) {
            return false;
        }
    }
}
