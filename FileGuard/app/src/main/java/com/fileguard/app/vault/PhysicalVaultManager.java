package com.fileguard.app.vault;

import android.content.Context;
import android.media.MediaScannerConnection;

import com.fileguard.app.security.fileencryption.CryptoWorkflowHelper;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.UUID;

public final class PhysicalVaultManager {
    private static final int COPY_BUFFER_SIZE = 64 * 1024;
    private final Context context;

    public interface VaultProgressListener {
        void onProgress(int percent, String phase, String message);
    }

    public PhysicalVaultManager(Context context) {
        this.context = context != null ? context.getApplicationContext() : null;
    }

    public static boolean isLegacyQuarantinePath(File target, Context context) {
        if (target == null || context == null) return false;
        String vaultRoot = new File(context.getFilesDir(), "physical_vault").getAbsolutePath();
        return target.getAbsolutePath().startsWith(vaultRoot + File.separator);
    }

    /**
     * Encrypts a file or folder IN PLACE so the encrypted .fgenc output stays visible
     * at the original path (e.g. report.pdf -> report.pdf.fgenc, notes.txt -> notes.txt.fgenc,
     * essay.docx -> essay.docx.fgenc). Each original plaintext file is deleted ONLY after
     * its corresponding .fgenc file is completely written and verified.
     */
    public File encryptInPlace(File original, char[] password, VaultProgressListener progressListener) throws IOException {
        if (original == null || !original.exists()) {
            throw new IOException("Source item does not exist.");
        }
        if (password == null || password.length == 0) {
            throw new IOException("Password cannot be empty.");
        }

        if (!original.isDirectory()) {
            if (isFgencFile(original)) {
                throw new IOException("File is already encrypted (.fgenc).");
            }
            if (progressListener != null) {
                progressListener.onProgress(10, "Encrypting", "Encrypting " + original.getName() + "...");
            }
            File encryptedFile = encryptSingleFileInPlace(original, password, (bytes, total) -> {
                if (progressListener != null && total > 0) {
                    int pct = 10 + (int) Math.min(85, (bytes * 85L) / total);
                    progressListener.onProgress(pct, "Encrypting", "Encrypting " + original.getName() + "...");
                }
            });
            if (progressListener != null) {
                progressListener.onProgress(98, "Finalizing", "Original deleted. Saved " + encryptedFile.getName());
            }
            return encryptedFile;
        }

        // Folder: encrypt every non-.fgenc file inside in place while keeping folder path visible
        List<File> filesToEncrypt = new ArrayList<>();
        collectFilesRecursive(original, filesToEncrypt, false);
        if (filesToEncrypt.isEmpty()) {
            if (progressListener != null) {
                progressListener.onProgress(98, "Finalizing", "Folder locked.");
            }
            return original;
        }

        for (int i = 0; i < filesToEncrypt.size(); i++) {
            final int index = i;
            final int totalFiles = filesToEncrypt.size();
            File sourceFile = filesToEncrypt.get(i);
            if (progressListener != null) {
                int basePct = 10 + (index * 85 / totalFiles);
                progressListener.onProgress(basePct, "Encrypting",
                        "Encrypting " + (index + 1) + " of " + totalFiles + ": " + sourceFile.getName());
            }
            encryptSingleFileInPlace(sourceFile, password, (bytes, total) -> {
                if (progressListener != null && total > 0) {
                    int filePct = (int) Math.min(100, (bytes * 100L) / total);
                    int overall = 10 + (index * 85 / totalFiles) + (filePct * 85 / totalFiles / 100);
                    progressListener.onProgress(Math.min(95, overall), "Encrypting",
                            "Encrypting " + sourceFile.getName());
                }
            });
        }
        if (progressListener != null) {
            progressListener.onProgress(98, "Finalizing", "Folder encrypted in place.");
        }
        return original;
    }

