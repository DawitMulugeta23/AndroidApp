package com.fileguard.app;

import com.fileguard.app.security.fileencryption.Argon2idKeyDerivation;
import com.fileguard.app.security.fileencryption.DecryptionResult;
import com.fileguard.app.security.fileencryption.EncryptionResult;
import com.fileguard.app.security.fileencryption.FileCryptoEngine;
import com.fileguard.app.security.fileencryption.FileKeyDerivationManager;
import com.fileguard.app.security.fileencryption.FileEncryptionMetadata;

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
 * Unit tests verifying Argon2id key derivation, KDF dispatcher routing,
 * Argon2id file encryption/decryption, and legacy PBKDF2 compatibility.
 */
public class Argon2idTest {

    @Test
    public void testArgon2idKeyDerivationValid() throws Exception {
        char[] pwd = "Argon2idSecurePassword!".toCharArray();
        byte[] salt = Argon2idKeyDerivation.generateSalt();

        SecretKeySpec key1 = Argon2idKeyDerivation.deriveKey(pwd, salt, 65536, 3, 1);
        SecretKeySpec key2 = Argon2idKeyDerivation.deriveKey(pwd, salt, 65536, 3, 1);

        assertNotNull(key1);
        assertNotNull(key2);
        assertEquals("AES", key1.getAlgorithm());
        assertArrayEquals(key1.getEncoded(), key2.getEncoded());
        assertEquals(32, key1.getEncoded().length); // 256-bit key
    }

    @Test
    public void testArgon2idDifferentSaltsDiffer() throws Exception {
        char[] pwd = "Argon2idSecurePassword!".toCharArray();
        byte[] salt1 = Argon2idKeyDerivation.generateSalt();
        byte[] salt2 = Argon2idKeyDerivation.generateSalt();

        SecretKeySpec key1 = Argon2idKeyDerivation.deriveKey(pwd, salt1, 65536, 3, 1);
        SecretKeySpec key2 = Argon2idKeyDerivation.deriveKey(pwd, salt2, 65536, 3, 1);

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
    public void testKdfDispatcherRouting() throws Exception {
        char[] pwd = "DispatcherTestPassword".toCharArray();
        byte[] salt = FileKeyDerivationManager.generateSalt();

        SecretKeySpec pbkdf2Key = FileKeyDerivationManager.deriveKey(pwd, salt, FileKeyDerivationManager.KDF_PBKDF2_HMAC_SHA256, 10000, 0, 0);
        SecretKeySpec argon2Key = FileKeyDerivationManager.deriveKey(pwd, salt, FileKeyDerivationManager.KDF_ARGON2ID, 3, 65536, 1);

        assertNotNull(pbkdf2Key);
        assertNotNull(argon2Key);
        assertEquals(32, pbkdf2Key.getEncoded().length);
        assertEquals(32, argon2Key.getEncoded().length);
    }

    @Test
    public void testArgon2idEncryptionDecryptionRoundTrip() {
        String plaintext = "Argon2id End-to-End Encryption Verified Successfully!";
        byte[] plainBytes = plaintext.getBytes(StandardCharsets.UTF_8);
        char[] password = "Argon2idProductionPassword123!".toCharArray();

        ByteArrayInputStream in = new ByteArrayInputStream(plainBytes);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        AtomicBoolean cancel = new AtomicBoolean(false);

        EncryptionResult encResult = FileCryptoEngine.encrypt(
                null, in, out, plainBytes.length, password, "secure_doc.pdf", "application/pdf", cancel, null
        );

        assertTrue(encResult.isSuccess());

        byte[] cipherData = out.toByteArray();
        ByteArrayInputStream cipherIn = new ByteArrayInputStream(cipherData);
        ByteArrayOutputStream plainOut = new ByteArrayOutputStream();

        DecryptionResult decResult = FileCryptoEngine.decrypt(
                null, cipherIn, plainOut, cipherData.length, password, cancel, null
        );

        assertTrue(decResult.isSuccess());
        assertEquals("secure_doc.pdf", decResult.getOriginalFilename());
        assertEquals("application/pdf", decResult.getOriginalMimeType());
        assertArrayEquals(plainBytes, plainOut.toByteArray());
    }

    @Test
    public void testLegacyPbkdf2CompatibilityDecryption() throws Exception {
        // Manually build a legacy PBKDF2 encrypted payload
        String plaintext = "Legacy PBKDF2 File Decryption Compatibility Test";
        byte[] plainBytes = plaintext.getBytes(StandardCharsets.UTF_8);
        char[] password = "LegacyPassword999!".toCharArray();
        byte[] salt = FileKeyDerivationManager.generateSalt();
        byte[] iv = new byte[12];

        // Serialize header with KDF_PBKDF2_HMAC_SHA256 (ID = 1)
        FileEncryptionMetadata legacyHeader = new FileEncryptionMetadata(
                100000, salt, iv, "legacy.txt", "text/plain"
        );
        byte[] headerBytes = legacyHeader.serializeHeader();

        // Encrypt body using PBKDF2 key
        javax.crypto.SecretKey key = FileKeyDerivationManager.deriveKey(password, salt, FileKeyDerivationManager.KDF_PBKDF2_HMAC_SHA256, 100000, 0, 0);
        javax.crypto.Cipher cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");
        javax.crypto.spec.GCMParameterSpec gcmSpec = new javax.crypto.spec.GCMParameterSpec(128, iv);
        cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, key, gcmSpec);
        cipher.updateAAD(headerBytes);
        byte[] ciphertext = cipher.doFinal(plainBytes);

        ByteArrayOutputStream fullStream = new ByteArrayOutputStream();
        fullStream.write(headerBytes);
        fullStream.write(ciphertext);

        ByteArrayInputStream cipherIn = new ByteArrayInputStream(fullStream.toByteArray());
        ByteArrayOutputStream plainOut = new ByteArrayOutputStream();
        AtomicBoolean cancel = new AtomicBoolean(false);

        DecryptionResult decResult = FileCryptoEngine.decrypt(
                null, cipherIn, plainOut, fullStream.size(), password, cancel, null
        );

        assertTrue(decResult.isSuccess());
        assertEquals("legacy.txt", decResult.getOriginalFilename());
        assertArrayEquals(plainBytes, plainOut.toByteArray());
    }
}
