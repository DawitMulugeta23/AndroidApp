package com.fileguard.app.monitoring;

import com.fileguard.app.services.FileSignatureDetector;

import java.util.List;

/**
 * Domain repository interface for recording and querying filesystem change events and signature detection results.
 */
public interface FileChangeRepository {
    long logChangeEvent(FileChangeEvent event);
    List<FileChangeEvent> getAllChangeEvents();
    List<FileChangeEvent> getRecentChangeEvents(int limit);

    void saveSignatureResult(FileSignatureDetector.FileTypeDetectionResult result);
    List<FileSignatureDetector.FileTypeDetectionResult> getAllSignatureResults();
    FileSignatureDetector.FileTypeDetectionResult getSignatureResultByRef(String fileReference);
}
