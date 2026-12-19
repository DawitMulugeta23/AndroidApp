package com.fileguard.app.models;

/**
 * Domain model for stored credential entries.
 * IMPORTANT: Strictly avoids storing plaintext passwords. Holds encrypted byte blobs, salt, and IV.
 */
public class PasswordEntry {

    private final long id;
    private final String title;
    private final String username;
    private final byte[] encryptedPasswordBlob;
    private final byte[] salt;
    private final byte[] iv;
    private final String category;
    private final long createdAt;
    private final long updatedAt;

    public PasswordEntry(long id, String title, String username, byte[] encryptedPasswordBlob,
                         byte[] salt, byte[] iv, String category, long createdAt, long updatedAt) {
        this.id = id;
        this.title = title;
        this.username = username;
        this.encryptedPasswordBlob = encryptedPasswordBlob;
        this.salt = salt;
        this.iv = iv;
        this.category = category;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public long getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getUsername() {
        return username;
    }

    public byte[] getEncryptedPasswordBlob() {
        return encryptedPasswordBlob;
    }

    public byte[] getSalt() {
        return salt;
    }

    public byte[] getIv() {
        return iv;
    }

    public String getCategory() {
        return category;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public long getUpdatedAt() {
        return updatedAt;
    }
}
