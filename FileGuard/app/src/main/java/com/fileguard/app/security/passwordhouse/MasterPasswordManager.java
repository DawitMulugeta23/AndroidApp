package com.fileguard.app.security.passwordhouse;

import android.content.Context;

import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.utils.AppLogger;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Locale;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

/**
 * Manager handling Master Password setup, envelope-encrypted DEK lifecycle,
 * dual AES-256-GCM wrapping (password KEK + recovery key KEK), lazy v1->v2 migration,
 * unconfirmed recovery key re-issuance, failed attempt backoff, and active key lifecycle.
 */
public class MasterPasswordManager {

    private static final String TAG = "MasterPasswordManager";
    private static final String VERIFICATION_TOKEN = "FILEGUARD_VAULT_OK";
    public static final int VAULT_VERSION_ENVELOPE = 2;
    private static final int DEK_LENGTH_BYTES = 32;

    static final byte[] AAD_PASSWORD_WRAP = "FG_DEK_PASSWORD_WRAP".getBytes(StandardCharsets.UTF_8);
    static final byte[] AAD_RECOVERY_WRAP = "FG_DEK_RECOVERY_WRAP".getBytes(StandardCharsets.UTF_8);

    public static final class RecoveryKeyPrompt {
        private final String recoveryKey;
        private final boolean oldKeyInvalidated;

        public RecoveryKeyPrompt(String recoveryKey, boolean oldKeyInvalidated) {
            this.recoveryKey = recoveryKey;
            this.oldKeyInvalidated = oldKeyInvalidated;
        }

        public String getRecoveryKey() {
            return recoveryKey;
        }

        public boolean isOldKeyInvalidated() {
            return oldKeyInvalidated;
        }
    }

    private static MasterPasswordManager instance;
    private final PasswordRepository repository;
    private final int defaultKdfIterations;

    private SecretKey activeVaultKey;
    private boolean isUnlocked = false;
    private int failedAttemptsCount = 0;
    private RecoveryKeyPrompt pendingRecoveryKeyPrompt;

    private MasterPasswordManager(Context context) {
        this(new PasswordRepositoryImpl(DatabaseHelper.getInstance(context.getApplicationContext())),
                PasswordKeyDerivation.DEFAULT_ITERATIONS);
    }

    MasterPasswordManager(PasswordRepository repository) {
        this(repository, PasswordKeyDerivation.DEFAULT_ITERATIONS);
    }

    MasterPasswordManager(PasswordRepository repository, int defaultKdfIterations) {
        this.repository = repository;
        this.defaultKdfIterations = Math.max(1000, defaultKdfIterations);
    }

    public static synchronized MasterPasswordManager getInstance(Context context) {
        if (instance == null) {
            instance = new MasterPasswordManager(context);
        }
        return instance;
    }

    public boolean isVaultInitialized() {
        return repository.getVaultConfig() != null;
    }

    public boolean isVaultUnlocked() {
        return isUnlocked && activeVaultKey != null;
    }

    public SecretKey getActiveVaultKey() {
        return isUnlocked ? activeVaultKey : null;
    }

    public synchronized RecoveryKeyPrompt consumePendingRecoveryKeyPrompt() {
        RecoveryKeyPrompt prompt = pendingRecoveryKeyPrompt;
        pendingRecoveryKeyPrompt = null;
        return prompt;
    }

