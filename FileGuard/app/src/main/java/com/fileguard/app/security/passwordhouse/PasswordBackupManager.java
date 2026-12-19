package com.fileguard.app.security.passwordhouse;

import android.content.Context;
import android.net.Uri;

import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.models.PasswordEntry;
import com.fileguard.app.utils.AppLogger;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import javax.crypto.SecretKey;

/**
 * Manager performing encrypted Password House vault export and import via SAF URIs using AES-256-GCM.
 */
public class PasswordBackupManager {

    private static final String TAG = "PasswordBackupManager";

    public static boolean exportVault(Context context, Uri destinationUri, char[] backupPassphrase, SecretKey activeVaultKey) {
        if (context == null || destinationUri == null || backupPassphrase == null || activeVaultKey == null) {
            return false;
        }

        try {
            PasswordRepository repo = new PasswordRepositoryImpl(DatabaseHelper.getInstance(context));
            List<PasswordEntry> entries = repo.getAllEntries();

            JSONArray array = new JSONArray();
            for (PasswordEntry entry : entries) {
                if (entry != null && entry.getEncryptedPasswordBlob() != null && entry.getIv() != null) {
                    String decryptedJson = PasswordCryptoEngine.decrypt(entry.getEncryptedPasswordBlob(), entry.getIv(), activeVaultKey);
                    JSONObject obj = new JSONObject();
                    obj.put("title", entry.getTitle());
                    obj.put("category", entry.getCategory());
                    obj.put("payload", decryptedJson);
                    array.put(obj);
                }
            }

            JSONObject exportJson = new JSONObject();
            exportJson.put("version", 1);
            exportJson.put("type", "FILEGUARD_VAULT_BACKUP");
            exportJson.put("createdAt", System.currentTimeMillis());
            exportJson.put("entries", array);

            String rawJson = exportJson.toString();

            // Encrypt rawJson with backupPassphrase
            byte[] salt = PasswordKeyDerivation.generateSalt();
            SecretKey backupKey = PasswordKeyDerivation.deriveKey(backupPassphrase, salt, PasswordKeyDerivation.DEFAULT_ITERATIONS);
            PasswordCryptoEngine.EncryptedBlob blob = PasswordCryptoEngine.encrypt(rawJson, backupKey);

            JSONObject wrapperJson = new JSONObject();
            wrapperJson.put("salt", android.util.Base64.encodeToString(salt, android.util.Base64.NO_WRAP));
            wrapperJson.put("iv", android.util.Base64.encodeToString(blob.getIv(), android.util.Base64.NO_WRAP));
            wrapperJson.put("data", android.util.Base64.encodeToString(blob.getCipherText(), android.util.Base64.NO_WRAP));

            try (OutputStream out = context.getContentResolver().openOutputStream(destinationUri)) {
                if (out == null) return false;
                out.write(wrapperJson.toString().getBytes(StandardCharsets.UTF_8));
                out.flush();
            }

            AppLogger.i(TAG, "Encrypted vault exported successfully (" + entries.size() + " entries)");
            return true;

        } catch (Exception e) {
            AppLogger.e(TAG, "Failed exporting encrypted vault", e);
            return false;
        }
    }

    public static boolean importVault(Context context, Uri sourceUri, char[] backupPassphrase, SecretKey activeVaultKey) {
        if (context == null || sourceUri == null || backupPassphrase == null || activeVaultKey == null) {
            return false;
        }

        try {
            StringBuilder sb = new StringBuilder();
            try (InputStream in = context.getContentResolver().openInputStream(sourceUri)) {
                if (in == null) return false;
                byte[] buffer = new byte[4096];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    sb.append(new String(buffer, 0, read, StandardCharsets.UTF_8));
                }
            }

            JSONObject wrapperJson = new JSONObject(sb.toString());
            byte[] salt = android.util.Base64.decode(wrapperJson.getString("salt"), android.util.Base64.NO_WRAP);
            byte[] iv = android.util.Base64.decode(wrapperJson.getString("iv"), android.util.Base64.NO_WRAP);
            byte[] data = android.util.Base64.decode(wrapperJson.getString("data"), android.util.Base64.NO_WRAP);

            SecretKey backupKey = PasswordKeyDerivation.deriveKey(backupPassphrase, salt, PasswordKeyDerivation.DEFAULT_ITERATIONS);
            String rawJson = PasswordCryptoEngine.decrypt(data, iv, backupKey);

            JSONObject exportJson = new JSONObject(rawJson);
            JSONArray entriesArray = exportJson.getJSONArray("entries");

            PasswordRepository repo = new PasswordRepositoryImpl(DatabaseHelper.getInstance(context));

            for (int i = 0; i < entriesArray.length(); i++) {
                JSONObject obj = entriesArray.getJSONObject(i);
                String title = obj.optString("title", "Imported Entry");
                String cat = obj.optString("category", "General");
                String payloadJson = obj.optString("payload", "{}");

                PasswordCredentialPayload payload = PasswordCredentialPayload.fromJsonString(payloadJson);
                PasswordCryptoEngine.EncryptedBlob encryptedBlob = PasswordCryptoEngine.encrypt(payloadJson, activeVaultKey);

                PasswordEntry entry = new PasswordEntry(
                        0, title, payload.getUsername(), encryptedBlob.getCipherText(), salt, encryptedBlob.getIv(),
                        cat, System.currentTimeMillis(), System.currentTimeMillis()
                );
                repo.insertEntry(entry);
            }

            AppLogger.i(TAG, "Imported " + entriesArray.length() + " entries into vault.");
            return true;

        } catch (Exception e) {
            AppLogger.e(TAG, "Failed importing encrypted vault", e);
            return false;
        }
    }
}