    /**
     * Restores (decrypts/unlocks) a locked file or folder in place back to its original extension
     * (e.g. report.pdf.fgenc -> report.pdf, notes.txt.fgenc -> notes.txt, essay.docx.fgenc -> essay.docx),
     * deleting each .fgenc file ONLY after the decrypted file is verified on disk.
     * Legacy items inside app-private physical_vault/ remain fully supported.
     */
    public File restoreInPlace(File lockedTarget, File originalTarget, char[] password, VaultProgressListener progressListener) throws IOException {
        if (lockedTarget == null || !lockedTarget.exists()) {
            throw new IOException("Locked item is missing.");
        }
        if (password == null || password.length == 0) {
            throw new IOException("Password cannot be empty.");
        }
        if (isLegacyQuarantinePath(lockedTarget, context)) {
            restore(lockedTarget, originalTarget, password, progressListener);
            return originalTarget;
        }

        if (!lockedTarget.isDirectory()) {
            if (progressListener != null) {
                progressListener.onProgress(10, "Decrypting", "Decrypting " + lockedTarget.getName() + "...");
            }
            File restored = decryptSingleFileInPlace(lockedTarget, originalTarget, password, (bytes, total) -> {
                if (progressListener != null && total > 0) {
                    int pct = 10 + (int) Math.min(85, (bytes * 85L) / total);
                    progressListener.onProgress(pct, "Decrypting", "Decrypting " + lockedTarget.getName() + "...");
                }
            });
            if (progressListener != null) {
                progressListener.onProgress(98, "Finalizing", "Restored " + restored.getName());
            }
            return restored;
        }

        // Folder: decrypt every .fgenc file inside back to its original filename & extension
        List<File> filesToDecrypt = new ArrayList<>();
        collectFilesRecursive(lockedTarget, filesToDecrypt, true);
        if (filesToDecrypt.isEmpty()) {
            if (progressListener != null) {
                progressListener.onProgress(98, "Finalizing", "Folder unlocked.");
            }
            return lockedTarget;
        }

        for (int i = 0; i < filesToDecrypt.size(); i++) {
            final int index = i;
            final int totalFiles = filesToDecrypt.size();
            File encFile = filesToDecrypt.get(i);
            if (progressListener != null) {
                int basePct = 10 + (index * 85 / totalFiles);
                progressListener.onProgress(basePct, "Decrypting",
                        "Decrypting " + (index + 1) + " of " + totalFiles + ": " + encFile.getName());
            }
            decryptSingleFileInPlace(encFile, null, password, (bytes, total) -> {
                if (progressListener != null && total > 0) {
                    int filePct = (int) Math.min(100, (bytes * 100L) / total);
                    int overall = 10 + (index * 85 / totalFiles) + (filePct * 85 / totalFiles / 100);
                    progressListener.onProgress(Math.min(95, overall), "Decrypting",
                            "Decrypting " + encFile.getName());
                }
            });
        }
        if (progressListener != null) {
            progressListener.onProgress(98, "Finalizing", "Folder decrypted and unlocked.");
        }
        return lockedTarget;
    }

    private File encryptSingleFileInPlace(File sourceFile, char[] password,
                                          FileCryptoEngine.ProgressListener listener) throws IOException {
        File parentDir = sourceFile.getParentFile();
        if (parentDir == null || !parentDir.isDirectory() || !parentDir.canWrite()) {
            throw new IOException("Folder is not writable: " + sourceFile.getAbsolutePath());
        }

        String targetName = CryptoWorkflowHelper.buildProposedEncryptedFileName(sourceFile.getName(), null);
        File targetFile = new File(parentDir, targetName);
        if (targetFile.exists()) {
            throw new IOException("Encrypted file already exists: " + targetFile.getName());
        }

        File cacheDir = getTempCacheDir();
        File stagedFile = File.createTempFile("fg_lock_enc_", ".tmp", cacheDir);
        File partFile = new File(parentDir, "." + targetName + ".fgpart_" + System.currentTimeMillis());

        try {
            EncryptionResult result;
            try (InputStream in = new FileInputStream(sourceFile);
                 OutputStream out = new FileOutputStream(stagedFile)) {
                result = FileCryptoEngine.encrypt(
                        context, in, out, sourceFile.length(), password,
                        sourceFile.getName(), "application/octet-stream",
                        new AtomicBoolean(false), listener
                );
                out.flush();
            }
            if (!result.isSuccess()) {
                throw new IOException(result.getErrorMessage());
            }

            long expectedBytes = stagedFile.length();
            if (expectedBytes <= 0) {
                throw new IOException("Encrypted output is empty.");
            }

            copyFile(stagedFile, partFile);
            if (!partFile.renameTo(targetFile)) {
                throw new IOException("Failed saving encrypted file: " + targetFile.getName());
            }
            if (!targetFile.exists() || !targetFile.isFile() || targetFile.length() != expectedBytes) {
                throw new IOException("Encrypted file verification failed: " + targetFile.getName());
            }

            if (!sourceFile.delete() && sourceFile.exists()) {
                throw new IOException("Unable to delete original file: " + sourceFile.getName());
            }

            notifyMediaScanner(sourceFile, targetFile);
            return targetFile;
        } finally {
            safeDelete(stagedFile);
            safeDelete(partFile);
        }
    }

