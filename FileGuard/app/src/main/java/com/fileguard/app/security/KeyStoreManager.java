package com.fileguard.app.security;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import com.fileguard.app.utils.AppLogger;

import java.security.KeyStore;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;

/**
 * Manages key generation and retrieval using the hardware-backed Android KeyStore system.
 */
public class KeyStoreManager {

    private static final String TAG = "KeyStoreManager";
    private static final String KEYSTORE_PROVIDER = "AndroidKeyStore";
    private static final String DEFAULT_ALIAS = "FileGuardMasterKey";

    private KeyStore keyStore;

    public KeyStoreManager() {
        try {
            keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER);
            keyStore.load(null);
        } catch (Exception e) {
            AppLogger.e(TAG, "Failed to initialize KeyStore", e);
        }
    }

    public SecretKey getOrCreateMasterKey() {
        try {
            if (keyStore.containsAlias(DEFAULT_ALIAS)) {
                return ((KeyStore.SecretKeyEntry) keyStore.getEntry(DEFAULT_ALIAS, null)).getSecretKey();
            }

            KeyGenerator keyGenerator = KeyGenerator.getInstance(
                    KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER);

            KeyGenParameterSpec keyGenParameterSpec = new KeyGenParameterSpec.Builder(
                    DEFAULT_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build();

            keyGenerator.init(keyGenParameterSpec);
            return keyGenerator.generateKey();

        } catch (Exception e) {
            AppLogger.e(TAG, "Error obtaining master key", e);
            return null;
        }
    }
}
