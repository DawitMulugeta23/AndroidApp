package com.fileguard.app.security;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import com.fileguard.app.security.passwordhouse.PasswordKeyDerivation;
import com.fileguard.app.utils.AppLogger;

import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Hardware-backed encrypted credential store for the Me -> Password Save screen.
 * Passwords are NEVER stored in plaintext: every value is encrypted using AES-256-GCM
 * with the Android Keystore master key (random IV generated per entry by the Keystore).
 */
public final class SavedPasswordsStore {

    private static final String TAG = "SavedPasswordsStore";
    private static final String PREFS = "fileguard_saved_passwords";
    private static final String KEY_ENTRIES = "entries";
    private static final String KEY_ACCESS_SALT = "access_salt";
    private static final String KEY_ACCESS_HASH = "access_hash";
    private static final String KEY_ACCESS_ITERATIONS = "access_iterations";
    private static final String CIPHER_TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int GCM_TAG_BITS = 128;

    public static final class SavedPasswordItem {
        public final String id;
        public final String title;
        public final String cipherTextBase64;
        public final String ivBase64;
        public final long updatedAt;

        public SavedPasswordItem(String id, String title, String cipherTextBase64, String ivBase64, long updatedAt) {
            this.id = id != null ? id : "";
            this.title = title != null ? title : "";
            this.cipherTextBase64 = cipherTextBase64 != null ? cipherTextBase64 : "";
            this.ivBase64 = ivBase64 != null ? ivBase64 : "";
            this.updatedAt = updatedAt;
        }
    }

    public static final class EncryptedPayload {
        public final byte[] cipherText;
        public final byte[] iv;

        public EncryptedPayload(byte[] cipherText, byte[] iv) {
            this.cipherText = cipherText;
            this.iv = iv;
        }
    }

    private final SharedPreferences prefs;
    private final KeyStoreManager keyStoreManager;

    public SavedPasswordsStore(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        this.keyStoreManager = new KeyStoreManager();
    }

    public boolean hasAccessPassword() {
        return !prefs.getString(KEY_ACCESS_SALT, "").isEmpty()
                && !prefs.getString(KEY_ACCESS_HASH, "").isEmpty();
    }