    public String setupVault(char[] masterPassword) throws Exception {
        if (isVaultInitialized()) {
            throw new IllegalStateException("Vault is already initialized");
        }
        if (masterPassword == null || masterPassword.length < 6) {
            throw new IllegalArgumentException("Master password must be at least 6 characters long");
        }

        byte[] dekBytes = new byte[DEK_LENGTH_BYTES];
        SecretKey pwKek = null;
        SecretKey recKek = null;
        char[] recoveryChars = null;
        try {
            new SecureRandom().nextBytes(dekBytes);
            SecretKey dek = new SecretKeySpec(dekBytes, "AES");

            // Wrap DEK with password-derived KEK
            byte[] pwSalt = PasswordKeyDerivation.generateSalt();
            pwKek = PasswordKeyDerivation.deriveKey(masterPassword, pwSalt, defaultKdfIterations);
            PasswordCryptoEngine.EncryptedBlob wrappedByPw =
                    PasswordCryptoEngine.encryptBytes(dekBytes, pwKek, AAD_PASSWORD_WRAP);

            // Wrap DEK with recovery-key-derived KEK (separate salt)
            String recoveryKey = generateRecoveryKey();
            recoveryChars = recoveryKey.toCharArray();
            byte[] recoverySalt = PasswordKeyDerivation.generateSalt();
            recKek = PasswordKeyDerivation.deriveKey(recoveryChars, recoverySalt, defaultKdfIterations);
            PasswordCryptoEngine.EncryptedBlob wrappedByRec =
                    PasswordCryptoEngine.encryptBytes(dekBytes, recKek, AAD_RECOVERY_WRAP);

            // Encrypt verification token using the DEK
            PasswordCryptoEngine.EncryptedBlob verificationBlob =
                    PasswordCryptoEngine.encrypt(VERIFICATION_TOKEN, dek);

            long now = System.currentTimeMillis();
            PasswordVaultConfig config = new PasswordVaultConfig(
                    1L, VAULT_VERSION_ENVELOPE, PasswordKeyDerivation.KDF_ALGORITHM, defaultKdfIterations,
                    pwSalt, verificationBlob.getCipherText(), verificationBlob.getIv(),
                    null, recoverySalt,
                    wrappedByPw.getCipherText(), wrappedByPw.getIv(),
                    wrappedByRec.getCipherText(), wrappedByRec.getIv(),
                    false, 300, false, now, now
            );
            repository.saveVaultConfig(config);

            this.activeVaultKey = dek;
            this.isUnlocked = true;
            this.failedAttemptsCount = 0;
            synchronized (this) {
                this.pendingRecoveryKeyPrompt = new RecoveryKeyPrompt(recoveryKey, false);
            }

            AppLogger.i(TAG, "Envelope-encrypted Master Password Vault initialized.");
            return recoveryKey;
        } finally {
            zeroBytes(dekBytes);
            zeroKey(pwKek);
            zeroKey(recKek);
            zeroChars(recoveryChars);
            zeroChars(masterPassword);
        }
    }

    public boolean unlockVault(char[] masterPassword) throws Exception {
        PasswordVaultConfig config = repository.getVaultConfig();
        if (config == null) {
            zeroChars(masterPassword);
            throw new IllegalStateException("Vault is not initialized");
        }

        if (failedAttemptsCount >= 3) {
            long delay = failedAttemptsCount >= 5 ? 5000 : 1000;
            Thread.sleep(delay);
        }

        SecretKey pwKek = null;
        byte[] dekBytes = null;
        try {
            if (config.hasWrappedDataKey()) {
                pwKek = PasswordKeyDerivation.deriveKey(masterPassword, config.getSalt(), config.getKdfIterations());
                dekBytes = PasswordCryptoEngine.decryptBytes(
                        config.getWrappedDekPassword(),
                        config.getWrappedDekPasswordIv(),
                        pwKek,
                        AAD_PASSWORD_WRAP
                );
                if (dekBytes.length != DEK_LENGTH_BYTES) {
                    throw new SecurityException("Invalid data key length");
                }
                SecretKey dek = new SecretKeySpec(dekBytes, "AES");
                String decryptedToken = PasswordCryptoEngine.decrypt(
                        config.getVerificationBlob(), config.getVerificationIv(), dek);
                if (!VERIFICATION_TOKEN.equals(decryptedToken)) {
                    throw new SecurityException("Verification token mismatch");
                }

                this.activeVaultKey = dek;
                this.isUnlocked = true;
                this.failedAttemptsCount = 0;

                if (!config.isRecoveryConfirmed()) {
                    reissueRecoveryKey(config, dekBytes, true);
                }

                AppLogger.i(TAG, "Vault unlocked successfully.");
                return true;
            } else {
                // Lazy v1 -> v2 migration: current password-derived key becomes the DEK
                // so existing password entries and private vault files need no re-encryption.
                pwKek = PasswordKeyDerivation.deriveKey(masterPassword, config.getSalt(), config.getKdfIterations());
                String decryptedToken = PasswordCryptoEngine.decrypt(
                        config.getVerificationBlob(), config.getVerificationIv(), pwKek);
                if (!VERIFICATION_TOKEN.equals(decryptedToken)) {
                    throw new SecurityException("Verification token mismatch");
                }

                dekBytes = pwKek.getEncoded();
                migrateLegacyVault(config, masterPassword, dekBytes);

                this.activeVaultKey = new SecretKeySpec(dekBytes, "AES");
                this.isUnlocked = true;
                this.failedAttemptsCount = 0;
                AppLogger.i(TAG, "Legacy vault migrated to envelope encryption (v2).");
                return true;
            }
        } catch (Exception e) {
            failedAttemptsCount++;
            AppLogger.w(TAG, "Failed unlock attempt (" + failedAttemptsCount + ")");
            throw new SecurityException("Incorrect Master Password");
        } finally {
            zeroBytes(dekBytes);
            zeroKey(pwKek);
            zeroChars(masterPassword);
        }
    }

