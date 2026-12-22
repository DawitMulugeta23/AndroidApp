package com.fileguard.app.security.fileencryption;

import java.security.SecureRandom;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * KDF Dispatcher managing both PBKDF2-HMAC-SHA256 (Legacy, ID = 1) and Argon2id (New default, ID = 2).
 */
public class FileKeyDerivationManager {

    public static final byte KDF_PBKDF2_HMAC_SHA256 = 1;
    public static final byte KDF_ARGON2ID = 2;

    public static final int DEFAULT_PBKDF2_ITERATIONS = 100000;
    public static final int KEY_LENGTH_BITS = 256;
    public static final int SALT_LENGTH_BYTES = 16;
    public static final String KDF_ALGORITHM = "PBKDF2WithHmacSHA256";

    public static byte[] generateSalt() {
        SecureRandom random = new SecureRandom();
        byte[] salt = new byte[SALT_LENGTH_BYTES];
        random.nextBytes(salt);
        return salt;
    }

    public static SecretKeySpec deriveKey(char[] password, byte[] salt, byte kdfId, int iterations, int memoryKb, int parallelism) throws Exception {
        if (kdfId == KDF_ARGON2ID) {
            return Argon2idKeyDerivation.deriveKey(
                    password,
                    salt,
                    memoryKb > 0 ? memoryKb : Argon2idKeyDerivation.DEFAULT_MEMORY_KB,
                    iterations > 0 ? iterations : Argon2idKeyDerivation.DEFAULT_ITERATIONS,
                    parallelism > 0 ? parallelism : Argon2idKeyDerivation.DEFAULT_PARALLELISM
            );
        } else {
            // Default PBKDF2
            int iter = iterations > 0 ? iterations : DEFAULT_PBKDF2_ITERATIONS;
            if (password == null || password.length == 0) {
                throw new IllegalArgumentException("Password cannot be empty");
            }
            if (salt == null || salt.length < 8) {
                throw new IllegalArgumentException("Salt must be at least 8 bytes");
            }
            if (iter < 1000) {
                throw new IllegalArgumentException("KDF iterations count must be at least 1000");
            }

            PBEKeySpec spec = new PBEKeySpec(password, salt, iter, KEY_LENGTH_BITS);
            SecretKeyFactory skf = SecretKeyFactory.getInstance(KDF_ALGORITHM);
            byte[] keyBytes = skf.generateSecret(spec).getEncoded();
            spec.clearPassword();

            return new SecretKeySpec(keyBytes, "AES");
        }
    }

    public static SecretKeySpec deriveKey(char[] password, byte[] salt, int iterations) throws Exception {
        return deriveKey(password, salt, KDF_PBKDF2_HMAC_SHA256, iterations, 0, 0);
    }
}
