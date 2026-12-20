package com.fileguard.app.security.fileencryption;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

/**
 * Constants and utility parsing for the custom FileGuard `.fgenc` binary format.
 */
public class FileEncryptionFormat {

    public static final String MAGIC_HEADER = "FGUARD_ENC";
    public static final int FORMAT_VERSION = 1;
    public static final String CIPHER_ALGORITHM = "AES/GCM/NoPadding";
    public static final String KDF_ALGORITHM = "Argon2id";

    public static final int CHUNK_SIZE_BYTES = 1024 * 1024; // 1 MB Streaming Chunks
    public static final int GCM_TAG_LENGTH_BYTES = 16; // 128-bit authentication tag
    public static final int GCM_IV_LENGTH_BYTES = 12; // 96-bit unique nonce

    public static byte[] constructManifest(int chunkCount, long plaintextSize) {
        // [Chunk Count: 4 bytes] + [Plaintext Size: 8 bytes]
        ByteBuffer buffer = ByteBuffer.allocate(12);
        buffer.putInt(chunkCount);
        buffer.putLong(plaintextSize);
        return buffer.array();
    }

    public static byte[] stringToBytes(String s) {
        if (s == null) return new byte[0];
        return s.getBytes(StandardCharsets.UTF_8);
    }
}
