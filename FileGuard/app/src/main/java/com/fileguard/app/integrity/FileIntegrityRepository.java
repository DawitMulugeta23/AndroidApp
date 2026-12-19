package com.fileguard.app.integrity;

import java.util.List;

/**
 * Domain repository interface managing SQLite storage for integrity baselines,
 * verification check history, and checksum manifests.
 */
public interface FileIntegrityRepository {
    long createBaseline(FileIntegrityBaseline baseline);
    boolean updateBaseline(FileIntegrityBaseline baseline);
    boolean deleteBaseline(long baselineId);
    FileIntegrityBaseline getBaselineByFileRef(String fileReference);
    List<FileIntegrityBaseline> getAllBaselines();
    List<FileIntegrityBaseline> getActiveBaselines();

    long logVerificationCheck(FileIntegrityCheck check);
    List<FileIntegrityCheck> getLatestVerificationChecks();

    long saveManifest(ChecksumManifest manifest);
    List<ChecksumManifest> getAllManifests();
    ChecksumManifest getManifestById(long manifestId);
    boolean deleteManifest(long manifestId);
}
