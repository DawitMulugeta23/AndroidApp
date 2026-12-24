package com.fileguard.app.security.passwordhouse;

import com.fileguard.app.models.PasswordEntry;

import org.junit.Test;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * Unit tests for Phase 1 envelope-encrypted DEK lifecycle, recovery without data loss,
 * lazy v1->v2 migration, interrupted confirmation re-issuance, AAD wrap binding,
 * and preservation of extra legacy rows in password_vault_config.
 */
public class MasterPasswordEnvelopeRecoveryTest {

    private static final int TEST_KDF_ITERATIONS = 1000;
    private static final String VERIFICATION_TOKEN = "FILEGUARD_VAULT_OK";

    @Test
    public void testRecoveryPreservesEntriesAndVaultFilesAndInvalidatesOldPassword() throws Exception {
        InMemoryPasswordRepository repo = new InMemoryPasswordRepository();
        MasterPasswordManager mgr = new MasterPasswordManager(repo, TEST_KDF_ITERATIONS);

        String recoveryKey = mgr.setupVault("OldPass123!".toCharArray());
        assertNotNull(recoveryKey);
        SecretKey originalDek = mgr.getActiveVaultKey();
        assertNotNull(originalDek);
        byte[] originalDekBytes = originalDek.getEncoded();

        PasswordVaultConfig afterSetup = repo.getVaultConfig();
        assertEquals(MasterPasswordManager.VAULT_VERSION_ENVELOPE, afterSetup.getVaultVersion());
        assertTrue(afterSetup.hasWrappedDataKey());
        assertFalse(afterSetup.isRecoveryConfirmed());
        assertNull(afterSetup.getRecoveryKeyHash());

        mgr.confirmRecoveryKeySaved();
        assertTrue(repo.getVaultConfig().isRecoveryConfirmed());

        // Encrypt a password entry and a Private-Vault-format binary file with the DEK
        PasswordCryptoEngine.EncryptedBlob entryBlob =
                PasswordCryptoEngine.encrypt("{\"username\":\"alice\",\"password\":\"S3cret!\"}", originalDek);
        byte[] originalFileBytes = randomBytes(4096);
        byte[] fileIv = randomBytes(12);
        byte[] encryptedFileBytes = aesGcmEncrypt(originalFileBytes, originalDek, fileIv);

        PasswordVaultConfig beforeRecovery = repo.getVaultConfig();

        // Recover with new master password
        mgr.lockVault();
        boolean recovered = mgr.unlockWithRecoveryKey(recoveryKey, "NewPass456!".toCharArray());
        assertTrue(recovered);
        assertTrue(mgr.isVaultUnlocked());

        SecretKey recoveredDek = mgr.getActiveVaultKey();
        assertArrayEquals(originalDekBytes, recoveredDek.getEncoded());

        // Both password entry and vault file still decrypt identically
        String decryptedEntry = PasswordCryptoEngine.decrypt(entryBlob.getCipherText(), entryBlob.getIv(), recoveredDek);
        assertEquals("{\"username\":\"alice\",\"password\":\"S3cret!\"}", decryptedEntry);
        byte[] decryptedFileBytes = aesGcmDecrypt(encryptedFileBytes, recoveredDek, fileIv);
        assertArrayEquals(originalFileBytes, decryptedFileBytes);

        // Recovery wrap slot and verification blob stay unchanged
        PasswordVaultConfig afterRecovery = repo.getVaultConfig();
        assertArrayEquals(beforeRecovery.getRecoveryKeySalt(), afterRecovery.getRecoveryKeySalt());
        assertArrayEquals(beforeRecovery.getWrappedDekRecovery(), afterRecovery.getWrappedDekRecovery());
        assertArrayEquals(beforeRecovery.getWrappedDekRecoveryIv(), afterRecovery.getWrappedDekRecoveryIv());
        assertArrayEquals(beforeRecovery.getVerificationBlob(), afterRecovery.getVerificationBlob());
        assertArrayEquals(beforeRecovery.getVerificationIv(), afterRecovery.getVerificationIv());
        assertTrue(afterRecovery.isRecoveryConfirmed());

        // Old password must fail
        mgr.lockVault();
        try {
            mgr.unlockVault("OldPass123!".toCharArray());
            fail("Expected old master password to fail after recovery");
        } catch (SecurityException expected) {
            // Expected
        }
        assertFalse(mgr.isVaultUnlocked());

        // New password must succeed and unlock the same DEK
        assertTrue(mgr.unlockVault("NewPass456!".toCharArray()));
        assertArrayEquals(originalDekBytes, mgr.getActiveVaultKey().getEncoded());
    }

