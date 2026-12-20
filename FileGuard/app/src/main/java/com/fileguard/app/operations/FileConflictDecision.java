package com.fileguard.app.operations;

/**
 * Enumeration representing user options when file or folder naming conflicts occur.
 */
public enum FileConflictDecision {
    RENAME("Auto Rename", "Create a unique non-conflicting filename"),
    REPLACE("Replace", "Overwrite existing file (explicit confirmation required)"),
    SKIP("Skip", "Bypass conflicting file and continue batch operation"),
    CANCEL("Cancel", "Abort remaining operation batch");

    private final String label;
    private final String description;

    FileConflictDecision(String label, String description) {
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
