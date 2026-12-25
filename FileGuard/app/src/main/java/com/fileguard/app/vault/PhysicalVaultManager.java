package com.fileguard.app.vault;

import android.content.Context;

import com.fileguard.app.security.fileencryption.DecryptionResult;
import com.fileguard.app.security.fileencryption.EncryptionResult;
import com.fileguard.app.security.fileencryption.FileCryptoEngine;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.UUID;

public final class PhysicalVaultManager {
    private final Context context;

    public interface VaultProgressListener {
        void onProgress(int percent, String phase, String message);
    }

    public PhysicalVaultManager(Context context) {
        this.context = context.getApplicationContext();
    }

    public File quarantine(File original, char[] password) throws IOException {
        return quarantine(original, password, null);
    }

    public File quarantine(File original, char[] password, VaultProgressListener progressListener) throws IOException {
        if (original == null || !original.exists()) throw new IOException("Source item does not exist.");
        if (progressListener != null) progressListener.onProgress(2, "Preparing", "Preparing secure vault container...");
        File vaultRoot = new File(context.getFilesDir(), "physical_vault");
        if (!vaultRoot.exists() && !vaultRoot.mkdirs()) throw new IOException("Cannot create vault storage.");
        File quarantined = new File(vaultRoot, UUID.randomUUID().toString());
        if (!quarantined.mkdirs()) throw new IOException("Cannot create encrypted vault container.");
        JSONObject manifest = new JSONObject();
        try {
            manifest.put("type", original.isDirectory() ? "folder" : "file");
            manifest.put("name", original.getName());
            JSONArray files = new JSONArray();
            if (original.isDirectory()) {
                JSONArray directories = new JSONArray();
                collectFolderContents(original, original, directories, files);
                manifest.put("files", files);
                manifest.put("directories", directories);
            } else {
                JSONObject file = new JSONObject();
                file.put("relative", "payload");
                file.put("name", original.getName());
                files.put(file);
                manifest.put("files", files);
            }
            writeText(new File(quarantined, "manifest.json"), manifest.toString());

            for (int i = 0; i < files.length(); i++) {
                final int fileIndex = i;
                if (progressListener != null) {
                    int percent = files.length() == 0 ? 10 : 10 + (fileIndex * 85 / files.length());
                    progressListener.onProgress(percent, "Encrypting",
                            "Encrypting " + (fileIndex + 1) + " of " + files.length() + " items");
                }
                JSONObject entry = files.getJSONObject(i);
                String relative = entry.getString("relative");
                validateRelativePath(relative);
                File source = original.isDirectory()
                        ? new File(original, relative.replace('/', File.separatorChar))
                        : original;
                File encrypted = new File(quarantined,
                        original.isDirectory() ? relative.replace('/', File.separatorChar) + ".fgenc" : "payload.fgenc");
                File parent = encrypted.getParentFile();
                if (parent != null && !parent.exists() && !parent.mkdirs()) throw new IOException("Cannot create vault path.");
                EncryptionResult result;
                try (InputStream in = new FileInputStream(source);
                     OutputStream out = new FileOutputStream(encrypted)) {
                    result = FileCryptoEngine.encrypt(context, in, out, source.length(), password,
                            relative, "application/octet-stream", new AtomicBoolean(false),
                            (bytes, total) -> {
                                if (progressListener != null && total > 0) {
                                    int filePercent = (int) (bytes * 100 / total);
                                    int overall = files.length() == 0 ? filePercent :
                                            10 + (fileIndex * 85 / files.length()) + (filePercent * 85 / files.length() / 100);
                                    progressListener.onProgress(Math.min(95, overall), "Encrypting",
                                            "Encrypting " + source.getName());
                                }
                            });
                }
                if (!result.isSuccess()) throw new IOException(result.getErrorMessage());
            }
            if (progressListener != null) progressListener.onProgress(96, "Finalizing", "Verifying encrypted vault...");
        } catch (Exception e) {
            delete(quarantined);
            if (e instanceof IOException) throw (IOException) e;
            throw new IOException(e.getMessage());
        }
        return quarantined;
    }

    public void restore(File quarantined, File original, char[] password) throws IOException {
        restore(quarantined, original, password, null);
    }

