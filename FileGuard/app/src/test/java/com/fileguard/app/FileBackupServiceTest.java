package com.fileguard.app;

import com.fileguard.app.backup.FileBackupService;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests verifying backup execution results and SHA-256 verification contracts.
 */
public class FileBackupServiceTest {

    @Test
    public void testBackupOperationResultSuccess() {
        FileBackupService.BackupOperationResult result = new FileBackupService.BackupOperationResult(
                true, null, "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", null
        );

        assertNotNull(result);
        assertTrue(result.isSuccess());
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", result.getSha256());
    }

    @Test
    public void testBackupOperationResultFailure() {
        FileBackupService.BackupOperationResult result = new FileBackupService.BackupOperationResult(
                false, null, null, "Checksum verification mismatch"
        );

        assertNotNull(result);
        assertTrue(!result.isSuccess());
        assertEquals("Checksum verification mismatch", result.getErrorMessage());
    }
}
