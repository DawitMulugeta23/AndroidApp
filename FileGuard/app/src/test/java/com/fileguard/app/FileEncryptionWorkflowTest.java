package com.fileguard.app;

import com.fileguard.app.models.FileBrowserMode;
import com.fileguard.app.security.fileencryption.CryptoOperationMode;
import com.fileguard.app.security.fileencryption.CryptoOperationState;
import com.fileguard.app.security.fileencryption.CryptoWorkflowHelper;
import com.fileguard.app.security.fileencryption.CryptoWorkflowSession;
import com.fileguard.app.security.fileencryption.DecryptionResult;
import com.fileguard.app.security.fileencryption.EncryptionResult;
import com.fileguard.app.security.fileencryption.FileCryptoEngine;
import com.fileguard.app.security.fileencryption.FileEncryptionMetadata;
import com.fileguard.app.security.fileencryption.FileKeyDerivationManager;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Comprehensive unit tests covering all 16 Encryption & Decryption workflow,
 * file selection, conflict handling, cancellation, and security scenarios.
 */
public class FileEncryptionWorkflowTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    private CryptoWorkflowSession.SelectedSource makeSource(String name, File file, boolean isDirectory) {
        return new CryptoWorkflowSession.SelectedSource(
                name,
                file.getParent() != null ? file.getParent() : "",
                file.toURI().toString(),
                file.getAbsolutePath(),
                isDirectory ? 0L : file.length(),
                "application/octet-stream",
                isDirectory
        );
    }

    // 1. Encryption without selecting a file
    @Test
    public void testEncryptionWithoutSelectedFileRejected() {
        CryptoWorkflowSession session = new CryptoWorkflowSession();
        assertEquals(CryptoOperationState.NO_FILE_SELECTED, session.getState());

        CryptoWorkflowHelper.ValidationResult result = session.requestOperationStart(CryptoOperationMode.ENCRYPT);
        assertFalse(result.isValid());
        assertTrue(result.getErrorMessage().toLowerCase().contains("select a file"));
        assertEquals(CryptoOperationState.NO_FILE_SELECTED, session.getState());
    }

    // 2. Decryption without selecting a file
    @Test
    public void testDecryptionWithoutSelectedFileRejected() {
        CryptoWorkflowSession session = new CryptoWorkflowSession();
        CryptoWorkflowHelper.ValidationResult result = session.requestOperationStart(CryptoOperationMode.DECRYPT);
        assertFalse(result.isValid());
        assertTrue(result.getErrorMessage().toLowerCase().contains("select a file"));
        assertEquals(CryptoOperationState.NO_FILE_SELECTED, session.getState());
    }

    // 3. Selecting ordinary files of different extensions
    @Test
    public void testSelectingOrdinaryFilesOfDifferentExtensions() throws Exception {
        String[] names = {"report.pdf", "notes.txt", "photo.png", "clip.mp4", "song.mp3", "archive.zip", "custom.xyz123"};
        for (String name : names) {
            File f = tempFolder.newFile(name);
            Files.write(f.toPath(), ("data-" + name).getBytes(StandardCharsets.UTF_8));

            CryptoWorkflowSession session = new CryptoWorkflowSession();
            CryptoWorkflowHelper.ValidationResult res = session.selectSource(makeSource(name, f, false), f.exists(), f.canRead());
            assertTrue("Should accept file: " + name, res.isValid());
            assertTrue(session.hasSelectedFile());
            assertEquals(CryptoOperationState.FILE_SELECTED, session.getState());
            assertEquals(name, session.getSelectedSource().getName());
        }
    }

    // 4. Selecting encrypted files (.fgenc, .enc, and arbitrary extension)
    @Test
    public void testSelectingEncryptedFilesRegardlessOfExtension() throws Exception {
        String[] names = {"secret.pdf.fgenc", "legacy.doc.enc", "renamed_vault.bin"};
        for (String name : names) {
            File f = tempFolder.newFile(name);
            Files.write(f.toPath(), new byte[]{0x46, 0x47, 0x45, 0x4E, 0x43});

            CryptoWorkflowSession session = new CryptoWorkflowSession();
            CryptoWorkflowHelper.ValidationResult res = session.selectSource(makeSource(name, f, false), f.exists(), f.canRead());
            assertTrue("Should accept encrypted candidate: " + name, res.isValid());
            assertEquals(CryptoOperationState.FILE_SELECTED, session.getState());
        }
    }

    // 5. Selecting a folder as a source must be rejected
    @Test
    public void testSelectingFolderAsSourceRejected() throws Exception {
        File dir = tempFolder.newFolder("my_folder");
        CryptoWorkflowSession session = new CryptoWorkflowSession();

        CryptoWorkflowHelper.ValidationResult res = session.selectSource(makeSource("my_folder", dir, true), dir.exists(), dir.canRead());
        assertFalse(res.isValid());
        assertTrue(res.getErrorMessage().toLowerCase().contains("folder"));
        assertFalse(session.hasSelectedFile());
        assertEquals(CryptoOperationState.NO_FILE_SELECTED, session.getState());
    }

    // 6. Password dialog opens only after operation button is clicked
    @Test
    public void testPasswordDialogOpensOnlyAfterOperationStart() throws Exception {
        File f = tempFolder.newFile("document.txt");
        CryptoWorkflowSession session = new CryptoWorkflowSession();

        // Initially no password dialog state
        assertEquals(CryptoOperationState.NO_FILE_SELECTED, session.getState());

        // Selecting a file does NOT open password dialog
        session.selectSource(makeSource("document.txt", f, false), true, true);
        assertEquals(CryptoOperationState.FILE_SELECTED, session.getState());

        // Clicking Encrypt opens password dialog state
        CryptoWorkflowHelper.ValidationResult startRes = session.requestOperationStart(CryptoOperationMode.ENCRYPT);
        assertTrue(startRes.isValid());
        assertEquals(CryptoOperationState.PASSWORD_DIALOG_OPEN, session.getState());
    }

    // 7. Destination selection after password confirmation
    @Test
    public void testDestinationSelectionAfterPasswordConfirmation() throws Exception {
        File f = tempFolder.newFile("contract.pdf");
        CryptoWorkflowSession session = new CryptoWorkflowSession();

        assertEquals(FileBrowserMode.SOURCE_FILE_SELECTION, FileBrowserMode.valueOf("SOURCE_FILE_SELECTION"));
        assertEquals(FileBrowserMode.DESTINATION_FOLDER_SELECTION, FileBrowserMode.valueOf("DESTINATION_FOLDER_SELECTION"));

        session.selectSource(makeSource("contract.pdf", f, false), true, true);
        session.requestOperationStart(CryptoOperationMode.ENCRYPT);

        // Password validation rules
        assertFalse(CryptoWorkflowHelper.validateEncryptPassword("12".toCharArray(), "12".toCharArray()).isValid());
        assertFalse(CryptoWorkflowHelper.validateEncryptPassword("Secret123".toCharArray(), "Mismatch!".toCharArray()).isValid());
        assertTrue(CryptoWorkflowHelper.validateEncryptPassword("Secret123".toCharArray(), "Secret123".toCharArray()).isValid());

        String proposed = CryptoWorkflowHelper.buildProposedEncryptedFileName("contract.pdf", null);
        session.onPasswordConfirmed(proposed);
        assertEquals(CryptoOperationState.DESTINATION_SELECTION, session.getState());
        assertEquals("contract.pdf.fgenc", session.getProposedOutputFilename());

        File destDir = tempFolder.newFolder("out_dir");
        session.onDestinationSelected(destDir.toURI().toString(), destDir.getAbsolutePath(), proposed);
        assertEquals(CryptoOperationState.READY_TO_PROCESS, session.getState());
        assertEquals("contract.pdf", session.getSelectedSource().getName());
    }

    // 8. Cancellation at every workflow stage preserves selected source file
    @Test
    public void testCancellationAtEveryStagePreservesSelectedSource() throws Exception {
        File f = tempFolder.newFile("important.docx");
        Files.write(f.toPath(), "keep me safe".getBytes(StandardCharsets.UTF_8));
        CryptoWorkflowSession session = new CryptoWorkflowSession();
        session.selectSource(makeSource("important.docx", f, false), true, true);

        // Cancel during password dialog
        session.requestOperationStart(CryptoOperationMode.ENCRYPT);
        session.onCancelled("Password cancelled");
        assertEquals(CryptoOperationState.CANCELLED, session.getState());
        session.resetToSelectionStateIfReady();
        assertEquals(CryptoOperationState.FILE_SELECTED, session.getState());
        assertEquals("important.docx", session.getSelectedSource().getName());

        // Cancel during destination selection
        session.requestOperationStart(CryptoOperationMode.ENCRYPT);
        session.onPasswordConfirmed("important.docx.fgenc");
        session.onCancelled("Destination cancelled");
        assertEquals(CryptoOperationState.CANCELLED, session.getState());
        session.resetToSelectionStateIfReady();
        assertEquals(CryptoOperationState.FILE_SELECTED, session.getState());
        assertEquals("important.docx", session.getSelectedSource().getName());

        // Cancel during processing
        assertTrue(session.tryStartProcessing("Encrypting..."));
        session.onCancelled("Processing cancelled");
        assertEquals(CryptoOperationState.CANCELLED, session.getState());
        assertTrue(f.exists());
        assertEquals("keep me safe", new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
    }

    // 9. Existing destination conflict handling (Rename suggestion & invalid name checks)
    @Test
    public void testDestinationConflictRenameSuggestionAndValidation() throws Exception {
        File destDir = tempFolder.newFolder("conflicts");
        File existing1 = new File(destDir, "report.pdf.fgenc");
        File existing2 = new File(destDir, "report.pdf (1).fgenc");
        assertTrue(existing1.createNewFile());
        assertTrue(existing2.createNewFile());

        String suggested = CryptoWorkflowHelper.suggestRenamedFileName("report.pdf.fgenc", destDir);
        assertEquals("report.pdf (2).fgenc", suggested);

        assertFalse(CryptoWorkflowHelper.isValidOutputFileName(""));
        assertFalse(CryptoWorkflowHelper.isValidOutputFileName("   "));
        assertFalse(CryptoWorkflowHelper.isValidOutputFileName("../evil.fgenc"));
        assertFalse(CryptoWorkflowHelper.isValidOutputFileName("sub/file.fgenc"));
        assertFalse(CryptoWorkflowHelper.isValidOutputFileName("sub\\file.fgenc"));
        assertTrue(CryptoWorkflowHelper.isValidOutputFileName("report_copy.pdf.fgenc"));
    }

    // 10. Correct output filenames and path-traversal sanitization
    @Test
    public void testCorrectOutputFilenames() {
        assertEquals("photo.jpg.fgenc", CryptoWorkflowHelper.buildProposedEncryptedFileName("photo.jpg", null));
        assertEquals("custom_name.fgenc", CryptoWorkflowHelper.buildProposedEncryptedFileName("photo.jpg", "custom_name"));
        assertEquals("custom_name.fgenc", CryptoWorkflowHelper.buildProposedEncryptedFileName("photo.jpg", "custom_name.fgenc"));

        assertEquals("photo.jpg", CryptoWorkflowHelper.buildProposedDecryptedFileName("photo.jpg", "vault.enc", null));
        assertEquals("secret.pdf", CryptoWorkflowHelper.buildProposedDecryptedFileName("", "secret.pdf.fgenc", null));
        assertEquals("notes.txt", CryptoWorkflowHelper.buildProposedDecryptedFileName(null, "notes.txt.enc", null));
        assertEquals("decrypted_blob.bin", CryptoWorkflowHelper.buildProposedDecryptedFileName(null, "blob.bin", null));

        // Sanitize traversal paths inside untrusted headers
        assertEquals("safe.txt", CryptoWorkflowHelper.buildProposedDecryptedFileName("../../etc/safe.txt", "enc.fgenc", null));
    }

    // 11, 12, 15. Successful encryption, successful decryption, and preservation of original source files
    @Test
    public void testSuccessfulEncryptionDecryptionAndSourcePreservation() throws Exception {
        byte[] originalContent = "FileGuard End-to-End AES-256-GCM + Argon2id Test Payload!".getBytes(StandardCharsets.UTF_8);
        char[] password = "StrongPassword#2026".toCharArray();
        File sourceFile = tempFolder.newFile("budget.xlsx");
        Files.write(sourceFile.toPath(), originalContent);

        File encryptedFile = new File(tempFolder.getRoot(), CryptoWorkflowHelper.buildProposedEncryptedFileName(sourceFile.getName(), null));
        File decryptedFile = new File(tempFolder.getRoot(), "restored_budget.xlsx");
        AtomicBoolean cancel = new AtomicBoolean(false);

        // Encrypt
        try (FileInputStream in = new FileInputStream(sourceFile);
             FileOutputStream out = new FileOutputStream(encryptedFile)) {
            EncryptionResult enc = FileCryptoEngine.encrypt(
                    null, in, out, originalContent.length, password, sourceFile.getName(), "application/octet-stream", cancel, null
            );
            assertTrue(enc.isSuccess());
        }

        // Source preserved after encryption
        assertTrue(sourceFile.exists());
        assertArrayEquals(originalContent, Files.readAllBytes(sourceFile.toPath()));
        assertTrue(encryptedFile.exists() && encryptedFile.length() > originalContent.length);

        // Decrypt
        try (FileInputStream encIn = new FileInputStream(encryptedFile);
             FileOutputStream decOut = new FileOutputStream(decryptedFile)) {
            DecryptionResult dec = FileCryptoEngine.decrypt(
                    null, encIn, decOut, encryptedFile.length(), password, cancel, null
            );
            assertTrue(dec.isSuccess());
            assertEquals("budget.xlsx", dec.getOriginalFilename());
        }

        // Decrypted matches original and encrypted source file preserved
        assertArrayEquals(originalContent, Files.readAllBytes(decryptedFile.toPath()));
        assertTrue(encryptedFile.exists());
    }

    // 12b. Legacy PBKDF2 decryption compatibility preserved
    @Test
    public void testLegacyPbkdf2DecryptionStillWorks() throws Exception {
        byte[] plaintext = "Legacy PBKDF2 payload".getBytes(StandardCharsets.UTF_8);
        char[] password = "LegacyPassword123!".toCharArray();
        byte[] salt = FileKeyDerivationManager.generateSalt();
        byte[] iv = new byte[12];
        for (int i = 0; i < iv.length; i++) iv[i] = (byte) (i + 3);

        FileEncryptionMetadata header = new FileEncryptionMetadata(10000, salt, iv, "old.txt", "text/plain");
        byte[] headerBytes = header.serializeHeader();

        SecretKey key = FileKeyDerivationManager.deriveKey(password, salt, FileKeyDerivationManager.KDF_PBKDF2_HMAC_SHA256, 10000, 0, 0);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, iv));
        cipher.updateAAD(headerBytes);
        byte[] ct = cipher.doFinal(plaintext);

        ByteArrayOutputStream full = new ByteArrayOutputStream();
        full.write(headerBytes);
        full.write(ct);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        DecryptionResult res = FileCryptoEngine.decrypt(
                null, new ByteArrayInputStream(full.toByteArray()), out, full.size(), password, new AtomicBoolean(false), null
        );
        assertTrue(res.isSuccess());
        assertEquals("old.txt", res.getOriginalFilename());
        assertArrayEquals(plaintext, out.toByteArray());
    }

    // 13. Incorrect password fails and publishes NO partial plaintext
    @Test
    public void testIncorrectPasswordPublishesNoPlaintext() {
        byte[] plaintext = "Top secret payload that must never leak on wrong password".getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream encOut = new ByteArrayOutputStream();
        EncryptionResult enc = FileCryptoEngine.encrypt(
                null, new ByteArrayInputStream(plaintext), encOut, plaintext.length,
                "CorrectPass!1".toCharArray(), "secret.txt", "text/plain", new AtomicBoolean(false), null
        );
        assertTrue(enc.isSuccess());

        ByteArrayOutputStream decOut = new ByteArrayOutputStream();
        DecryptionResult dec = FileCryptoEngine.decrypt(
                null, new ByteArrayInputStream(encOut.toByteArray()), decOut, encOut.size(),
                "WrongPass!2".toCharArray(), new AtomicBoolean(false), null
        );
        assertFalse(dec.isSuccess());
        assertEquals("No partial plaintext may be published on authentication failure", 0, decOut.size());
    }

    // 14. Malformed encrypted file (including ordinary file renamed to .enc) rejected by header check
    @Test
    public void testMalformedAndFakeEncFileRejected() throws Exception {
        File fakeEnc = tempFolder.newFile("pretend.enc");
        byte[] fakeData = "This is just plain text renamed to .enc!".getBytes(StandardCharsets.UTF_8);
        Files.write(fakeEnc.toPath(), fakeData);

        ByteArrayOutputStream decOut = new ByteArrayOutputStream();
        try (FileInputStream in = new FileInputStream(fakeEnc)) {
            DecryptionResult res = FileCryptoEngine.decrypt(
                    null, in, decOut, fakeData.length, "AnyPassword".toCharArray(), new AtomicBoolean(false), null
            );
            assertFalse(res.isSuccess());
            assertNotNull(res.getErrorMessage());
            assertTrue(res.getErrorMessage().toLowerCase().contains("invalid") || res.getErrorMessage().toLowerCase().contains("magic"));
        }
        assertEquals(0, decOut.size());

        // Truncated header
        ByteArrayOutputStream truncOut = new ByteArrayOutputStream();
        byte[] truncated = new byte[]{0x46, 0x47, 0x45};
        DecryptionResult truncRes = FileCryptoEngine.decrypt(
                null, new ByteArrayInputStream(truncated), truncOut, truncated.length,
                "AnyPassword".toCharArray(), new AtomicBoolean(false), null
        );
        assertFalse(truncRes.isSuccess());
        assertEquals(0, truncOut.size());
    }

    // 16. Prevention of duplicate operations
    @Test
    public void testDuplicateOperationsPrevented() throws Exception {
        File f = tempFolder.newFile("video.mp4");
        CryptoWorkflowSession session = new CryptoWorkflowSession();
        session.selectSource(makeSource("video.mp4", f, false), true, true);

        assertTrue(session.tryStartProcessing("Encrypting..."));
        assertTrue(session.isProcessing());

        // Second attempt to start processing MUST be rejected
        assertFalse(session.tryStartProcessing("Duplicate attempt"));

        // Requesting another operation start while PROCESSING MUST be rejected
        CryptoWorkflowHelper.ValidationResult startAgain = session.requestOperationStart(CryptoOperationMode.ENCRYPT);
        assertFalse(startAgain.isValid());

        // Changing source while PROCESSING is ignored
        File other = tempFolder.newFile("other.mp4");
        CryptoWorkflowHelper.ValidationResult changeRes = session.selectSource(makeSource("other.mp4", other, false), true, true);
        assertFalse(changeRes.isValid());
        assertEquals("video.mp4", session.getSelectedSource().getName());

        // After completion, new operation is allowed again
        session.onSuccess("Done");
        assertFalse(session.isProcessing());
        assertTrue(session.requestOperationStart(CryptoOperationMode.ENCRYPT).isValid());
    }

    @Test
    public void testDecryptionStageAuthenticatedLeavesProcessingState() throws Exception {
        File f = tempFolder.newFile("secret.txt.fgenc");
        CryptoWorkflowSession session = new CryptoWorkflowSession();
        session.selectSource(makeSource("secret.txt.fgenc", f, false), true, true);

        assertTrue(session.requestOperationStart(CryptoOperationMode.DECRYPT).isValid());
        assertTrue(session.tryStartProcessing("Verifying encrypted file and password..."));
        assertTrue(session.isProcessing());

        session.onDecryptionAuthenticated("secret.txt");
        assertFalse(session.isProcessing());
        assertEquals(CryptoOperationState.DESTINATION_SELECTION, session.getState());
        assertEquals("secret.txt", session.getProposedOutputFilename());

        session.onDestinationSelected("file:///tmp/out", "/tmp/out", "secret.txt");
        assertEquals(CryptoOperationState.READY_TO_PROCESS, session.getState());
        assertTrue(session.tryStartProcessing("Saving decrypted file..."));
        assertTrue(session.isProcessing());
        session.onSuccess("Decryption completed: secret.txt");
        assertEquals(CryptoOperationState.SUCCESS, session.getState());
    }

    @Test
    public void testAlreadyEncryptedFileNameDetection() {
        assertTrue(CryptoWorkflowHelper.isAlreadyEncryptedFileName("report.pdf.fgenc"));
        assertTrue(CryptoWorkflowHelper.isAlreadyEncryptedFileName("BACKUP.FGENC"));
        assertTrue(CryptoWorkflowHelper.isAlreadyEncryptedFileName("legacy.enc"));
        assertTrue(CryptoWorkflowHelper.isAlreadyEncryptedFileName("notes.TXT.ENC"));
        assertFalse(CryptoWorkflowHelper.isAlreadyEncryptedFileName("report.pdf"));
        assertFalse(CryptoWorkflowHelper.isAlreadyEncryptedFileName("encoder.txt"));
        assertFalse(CryptoWorkflowHelper.isAlreadyEncryptedFileName(""));
        assertFalse(CryptoWorkflowHelper.isAlreadyEncryptedFileName(null));
    }

    @Test
    public void testClearSelectionResetsSessionState() throws Exception {
        File f = tempFolder.newFile("photo.jpg");
        CryptoWorkflowSession session = new CryptoWorkflowSession();
        session.selectSource(makeSource("photo.jpg", f, false), true, true);
        assertTrue(session.hasSelectedFile());

        session.clearSelection();
        assertFalse(session.hasSelectedFile());
        assertEquals(CryptoOperationState.NO_FILE_SELECTED, session.getState());
    }
}
