package com.fileguard.app.integrity;

import java.util.ArrayList;
import java.util.List;

/**
 * Domain model representing a portable Checksum Manifest containing file records and SHA-256 digests.
 */
public class ChecksumManifest {

    private final long id;
    private final String manifestName;
    private final int manifestVersion;
    private final String hashAlgorithm;
    private final String manifestSource;
    private final int fileCount;
    private final String importedOrGenerated; // "GENERATED" or "IMPORTED"
    private final long createdAt;
    private final long updatedAt;
    private final List<ChecksumManifestItem> items;

    public ChecksumManifest(long id, String manifestName, int manifestVersion, String hashAlgorithm,
                            String manifestSource, int fileCount, String importedOrGenerated,
                            long createdAt, long updatedAt, List<ChecksumManifestItem> items) {
        this.id = id;
        this.manifestName = manifestName != null ? manifestName : "Manifest";
        this.manifestVersion = manifestVersion;
        this.hashAlgorithm = hashAlgorithm != null ? hashAlgorithm : "SHA-256";
        this.manifestSource = manifestSource != null ? manifestSource : "";
        this.fileCount = fileCount;
        this.importedOrGenerated = importedOrGenerated != null ? importedOrGenerated : "GENERATED";
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.items = items != null ? items : new ArrayList<>();
    }

    public long getId() {
        return id;
    }

    public String getManifestName() {
        return manifestName;
    }

    public int getManifestVersion() {
        return manifestVersion;
    }

    public String getHashAlgorithm() {
        return hashAlgorithm;
    }

    public String getManifestSource() {
        return manifestSource;
    }

    public int getFileCount() {
        return fileCount;
    }

    public String getImportedOrGenerated() {
        return importedOrGenerated;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public long getUpdatedAt() {
        return updatedAt;
    }

    public List<ChecksumManifestItem> getItems() {
        return items;
    }
}
