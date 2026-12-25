package com.fileguard.app.vault;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import com.fileguard.app.security.PasswordSecurity;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public final class LockedItemsStore {
    private static final String PREFS = "fileguard_locked_items";
    private static final String KEY_ITEMS = "items";

    public static final class LockedItem {
        public final String id;
        public final String name;
        public final String uri;
        public final String path;
        public final boolean directory;
        public final String salt;
        public final String passwordHash;
        public final String quarantinePath;
        public final String originalUri;
        public final String originalPath;

        LockedItem(String id, String name, String uri, String path, boolean directory, String salt, String passwordHash,
                   String quarantinePath, String originalUri, String originalPath) {
            this.id = id;
            this.name = name;
            this.uri = uri;
            this.path = path;
            this.directory = directory;
            this.salt = salt;
            this.passwordHash = passwordHash;
            this.quarantinePath = quarantinePath;
            this.originalUri = originalUri;
            this.originalPath = originalPath;
        }
    }

    private final SharedPreferences prefs;

    public LockedItemsStore(Context context) {
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public boolean isLocked(String uri, String path) {
        String id = itemId(uri, path);
        for (LockedItem item : getItems()) {
            if (item.id.equals(id)) return true;
        }
        return false;
    }

    public boolean verify(String uri, String path, char[] password) {
        LockedItem item = find(uri, path);
        return item != null && verifyPassword(password, item.salt, item.passwordHash);
    }

    public LockedItem find(String uri, String path) {
        String id = itemId(uri, path);
        for (LockedItem item : getItems()) {
            if (item.id.equals(id)
                    || (uri != null && !uri.isEmpty() && uri.equals(item.uri))
                    || (path != null && !path.isEmpty()
                        && (path.equals(item.path) || path.equals(item.originalPath)))) {
                return item;
            }
        }
        return null;
    }

    public boolean lock(String uri, String path, String name, boolean directory, char[] password) {
        return lock(uri, path, name, directory, password, "", "");
    }

    public boolean lock(String uri, String path, String name, boolean directory, char[] password,
                        String quarantinePath, String originalPath) {
        try {
            byte[] salt = PasswordSecurity.generateSalt();
            byte[] hash = PasswordSecurity.hashPassword(password, salt);
            String id = itemId(uri, path);
            JSONArray items = readArray();
            for (int i = 0; i < items.length(); i++) {
                JSONObject existing = items.optJSONObject(i);
                if (existing != null && id.equals(existing.optString("id"))) items.remove(i);
            }
            JSONObject item = new JSONObject();
            item.put("id", id);
            item.put("name", name);
            item.put("uri", uri);
            item.put("path", path);
            item.put("directory", directory);
            item.put("salt", encode(salt));
            item.put("passwordHash", encode(hash));
            item.put("quarantinePath", quarantinePath);
            item.put("originalUri", uri);
            item.put("originalPath", originalPath);
            items.put(item);
            prefs.edit().putString(KEY_ITEMS, items.toString()).apply();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public boolean unlock(String uri, String path, char[] password) {
        if (!verify(uri, path, password)) return false;
        return remove(uri, path);
    }

    public boolean remove(String uri, String path) {
        String id = itemId(uri, path);
        JSONArray source = readArray();
        JSONArray result = new JSONArray();
        for (int i = 0; i < source.length(); i++) {
            JSONObject item = source.optJSONObject(i);
            if (item == null || !id.equals(item.optString("id"))) result.put(item);
        }
        prefs.edit().putString(KEY_ITEMS, result.toString()).apply();
        return true;
    }

    public List<LockedItem> getItems() {
        List<LockedItem> result = new ArrayList<>();
        JSONArray items = readArray();
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item == null) continue;
            result.add(new LockedItem(
                    item.optString("id"), item.optString("name"), item.optString("uri"),
                    item.optString("path"), item.optBoolean("directory"),
                        item.optString("salt"), item.optString("passwordHash"),
                        item.optString("quarantinePath"), item.optString("originalUri"), item.optString("originalPath")));
        }
        return result;
    }

    private boolean verifyPassword(char[] password, String saltValue, String hashValue) {
        try {
            byte[] hash = PasswordSecurity.hashPassword(password, decode(saltValue));
            return constantEquals(hash, decode(hashValue));
        } catch (Exception e) {
            return false;
        }
    }

    private boolean constantEquals(byte[] left, byte[] right) {
        if (left.length != right.length) return false;
        int result = 0;
        for (int i = 0; i < left.length; i++) result |= left[i] ^ right[i];
        return result == 0;
    }

    private JSONArray readArray() {
        try {
            return new JSONArray(prefs.getString(KEY_ITEMS, "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    private static String itemId(String uri, String path) {
        String value = uri != null && !uri.isEmpty() ? uri : path != null ? path : "";
        return encode(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private static String encode(byte[] value) {
        return Base64.encodeToString(value, Base64.NO_WRAP);
    }

    private static byte[] decode(String value) {
        return Base64.decode(value, Base64.NO_WRAP);
    }
}
