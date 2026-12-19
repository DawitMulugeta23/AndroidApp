package com.fileguard.app.organization;

/**
 * Domain model representing a user-configured rule for automated file organization.
 */
public class FileOrganizationRule {

    private final long id;
    private final String ruleName;
    private final String targetCategory;
    private final String extensionFilter;
    private final String destinationFolderName;
    private final boolean active;

    public FileOrganizationRule(long id, String ruleName, String targetCategory,
                                String extensionFilter, String destinationFolderName, boolean active) {
        this.id = id;
        this.ruleName = ruleName != null ? ruleName : "Rule";
        this.targetCategory = targetCategory != null ? targetCategory : "ALL";
        this.extensionFilter = extensionFilter != null ? extensionFilter : "";
        this.destinationFolderName = destinationFolderName != null ? destinationFolderName : "Organized";
        this.active = active;
    }

    public long getId() {
        return id;
    }

    public String getRuleName() {
        return ruleName;
    }

    public String getTargetCategory() {
        return targetCategory;
    }

    public String getExtensionFilter() {
        return extensionFilter;
    }

    public String getDestinationFolderName() {
        return destinationFolderName;
    }

    public boolean isActive() {
        return active;
    }
}
