package com.fileguard.app.security.fileencryption;

import org.bouncycastle.crypto.generators.Argon2BytesGenerator;
import org.bouncycastle.crypto.params.Argon2Parameters;

import java.security.SecureRandom;
import javax.crypto.spec.SecretKeySpec;

/**
 * Key derivation manager implementing Argon2id (version 1.3) via Bouncy Castle.
 * Default parameters: 64 MB memory cost (65536 KB), 3 iterations (time cost), 1 parallelism, 256-bit key.
 */
public class Argon2idKeyDerivation {

    public static final int DEFAULT_MEMORY_KB = 65536; // 64 MB
    public static final int DEFAULT_ITERATIONS = 3;    // Time cost
    public static final int DEFAULT_PARALLELISM = 1;
    public static final int KEY_LENGTH_BYTES = 32;     // 256-bit key
    public static final int SALT_LENGTH_BYTES = 16;

    public static byte[] generateSalt() {
        SecureRandom random = new SecureRandom();
        byte[] salt = new byte[SALT_LENGTH_BYTES];
        random.nextBytes(salt);
        return salt;
    }

    public static SecretKeySpec deriveKey(char[] password, byte[] salt, int memoryKb, int iterations, int parallelism) throws Exception {
        if (password == null || password.length == 0) {
            throw new IllegalArgumentException("Password cannot be empty");
        }
        if (salt == null || salt.length < 8) {
            throw new IllegalArgumentException("Salt must be at least 8 bytes");
        }
        if (memoryKb < 1024 || memoryKb > 1048576) {
            throw new IllegalArgumentException("Invalid memory cost: must be between 1 MB and 1024 MB");
        }
        if (iterations < 1 || iterations > 100) {
            throw new IllegalArgumentException("Invalid iterations: must be between 1 and 100");
        }
        if (parallelism < 1 || parallelism > 16) {
            throw new IllegalArgumentException("Invalid parallelism: must be between 1 and 16");
        }

        Argon2Parameters.Builder builder = new Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                .version(Argon2Parameters.ARGON2_VERSION_13)
                .withSalt(salt)
                .withMemoryKB(memoryKb)
                .withIterations(iterations)
                .withParallelism(parallelism);

        Argon2Parameters parameters = builder.build();
        Argon2BytesGenerator generator = new Argon2BytesGenerator();
        generator.init(parameters);

        byte[] derivedKeyBytes = new byte[KEY_LENGTH_BYTES];
        byte[] passwordBytes = new String(password).getBytes(java.nio.charset.StandardCharsets.UTF_8);

        try {
            generator.generateBytes(passwordBytes, derivedKeyBytes, 0, derivedKeyBytes.length);
        } finally {
            // Clear password bytes in memory
            java.util.Arrays.fill(passwordBytes, (byte) 0);
        }

        return new SecretKeySpec(derivedKeyBytes, "AES");
    }
}
