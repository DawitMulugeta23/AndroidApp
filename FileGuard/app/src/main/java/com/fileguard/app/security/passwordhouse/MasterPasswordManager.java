package com.fileguard.app.security.passwordhouse;

import android.content.Context;

import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.utils.AppLogger;

import java.security.SecureRandom;

import javax.crypto.SecretKey;

/**
 * Manager handling Master Password setup, vault verification blob checks,
 * recovery key generation & verification, failed attempt backoff, and active key lifecycle.
 */
public class MasterPasswordManager {

    private static final String TAG = "MasterPasswordManager";
    private static final String VERIFICATION_TOKEN = "FILEGUARD_VAULT_OK";

    private static MasterPasswordManager instance;
    private final PasswordRepository repository;

    private SecretKey activeVaultKey;
    private boolean isUnlocked = false;
    private int failedAttemptsCount = 0;

    private MasterPasswordManager(Context context) {
        this.repository = new PasswordRepositoryImpl(DatabaseHelper.getInstance(context.getApplicationContext()));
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

    public String setupVault(char[] masterPassword) throws Exception {
        if (isVaultInitialized()) {
            throw new IllegalStateException("Vault is already initialized");
        }
        if (masterPassword == null || masterPassword.length < 6) {
            throw new IllegalArgumentException("Master password must be at least 6 characters long");
        }

        // 1. Generate salt & derive 256-bit key
        byte[] salt = PasswordKeyDerivation.generateSalt();
        SecretKey key = PasswordKeyDerivation.deriveKey(masterPassword, salt, PasswordKeyDerivation.DEFAULT_ITERATIONS);

        // 2. Encrypt verification token
        PasswordCryptoEngine.EncryptedBlob verificationBlob = PasswordCryptoEngine.encrypt(VERIFICATION_TOKEN, key);

        // 3. Generate high-entropy 24-char recovery key
        String recoveryKey = generateRecoveryKey();
        byte[] recoverySalt = PasswordKeyDerivation.generateSalt();
        SecretKey recKey = PasswordKeyDerivation.deriveKey(recoveryKey.toCharArray(), recoverySalt, PasswordKeyDerivation.DEFAULT_ITERATIONS);

        // 4. Save Vault Config in SQLite
        PasswordVaultConfig config = new PasswordVaultConfig(
                1, 1, PasswordKeyDerivation.KDF_ALGORITHM, PasswordKeyDerivation.DEFAULT_ITERATIONS,
                salt, verificationBlob.getCipherText(), verificationBlob.getIv(),
                recKey.getEncoded(), recoverySalt, 300, false, System.currentTimeMillis(), System.currentTimeMillis()
        );
        repository.saveVaultConfig(config);

        this.activeVaultKey = key;
        this.isUnlocked = true;
        this.failedAttemptsCount = 0;

        AppLogger.i(TAG, "Master Password Vault setup successfully.");
        return recoveryKey;
    }

    public boolean unlockVault(char[] masterPassword) throws Exception {
        PasswordVaultConfig config = repository.getVaultConfig();
        if (config == null) {
            throw new IllegalStateException("Vault is not initialized");
        }

        if (failedAttemptsCount >= 3) {
            long delay = failedAttemptsCount >= 5 ? 5000 : 1000;
            Thread.sleep(delay);
        }

        try {
            SecretKey candidateKey = PasswordKeyDerivation.deriveKey(masterPassword, config.getSalt(), config.getKdfIterations());
            String decryptedToken = PasswordCryptoEngine.decrypt(config.getVerificationBlob(), config.getVerificationIv(), candidateKey);

            if (VERIFICATION_TOKEN.equals(decryptedToken)) {
                this.activeVaultKey = candidateKey;
                this.isUnlocked = true;
                this.failedAttemptsCount = 0;
                AppLogger.i(TAG, "Vault unlocked successfully.");
                return true;
            }
        } catch (Exception e) {
            failedAttemptsCount++;
            AppLogger.w(TAG, "Failed unlock attempt (" + failedAttemptsCount + ")");
        }

        throw new SecurityException("Incorrect Master Password");
    }

    public boolean unlockWithRecoveryKey(String recoveryKeyInput, char[] newMasterPassword) throws Exception {
        PasswordVaultConfig config = repository.getVaultConfig();
        if (config == null || recoveryKeyInput == null) return false;

        SecretKey candidateRecKey = PasswordKeyDerivation.deriveKey(recoveryKeyInput.trim().toCharArray(), config.getRecoveryKeySalt(), config.getKdfIterations());

        if (java.util.Arrays.equals(candidateRecKey.getEncoded(), config.getRecoveryKeyHash())) {
            // Recovery key verified! Reset vault with new master password
            byte[] newSalt = PasswordKeyDerivation.generateSalt();
            SecretKey newKey = PasswordKeyDerivation.deriveKey(newMasterPassword, newSalt, PasswordKeyDerivation.DEFAULT_ITERATIONS);
            PasswordCryptoEngine.EncryptedBlob newVerificationBlob = PasswordCryptoEngine.encrypt(VERIFICATION_TOKEN, newKey);

            PasswordVaultConfig newConfig = new PasswordVaultConfig(
                    config.getId(), config.getVaultVersion(), config.getKdfAlgorithm(), config.getKdfIterations(),
                    newSalt, newVerificationBlob.getCipherText(), newVerificationBlob.getIv(),
                    config.getRecoveryKeyHash(), config.getRecoveryKeySalt(), config.getAutoLockSeconds(),
                    config.isBiometricEnabled(), config.getCreatedAt(), System.currentTimeMillis()
            );
            repository.updateVaultConfig(newConfig);

            this.activeVaultKey = newKey;
            this.isUnlocked = true;
            this.failedAttemptsCount = 0;
            return true;
        }

        return false;
    }

    public void lockVault() {
        this.activeVaultKey = null;
        this.isUnlocked = false;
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
}