    public boolean setAccessPassword(char[] password) {
        if (password == null || password.length == 0) {
            return false;
        }
        byte[] hash = null;
        try {
            byte[] salt = PasswordKeyDerivation.generateSalt();
            int iterations = PasswordKeyDerivation.DEFAULT_ITERATIONS;
            hash = hashAccessPassword(password, salt, iterations);
            prefs.edit()
                    .putString(KEY_ACCESS_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
                    .putString(KEY_ACCESS_HASH, Base64.encodeToString(hash, Base64.NO_WRAP))
                    .putInt(KEY_ACCESS_ITERATIONS, iterations)
                    .apply();
            return true;
        } catch (Exception e) {
            AppLogger.e(TAG, "Failed saving Password Save access password", e);
            return false;
        } finally {
            if (hash != null) {
                Arrays.fill(hash, (byte) 0);
            }
        }
    }

    public boolean verifyAccessPassword(char[] password) {
        if (password == null || password.length == 0) {
            return false;
        }
        String saltB64 = prefs.getString(KEY_ACCESS_SALT, "");
        String hashB64 = prefs.getString(KEY_ACCESS_HASH, "");
        if (saltB64.isEmpty() || hashB64.isEmpty()) {
            return false;
        }
        int iterations = Math.max(1000, prefs.getInt(KEY_ACCESS_ITERATIONS, PasswordKeyDerivation.DEFAULT_ITERATIONS));
        byte[] computed = null;
        try {
            byte[] salt = Base64.decode(saltB64, Base64.NO_WRAP);
            byte[] stored = Base64.decode(hashB64, Base64.NO_WRAP);
            computed = hashAccessPassword(password, salt, iterations);
            return constantTimeEquals(computed, stored);
        } catch (Exception e) {
            AppLogger.e(TAG, "Failed verifying Password Save access password", e);
            return false;
        } finally {
            if (computed != null) {
                Arrays.fill(computed, (byte) 0);
            }
        }
    }

    public static byte[] hashAccessPassword(char[] password, byte[] salt, int iterations) throws Exception {
        SecretKey key = PasswordKeyDerivation.deriveKey(password, salt, iterations);
        return key.getEncoded();
    }

    public static boolean constantTimeEquals(byte[] left, byte[] right) {
        if (left == null || right == null || left.length != right.length) {
            return false;
        }
        int diff = 0;
        for (int i = 0; i < left.length; i++) {
            diff |= left[i] ^ right[i];
        }
        return diff == 0;
    }

    public boolean saveEntry(String title, char[] password) {
        if (title == null || title.trim().isEmpty() || password == null || password.length == 0) {
            return false;
        }
        String cleanTitle = title.trim();
        SecretKey masterKey = keyStoreManager.getOrCreateMasterKey();
        if (masterKey == null) {
            AppLogger.e(TAG, "Android Keystore master key unavailable.");
            return false;
        }

        byte[] plainBytes = charsToUtf8Bytes(password);
        try {
            // Let Android Keystore generate a fresh random IV per encryption call
            EncryptedPayload payload = encryptBytesWithKeystoreKey(plainBytes, masterKey);
            JSONArray array = readArray();

            JSONObject obj = new JSONObject();
            obj.put("id", UUID.randomUUID().toString());
            obj.put("title", cleanTitle);
            obj.put("cipherText", Base64.encodeToString(payload.cipherText, Base64.NO_WRAP));
            obj.put("iv", Base64.encodeToString(payload.iv, Base64.NO_WRAP));
            obj.put("updatedAt", System.currentTimeMillis());

            // Prepend newest entry first
            JSONArray updated = new JSONArray();
            updated.put(obj);
            for (int i = 0; i < array.length(); i++) {
                updated.put(array.get(i));
            }
            prefs.edit().putString(KEY_ENTRIES, updated.toString()).apply();
            return true;
        } catch (Exception e) {
            AppLogger.e(TAG, "Failed encrypting saved password entry", e);
            return false;
        } finally {
            Arrays.fill(plainBytes, (byte) 0);
        }
    }

    public List<SavedPasswordItem> getAllEntries() {
        List<SavedPasswordItem> result = new ArrayList<>();
        JSONArray array = readArray();
        for (int i = 0; i < array.length(); i++) {
            JSONObject obj = array.optJSONObject(i);
            if (obj == null) continue;
            result.add(new SavedPasswordItem(
                    obj.optString("id"),
                    obj.optString("title"),
                    obj.optString("cipherText"),
                    obj.optString("iv"),
                    obj.optLong("updatedAt", 0L)
            ));
        }
        return result;
    }

    public String decryptPassword(SavedPasswordItem item) {
        if (item == null || item.cipherTextBase64.isEmpty() || item.ivBase64.isEmpty()) {
            return null;
        }
        SecretKey masterKey = keyStoreManager.getOrCreateMasterKey();
        if (masterKey == null) {
            return null;
        }
        byte[] plainBytes = null;
        try {
            byte[] cipherText = Base64.decode(item.cipherTextBase64, Base64.NO_WRAP);
            byte[] iv = Base64.decode(item.ivBase64, Base64.NO_WRAP);
            plainBytes = decryptBytesWithKey(cipherText, iv, masterKey);
            return new String(plainBytes, StandardCharsets.UTF_8);
        } catch (Exception e) {
            AppLogger.e(TAG, "Failed decrypting saved password entry", e);
            return null;
        } finally {
            if (plainBytes != null) {
                Arrays.fill(plainBytes, (byte) 0);
            }
        }
    }

    public boolean deleteEntry(String id) {
        if (id == null || id.isEmpty()) return false;
        JSONArray source = readArray();
        JSONArray updated = new JSONArray();
        boolean removed = false;
        for (int i = 0; i < source.length(); i++) {
            JSONObject obj = source.optJSONObject(i);
            if (obj == null) continue;
            if (id.equals(obj.optString("id"))) {
                removed = true;
            } else {
                updated.put(obj);
            }
        }
        if (removed) {
            prefs.edit().putString(KEY_ENTRIES, updated.toString()).apply();
        }
        return removed;
    }

    /**
     * Encrypts bytes letting the JCE provider/Android Keystore generate a fresh random IV.
     */
    public static EncryptedPayload encryptBytesWithKeystoreKey(byte[] plainBytes, SecretKey key) throws Exception {
        if (plainBytes == null || key == null) {
            throw new IllegalArgumentException("Plaintext and key cannot be null.");
        }
        Cipher cipher = Cipher.getInstance(CIPHER_TRANSFORMATION);
        cipher.init(Cipher.ENCRYPT_MODE, key);
        byte[] iv = cipher.getIV();
        if (iv == null || iv.length == 0) {
            iv = new byte[12];
            new SecureRandom().nextBytes(iv);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, iv));
        }
        byte[] cipherText = cipher.doFinal(plainBytes);
        return new EncryptedPayload(cipherText, iv);
    }

    /**
     * Pure-Java AES-256-GCM decryption helper usable both at runtime and in JVM unit tests.
     */
    public static byte[] decryptBytesWithKey(byte[] cipherText, byte[] iv, SecretKey key) throws Exception {
        if (cipherText == null || iv == null || key == null) {
            throw new IllegalArgumentException("Invalid decryption parameters.");
        }
        Cipher cipher = Cipher.getInstance(CIPHER_TRANSFORMATION);
        cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, iv));
        return cipher.doFinal(cipherText);
    }

    private static byte[] charsToUtf8Bytes(char[] chars) {
        java.nio.ByteBuffer bb = StandardCharsets.UTF_8.encode(java.nio.CharBuffer.wrap(chars));
        byte[] bytes = new byte[bb.remaining()];
        bb.get(bytes);
        if (bb.hasArray()) {
            Arrays.fill(bb.array(), (byte) 0);
        }
        return bytes;
    }

    private JSONArray readArray() {
        try {
            return new JSONArray(prefs.getString(KEY_ENTRIES, "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }
}
