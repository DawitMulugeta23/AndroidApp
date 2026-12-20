package com.fileguard.app.security.passwordhouse;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import com.fileguard.app.utils.AppLogger;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Securely links Biometric authentication to the Vault by encrypting the Master Password
 * using a hardware-backed Keystore key that requires User Authentication (Biometrics).
 * Prevents insecure bypasses around vault encryption.
 */
public class VaultBiometricHelper {

    private static final String TAG = "VaultBiometricHelper";
    private static final String KEY_ALIAS = "FileGuardBiometricVaultKey";
    private static final String PREFS_NAME = "VaultBiometricPrefs";
    private static final String PREF_ENC_MASTER_PWD = "enc_master_pwd";
    private static final String PREF_IV = "enc_master_iv";

    public static boolean isBiometricEnrolled(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.contains(PREF_ENC_MASTER_PWD) && prefs.contains(PREF_IV);
    }

    public static void clearBiometricEnrollment(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().clear().apply();
        try {
            KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
            keyStore.load(null);
            if (keyStore.containsAlias(KEY_ALIAS)) {
                keyStore.deleteEntry(KEY_ALIAS);
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Failed to clear biometric Keystore key", e);
        }
    }

    public static Cipher getEncryptionCipher() throws Exception {
        KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
        keyStore.load(null);

        if (!keyStore.containsAlias(KEY_ALIAS)) {
            KeyGenerator keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            KeyGenParameterSpec.Builder builder = new KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setUserAuthenticationRequired(true)
                    .setKeySize(256);
            keyGenerator.init(builder.build());
            keyGenerator.generateKey();
        }

        SecretKey secretKey = ((KeyStore.SecretKeyEntry) keyStore.getEntry(KEY_ALIAS, null)).getSecretKey();
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, secretKey);
        return cipher;
    }

    public static Cipher getDecryptionCipher(Context context) throws Exception {
        KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
        keyStore.load(null);
        SecretKey secretKey = ((KeyStore.SecretKeyEntry) keyStore.getEntry(KEY_ALIAS, null)).getSecretKey();

        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String ivBase64 = prefs.getString(PREF_IV, null);
        if (ivBase64 == null) throw new IllegalStateException("Missing IV for biometric decryption");

        byte[] iv = Base64.decode(ivBase64, Base64.DEFAULT);

        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        GCMParameterSpec spec = new GCMParameterSpec(128, iv);
        cipher.init(Cipher.DECRYPT_MODE, secretKey, spec);
        return cipher;
    }

    public static void saveEncryptedMasterPassword(Context context, Cipher cipher, char[] masterPassword) throws Exception {
        byte[] bytes = new String(masterPassword).getBytes(StandardCharsets.UTF_8);
        byte[] encrypted = cipher.doFinal(bytes);
        byte[] iv = cipher.getIV();

        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit()
                .putString(PREF_ENC_MASTER_PWD, Base64.encodeToString(encrypted, Base64.DEFAULT))
                .putString(PREF_IV, Base64.encodeToString(iv, Base64.DEFAULT))
                .apply();
        
        AppLogger.i(TAG, "Biometric vault wrapper successfully enrolled.");
    }

    public static char[] decryptMasterPassword(Context context, Cipher cipher) throws Exception {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String encBase64 = prefs.getString(PREF_ENC_MASTER_PWD, null);
        if (encBase64 == null) throw new IllegalStateException("Missing encrypted master password");

        byte[] encrypted = Base64.decode(encBase64, Base64.DEFAULT);
        byte[] decrypted = cipher.doFinal(encrypted);
        return new String(decrypted, StandardCharsets.UTF_8).toCharArray();
    }
}
