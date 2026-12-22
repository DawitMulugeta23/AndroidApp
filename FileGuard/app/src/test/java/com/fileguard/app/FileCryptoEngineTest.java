package com.fileguard.app;

import com.fileguard.app.security.fileencryption.DecryptionResult;
import com.fileguard.app.security.fileencryption.EncryptionResult;
import com.fileguard.app.security.fileencryption.FileCryptoEngine;
import com.fileguard.app.security.fileencryption.FileKeyDerivationManager;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.crypto.spec.SecretKeySpec;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests for AES-256-GCM file cryptographic engine, key derivation, and header verification.
 */
public class FileCryptoEngineTest {

    @Test
    public void testKeyDerivationDeterministicForSameSaltAndPassword() throws Exception {
        char[] pwd = "SuperSecretPassword123!".toCharArray();
        byte[] salt = FileKeyDerivationManager.generateSalt();

        SecretKeySpec key1 = FileKeyDerivationManager.deriveKey(pwd, salt, 10000);
        SecretKeySpec key2 = FileKeyDerivationManager.deriveKey(pwd, salt, 10000);

        assertNotNull(key1);
        assertNotNull(key2);
        assertArrayEquals(key1.getEncoded(), key2.getEncoded());
    }

    @Test
    public void testKeyDerivationDifferentForDifferentSalts() throws Exception {
        char[] pwd = "SuperSecretPassword123!".toCharArray();
        byte[] salt1 = FileKeyDerivationManager.generateSalt();
        byte[] salt2 = FileKeyDerivationManager.generateSalt();

        SecretKeySpec key1 = FileKeyDerivationManager.deriveKey(pwd, salt1, 10000);
        SecretKeySpec key2 = FileKeyDerivationManager.deriveKey(pwd, salt2, 10000);

        assertNotNull(key1);
        assertNotNull(key2);
        boolean identical = true;
        for (int i = 0; i < key1.getEncoded().length; i++) {
            if (key1.getEncoded()[i] != key2.getEncoded()[i]) {
                identical = false;
                break;
            }
        }
        assertFalse(identical);
    }

    @Test
    public void testEncryptionDecryptionRoundTrip() {
        String plaintext = "Milestone 3 Secret Data: AES-256-GCM streaming encryption verified.";
        byte[] plainBytes = plaintext.getBytes(StandardCharsets.UTF_8);
        char[] password = "StrongPassword#2026".toCharArray();

        ByteArrayInputStream in = new ByteArrayInputStream(plainBytes);
        ByteArrayOutputStream out = new ByteArrayOutputStream();

        AtomicBoolean cancel = new AtomicBoolean(false);

        EncryptionResult encResult = FileCryptoEngine.encrypt(
                null, in, out, plainBytes.length, password, "test.txt", "text/plain", cancel, null
        );

        assertTrue(encResult.isSuccess());

        byte[] cipherData = out.toByteArray();
        ByteArrayInputStream cipherIn = new ByteArrayInputStream(cipherData);
        ByteArrayOutputStream plainOut = new ByteArrayOutputStream();

        DecryptionResult decResult = FileCryptoEngine.decrypt(
                null, cipherIn, plainOut, cipherData.length, password, cancel, null
        );

        assertTrue(decResult.isSuccess());
        assertEquals("test.txt", decResult.getOriginalFilename());
        assertArrayEquals(plainBytes, plainOut.toByteArray());
    }

    @Test
    public void testIncorrectPasswordFailsDecryption() {
        String plaintext = "Confidential Payload";
        byte[] plainBytes = plaintext.getBytes(StandardCharsets.UTF_8);
        char[] correctPassword = "CorrectPassword123".toCharArray();
        char[] wrongPassword = "WrongPassword999!".toCharArray();

        ByteArrayInputStream in = new ByteArrayInputStream(plainBytes);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        AtomicBoolean cancel = new AtomicBoolean(false);

        FileCryptoEngine.encrypt(null, in, out, plainBytes.length, correctPassword, "secret.txt", "text/plain", cancel, null);

        byte[] cipherData = out.toByteArray();
        ByteArrayInputStream cipherIn = new ByteArrayInputStream(cipherData);
        ByteArrayOutputStream plainOut = new ByteArrayOutputStream();

        DecryptionResult decResult = FileCryptoEngine.decrypt(
                null, cipherIn, plainOut, cipherData.length, wrongPassword, cancel, null
        );

        assertFalse(decResult.isSuccess());
    }
}
