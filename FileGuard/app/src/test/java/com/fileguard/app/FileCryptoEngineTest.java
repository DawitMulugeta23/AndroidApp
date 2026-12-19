package com.fileguard.app;

import com.fileguard.app.security.fileencryption.FileCryptoEngine;
import com.fileguard.app.security.fileencryption.FileKeyDerivationManager;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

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
}
