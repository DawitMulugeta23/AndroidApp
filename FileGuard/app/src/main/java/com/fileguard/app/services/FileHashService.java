package com.fileguard.app.services;

import android.content.Context;
import android.net.Uri;

import com.fileguard.app.domain.repository.DuplicateRepository;
import com.fileguard.app.models.FileItem;
import com.fileguard.app.utils.AppLogger;

import java.io.InputStream;
import java.security.MessageDigest;

/**
 * Service performing streaming SHA-256 cryptographic hash calculations with SQLite hash cache integration.
 */
public class FileHashService {

    private static final String TAG = "FileHashService";
    private static final int BUFFER_SIZE = 64 * 1024; // 64 KB streaming buffer

    public static String getOrCalculateSHA256(Context context, DuplicateRepository repository, FileItem item) {
        if (item == null || item.getUri() == null) return null;

        String uriString = item.getUri().toString();
        if (repository != null) {
            String cachedHash = repository.getCachedHash(uriString, item.getSize(), item.getLastModified());
            if (cachedHash != null && !cachedHash.isEmpty()) {
                AppLogger.d(TAG, "Reusing cached SHA-256 hash for: " + item.getName());
                return cachedHash;
            }
        }

        String computedHash = calculateSHA256(context, item.getUri());
        if (computedHash != null && repository != null) {
            repository.cacheFileHash(uriString, item.getName(), item.getMimeType(), item.getExtension(), item.getSize(), computedHash, item.getLastModified());
        }
        return computedHash;
    }

    public static String calculateSHA256(Context context, Uri fileUri) {
        if (context == null || fileUri == null) return null;
        try (InputStream in = context.getContentResolver().openInputStream(fileUri)) {
            if (in == null) return null;

            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[BUFFER_SIZE];
            int bytesRead;

            while ((bytesRead = in.read(buffer)) != -1) {
                digest.update(buffer, 0, bytesRead);
            }

            byte[] mdBytes = digest.digest();
            StringBuilder sb = new StringBuilder();
            for (byte b : mdBytes) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            AppLogger.e(TAG, "Error hashing file: " + fileUri, e);
            return null;
        }
    }
}
