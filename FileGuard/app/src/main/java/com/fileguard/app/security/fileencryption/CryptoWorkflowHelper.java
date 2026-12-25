package com.fileguard.app.security.fileencryption;

import java.io.File;
import java.util.Arrays;
import java.util.Locale;

/**
 * Pure Java validation, naming, and conflict-resolution helpers for the
 * encryption and decryption workflow. Never logs passwords or sensitive values.
 */
public final class CryptoWorkflowHelper {

    public static final String DEFAULT_ENCRYPTED_EXTENSION = ".fgenc";
    public static final String LEGACY_ENCRYPTED_EXTENSION = ".enc";
    public static final int MIN_PASSWORD_LENGTH = 4;

    public static boolean isAlreadyEncryptedFileName(String fileName) {
        if (fileName == null || fileName.trim().isEmpty()) {
            return false;
        }
        String lower = fileName.trim().toLowerCase(Locale.ROOT);
        return lower.endsWith(DEFAULT_ENCRYPTED_EXTENSION) || lower.endsWith(LEGACY_ENCRYPTED_EXTENSION);
    }

    private CryptoWorkflowHelper() {
    }

    public static final class ValidationResult {
        private final boolean valid;
        private final String errorMessage;

        public ValidationResult(boolean valid, String errorMessage) {
            this.valid = valid;
            this.errorMessage = errorMessage != null ? errorMessage : "";
        }

        public boolean isValid() {
            return valid;
        }

        public String getErrorMessage() {
            return errorMessage;
        }
    }

    public static ValidationResult validateSourceFileSelection(String name, boolean exists, boolean isDirectory, boolean canRead) {
        if (name == null || name.trim().isEmpty()) {
            return new ValidationResult(false, "Please select a valid file.");
        }
        if (isDirectory) {
            return new ValidationResult(false, "Folders cannot be selected. Please choose a single file.");
        }
        if (!exists) {
            return new ValidationResult(false, "The selected file is no longer available.");
        }
        if (!canRead) {
            return new ValidationResult(false, "The selected file cannot be read or access is restricted.");
        }
        return new ValidationResult(true, "");
    }

    public static ValidationResult validateEncryptPassword(char[] password, char[] confirmPassword) {
        if (password == null || password.length == 0) {
            return new ValidationResult(false, "Please enter an encryption password.");
        }
        if (password.length < MIN_PASSWORD_LENGTH) {
            return new ValidationResult(false, "Password must be at least " + MIN_PASSWORD_LENGTH + " characters.");
        }
        if (confirmPassword == null || confirmPassword.length == 0) {
            return new ValidationResult(false, "Please confirm your encryption password.");
        }
        if (!Arrays.equals(password, confirmPassword)) {
            return new ValidationResult(false, "Passwords do not match.");
        }
        return new ValidationResult(true, "");
    }

    public static ValidationResult validateDecryptPassword(char[] password) {
        if (password == null || password.length == 0) {
            return new ValidationResult(false, "Please enter the decryption password.");
        }
        return new ValidationResult(true, "");
    }

    public static boolean isValidOutputFileName(String name) {
        if (name == null) return false;
        String trimmed = name.trim();
        if (trimmed.isEmpty() || ".".equals(trimmed) || "..".equals(trimmed)) {
            return false;
        }
        return trimmed.indexOf('/') == -1
                && trimmed.indexOf('\\') == -1
                && trimmed.indexOf('\0') == -1;
    }

    /**
     * Extracts a safe basename to prevent path traversal from untrusted metadata headers.
     */
    public static String sanitizeFileName(String rawName, String fallback) {
        if (rawName == null || rawName.trim().isEmpty()) {
            return fallback;
        }
        String normalized = rawName.trim().replace('\\', '/');
        int lastSlash = normalized.lastIndexOf('/');
        String base = lastSlash >= 0 ? normalized.substring(lastSlash + 1) : normalized;
        base = base.replace("\0", "").trim();
        if (base.isEmpty() || ".".equals(base) || "..".equals(base)) {
            return fallback;
        }
        return base;
    }

    public static String buildProposedEncryptedFileName(String sourceFileName, String customOutputName) {
        String safeSource = sanitizeFileName(sourceFileName, "file");
        if (customOutputName != null && !customOutputName.trim().isEmpty()) {
            String safeCustom = sanitizeFileName(customOutputName, safeSource);
            if (!safeCustom.toLowerCase(Locale.ROOT).endsWith(DEFAULT_ENCRYPTED_EXTENSION)) {
                return safeCustom + DEFAULT_ENCRYPTED_EXTENSION;
            }
            return safeCustom;
        }
        return safeSource + DEFAULT_ENCRYPTED_EXTENSION;
    }

    public static String buildProposedDecryptedFileName(String authenticatedOriginalFilename,
                                                        String sourceFileName,
                                                        String customOutputName) {
        String safeSource = sanitizeFileName(sourceFileName, "file");
        if (customOutputName != null && !customOutputName.trim().isEmpty()) {
            return sanitizeFileName(customOutputName, "decrypted_" + safeSource);
        }
        if (authenticatedOriginalFilename != null && !authenticatedOriginalFilename.trim().isEmpty()) {
            return sanitizeFileName(authenticatedOriginalFilename, "decrypted_" + safeSource);
        }
        String lower = safeSource.toLowerCase(Locale.ROOT);
        if (lower.endsWith(DEFAULT_ENCRYPTED_EXTENSION) && safeSource.length() > DEFAULT_ENCRYPTED_EXTENSION.length()) {
            return safeSource.substring(0, safeSource.length() - DEFAULT_ENCRYPTED_EXTENSION.length());
        }
        if (lower.endsWith(LEGACY_ENCRYPTED_EXTENSION) && safeSource.length() > LEGACY_ENCRYPTED_EXTENSION.length()) {
            return safeSource.substring(0, safeSource.length() - LEGACY_ENCRYPTED_EXTENSION.length());
        }
        return "decrypted_" + safeSource;
    }

    public static String suggestRenamedFileName(String existingFileName, File destDir) {
        String safeName = sanitizeFileName(existingFileName, "output");
        String baseName = safeName;
        String extension = "";

        int dotIndex = safeName.lastIndexOf('.');
        if (dotIndex > 0 && dotIndex < safeName.length() - 1) {
            baseName = safeName.substring(0, dotIndex);
            extension = safeName.substring(dotIndex);
        }

        if (destDir == null) {
            return baseName + " (1)" + extension;
        }

        int counter = 1;
        while (counter < 10000) {
            String candidate = baseName + " (" + counter + ")" + extension;
            if (!new File(destDir, candidate).exists()) {
                return candidate;
            }
            counter++;
        }
        return baseName + "_" + System.currentTimeMillis() + extension;
    }

    public static String formatDisplayPath(String path) {
        if (path == null || path.trim().isEmpty()) {
            return "Unknown location";
        }
        return path.trim();
    }

    public static String getParentLocationDisplay(String filePath, String fallbackLocation) {
        if (filePath != null && !filePath.trim().isEmpty()) {
            File f = new File(filePath);
            File parent = f.getParentFile();
            if (parent != null && parent.getAbsolutePath() != null && !parent.getAbsolutePath().isEmpty()) {
                return parent.getAbsolutePath();
            }
        }
        return fallbackLocation != null && !fallbackLocation.trim().isEmpty() ? fallbackLocation : "Unknown location";
    }

    public static void zeroCharArray(char[] chars) {
        if (chars != null) {
            Arrays.fill(chars, '\0');
        }
    }
}
