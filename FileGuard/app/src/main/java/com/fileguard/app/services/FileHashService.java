package com.fileguard.app.services;

import android.content.Context;
import android.net.Uri;

import com.fileguard.app.utils.AppLogger;

import java.io.InputStream;
import java.security.MessageDigest;

/**
 * Service performing streaming SHA-256 cryptographic hash calculations.
 */
public class FileHashService {

    private static final String TAG = "FileHashService";
    private static final int BUFFER_SIZE = 64 * 1024; // 64 KB streaming buffer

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