    @Test
    public void testWrongRecoveryKeyChangesNothing() throws Exception {
        InMemoryPasswordRepository repo = new InMemoryPasswordRepository();
        MasterPasswordManager mgr = new MasterPasswordManager(repo, TEST_KDF_ITERATIONS);

        String realRecoveryKey = mgr.setupVault("StrongPass1!".toCharArray());
        mgr.confirmRecoveryKeySaved();
        byte[] originalDekBytes = mgr.getActiveVaultKey().getEncoded();
        PasswordVaultConfig snapshot = repo.getVaultConfig();

        mgr.lockVault();
        boolean recovered = mgr.unlockWithRecoveryKey("AAAA-BBBB-CCCC-DDDD-EEEE-FFFF", "OtherPass2!".toCharArray());
        assertFalse(recovered);
        assertFalse(mgr.isVaultUnlocked());

        PasswordVaultConfig afterFailed = repo.getVaultConfig();
        assertArrayEquals(snapshot.getSalt(), afterFailed.getSalt());
        assertArrayEquals(snapshot.getWrappedDekPassword(), afterFailed.getWrappedDekPassword());
        assertArrayEquals(snapshot.getWrappedDekPasswordIv(), afterFailed.getWrappedDekPasswordIv());
        assertArrayEquals(snapshot.getRecoveryKeySalt(), afterFailed.getRecoveryKeySalt());
        assertArrayEquals(snapshot.getWrappedDekRecovery(), afterFailed.getWrappedDekRecovery());
        assertArrayEquals(snapshot.getWrappedDekRecoveryIv(), afterFailed.getWrappedDekRecoveryIv());
        assertEquals(snapshot.getUpdatedAt(), afterFailed.getUpdatedAt());

        // Original password and real recovery key still work
        assertTrue(mgr.unlockVault("StrongPass1!".toCharArray()));
        assertArrayEquals(originalDekBytes, mgr.getActiveVaultKey().getEncoded());
        mgr.lockVault();
        assertTrue(mgr.unlockWithRecoveryKey(realRecoveryKey, "FinalPass3!".toCharArray()));
        assertArrayEquals(originalDekBytes, mgr.getActiveVaultKey().getEncoded());
    }

    @Test
    public void testShortNewPasswordDoesNotModifyConfig() throws Exception {
        InMemoryPasswordRepository repo = new InMemoryPasswordRepository();
        MasterPasswordManager mgr = new MasterPasswordManager(repo, TEST_KDF_ITERATIONS);
        String recoveryKey = mgr.setupVault("StrongPass1!".toCharArray());
        mgr.confirmRecoveryKeySaved();
        PasswordVaultConfig snapshot = repo.getVaultConfig();

        mgr.lockVault();
        try {
            mgr.unlockWithRecoveryKey(recoveryKey, "123".toCharArray());
            fail("Expected IllegalArgumentException for short password");
        } catch (IllegalArgumentException expected) {
            // Expected
        }
        assertArrayEquals(snapshot.getSalt(), repo.getVaultConfig().getSalt());
        assertArrayEquals(snapshot.getWrappedDekPassword(), repo.getVaultConfig().getWrappedDekPassword());
    }

