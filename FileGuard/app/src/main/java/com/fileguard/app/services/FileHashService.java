package com.fileguard.app.services;

import android.content.Context;
import android.net.Uri;

import com.fileguard.app.domain.repository.DuplicateRepository;
import com.fileguard.app.models.FileItem;
import com.fileguard.app.utils.AppLogger;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Service performing buffered streaming SHA-256 cryptographic hash calculations,
 * fast preliminary head+tail signatures, safe cancellation, and validated SQLite cache lookup.
 */
public class FileHashService {

    private static final String TAG = "FileHashService";
    private static final int BUFFER_SIZE = 64 * 1024; // 64 KB streaming buffer
    static final int PARTIAL_SAMPLE_BYTES = 4 * 1024; // 4 KB head + 4 KB tail

    public static String getOrCalculateSHA256(Context context, DuplicateRepository repository, FileItem item) {
        return getOrCalculateSHA256(context, repository, item, null);
    }

    public static String getOrCalculateSHA256(Context context, DuplicateRepository repository,
                                              FileItem item, AtomicBoolean cancelFlag) {
        if (item == null || (cancelFlag != null && cancelFlag.get())) return null;

        String cacheKey = buildCacheKey(item);
        if (cacheKey == null) return null;

        long preSize = item.getSize();
        long preMod = item.getLastModified();
        File localFile = resolveLocalFile(item);
        if (localFile != null) {
            if (!localFile.exists() || !localFile.isFile() || !localFile.canRead()) {
                return null;
            }
            preSize = localFile.length();
            preMod = localFile.lastModified();
        }

        if (repository != null && preMod > 0) {
            String cachedHash = repository.getCachedHash(cacheKey, preSize, preMod);
            if (cachedHash != null && !cachedHash.isEmpty()) {
                AppLogger.d(TAG, "Reusing cached SHA-256 hash for: " + item.getName());
                return cachedHash;
            }
        }

        String computedHash = localFile != null
                ? calculateSHA256(localFile, cancelFlag)
                : calculateSHA256(context, item.getUri(), cancelFlag);

        if (computedHash == null || (cancelFlag != null && cancelFlag.get())) {
            return null;
        }

        // Validate file did not change mid-read before trusting/caching the digest
        if (localFile != null) {
            if (!localFile.exists() || localFile.length() != preSize || localFile.lastModified() != preMod) {
                AppLogger.w(TAG, "File changed during hashing; discarding result: " + item.getName());
                return null;
            }
        }

        if (repository != null && preMod > 0) {
            repository.cacheFileHash(
                    cacheKey, item.getName(), item.getMimeType(), item.getExtension(),
                    preSize, computedHash, preMod
            );
        }
        return computedHash;
    }

    /**
     * Computes a fast preliminary signature from file size plus up to 4 KB head and 4 KB tail bytes.
     * Used only to prune obvious non-duplicates before full streaming SHA-256.
     */
    public static String calculatePartialSignature(Context context, FileItem item, AtomicBoolean cancelFlag) {
        if (item == null || (cancelFlag != null && cancelFlag.get())) return null;
        File localFile = resolveLocalFile(item);
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            if (localFile != null) {
                if (!localFile.exists() || !localFile.isFile() || !localFile.canRead()) {
                    return null;
                }
                long len = localFile.length();
                digest.update(ByteBuffer.allocate(8).putLong(len).array());
                if (len == 0) {
                    return toHex(digest.digest());
                }
                try (RandomAccessFile raf = new RandomAccessFile(localFile, "r")) {
                    int headLen = (int) Math.min(PARTIAL_SAMPLE_BYTES, len);
                    byte[] buf = new byte[headLen];
                    raf.readFully(buf);
                    digest.update(buf);
                    if (len > PARTIAL_SAMPLE_BYTES) {
                        int tailLen = (int) Math.min(PARTIAL_SAMPLE_BYTES, len - headLen);
                        raf.seek(len - tailLen);
                        byte[] tailBuf = new byte[tailLen];
                        raf.readFully(tailBuf);
                        digest.update(tailBuf);
                    }
                }
                return toHex(digest.digest());
            }

            if (context == null || item.getUri() == null) return null;
            digest.update(ByteBuffer.allocate(8).putLong(item.getSize()).array());
            try (InputStream in = context.getContentResolver().openInputStream(item.getUri())) {
                if (in == null) return null;
                byte[] buf = new byte[PARTIAL_SAMPLE_BYTES];
                int read = in.read(buf);
                if (read > 0) {
                    digest.update(buf, 0, read);
                }
            }
            return toHex(digest.digest());
        } catch (Exception e) {
            AppLogger.w(TAG, "Unable to compute partial signature for " + item.getName() + ": " + e.getMessage());
            return null;
        }
    }

    public static String calculateSHA256(Context context, Uri fileUri) {
        return calculateSHA256(context, fileUri, null);
    }

    public static String calculateSHA256(Context context, Uri fileUri, AtomicBoolean cancelFlag) {
        if (fileUri == null || (cancelFlag != null && cancelFlag.get())) return null;
        if ("file".equalsIgnoreCase(fileUri.getScheme()) && fileUri.getPath() != null) {
            return calculateSHA256(new File(fileUri.getPath()), cancelFlag);
        }
        if (context == null) return null;
        try (InputStream in = context.getContentResolver().openInputStream(fileUri)) {
            if (in == null) return null;
            return hashStream(in, cancelFlag);
        } catch (Exception e) {
            AppLogger.w(TAG, "Error hashing file: " + fileUri + " (" + e.getClass().getSimpleName() + ")");
            return null;
        }
    }

    public static String calculateSHA256(File file, AtomicBoolean cancelFlag) {
        if (file == null || !file.exists() || !file.isFile() || !file.canRead()) return null;
        try (InputStream in = new FileInputStream(file)) {
            return hashStream(in, cancelFlag);
        } catch (Exception e) {
            AppLogger.w(TAG, "Error hashing local file: " + file.getAbsolutePath() + " (" + e.getClass().getSimpleName() + ")");
            return null;
        }
    }

    private static String hashStream(InputStream in, AtomicBoolean cancelFlag) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] buffer = new byte[BUFFER_SIZE];
        int bytesRead;
        while ((bytesRead = in.read(buffer)) != -1) {
            if (cancelFlag != null && cancelFlag.get()) {
                return null;
            }
            digest.update(buffer, 0, bytesRead);
        }
        return toHex(digest.digest());
    }

    static File resolveLocalFile(FileItem item) {
        if (item == null) return null;
        if (item.getUri() != null && "file".equalsIgnoreCase(item.getUri().getScheme()) && item.getUri().getPath() != null) {
            return new File(item.getUri().getPath());
        }
        if (item.getPath() != null && item.getPath().startsWith("/")) {
            File candidate = new File(item.getPath());
            if (candidate.exists()) return candidate;
        }
        return null;
    }

    private static String buildCacheKey(FileItem item) {
        if (item.getUri() != null) return item.getUri().toString();
        if (item.getPath() != null && !item.getPath().isEmpty()) return item.getPath();
        return null;
    }

    private static String toHex(byte[] mdBytes) {
        StringBuilder sb = new StringBuilder(mdBytes.length * 2);
        for (byte b : mdBytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}
