package com.fileguard.app.services;

import android.content.Context;
import android.net.Uri;

import com.fileguard.app.integrity.ChecksumManifest;
import com.fileguard.app.integrity.ChecksumManifestItem;
import com.fileguard.app.integrity.FileIntegrityRepository;
import com.fileguard.app.models.FileItem;
import com.fileguard.app.models.IntegrityStatus;
import com.fileguard.app.utils.AppLogger;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Service for generating, exporting, importing, and validating portable SHA-256 Checksum Manifests.
 * Prevents path traversal and enforces strict schema validation.
 */
public class ChecksumManifestService {

    private static final String TAG = "ChecksumManifestService";
    public static final String FORMAT_NAME = "FileGuardChecksumManifest";
    public static final int FORMAT_VERSION = 1;

    public interface ManifestProgressListener {
        void onProgress(int current, int total, String currentFileName);
    }

    public static boolean generateAndExportManifest(Context context, Uri targetSafUri, List<FileItem> files,
                                                     String manifestName, AtomicBoolean cancelFlag,
                                                     ManifestProgressListener listener) {
        if (context == null || targetSafUri == null || files == null || files.isEmpty()) {
            return false;
        }

        try {
            JSONArray filesArray = new JSONArray();
            int total = files.size();

            for (int i = 0; i < total; i++) {
                if (cancelFlag != null && cancelFlag.get()) return false;

                FileItem item = files.get(i);
                if (item == null || item.getUri() == null || item.isDirectory()) continue;

                if (listener != null) listener.onProgress(i + 1, total, item.getName());

                Sha256ChecksumService.ChecksumResult result = Sha256ChecksumService.calculateChecksum(context, item.getUri(), cancelFlag);
                if (result.isSuccess() && !result.getSha256Digest().isEmpty()) {
                    String relativePath = sanitizePath(item.getName());
                    JSONObject record = new JSONObject();
                    record.put("relativePath", relativePath);
                    record.put("size", result.getFileSizeBytes());
                    record.put("sha256", result.getSha256Digest());
                    filesArray.put(record);
                }
            }

            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
            JSONObject root = new JSONObject();
            root.put("format", FORMAT_NAME);
            root.put("version", FORMAT_VERSION);
            root.put("algorithm", "SHA-256");
            root.put("createdAt", sdf.format(new Date()));
            root.put("fileCount", filesArray.length());
            root.put("files", filesArray);

            try (OutputStream out = context.getContentResolver().openOutputStream(targetSafUri)) {
                if (out == null) return false;
                out.write(root.toString(2).getBytes(StandardCharsets.UTF_8));
                out.flush();
            }

            AppLogger.i(TAG, "Manifest exported successfully with " + filesArray.length() + " file digests.");
            return true;

        } catch (Exception e) {
            AppLogger.e(TAG, "Error generating manifest", e);
            return false;
        }
    }

    public static ChecksumManifest importAndValidateManifest(Context context, Uri sourceSafUri, FileIntegrityRepository repository) {
        if (context == null || sourceSafUri == null) return null;

        try {
            StringBuilder sb = new StringBuilder();
            try (InputStream in = context.getContentResolver().openInputStream(sourceSafUri)) {
                if (in == null) return null;
                byte[] buffer = new byte[4096];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    sb.append(new String(buffer, 0, read, StandardCharsets.UTF_8));
                }
            }

            JSONObject root = new JSONObject(sb.toString());
            String format = root.optString("format", "");
            int version = root.optInt("version", 0);
            String algorithm = root.optString("algorithm", "");

            if (!FORMAT_NAME.equals(format)) {
                throw new SecurityException("Unsupported manifest format: " + format);
            }
            if (version > FORMAT_VERSION) {
                throw new SecurityException("Unsupported manifest version: " + version);
            }
            if (!"SHA-256".equalsIgnoreCase(algorithm)) {
                throw new SecurityException("Unsupported hash algorithm in manifest: " + algorithm);
            }

            JSONArray filesArray = root.getJSONArray("files");
            List<ChecksumManifestItem> items = new ArrayList<>();

            for (int i = 0; i < filesArray.length(); i++) {
                JSONObject obj = filesArray.getJSONObject(i);
                String relPath = sanitizePath(obj.optString("relativePath", ""));
                long size = obj.optLong("size", 0);
                String sha256 = obj.optString("sha256", "").trim().toLowerCase();

                if (sha256.length() == 64 && !relPath.isEmpty()) {
                    items.add(new ChecksumManifestItem(
                            0, 0, relPath, sha256, size, "", IntegrityStatus.PENDING, 0
                    ));
                }
            }

            long now = System.currentTimeMillis();
            ChecksumManifest manifest = new ChecksumManifest(
                    0,
                    sourceSafUri.getLastPathSegment() != null ? sourceSafUri.getLastPathSegment() : "Imported Manifest",
                    version,
                    algorithm,
                    sourceSafUri.toString(),
                    items.size(),
                    "IMPORTED",
                    now,
                    now,
                    items
            );

            if (repository != null) {
                long id = repository.saveManifest(manifest);
                return repository.getManifestById(id);
            }

            return manifest;

        } catch (Exception e) {
            AppLogger.e(TAG, "Error importing manifest", e);
            return null;
        }
    }

    public static String sanitizePath(String rawPath) {
        if (rawPath == null) return "";
        // Prevent path traversal vulnerabilities (e.g. "../", "..\", etc.)
        String sanitized = rawPath.replaceAll("\\.\\.[\\\\/]", "").replaceAll("[\\\\/]\\.\\.", "");
        while (sanitized.startsWith("/") || sanitized.startsWith("\\")) {
            sanitized = sanitized.substring(1);
        }
        return sanitized.trim();
    }
}
