package com.fileguard.app;

import com.fileguard.app.vault.PhysicalVaultManager;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * End-to-end JVM tests verifying in-place .fgenc lock/encrypt and unlock/decrypt
 * for PDF, TXT, DOCX files and nested folders.
 */
public class InPlaceVaultEncryptionTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void testFileLockAndUnlockPreservesExtensionsAndDeletesOriginals() throws Exception {
        String[] filenames = {"report.pdf", "notes.txt", "essay.docx"};
        PhysicalVaultManager manager = new PhysicalVaultManager(null);

        for (String name : filenames) {
            byte[] content = ("FileGuard payload for " + name).getBytes(StandardCharsets.UTF_8);
            File original = tempFolder.newFile(name);
            Files.write(original.toPath(), content);
            char[] password = "LockPassword#2026".toCharArray();

            // Encrypt/lock in place -> <name>.fgenc saved at same path, original deleted
            File locked = manager.encryptInPlace(original, password, null);
            assertEquals(name + ".fgenc", locked.getName());
            assertEquals(original.getParentFile().getAbsolutePath(), locked.getParentFile().getAbsolutePath());
            assertTrue(locked.exists());
            assertTrue(locked.length() > content.length);
            assertFalse("Original file must be deleted after encryption", original.exists());

            // Decrypt/unlock in place -> original extension restored, .fgenc deleted
            File restored = manager.restoreInPlace(locked, original, password, null);
            assertEquals(name, restored.getName());
            assertTrue(restored.exists());
            assertFalse("Encrypted .fgenc file must be deleted after unlock", locked.exists());
            assertArrayEquals(content, Files.readAllBytes(restored.toPath()));
        }
    }

    @Test
    public void testFolderLockAndUnlockInPlace() throws Exception {
        File folder = tempFolder.newFolder("WorkDocs");
        File sub = new File(folder, "SubFolder");
        assertTrue(sub.mkdirs());

        File pdf = new File(folder, "contract.pdf");
        File txt = new File(folder, "todo.txt");
        File docx = new File(sub, "proposal.docx");
        byte[] pdfBytes = "%PDF-1.4 fake pdf".getBytes(StandardCharsets.UTF_8);
        byte[] txtBytes = "Buy milk and encrypt files".getBytes(StandardCharsets.UTF_8);
        byte[] docxBytes = "PK\u0003\u0004 fake docx".getBytes(StandardCharsets.UTF_8);
        Files.write(pdf.toPath(), pdfBytes);
        Files.write(txt.toPath(), txtBytes);
        Files.write(docx.toPath(), docxBytes);

        char[] password = "FolderPass#2026".toCharArray();
        PhysicalVaultManager manager = new PhysicalVaultManager(null);

        // Lock folder in place
        File lockedFolder = manager.encryptInPlace(folder, password, null);
        assertEquals(folder.getAbsolutePath(), lockedFolder.getAbsolutePath());
        assertTrue(new File(folder, "contract.pdf.fgenc").exists());
        assertTrue(new File(folder, "todo.txt.fgenc").exists());
        assertTrue(new File(sub, "proposal.docx.fgenc").exists());
        assertFalse(pdf.exists());
        assertFalse(txt.exists());
        assertFalse(docx.exists());

        // Unlock folder in place
        File restoredFolder = manager.restoreInPlace(folder, folder, password, null);
        assertEquals(folder.getAbsolutePath(), restoredFolder.getAbsolutePath());
        assertTrue(pdf.exists());
        assertTrue(txt.exists());
        assertTrue(docx.exists());
        assertFalse(new File(folder, "contract.pdf.fgenc").exists());
        assertFalse(new File(folder, "todo.txt.fgenc").exists());
        assertFalse(new File(sub, "proposal.docx.fgenc").exists());
        assertArrayEquals(pdfBytes, Files.readAllBytes(pdf.toPath()));
        assertArrayEquals(txtBytes, Files.readAllBytes(txt.toPath()));
        assertArrayEquals(docxBytes, Files.readAllBytes(docx.toPath()));
    }

    @Test
    public void testWrongPasswordKeepsEncryptedFileIntact() throws Exception {
        byte[] content = "Top secret".getBytes(StandardCharsets.UTF_8);
        File original = tempFolder.newFile("secret.pdf");
        Files.write(original.toPath(), content);
        PhysicalVaultManager manager = new PhysicalVaultManager(null);

        File locked = manager.encryptInPlace(original, "CorrectPass".toCharArray(), null);
        assertTrue(locked.exists());
        assertFalse(original.exists());

        try {
            manager.restoreInPlace(locked, original, "WrongPass".toCharArray(), null);
            fail("Expected IOException on wrong password");
        } catch (IOException expected) {
            // Encrypted file must remain intact and no plaintext restored
            assertTrue(locked.exists());
            assertFalse(original.exists());
        }
    }
}