    private void migrateLegacyVault(PasswordVaultConfig legacyConfig, char[] masterPassword, byte[] dekBytes) throws Exception {
        SecretKey newPwKek = null;
        SecretKey newRecKek = null;
        char[] recoveryChars = null;
        try {
            SecretKey dek = new SecretKeySpec(dekBytes, "AES");
            int iterations = Math.max(1000, legacyConfig.getKdfIterations());

            byte[] newPwSalt = PasswordKeyDerivation.generateSalt();
            newPwKek = PasswordKeyDerivation.deriveKey(masterPassword, newPwSalt, iterations);
            PasswordCryptoEngine.EncryptedBlob wrappedByPw =
                    PasswordCryptoEngine.encryptBytes(dekBytes, newPwKek, AAD_PASSWORD_WRAP);

            String newRecoveryKey = generateRecoveryKey();
            recoveryChars = newRecoveryKey.toCharArray();
            byte[] newRecSalt = PasswordKeyDerivation.generateSalt();
            newRecKek = PasswordKeyDerivation.deriveKey(recoveryChars, newRecSalt, iterations);
            PasswordCryptoEngine.EncryptedBlob wrappedByRec =
                    PasswordCryptoEngine.encryptBytes(dekBytes, newRecKek, AAD_RECOVERY_WRAP);

            PasswordCryptoEngine.EncryptedBlob verificationBlob =
                    PasswordCryptoEngine.encrypt(VERIFICATION_TOKEN, dek);

            long targetId = legacyConfig.getId() > 0 ? legacyConfig.getId() : 1L;
            PasswordVaultConfig migrated = new PasswordVaultConfig(
                    targetId, VAULT_VERSION_ENVELOPE, PasswordKeyDerivation.KDF_ALGORITHM, iterations,
                    newPwSalt, verificationBlob.getCipherText(), verificationBlob.getIv(),
                    null, newRecSalt,
                    wrappedByPw.getCipherText(), wrappedByPw.getIv(),
                    wrappedByRec.getCipherText(), wrappedByRec.getIv(),
                    false, legacyConfig.getAutoLockSeconds(), legacyConfig.isBiometricEnabled(),
                    legacyConfig.getCreatedAt(), System.currentTimeMillis()
            );
            repository.updateVaultConfig(migrated);

            synchronized (this) {
                this.pendingRecoveryKeyPrompt = new RecoveryKeyPrompt(newRecoveryKey, true);
            }
        } finally {
            zeroKey(newPwKek);
            zeroKey(newRecKek);
            zeroChars(recoveryChars);
        }
    }

