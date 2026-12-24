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
    private final byte[] wrappedDekPassword;
    private final byte[] wrappedDekPasswordIv;
    private final byte[] wrappedDekRecovery;
    private final byte[] wrappedDekRecoveryIv;
    private final boolean recoveryConfirmed;
    private final int autoLockSeconds;
    private final boolean biometricEnabled;
    private final long createdAt;
    private final long updatedAt;

    public PasswordVaultConfig(long id, int vaultVersion, String kdfAlgorithm, int kdfIterations,
                              byte[] salt, byte[] verificationBlob, byte[] verificationIv,
                              byte[] recoveryKeyHash, byte[] recoveryKeySalt, int autoLockSeconds,
                              boolean biometricEnabled, long createdAt, long updatedAt) {
        this(id, vaultVersion, kdfAlgorithm, kdfIterations, salt, verificationBlob, verificationIv,
                recoveryKeyHash, recoveryKeySalt, null, null, null, null, false,
                autoLockSeconds, biometricEnabled, createdAt, updatedAt);
    }

    public PasswordVaultConfig(long id, int vaultVersion, String kdfAlgorithm, int kdfIterations,
                              byte[] salt, byte[] verificationBlob, byte[] verificationIv,
                              byte[] recoveryKeyHash, byte[] recoveryKeySalt,
                              byte[] wrappedDekPassword, byte[] wrappedDekPasswordIv,
                              byte[] wrappedDekRecovery, byte[] wrappedDekRecoveryIv,
                              boolean recoveryConfirmed, int autoLockSeconds,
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
        this.wrappedDekPassword = wrappedDekPassword;
        this.wrappedDekPasswordIv = wrappedDekPasswordIv;
        this.wrappedDekRecovery = wrappedDekRecovery;
        this.wrappedDekRecoveryIv = wrappedDekRecoveryIv;
        this.recoveryConfirmed = recoveryConfirmed;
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

    public byte[] getWrappedDekPassword() {
        return wrappedDekPassword;
    }

    public byte[] getWrappedDekPasswordIv() {
        return wrappedDekPasswordIv;
    }

    public byte[] getWrappedDekRecovery() {
        return wrappedDekRecovery;
    }

    public byte[] getWrappedDekRecoveryIv() {
        return wrappedDekRecoveryIv;
    }

    public boolean isRecoveryConfirmed() {
        return recoveryConfirmed;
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

    public boolean hasWrappedDataKey() {
        return vaultVersion >= 2
                && wrappedDekPassword != null && wrappedDekPasswordIv != null
                && wrappedDekRecovery != null && wrappedDekRecoveryIv != null
                && recoveryKeySalt != null;
    }
}
