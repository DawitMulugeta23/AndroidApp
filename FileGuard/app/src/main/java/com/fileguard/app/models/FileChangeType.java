package com.fileguard.app.models;

/**
 * Enumeration representing filesystem change detection event types.
 */
public enum FileChangeType {
    FILE_CREATED("Created"),
    FILE_MODIFIED("Modified"),
    FILE_DELETED("Deleted"),
    FILE_RENAMED("Renamed"),
    FILE_MOVED("Moved"),
    FILE_BECAME_INACCESSIBLE("Inaccessible"),
    FILE_BECAME_ACCESSIBLE("Accessible"),
    STORAGE_VOLUME_CONNECTED("Volume Connected"),
    STORAGE_VOLUME_DISCONNECTED("Volume Disconnected"),
    FILE_METADATA_CHANGED("Metadata Changed"),
    UNKNOWN_CHANGE("Unknown Change");

    private final String label;

    FileChangeType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
