package com.fileguard.app.models;

/**
 * Enumeration representing integrity verification statuses for tracked files and manifests.
 */
public enum IntegrityStatus {
    VERIFIED("Verified", "Current SHA-256 digest matches trusted baseline."),
    MODIFIED("Modified", "Current SHA-256 digest differs from trusted baseline."),
    MISSING("Missing", "The previously tracked file cannot be located on storage."),
    INACCESSIBLE("Inaccessible", "Storage access permission revoked or volume disconnected."),
    ERROR("Error", "Unexpected stream I/O or verification processing error."),
    NOT_TRACKED("Not Tracked", "No trusted baseline exists for this file."),
    PENDING("Pending", "Verification scan has not yet executed.");

    private final String label;
    private final String description;

    IntegrityStatus(String label, String description) {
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