    private void reissueRecoveryKey(PasswordVaultConfig config, byte[] dekBytes, boolean oldKeyInvalidated) throws Exception {
        SecretKey newRecKek = null;
        char[] recoveryChars = null;
        try {
            String newRecoveryKey = generateRecoveryKey();
            recoveryChars = newRecoveryKey.toCharArray();
            byte[] newRecSalt = PasswordKeyDerivation.generateSalt();
            int iterations = Math.max(1000, config.getKdfIterations());
            newRecKek = PasswordKeyDerivation.deriveKey(recoveryChars, newRecSalt, iterations);
            PasswordCryptoEngine.EncryptedBlob wrappedByRec =
                    PasswordCryptoEngine.encryptBytes(dekBytes, newRecKek, AAD_RECOVERY_WRAP);

            long targetId = config.getId() > 0 ? config.getId() : 1L;
            PasswordVaultConfig updated = new PasswordVaultConfig(
                    targetId, config.getVaultVersion(), config.getKdfAlgorithm(), config.getKdfIterations(),
                    config.getSalt(), config.getVerificationBlob(), config.getVerificationIv(),
                    null, newRecSalt,
                    config.getWrappedDekPassword(), config.getWrappedDekPasswordIv(),
                    wrappedByRec.getCipherText(), wrappedByRec.getIv(),
                    false, config.getAutoLockSeconds(), config.isBiometricEnabled(),
                    config.getCreatedAt(), System.currentTimeMillis()
            );
            repository.updateVaultConfig(updated);

            synchronized (this) {
                this.pendingRecoveryKeyPrompt = new RecoveryKeyPrompt(newRecoveryKey, oldKeyInvalidated);
            }
        } finally {
            zeroKey(newRecKek);
            zeroChars(recoveryChars);
        }
    }

    public void confirmRecoveryKeySaved() {
        PasswordVaultConfig config = repository.getVaultConfig();
        if (config != null && config.hasWrappedDataKey() && !config.isRecoveryConfirmed()) {
            long targetId = config.getId() > 0 ? config.getId() : 1L;
            PasswordVaultConfig updated = new PasswordVaultConfig(
                    targetId, config.getVaultVersion(), config.getKdfAlgorithm(), config.getKdfIterations(),
                    config.getSalt(), config.getVerificationBlob(), config.getVerificationIv(),
                    config.getRecoveryKeyHash(), config.getRecoveryKeySalt(),
                    config.getWrappedDekPassword(), config.getWrappedDekPasswordIv(),
                    config.getWrappedDekRecovery(), config.getWrappedDekRecoveryIv(),
                    true, config.getAutoLockSeconds(), config.isBiometricEnabled(),
                    config.getCreatedAt(), System.currentTimeMillis()
            );
            repository.updateVaultConfig(updated);
        }
        synchronized (this) {
            pendingRecoveryKeyPrompt = null;
        }
    }

