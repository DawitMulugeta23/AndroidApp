package com.fileguard.app.security.passwordhouse;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Encrypted payload engine executing AES-256-GCM authenticated encryption/decryption for credentials.
 */
public class PasswordCryptoEngine {

    private static final String CIPHER_TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int GCM_TAG_LENGTH_BITS = 128;
    private static final int GCM_IV_LENGTH_BYTES = 12;

    public static class EncryptedBlob {
        private final byte[] cipherText;
        private final byte[] iv;

        public EncryptedBlob(byte[] cipherText, byte[] iv) {
            this.cipherText = cipherText;
            this.iv = iv;
        }

        public byte[] getCipherText() {
            return cipherText;
        }

        public byte[] getIv() {
            return iv;
        }
    }

    public static EncryptedBlob encrypt(String plaintext, SecretKey key) throws Exception {
        if (plaintext == null) plaintext = "";
        return encryptBytes(plaintext.getBytes(StandardCharsets.UTF_8), key, null);
    }

    public static EncryptedBlob encryptBytes(byte[] plaintext, SecretKey key, byte[] aad) throws Exception {
        if (plaintext == null) throw new IllegalArgumentException("Plaintext bytes cannot be null");
        if (key == null) throw new IllegalArgumentException("Encryption key cannot be null");

        byte[] iv = new byte[GCM_IV_LENGTH_BYTES];
        new SecureRandom().nextBytes(iv);

        Cipher cipher = Cipher.getInstance(CIPHER_TRANSFORMATION);
        GCMParameterSpec spec = new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv);
        cipher.init(Cipher.ENCRYPT_MODE, key, spec);
        if (aad != null && aad.length > 0) {
            cipher.updateAAD(aad);
        }

        byte[] cipherText = cipher.doFinal(plaintext);
        return new EncryptedBlob(cipherText, iv);
    }

    public static String decrypt(byte[] cipherText, byte[] iv, SecretKey key) throws Exception {
        byte[] plaintextBytes = decryptBytes(cipherText, iv, key, null);
        return new String(plaintextBytes, StandardCharsets.UTF_8);
    }

    public static byte[] decryptBytes(byte[] cipherText, byte[] iv, SecretKey key, byte[] aad) throws Exception {
        if (cipherText == null || iv == null || key == null) {
            throw new IllegalArgumentException("Invalid cipher parameters");
        }

        Cipher cipher = Cipher.getInstance(CIPHER_TRANSFORMATION);
        GCMParameterSpec spec = new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv);
        cipher.init(Cipher.DECRYPT_MODE, key, spec);
        if (aad != null && aad.length > 0) {
            cipher.updateAAD(aad);
        }

        return cipher.doFinal(cipherText);
    }
}
