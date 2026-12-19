package com.fileguard.app.security.passwordhouse;

/**
 * Domain model representing Master Password Vault configuration and verification parameters.
 */
public class PasswordVaultConfig {

    private final long id;
    private final int vaultVersion;
    private final String kdfAlgorithm;
    private final int kdfIterations;
    private final byte[] salt;
    private final byte[] verificationBlob;
    private final byte[] verificationIv;
    private final byte[] recoveryKeyHash;
    private final byte[] recoveryKeySalt;
    private final int autoLockSeconds;
    private final boolean biometricEnabled;
    private final long createdAt;
    private final long updatedAt;

    public PasswordVaultConfig(long id, int vaultVersion, String kdfAlgorithm, int kdfIterations,
                              byte[] salt, byte[] verificationBlob, byte[] verificationIv,
                              byte[] recoveryKeyHash, byte[] recoveryKeySalt, int autoLockSeconds,
                              boolean biometricEnabled, long createdAt, long updatedAt) {
        this.id = id;
        this.vaultVersion = vaultVersion;
        this.kdfAlgorithm = kdfAlgorithm != null ? kdfAlgorithm : "PBKDF2WithHmacSHA256";
        this.kdfIterations = kdfIterations;
        this.salt = salt;
        this.verificationBlob = verificationBlob;
        this.verificationIv = verificationIv;
        this.recoveryKeyHash = recoveryKeyHash;
        this.recoveryKeySalt = recoveryKeySalt;
        this.autoLockSeconds = autoLockSeconds;
        this.biometricEnabled = biometricEnabled;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public long getId() {
        return id;
    }

    public int getVaultVersion() {
        return vaultVersion;
    }

    public String getKdfAlgorithm() {
        return kdfAlgorithm;
    }

    public int getKdfIterations() {
        return kdfIterations;
    }

    public byte[] getSalt() {
        return salt;
    }

    public byte[] getVerificationBlob() {
        return verificationBlob;
    }

    public byte[] getVerificationIv() {
        return verificationIv;
    }

    public byte[] getRecoveryKeyHash() {
        return recoveryKeyHash;
    }

    public byte[] getRecoveryKeySalt() {
        return recoveryKeySalt;
    }

    public int getAutoLockSeconds() {
        return autoLockSeconds;
    }

    public boolean isBiometricEnabled() {
        return biometricEnabled;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public long getUpdatedAt() {
        return updatedAt;
    }
}
