package com.fileguard.app.security.fileencryption;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Versioned binary header specification for .fgenc encrypted files.
 * Header includes Magic Bytes (FGENC), Format Version, KDF ID, Iterations, Salt, IV,
 * Original Filename, and Original MIME Type.
 */
public class FileEncryptionMetadata {

    public static final byte[] MAGIC_BYTES = new byte[]{0x46, 0x47, 0x45, 0x4E, 0x43}; // "FGENC"
    public static final byte CURRENT_FORMAT_VERSION = 1;
    public static final byte KDF_PBKDF2_HMAC_SHA256 = 1;

    private final byte formatVersion;
    private final byte kdfAlgorithmId;
    private final int kdfIterations;
    private final byte[] salt;
    private final byte[] iv;
    private final String originalFilename;
    private final String originalMimeType;

    public FileEncryptionMetadata(byte formatVersion, byte kdfAlgorithmId, int kdfIterations,
                                  byte[] salt, byte[] iv, String originalFilename, String originalMimeType) {
        this.formatVersion = formatVersion;
        this.kdfAlgorithmId = kdfAlgorithmId;
        this.kdfIterations = kdfIterations;
        this.salt = salt;
        this.iv = iv;
        this.originalFilename = originalFilename != null ? originalFilename : "";
        this.originalMimeType = originalMimeType != null ? originalMimeType : "application/octet-stream";
    }

    public FileEncryptionMetadata(int kdfIterations, byte[] salt, byte[] iv, String originalFilename, String originalMimeType) {
        this(CURRENT_FORMAT_VERSION, KDF_PBKDF2_HMAC_SHA256, kdfIterations, salt, iv, originalFilename, originalMimeType);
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
        int iterations = dis.readInt();
        if (iterations < 1000 || iterations > 10000000) {
            throw new SecurityException("Invalid or unsafe KDF iteration count: " + iterations);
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

        return new FileEncryptionMetadata(version, kdfId, iterations, salt, iv, name, mime);
    }
}
