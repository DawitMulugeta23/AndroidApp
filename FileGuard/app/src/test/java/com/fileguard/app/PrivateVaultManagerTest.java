package com.fileguard.app;

import com.fileguard.app.security.passwordhouse.PasswordKeyDerivation;
import com.fileguard.app.vault.VaultFile;

import org.junit.Test;

import javax.crypto.SecretKey;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

/**
 * Unit tests for Private Vault model formatting, key derivation, and vault operations.
 */
public class PrivateVaultManagerTest {

    @Test
    public void testVaultFileModelFormatting() throws Exception {
        byte[] nonce = new byte[12];
        VaultFile file = new VaultFile(
                1,
                "private_document.pdf",
                "enc_992.vlt",
                "application/pdf",
                1024576L,
                1024600L,
                nonce,
                1,
                "Documents",
                0,
                System.currentTimeMillis(),
                System.currentTimeMillis()
        );

        assertNotNull(file);
        assertEquals("private_document.pdf", file.getOriginalDisplayName());
        assertEquals("pdf", file.getExtension());
        assertEquals("Documents", file.getCategoryId());
    }

    @Test
    public void testVaultKeyDerivation() throws Exception {
        char[] pwd = "VaultMasterPassword123!".toCharArray();
        byte[] salt = PasswordKeyDerivation.generateSalt();

        SecretKey key1 = PasswordKeyDerivation.deriveKey(pwd, salt, 10000);
        SecretKey key2 = PasswordKeyDerivation.deriveKey(pwd, salt, 10000);

        assertNotNull(key1);
        assertNotNull(key2);
        assertEquals("AES", key1.getAlgorithm());
    }
}