    private File decryptSingleFileInPlace(File encryptedFile, File preferredOriginal, char[] password,
                                          FileCryptoEngine.ProgressListener listener) throws IOException {
        File parentDir = encryptedFile.getParentFile();
        if (parentDir == null || !parentDir.isDirectory() || !parentDir.canWrite()) {
            throw new IOException("Folder is not writable: " + encryptedFile.getAbsolutePath());
        }

        File cacheDir = getTempCacheDir();
        File stagedFile = File.createTempFile("fg_lock_dec_", ".tmp", cacheDir);
        File partFile = null;

        try {
            DecryptionResult decResult;
            try (InputStream in = new FileInputStream(encryptedFile);
                 OutputStream out = new FileOutputStream(stagedFile)) {
                decResult = FileCryptoEngine.decrypt(
                        context, in, out, encryptedFile.length(), password,
                        new AtomicBoolean(false), listener
                );
                out.flush();
            }
            if (!decResult.isSuccess()) {
                throw new IOException(decResult.getErrorMessage());
            }

            File restoredFile;
            if (preferredOriginal != null && !isFgencFile(preferredOriginal)) {
                restoredFile = preferredOriginal;
            } else {
                String restoredName = CryptoWorkflowHelper.buildProposedDecryptedFileName(
                        decResult.getOriginalFilename(), encryptedFile.getName(), null
                );
                restoredFile = new File(parentDir, restoredName);
            }

            File restoredParent = restoredFile.getParentFile();
            if (restoredParent != null && !restoredParent.exists() && !restoredParent.mkdirs()) {
                throw new IOException("Cannot create restore folder.");
            }
            if (restoredFile.exists()) {
                throw new IOException("A file named '" + restoredFile.getName() + "' already exists.");
            }

            partFile = new File(restoredParent != null ? restoredParent : parentDir,
                    "." + restoredFile.getName() + ".fgpart_" + System.currentTimeMillis());
            copyFile(stagedFile, partFile);
            if (!partFile.renameTo(restoredFile)) {
                throw new IOException("Failed saving decrypted file: " + restoredFile.getName());
            }

            long expectedBytes = decResult.getDecryptedSizeBytes();
            if (!restoredFile.exists() || !restoredFile.isFile() || restoredFile.length() != expectedBytes) {
                throw new IOException("Decrypted file verification failed: " + restoredFile.getName());
            }

            if (!encryptedFile.delete() && encryptedFile.exists()) {
                throw new IOException("Unable to remove encrypted file: " + encryptedFile.getName());
            }

            notifyMediaScanner(encryptedFile, restoredFile);
            return restoredFile;
        } finally {
            safeDelete(stagedFile);
            safeDelete(partFile);
        }
    }

    private void collectFilesRecursive(File dir, List<File> out, boolean onlyFgenc) {
        File[] children = dir.listFiles();
        if (children == null) return;
        for (File child : children) {
            if (child == null) continue;
            if (child.isDirectory()) {
                collectFilesRecursive(child, out, onlyFgenc);
            } else if (child.isFile()) {
                boolean isFgenc = isFgencFile(child);
                if (onlyFgenc && isFgenc) {
                    out.add(child);
                } else if (!onlyFgenc && !isFgenc) {
                    out.add(child);
                }
            }
        }
    }

    private static boolean isFgencFile(File file) {
        if (file == null || file.getName() == null) return false;
        String lower = file.getName().toLowerCase(Locale.ROOT);
        return lower.endsWith(CryptoWorkflowHelper.DEFAULT_ENCRYPTED_EXTENSION);
    }

    private File getTempCacheDir() {
        File dir = (context != null && context.getCacheDir() != null)
                ? context.getCacheDir()
                : new File(System.getProperty("java.io.tmpdir", "."));
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    private static void copyFile(File source, File target) throws IOException {
        try (InputStream in = new FileInputStream(source);
             OutputStream out = new FileOutputStream(target)) {
            byte[] buffer = new byte[COPY_BUFFER_SIZE];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            out.flush();
        }
    }

    private static void safeDelete(File file) {
        if (file != null && file.exists()) {
            try {
                file.delete();
            } catch (Exception ignored) {
            }
        }
    }

    private void notifyMediaScanner(File oldFile, File newFile) {
        if (context == null) return;
        try {
            MediaScannerConnection.scanFile(
                    context,
                    new String[]{oldFile.getAbsolutePath(), newFile.getAbsolutePath()},
                    null,
                    null
            );
        } catch (Exception ignored) {
        }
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
