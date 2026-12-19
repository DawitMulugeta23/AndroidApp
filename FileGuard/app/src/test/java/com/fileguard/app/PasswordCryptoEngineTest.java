package com.fileguard.app;

import com.fileguard.app.security.passwordhouse.PasswordCredentialPayload;
import com.fileguard.app.security.passwordhouse.PasswordCryptoEngine;
import com.fileguard.app.security.passwordhouse.PasswordCustomField;
import com.fileguard.app.security.passwordhouse.PasswordKeyDerivation;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import javax.crypto.SecretKey;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

/**
 * Unit tests verifying AES-256-GCM credential payload encryption, custom field serialization, and decryption.
 */
public class PasswordCryptoEngineTest {

    @Test
    public void testCredentialPayloadEncryptionAndDecryption() throws Exception {
        List<PasswordCustomField> customFields = new ArrayList<>();
        customFields.add(new PasswordCustomField("Account Number", "ACCT-99283", false));
        customFields.add(new PasswordCustomField("PIN", "8821", true));

        PasswordCredentialPayload payload = new PasswordCredentialPayload(
                "john_doe",
                "SecretPass123!",
                "john@example.com",
                "https://example.com",
                "com.example.app",
                "Private backup notes",
                customFields
        );

        String jsonPayload = payload.toJsonString();
        assertNotNull(jsonPayload);

        char[] pwd = "VaultMasterPassword!".toCharArray();
        byte[] salt = PasswordKeyDerivation.generateSalt();
        SecretKey key = PasswordKeyDerivation.deriveKey(pwd, salt, 10000);

        PasswordCryptoEngine.EncryptedBlob blob = PasswordCryptoEngine.encrypt(jsonPayload, key);
        assertNotNull(blob.getCipherText());
        assertNotNull(blob.getIv());

        String decryptedJson = PasswordCryptoEngine.decrypt(blob.getCipherText(), blob.getIv(), key);
        assertEquals(jsonPayload, decryptedJson);

        PasswordCredentialPayload restoredPayload = PasswordCredentialPayload.fromJsonString(decryptedJson);
        assertEquals("john_doe", restoredPayload.getUsername());
        assertEquals("SecretPass123!", restoredPayload.getPassword());
        assertEquals(2, restoredPayload.getCustomFields().size());
        assertEquals("PIN", restoredPayload.getCustomFields().get(1).getName());
        assertEquals("8821", restoredPayload.getCustomFields().get(1).getValue());
    }
}