    @Test
    public void testLegacyV1MigrationPreservesDekAndIssuesNewRecoveryKey() throws Exception {
        InMemoryPasswordRepository repo = new InMemoryPasswordRepository();
        char[] legacyPwd = "LegacyPass9!".toCharArray();
        byte[] legacySalt = PasswordKeyDerivation.generateSalt();
        SecretKey legacyKey = PasswordKeyDerivation.deriveKey(legacyPwd, legacySalt, TEST_KDF_ITERATIONS);
        byte[] legacyKeyBytes = legacyKey.getEncoded();
        PasswordCryptoEngine.EncryptedBlob legacyVer = PasswordCryptoEngine.encrypt(VERIFICATION_TOKEN, legacyKey);

        // Encrypt legacy password entry and vault file using the v1 password-derived key
        PasswordCryptoEngine.EncryptedBlob legacyEntry = PasswordCryptoEngine.encrypt("legacy-secret", legacyKey);
        byte[] legacyFileData = randomBytes(2048);
        byte[] legacyFileIv = randomBytes(12);
        byte[] legacyEncFile = aesGcmEncrypt(legacyFileData, legacyKey, legacyFileIv);

        PasswordVaultConfig v1Config = new PasswordVaultConfig(
                1L, 1, PasswordKeyDerivation.KDF_ALGORITHM, TEST_KDF_ITERATIONS,
                legacySalt, legacyVer.getCipherText(), legacyVer.getIv(),
                randomBytes(32), PasswordKeyDerivation.generateSalt(),
                300, false, 1000L, 1000L
        );
        repo.saveVaultConfig(v1Config);

        MasterPasswordManager mgr = new MasterPasswordManager(repo, TEST_KDF_ITERATIONS);

        // Recovery must be refused before migrating v1 vault
        try {
            mgr.unlockWithRecoveryKey("AAAA-BBBB-CCCC-DDDD-EEEE-FFFF", "ResetPass1!".toCharArray());
            fail("Expected IllegalStateException on unmigrated v1 vault");
        } catch (IllegalStateException expected) {
            // Expected
        }
        assertEquals(1, repo.getVaultConfig().getVaultVersion());

        // Next password unlock migrates to v2 without changing the DEK
        assertTrue(mgr.unlockVault("LegacyPass9!".toCharArray()));
        assertArrayEquals(legacyKeyBytes, mgr.getActiveVaultKey().getEncoded());

        PasswordVaultConfig migrated = repo.getVaultConfig();
        assertEquals(MasterPasswordManager.VAULT_VERSION_ENVELOPE, migrated.getVaultVersion());
        assertTrue(migrated.hasWrappedDataKey());
        assertFalse(migrated.isRecoveryConfirmed());

        MasterPasswordManager.RecoveryKeyPrompt prompt = mgr.consumePendingRecoveryKeyPrompt();
        assertNotNull(prompt);
        assertTrue(prompt.isOldKeyInvalidated());

        // Legacy data decrypts unchanged
        assertEquals("legacy-secret", PasswordCryptoEngine.decrypt(
                legacyEntry.getCipherText(), legacyEntry.getIv(), mgr.getActiveVaultKey()));
        assertArrayEquals(legacyFileData, aesGcmDecrypt(legacyEncFile, mgr.getActiveVaultKey(), legacyFileIv));

        // Newly issued recovery key works and preserves legacy DEK
        mgr.confirmRecoveryKeySaved();
        mgr.lockVault();
        assertTrue(mgr.unlockWithRecoveryKey(prompt.getRecoveryKey(), "AfterMigPass!".toCharArray()));
        assertArrayEquals(legacyKeyBytes, mgr.getActiveVaultKey().getEncoded());
    }