    public void restore(File quarantined, File original, char[] password, VaultProgressListener progressListener) throws IOException {
        if (quarantined == null || !quarantined.exists()) throw new IOException("Locked item is missing.");
        if (progressListener != null) progressListener.onProgress(2, "Preparing", "Reading encrypted vault...");
        JSONObject manifest;
        try {
            manifest = new JSONObject(readText(new File(quarantined, "manifest.json")));
            JSONArray files = manifest.getJSONArray("files");
            boolean folder = "folder".equals(manifest.optString("type"));
            if (!folder) {
                if (progressListener != null) progressListener.onProgress(10, "Decrypting", "Decrypting " + original.getName());
                File parent = original.getParentFile();
                if (parent != null && !parent.exists() && !parent.mkdirs()) throw new IOException("Cannot create restore folder.");
                decryptFile(new File(quarantined, "payload.fgenc"), original, password);
                if (progressListener != null) progressListener.onProgress(96, "Finalizing", "Restoring " + original.getName());
            } else {
                if (!original.exists() && !original.mkdirs()) throw new IOException("Cannot create restore folder.");
                JSONArray directories = manifest.optJSONArray("directories");
                if (directories != null) {
                    for (int i = 0; i < directories.length(); i++) {
                        String relative = directories.getString(i);
                        validateRelativePath(relative);
                        File directory = new File(original, relative.replace('/', File.separatorChar));
                        if (!directory.exists() && !directory.mkdirs()) throw new IOException("Cannot restore directory " + relative);
                    }
                }
                for (int i = 0; i < files.length(); i++) {
                    final int fileIndex = i;
                    if (progressListener != null) {
                        progressListener.onProgress(10 + (fileIndex * 85 / files.length()),
                                "Decrypting", "Decrypting " + (fileIndex + 1) + " of " + files.length());
                    }
                    JSONObject entry = files.getJSONObject(i);
                    String relative = entry.getString("relative");
                    validateRelativePath(relative);
                    File target = new File(original, relative.replace('/', File.separatorChar));
                    File targetParent = target.getParentFile();
                    if (targetParent != null && !targetParent.exists() && !targetParent.mkdirs()) throw new IOException("Cannot create restore path.");
                    decryptFile(new File(quarantined, relative.replace('/', File.separatorChar) + ".fgenc"), target, password);
                }
                if (progressListener != null) progressListener.onProgress(96, "Finalizing", "Restoring folder structure...");
            }
        } catch (Exception e) {
            if (e instanceof IOException) throw (IOException) e;
            throw new IOException(e.getMessage());
        }
        delete(quarantined);
    }

    private void decryptFile(File encrypted, File target, char[] password) throws IOException {
        DecryptionResult result;
        try (InputStream in = new FileInputStream(encrypted);
             OutputStream out = new FileOutputStream(target)) {
            result = FileCryptoEngine.decrypt(context, in, out, encrypted.length(), password,
                    new AtomicBoolean(false), null);
        }
        if (!result.isSuccess()) throw new IOException(result.getErrorMessage());
    }

    private void collectFolderContents(File root, File current, JSONArray directories, JSONArray files) throws Exception {
        File[] children = current.listFiles();
        if (children == null) return;
        for (File child : children) {
            if (child.isDirectory()) {
                directories.put(relativePath(root, child));
                collectFolderContents(root, child, directories, files);
            } else {
                JSONObject entry = new JSONObject();
                entry.put("relative", relativePath(root, child));
                files.put(entry);
            }
        }
    }

    private String relativePath(File root, File child) throws IOException {
        String rootPath = root.getCanonicalPath();
        String childPath = child.getCanonicalPath();
        if (!childPath.startsWith(rootPath + File.separator)) {
            throw new IOException("Folder item is outside the selected root.");
        }
        return childPath.substring(rootPath.length() + 1).replace(File.separatorChar, '/');
    }

    private void validateRelativePath(String relative) throws IOException {
        if (relative == null || relative.isEmpty() || relative.startsWith("/")
                || relative.equals("..") || relative.contains("../") || relative.contains("/..")) {
            throw new IOException("Invalid vault relative path.");
        }
        for (String segment : relative.split("/")) {
            if (".".equals(segment) || "..".equals(segment)) throw new IOException("Invalid vault relative path.");
        }
    }

    private void writeText(File file, String text) throws IOException {
        try (FileWriter writer = new FileWriter(file, StandardCharsets.UTF_8)) {
            writer.write(text);
        }
    }

    private String readText(File file) throws IOException {
        byte[] bytes;
        try (InputStream in = new FileInputStream(file)) {
            bytes = in.readAllBytes();
        }
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private void delete(File item) throws IOException {
        if (item.isDirectory()) {
            File[] children = item.listFiles();
            if (children != null) for (File child : children) delete(child);
        }
        if (!item.delete()) throw new IOException("Unable to remove " + item.getAbsolutePath());
    }
}
