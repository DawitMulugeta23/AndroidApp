package com.fileguard.app.services;

import android.content.Context;
import android.net.Uri;

import com.fileguard.app.utils.AppLogger;

import java.io.InputStream;
import java.security.MessageDigest;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Reusable SHA-256 cryptographic checksum service using 64KB incremental streaming buffers.
 * Operates on Android content URIs, SAF document URIs, and MediaStore streams without OOM risks.
 */
public class Sha256ChecksumService {

    private static final String TAG = "Sha256ChecksumService";
    private static final int BUFFER_SIZE = 64 * 1024; // 64 KB streaming buffer

    public static class ChecksumResult {
        private final Uri fileUri;
        private final String sha256Digest;
        private final long fileSizeBytes;
        private final long durationMillis;
        private final boolean success;
        private final String errorMessage;

        public ChecksumResult(Uri fileUri, String sha256Digest, long fileSizeBytes,
                              long durationMillis, boolean success, String errorMessage) {
            this.fileUri = fileUri;
            this.sha256Digest = sha256Digest != null ? sha256Digest.toLowerCase() : "";
            this.fileSizeBytes = fileSizeBytes;
            this.durationMillis = durationMillis;
            this.success = success;
            this.errorMessage = errorMessage != null ? errorMessage : "";
        }

        public Uri getFileUri() {
            return fileUri;
        }

        public String getSha256Digest() {
            return sha256Digest;
        }

        public long getFileSizeBytes() {
            return fileSizeBytes;
        }

        public long getDurationMillis() {
            return durationMillis;
        }

        public boolean isSuccess() {
            return success;
        }

        public String getErrorMessage() {
            return errorMessage;
        }
    }

    public static ChecksumResult calculateChecksum(Context context, Uri fileUri, AtomicBoolean cancelFlag) {
        long startTime = System.currentTimeMillis();
        if (context == null || fileUri == null) {
            return new ChecksumResult(fileUri, "", 0, 0, false, "Invalid context or content URI");
        }

        try (InputStream in = context.getContentResolver().openInputStream(fileUri)) {
            if (in == null) {
                return new ChecksumResult(fileUri, "", 0, System.currentTimeMillis() - startTime, false, "Cannot open input stream for URI");
            }

            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[BUFFER_SIZE];
            int bytesRead;
            long totalBytes = 0;

            while ((bytesRead = in.read(buffer)) != -1) {
                if (cancelFlag != null && cancelFlag.get()) {
                    return new ChecksumResult(fileUri, "", totalBytes, System.currentTimeMillis() - startTime, false, "Checksum calculation cancelled");
                }
                digest.update(buffer, 0, bytesRead);
                totalBytes += bytesRead;
            }

            byte[] hashBytes = digest.digest();
            StringBuilder sb = new StringBuilder();
            for (byte b : hashBytes) {
                sb.append(String.format("%02x", b));
            }

            long duration = System.currentTimeMillis() - startTime;
            String hexDigest = sb.toString().toLowerCase();
            AppLogger.d(TAG, "SHA-256 calculated for " + fileUri.getLastPathSegment() + ": " + hexDigest);

            return new ChecksumResult(fileUri, hexDigest, totalBytes, duration, true, null);

        } catch (Exception e) {
            AppLogger.e(TAG, "Failed calculating SHA-256 for " + fileUri, e);
            return new ChecksumResult(fileUri, "", 0, System.currentTimeMillis() - startTime, false, "Error: " + e.getMessage());
        }
    }
}