    @Test
    public void testInterruptedConfirmationReissuesNewRecoveryKeyOnNextUnlock() throws Exception {
        InMemoryPasswordRepository repo = new InMemoryPasswordRepository();
        MasterPasswordManager firstSession = new MasterPasswordManager(repo, TEST_KDF_ITERATIONS);

        String firstRecoveryKey = firstSession.setupVault("MasterPass1!".toCharArray());
        assertFalse(repo.getVaultConfig().isRecoveryConfirmed());
        // Simulate process death before user confirms recovery key (do NOT call confirmRecoveryKeySaved)

        MasterPasswordManager secondSession = new MasterPasswordManager(repo, TEST_KDF_ITERATIONS);
        assertTrue(secondSession.unlockVault("MasterPass1!".toCharArray()));

        MasterPasswordManager.RecoveryKeyPrompt reissuePrompt = secondSession.consumePendingRecoveryKeyPrompt();
        assertNotNull(reissuePrompt);
        assertTrue(reissuePrompt.isOldKeyInvalidated());
        String secondRecoveryKey = reissuePrompt.getRecoveryKey();
        assertNotEquals(firstRecoveryKey, secondRecoveryKey);
        assertFalse(repo.getVaultConfig().isRecoveryConfirmed());

        // Old unconfirmed recovery key must fail; new one must succeed
        secondSession.lockVault();
        assertFalse(secondSession.unlockWithRecoveryKey(firstRecoveryKey, "ResetFail1!".toCharArray()));
        assertTrue(secondSession.unlockVault("MasterPass1!".toCharArray()));
        MasterPasswordManager.RecoveryKeyPrompt thirdPrompt = secondSession.consumePendingRecoveryKeyPrompt();
        assertNotNull(thirdPrompt);
        String confirmedRecoveryKey = thirdPrompt.getRecoveryKey();

        secondSession.confirmRecoveryKeySaved();
        assertTrue(repo.getVaultConfig().isRecoveryConfirmed());

        // Subsequent unlock must NOT reissue once confirmed
        MasterPasswordManager thirdSession = new MasterPasswordManager(repo, TEST_KDF_ITERATIONS);
        assertTrue(thirdSession.unlockVault("MasterPass1!".toCharArray()));
        assertNull(thirdSession.consumePendingRecoveryKeyPrompt());

        thirdSession.lockVault();
        assertTrue(thirdSession.unlockWithRecoveryKey(confirmedRecoveryKey, "RecoveredPass!".toCharArray()));
    }

    @Test
    public void testConfigTableWithExtraRowsReadsRow1AndPreservesOtherRows() throws Exception {
        InMemoryPasswordRepository repo = new InMemoryPasswordRepository();

        // Insert row 1 (legacy v1)
        char[] row1Pwd = "Row1Pass!".toCharArray();
        byte[] row1Salt = PasswordKeyDerivation.generateSalt();
        SecretKey row1Key = PasswordKeyDerivation.deriveKey(row1Pwd, row1Salt, TEST_KDF_ITERATIONS);
        PasswordCryptoEngine.EncryptedBlob row1Ver = PasswordCryptoEngine.encrypt(VERIFICATION_TOKEN, row1Key);
        PasswordVaultConfig row1 = new PasswordVaultConfig(
                1L, 1, PasswordKeyDerivation.KDF_ALGORITHM, TEST_KDF_ITERATIONS,
                row1Salt, row1Ver.getCipherText(), row1Ver.getIv(),
                randomBytes(32), PasswordKeyDerivation.generateSalt(),
                300, false, 1000L, 1000L
        );
        repo.saveVaultConfig(row1);

        // Insert extra stale row 2 simulating earlier missing-COLUMN_ID recovery bug
        byte[] row2Salt = PasswordKeyDerivation.generateSalt();
        byte[] row2VerBlob = randomBytes(32);
        byte[] row2VerIv = randomBytes(12);
        PasswordVaultConfig row2 = new PasswordVaultConfig(
                2L, 1, PasswordKeyDerivation.KDF_ALGORITHM, TEST_KDF_ITERATIONS,
                row2Salt, row2VerBlob, row2VerIv,
                randomBytes(32), PasswordKeyDerivation.generateSalt(),
                300, false, 2000L, 2000L
        );
        repo.saveVaultConfig(row2);
        assertEquals(2, repo.getRowCount());

        // Unlocking migrates row 1 only and never deletes or modifies row 2
        MasterPasswordManager mgr = new MasterPasswordManager(repo, TEST_KDF_ITERATIONS);
        assertTrue(mgr.unlockVault("Row1Pass!".toCharArray()));
        MasterPasswordManager.RecoveryKeyPrompt prompt = mgr.consumePendingRecoveryKeyPrompt();
        assertNotNull(prompt);
        mgr.confirmRecoveryKeySaved();

        assertEquals(2, repo.getRowCount());
        assertEquals(1L, repo.getVaultConfig().getId());
        assertEquals(2, repo.getVaultConfig().getVaultVersion());

        PasswordVaultConfig preservedRow2 = repo.getRowById(2L);
        assertNotNull(preservedRow2);
        assertEquals(1, preservedRow2.getVaultVersion());
        assertArrayEquals(row2Salt, preservedRow2.getSalt());
        assertArrayEquals(row2VerBlob, preservedRow2.getVerificationBlob());
        assertArrayEquals(row2VerIv, preservedRow2.getVerificationIv());

        // Recovery updates row 1 only; row 2 remains completely untouched
        mgr.lockVault();
        assertTrue(mgr.unlockWithRecoveryKey(prompt.getRecoveryKey(), "Row1NewPass!".toCharArray()));
        assertEquals(2, repo.getRowCount());
        assertArrayEquals(row2VerBlob, repo.getRowById(2L).getVerificationBlob());
    }

