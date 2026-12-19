package com.fileguard.app.security.fileencryption;

import java.security.SecureRandom;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Key derivation manager using PBKDF2WithHmacSHA256 with 100,000 iterations and 16-byte random salt.
 * Generates 256-bit AES symmetric keys for file encryption.
 */
public class FileKeyDerivationManager {

    public static final int DEFAULT_ITERATIONS = 100000;
    public static final int KEY_LENGTH_BITS = 256;
    public static final int SALT_LENGTH_BYTES = 16;
    public static final String KDF_ALGORITHM = "PBKDF2WithHmacSHA256";

    public static byte[] generateSalt() {
        SecureRandom random = new SecureRandom();
        byte[] salt = new byte[SALT_LENGTH_BYTES];
        random.nextBytes(salt);
        return salt;
    }

    public static SecretKeySpec deriveKey(char[] password, byte[] salt, int iterations) throws Exception {
        if (password == null || password.length == 0) {
            throw new IllegalArgumentException("Password cannot be empty");
        }
        if (salt == null || salt.length < 8) {
            throw new IllegalArgumentException("Salt must be at least 8 bytes");
        }
        if (iterations < 1000) {
            throw new IllegalArgumentException("KDF iterations count must be at least 1000");
        }

        PBEKeySpec spec = new PBEKeySpec(password, salt, iterations, KEY_LENGTH_BITS);
        SecretKeyFactory skf = SecretKeyFactory.getInstance(KDF_ALGORITHM);
        byte[] keyBytes = skf.generateSecret(spec).getEncoded();
        spec.clearPassword();

        return new SecretKeySpec(keyBytes, "AES");
    }
}
