package com.fileguard.app.models;

/**
 * Enumeration representing binary signature (magic bytes) format detection vs extension match status.
 */
public enum SignatureMatchStatus {
    MATCH("Match", "Detected binary signature agrees with file extension."),
    EXTENSION_MISMATCH("Extension Mismatch", "CRITICAL WARNING: Binary header conflicts with declared extension!"),
    UNKNOWN_SIGNATURE("Unknown Signature", "No known magic bytes signature pattern recognized."),
    INSUFFICIENT_DATA("Insufficient Data", "File is too small for signature analysis."),
    UNREADABLE("Unreadable", "Stream I/O error or permission denied.");

    private final String label;
    private final String description;

    SignatureMatchStatus(String label, String description) {
        this.label = label;
        this.description = description;
    }

    public String getLabel() {
        return label;
    }

    public String getDescription() {
        return description;
    }
}