    @Test
    public void testSwappedWrapBlobsFailAadVerification() throws Exception {
        InMemoryPasswordRepository repo = new InMemoryPasswordRepository();
        MasterPasswordManager mgr = new MasterPasswordManager(repo, TEST_KDF_ITERATIONS);

        String recoveryKey = mgr.setupVault("MasterPass1!".toCharArray());
        PasswordVaultConfig cfg = repo.getVaultConfig();

        PasswordVaultConfig swapped = new PasswordVaultConfig(
                cfg.getId(), cfg.getVaultVersion(), cfg.getKdfAlgorithm(), cfg.getKdfIterations(),
                cfg.getSalt(), cfg.getVerificationBlob(), cfg.getVerificationIv(),
                cfg.getRecoveryKeyHash(), cfg.getRecoveryKeySalt(),
                cfg.getWrappedDekRecovery(), cfg.getWrappedDekRecoveryIv(),
                cfg.getWrappedDekPassword(), cfg.getWrappedDekPasswordIv(),
                true, cfg.getAutoLockSeconds(), cfg.isBiometricEnabled(),
                cfg.getCreatedAt(), cfg.getUpdatedAt()
        );
        repo.updateVaultConfig(swapped);

        mgr.lockVault();
        try {
            mgr.unlockVault("MasterPass1!".toCharArray());
            fail("Swapped password wrap must fail AAD check");
        } catch (SecurityException expected) {
            // Expected
        }
        assertFalse(mgr.unlockWithRecoveryKey(recoveryKey, "AnotherPass!".toCharArray()));
    }

    private static byte[] randomBytes(int length) {
        byte[] b = new byte[length];
        new SecureRandom().nextBytes(b);
        return b;
    }

    private static byte[] aesGcmEncrypt(byte[] plaintext, SecretKey key, byte[] iv) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, iv));
        return cipher.doFinal(plaintext);
    }

    private static byte[] aesGcmDecrypt(byte[] ciphertext, SecretKey key, byte[] iv) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, iv));
        return cipher.doFinal(ciphertext);
    }

    private static final class InMemoryPasswordRepository implements PasswordRepository {
        private final Map<Long, PasswordVaultConfig> configs = new LinkedHashMap<>();

        @Override
        public void saveVaultConfig(PasswordVaultConfig config) {
            if (config == null) return;
            long id = config.getId() > 0 ? config.getId() : 1L;
            configs.put(id, config);
        }

        @Override
        public PasswordVaultConfig getVaultConfig() {
            if (configs.isEmpty()) return null;
            long minId = Long.MAX_VALUE;
            for (Long id : configs.keySet()) {
                if (id < minId) minId = id;
            }
            return configs.get(minId);
        }

        @Override
        public void updateVaultConfig(PasswordVaultConfig config) {
            saveVaultConfig(config);
        }

        PasswordVaultConfig getRowById(long id) {
            return configs.get(id);
        }

        int getRowCount() {
            return configs.size();
        }

        @Override
        public long insertEntry(PasswordEntry entry) {
            return 0;
        }

        @Override
        public boolean updateEntry(PasswordEntry entry) {
            return false;
        }

        @Override
        public boolean deleteEntry(long entryId) {
            return false;
        }

        @Override
        public List<PasswordEntry> getAllEntries() {
            return new ArrayList<>();
        }

        @Override
        public PasswordEntry getEntryById(long entryId) {
            return null;
        }

        @Override
        public void clearVault() {
            configs.clear();
        }
    }
}
