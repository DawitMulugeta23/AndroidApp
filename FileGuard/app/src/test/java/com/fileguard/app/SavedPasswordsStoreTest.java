package com.fileguard.app;

import com.fileguard.app.security.SavedPasswordsStore;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import javax.crypto.AEADBadTagException;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * Unit tests verifying AES-256-GCM encryption/decryption and tamper rejection
 * for SavedPasswordsStore helper methods.
 */
public class SavedPasswordsStoreTest {

    @Test
    public void testEncryptDecryptRoundTripAndNoPlaintext() throws Exception {
        KeyGenerator keyGen = KeyGenerator.getInstance("AES");
        keyGen.init(256);
        SecretKey key = keyGen.generateKey();

        String secret = "MyStrong!Pass@2026";
        byte[] plainBytes = secret.getBytes(StandardCharsets.UTF_8);

        SavedPasswordsStore.EncryptedPayload payload =
                SavedPasswordsStore.encryptBytesWithKeystoreKey(plainBytes, key);

        assertTrue(payload.iv.length >= 12);
        assertFalse("Ciphertext must not equal plaintext", Arrays.equals(plainBytes, payload.cipherText));
        assertFalse("Ciphertext must not contain plaintext string",
                new String(payload.cipherText, StandardCharsets.ISO_8859_1).contains(secret));

        byte[] decrypted = SavedPasswordsStore.decryptBytesWithKey(payload.cipherText, payload.iv, key);
        assertEquals(secret, new String(decrypted, StandardCharsets.UTF_8));
    }

    @Test
    public void testDistinctIvsForSamePlaintext() throws Exception {
        KeyGenerator keyGen = KeyGenerator.getInstance("AES");
        keyGen.init(256);
        SecretKey key = keyGen.generateKey();

        byte[] plainBytes = "SameSecret123".getBytes(StandardCharsets.UTF_8);
        SavedPasswordsStore.EncryptedPayload first =
                SavedPasswordsStore.encryptBytesWithKeystoreKey(plainBytes, key);
        SavedPasswordsStore.EncryptedPayload second =
                SavedPasswordsStore.encryptBytesWithKeystoreKey(plainBytes, key);

        assertFalse("Each entry must use a unique IV", Arrays.equals(first.iv, second.iv));
        assertFalse("Ciphertexts must differ with unique IVs", Arrays.equals(first.cipherText, second.cipherText));
    }

    @Test
    public void testTamperedCiphertextRejected() throws Exception {
        KeyGenerator keyGen = KeyGenerator.getInstance("AES");
        keyGen.init(256);
        SecretKey key = keyGen.generateKey();

        SavedPasswordsStore.EncryptedPayload payload =
                SavedPasswordsStore.encryptBytesWithKeystoreKey("BankPin9999".getBytes(StandardCharsets.UTF_8), key);
        payload.cipherText[0] ^= 0x01;

        try {
            SavedPasswordsStore.decryptBytesWithKey(payload.cipherText, payload.iv, key);
            fail("Expected AEADBadTagException on tampered ciphertext");
        } catch (AEADBadTagException expected) {
            // Authentication tag rejected tampering as required
        }
    }
}
