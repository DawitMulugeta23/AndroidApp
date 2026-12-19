package com.fileguard.app;

import com.fileguard.app.security.fileencryption.FileEncryptionMetadata;
import com.fileguard.app.security.fileencryption.FileKeyDerivationManager;

import org.junit.Test;

import java.io.ByteArrayInputStream;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

/**
 * Unit tests verifying .fgenc binary header serialization and parsing.
 */
public class FileEncryptionMetadataTest {

    @Test
    public void testHeaderSerializationAndParsing() throws Exception {
        byte[] salt = FileKeyDerivationManager.generateSalt();
        byte[] iv = new byte[12];
        for (int i = 0; i < 12; i++) iv[i] = (byte) (i + 1);

        FileEncryptionMetadata original = new FileEncryptionMetadata(
                100000,
                salt,
                iv,
                "document_test.pdf",
                "application/pdf"
        );

        byte[] headerBytes = original.serializeHeader();
        assertNotNull(headerBytes);

        ByteArrayInputStream in = new ByteArrayInputStream(headerBytes);
        FileEncryptionMetadata parsed = FileEncryptionMetadata.parseHeader(in);

        assertNotNull(parsed);
        assertEquals(FileEncryptionMetadata.CURRENT_FORMAT_VERSION, parsed.getFormatVersion());
        assertEquals(FileEncryptionMetadata.KDF_PBKDF2_HMAC_SHA256, parsed.getKdfAlgorithmId());
        assertEquals(100000, parsed.getKdfIterations());
        assertArrayEquals(salt, parsed.getSalt());
        assertArrayEquals(iv, parsed.getIv());
        assertEquals("document_test.pdf", parsed.getOriginalFilename());
        assertEquals("application/pdf", parsed.getOriginalMimeType());
    }

    @Test(expected = SecurityException.class)
    public void testInvalidMagicThrowsSecurityException() throws Exception {
        byte[] invalidMagicHeader = new byte[]{0x00, 0x00, 0x00, 0x00, 0x00, 0x01, 0x01};
        ByteArrayInputStream in = new ByteArrayInputStream(invalidMagicHeader);
        FileEncryptionMetadata.parseHeader(in);
    }
}
