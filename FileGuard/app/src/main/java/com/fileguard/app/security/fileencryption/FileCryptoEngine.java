package com.fileguard.app.security.fileencryption;

import android.content.Context;

import com.fileguard.app.utils.AppLogger;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.SecureRandom;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.crypto.Cipher;
import javax.crypto.CipherInputStream;
import javax.crypto.CipherOutputStream;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Core cryptographic engine executing streaming AES-256-GCM file encryption and decryption.
 * Uses 96-bit random IVs, 128-bit authentication tags, AAD header authentication,
 * and staging temporary files to prevent publishing unauthenticated plaintext.
 */
public class FileCryptoEngine {

    private static final String TAG = "FileCryptoEngine";
    private static final String CIPHER_TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int GCM_TAG_LENGTH_BITS = 128;
    private static final int GCM_IV_LENGTH_BYTES = 12;
    private static final int BUFFER_SIZE = 64 * 1024; // 64 KB streaming buffer

    public interface ProgressListener {
        void onProgress(long bytesProcessed, long totalBytes);
    }

    public static EncryptionResult encrypt(Context context, InputStream input, OutputStream output,
                                           long totalSizeBytes, char[] password, String fileName,
                                           String mimeType, AtomicBoolean cancelFlag, ProgressListener listener) {
        long startTime = System.currentTimeMillis();
        if (input == null || output == null || password == null || password.length == 0) {
            return new EncryptionResult(false, null, fileName, 0, 0, "Invalid inputs or password");
        }

        try {
            // 1. Generate fresh salt and IV (Argon2id default)
            byte[] salt = Argon2idKeyDerivation.generateSalt();
            byte[] iv = new byte[GCM_IV_LENGTH_BYTES];
            new SecureRandom().nextBytes(iv);

            // 2. Derive 256-bit AES key via Argon2id (64 MB, 3 iterations, 1 parallelism)
            SecretKey key = FileKeyDerivationManager.deriveKey(
                    password, salt, FileKeyDerivationManager.KDF_ARGON2ID,
                    Argon2idKeyDerivation.DEFAULT_ITERATIONS,
                    Argon2idKeyDerivation.DEFAULT_MEMORY_KB,
                    Argon2idKeyDerivation.DEFAULT_PARALLELISM
            );

            // 3. Construct and write versioned header (.fgenc format with Argon2id parameters)
            FileEncryptionMetadata header = new FileEncryptionMetadata(
                    Argon2idKeyDerivation.DEFAULT_MEMORY_KB,
                    Argon2idKeyDerivation.DEFAULT_ITERATIONS,
                    Argon2idKeyDerivation.DEFAULT_PARALLELISM,
                    salt,
                    iv,
                    fileName,
                    mimeType
            );
            byte[] headerBytes = header.serializeHeader();
            output.write(headerBytes);

            // 4. Initialize AES-256-GCM Cipher
            Cipher cipher = Cipher.getInstance(CIPHER_TRANSFORMATION);
            GCMParameterSpec gcmSpec = new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv);
            cipher.init(Cipher.ENCRYPT_MODE, key, gcmSpec);
            cipher.updateAAD(headerBytes);

            // 5. Stream encryption
            long processed = 0;
            byte[] buffer = new byte[BUFFER_SIZE];
            int read;

            try (CipherOutputStream cos = new CipherOutputStream(output, cipher)) {
                while ((read = input.read(buffer)) != -1) {
                    if (cancelFlag != null && cancelFlag.get()) {
                        return new EncryptionResult(false, null, fileName, 0, System.currentTimeMillis() - startTime, "Encryption cancelled by user");
                    }
                    cos.write(buffer, 0, read);
                    processed += read;
                    if (listener != null) {
                        listener.onProgress(processed, totalSizeBytes);
                    }
                }
                cos.flush();
            }

            long duration = System.currentTimeMillis() - startTime;
            AppLogger.i(TAG, "File encrypted successfully using AES-256-GCM (" + processed + " bytes)");
            return new EncryptionResult(true, null, fileName, processed + headerBytes.length + 16, duration, null);

        } catch (OutOfMemoryError oom) {
            AppLogger.e(TAG, "Out of memory during AES-256-GCM encryption", oom);
            return new EncryptionResult(false, null, fileName, 0, System.currentTimeMillis() - startTime,
                    "Insufficient memory for Argon2id key derivation. Please close background apps and try again.");
        } catch (Exception e) {
            AppLogger.e(TAG, "AES-256-GCM encryption failed", e);
            String detail = e.getMessage() != null && !e.getMessage().isEmpty()
                    ? e.getClass().getSimpleName() + ": " + e.getMessage()
                    : e.getClass().getSimpleName();
            return new EncryptionResult(false, null, fileName, 0, System.currentTimeMillis() - startTime, "Encryption error: " + detail);
        }
    }

    public static DecryptionResult decrypt(Context context, InputStream input, OutputStream destinationOutput,
                                           long totalSizeBytes, char[] password, AtomicBoolean cancelFlag, ProgressListener listener) {
        long startTime = System.currentTimeMillis();
        if (input == null || destinationOutput == null || password == null || password.length == 0) {
            return new DecryptionResult(false, null, "", "", 0, 0, "Invalid inputs or password");
        }

        File tempFile = null;
        try {
            // 1. Parse and validate .fgenc binary header
            FileEncryptionMetadata header = FileEncryptionMetadata.parseHeader(input);
            byte[] headerBytes = header.serializeHeader();

            // 2. Derive 256-bit AES key using KDF dispatcher based on header
            SecretKey key = FileKeyDerivationManager.deriveKey(
                    password, header.getSalt(), header.getKdfAlgorithmId(),
                    header.getKdfIterations(), header.getMemoryKb(), header.getParallelism()
            );

            // 3. Initialize AES-256-GCM Cipher in DECRYPT_MODE
            Cipher cipher = Cipher.getInstance(CIPHER_TRANSFORMATION);
            GCMParameterSpec gcmSpec = new GCMParameterSpec(GCM_TAG_LENGTH_BITS, header.getIv());
            cipher.init(Cipher.DECRYPT_MODE, key, gcmSpec);
            cipher.updateAAD(headerBytes);

            // 4. Create private temporary file for unauthenticated plaintext staging
            File cacheDir = (context != null && context.getCacheDir() != null) ? context.getCacheDir() : new File(System.getProperty("java.io.tmpdir") != null ? System.getProperty("java.io.tmpdir") : ".");
            tempFile = File.createTempFile("fg_dec_", ".tmp", cacheDir);

            long processed = 0;
            byte[] buffer = new byte[BUFFER_SIZE];
            int read;

            // 5. Decrypt stream into private temporary file
            try (FileOutputStream tempOut = new FileOutputStream(tempFile);
                 CipherInputStream cis = new CipherInputStream(input, cipher)) {

                while ((read = cis.read(buffer)) != -1) {
                    if (cancelFlag != null && cancelFlag.get()) {
                        cleanTempFile(tempFile);
                        return new DecryptionResult(false, null, header.getOriginalFilename(), header.getOriginalMimeType(), 0, System.currentTimeMillis() - startTime, "Decryption cancelled by user");
                    }
                    tempOut.write(buffer, 0, read);
                    processed += read;
                    if (listener != null) {
                        listener.onProgress(processed, totalSizeBytes);
                    }
                }
                tempOut.flush();
            } catch (Exception streamEx) {
                cleanTempFile(tempFile);
                throw new SecurityException("GCM Authentication failed: Incorrect password or tampered ciphertext", streamEx);
            }

            // 6. GCM authentication verified! Publish decrypted temporary content to destination
            try (FileInputStream tempIn = new FileInputStream(tempFile)) {
                while ((read = tempIn.read(buffer)) != -1) {
                    destinationOutput.write(buffer, 0, read);
                }
                destinationOutput.flush();
            }

            cleanTempFile(tempFile);
            long duration = System.currentTimeMillis() - startTime;
            AppLogger.i(TAG, "File decrypted and authenticated successfully (" + processed + " bytes)");

            return new DecryptionResult(true, null, header.getOriginalFilename(), header.getOriginalMimeType(), processed, duration, null);

        } catch (OutOfMemoryError oom) {
            cleanTempFile(tempFile);
            AppLogger.e(TAG, "Out of memory during AES-256-GCM decryption", oom);
            return new DecryptionResult(false, null, "", "", 0, System.currentTimeMillis() - startTime,
                    "Insufficient memory for Argon2id key derivation. Please close background apps and try again.");
        } catch (Exception e) {
            cleanTempFile(tempFile);
            AppLogger.e(TAG, "AES-256-GCM decryption failed", e);
            String detail = e.getMessage() != null && !e.getMessage().isEmpty()
                    ? e.getClass().getSimpleName() + ": " + e.getMessage()
                    : e.getClass().getSimpleName();
            return new DecryptionResult(false, null, "", "", 0, System.currentTimeMillis() - startTime, "Decryption error: " + detail);
        }
    }

    private static void cleanTempFile(File tempFile) {
        if (tempFile != null && tempFile.exists()) {
            try {
                boolean deleted = tempFile.delete();
                AppLogger.d(TAG, "Temporary decryption file cleaned up: " + deleted);
            } catch (Exception ignored) {
            }
        }
    }
}