    public boolean unlockWithRecoveryKey(String recoveryKeyInput, char[] newMasterPassword) throws Exception {
        if (newMasterPassword == null || newMasterPassword.length < 6) {
            zeroChars(newMasterPassword);
            throw new IllegalArgumentException("New master password must be at least 6 characters long");
        }
        PasswordVaultConfig config = repository.getVaultConfig();
        if (config == null) {
            zeroChars(newMasterPassword);
            throw new IllegalStateException("Vault is not initialized");
        }
        if (!config.hasWrappedDataKey()) {
            zeroChars(newMasterPassword);
            throw new IllegalStateException(
                    "Unlock once with your current master password to upgrade recovery before using a recovery key.");
        }
        if (recoveryKeyInput == null || recoveryKeyInput.trim().isEmpty()) {
            zeroChars(newMasterPassword);
            return false;
        }

        char[] normalizedRec = recoveryKeyInput.trim().toUpperCase(Locale.US).toCharArray();
        SecretKey recKek = null;
        SecretKey newPwKek = null;
        byte[] dekBytes = null;
        try {
            int iterations = Math.max(1000, config.getKdfIterations());
            recKek = PasswordKeyDerivation.deriveKey(normalizedRec, config.getRecoveryKeySalt(), iterations);

            try {
                dekBytes = PasswordCryptoEngine.decryptBytes(
                        config.getWrappedDekRecovery(),
                        config.getWrappedDekRecoveryIv(),
                        recKek,
                        AAD_RECOVERY_WRAP
                );
            } catch (Exception authFailure) {
                failedAttemptsCount++;
                AppLogger.w(TAG, "Failed recovery key attempt (" + failedAttemptsCount + ")");
                return false;
            }

            if (dekBytes.length != DEK_LENGTH_BYTES) {
                return false;
            }
            SecretKey dek = new SecretKeySpec(dekBytes, "AES");
            String decryptedToken = PasswordCryptoEngine.decrypt(
                    config.getVerificationBlob(), config.getVerificationIv(), dek);
            if (!VERIFICATION_TOKEN.equals(decryptedToken)) {
                return false;
            }

            // Re-wrap the existing DEK with the new master password only;
            // keep recovery wrap and all vault content untouched.
            byte[] newPwSalt = PasswordKeyDerivation.generateSalt();
            newPwKek = PasswordKeyDerivation.deriveKey(newMasterPassword, newPwSalt, iterations);
            PasswordCryptoEngine.EncryptedBlob newWrappedByPw =
                    PasswordCryptoEngine.encryptBytes(dekBytes, newPwKek, AAD_PASSWORD_WRAP);

            long targetId = config.getId() > 0 ? config.getId() : 1L;
            PasswordVaultConfig updated = new PasswordVaultConfig(
                    targetId, config.getVaultVersion(), config.getKdfAlgorithm(), iterations,
                    newPwSalt, config.getVerificationBlob(), config.getVerificationIv(),
                    null, config.getRecoveryKeySalt(),
                    newWrappedByPw.getCipherText(), newWrappedByPw.getIv(),
                    config.getWrappedDekRecovery(), config.getWrappedDekRecoveryIv(),
                    config.isRecoveryConfirmed(), config.getAutoLockSeconds(), config.isBiometricEnabled(),
                    config.getCreatedAt(), System.currentTimeMillis()
            );
            repository.updateVaultConfig(updated);

            this.activeVaultKey = dek;
            this.isUnlocked = true;
            this.failedAttemptsCount = 0;
            AppLogger.i(TAG, "Vault recovered and password wrap updated.");
            return true;
        } finally {
            zeroBytes(dekBytes);
            zeroKey(recKek);
            zeroKey(newPwKek);
            zeroChars(normalizedRec);
            zeroChars(newMasterPassword);
        }
    }

    public void lockVault() {
        this.activeVaultKey = null;
        this.isUnlocked = false;
        synchronized (this) {
            this.pendingRecoveryKeyPrompt = null;
        }
        AppLogger.i(TAG, "Master Password Vault locked.");
    }

    private String generateRecoveryKey() {
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"; // Base32 ambiguous-free
        SecureRandom random = new SecureRandom();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 24; i++) {
            if (i > 0 && i % 4 == 0) sb.append("-");
            sb.append(chars.charAt(random.nextInt(chars.length())));
        }
        return sb.toString();
    }

    private static void zeroBytes(byte[] bytes) {
        if (bytes != null) {
            Arrays.fill(bytes, (byte) 0);
        }
    }

    private static void zeroChars(char[] chars) {
        if (chars != null) {
            Arrays.fill(chars, '\0');
        }
    }

    private static void zeroKey(SecretKey key) {
        if (key == null) return;
        try {
            byte[] encoded = key.getEncoded();
            if (encoded != null) {
                Arrays.fill(encoded, (byte) 0);
            }
        } catch (Exception ignored) {
        }
    }
}
