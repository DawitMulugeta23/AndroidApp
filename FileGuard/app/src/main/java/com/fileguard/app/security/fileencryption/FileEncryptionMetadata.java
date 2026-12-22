package com.fileguard.app.security.fileencryption;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Versioned binary header specification for .fgenc encrypted files supporting both
 * PBKDF2-HMAC-SHA256 (ID = 1) and Argon2id (ID = 2).
 */
public class FileEncryptionMetadata {

    public static final byte[] MAGIC_BYTES = new byte[]{0x46, 0x47, 0x45, 0x4E, 0x43}; // "FGENC"
    public static final byte CURRENT_FORMAT_VERSION = 1;
    public static final byte KDF_PBKDF2_HMAC_SHA256 = 1;
    public static final byte KDF_ARGON2ID = 2;

    private final byte formatVersion;
    private final byte kdfAlgorithmId;
    private final int kdfIterations;
    private final int memoryKb;
    private final int parallelism;
    private final byte[] salt;
    private final byte[] iv;
    private final String originalFilename;
    private final String originalMimeType;

    public FileEncryptionMetadata(byte formatVersion, byte kdfAlgorithmId, int kdfIterations,
                                  int memoryKb, int parallelism,
                                  byte[] salt, byte[] iv, String originalFilename, String originalMimeType) {
        this.formatVersion = formatVersion;
        this.kdfAlgorithmId = kdfAlgorithmId;
        this.kdfIterations = kdfIterations;
        this.memoryKb = memoryKb;
        this.parallelism = parallelism;
        this.salt = salt;
        this.iv = iv;
        this.originalFilename = originalFilename != null ? originalFilename : "";
        this.originalMimeType = originalMimeType != null ? originalMimeType : "application/octet-stream";
    }

    // Constructor for Argon2id (default)
    public FileEncryptionMetadata(int memoryKb, int iterations, int parallelism, byte[] salt, byte[] iv, String originalFilename, String originalMimeType) {
        this(CURRENT_FORMAT_VERSION, KDF_ARGON2ID, iterations, memoryKb, parallelism, salt, iv, originalFilename, originalMimeType);
    }

    // Constructor for legacy PBKDF2
    public FileEncryptionMetadata(int kdfIterations, byte[] salt, byte[] iv, String originalFilename, String originalMimeType) {
        this(CURRENT_FORMAT_VERSION, KDF_PBKDF2_HMAC_SHA256, kdfIterations, 0, 0, salt, iv, originalFilename, originalMimeType);
    }

    public byte getFormatVersion() {
        return formatVersion;
    }

    public byte getKdfAlgorithmId() {
        return kdfAlgorithmId;
    }

    public int getKdfIterations() {
        return kdfIterations;
    }

    public int getMemoryKb() {
        return memoryKb;
    }

    public int getParallelism() {
        return parallelism;
    }

    public byte[] getSalt() {
        return salt;
    }

    public byte[] getIv() {
        return iv;
    }

    public String getOriginalFilename() {
        return originalFilename;
    }

    public String getOriginalMimeType() {
        return originalMimeType;
    }

    public byte[] serializeHeader() throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        DataOutputStream dos = new DataOutputStream(baos);

        dos.write(MAGIC_BYTES);
        dos.writeByte(formatVersion);
        dos.writeByte(kdfAlgorithmId);
        dos.writeInt(kdfIterations);

        if (kdfAlgorithmId == KDF_ARGON2ID) {
            dos.writeInt(memoryKb);
            dos.writeInt(parallelism);
        }

        dos.writeByte(salt.length);
        dos.write(salt);

        dos.writeByte(iv.length);
        dos.write(iv);

        byte[] nameBytes = originalFilename.getBytes(StandardCharsets.UTF_8);
        dos.writeShort(nameBytes.length);
        dos.write(nameBytes);

        byte[] mimeBytes = originalMimeType.getBytes(StandardCharsets.UTF_8);
        dos.writeShort(mimeBytes.length);
        dos.write(mimeBytes);

        dos.flush();
        return baos.toByteArray();
    }

    public static FileEncryptionMetadata parseHeader(InputStream in) throws Exception {
        DataInputStream dis = new DataInputStream(in);

        byte[] magic = new byte[MAGIC_BYTES.length];
        dis.readFully(magic);
        for (int i = 0; i < MAGIC_BYTES.length; i++) {
            if (magic[i] != MAGIC_BYTES[i]) {
                throw new SecurityException("Invalid magic identifier: Not a valid .fgenc encrypted file format");
            }
        }

        byte version = dis.readByte();
        if (version > CURRENT_FORMAT_VERSION) {
            throw new SecurityException("Unsupported format version: " + version);
        }

        byte kdfId = dis.readByte();
        if (kdfId != KDF_PBKDF2_HMAC_SHA256 && kdfId != KDF_ARGON2ID) {
            throw new SecurityException("Unsupported KDF algorithm identifier: " + kdfId);
        }

        int iterations = dis.readInt();
        if (iterations < 1 || iterations > 10000000) {
            throw new SecurityException("Invalid or unsafe KDF iteration count: " + iterations);
        }

        int memKb = 0;
        int par = 0;
        if (kdfId == KDF_ARGON2ID) {
            memKb = dis.readInt();
            if (memKb < 1024 || memKb > 1048576) {
                throw new SecurityException("Invalid or unsafe Argon2id memory cost: " + memKb);
            }
            par = dis.readInt();
            if (par < 1 || par > 16) {
                throw new SecurityException("Invalid or unsafe Argon2id parallelism: " + par);
            }
        }

        int saltLen = dis.readUnsignedByte();
        byte[] salt = new byte[saltLen];
        dis.readFully(salt);

        int ivLen = dis.readUnsignedByte();
        byte[] iv = new byte[ivLen];
        dis.readFully(iv);

        int nameLen = dis.readUnsignedShort();
        byte[] nameBytes = new byte[nameLen];
        dis.readFully(nameBytes);
        String name = new String(nameBytes, StandardCharsets.UTF_8);

        int mimeLen = dis.readUnsignedShort();
        byte[] mimeBytes = new byte[mimeLen];
        dis.readFully(mimeBytes);
        String mime = new String(mimeBytes, StandardCharsets.UTF_8);

        if (kdfId == KDF_ARGON2ID) {
            return new FileEncryptionMetadata(version, kdfId, iterations, memKb, par, salt, iv, name, mime);
        } else {
            return new FileEncryptionMetadata(version, kdfId, iterations, 0, 0, salt, iv, name, mime);
        }
    }
}
