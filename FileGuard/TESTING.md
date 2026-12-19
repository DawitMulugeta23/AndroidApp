# FileGuard Test Environment & Verification Guide

## Automated Unit Test Execution
Execute the automated unit test suite using Gradle:

```bash
./gradlew test
```

Expected Output:
```
BUILD SUCCESSFUL
36 passed, 0 skipped, 0 failed
```

## Covered Test Components
1. **Sha256ChecksumServiceTest**: Streaming 64KB incremental SHA-256 calculation & empty string test vector validation.
2. **FileCryptoEngineTest**: AES-256-GCM authenticated encryption, decryption, invalid key rejection, and modified ciphertext detection.
3. **PasswordStrengthCheckerTest**: Entropy score calculation, dictionary pattern detection, and strength level categorization (`WEAK`, `MODERATE`, `STRONG`).
4. **PasswordGeneratorTest**: Cryptographically secure random password generation with character set constraints.
5. **DuplicateDetectionEngineTest**: dHash image similarity, normalized Levenshtein text edit distance, and SHA-256 exact content matching.
6. **ChecksumManifestServiceTest**: Path traversal sanitization (`sanitizePath`) and format version validation.
7. **FileSignatureDetectorTest**: Binary magic bytes detection (PNG, JPEG, PDF, ZIP, ELF, SQLite) and `EXTENSION_MISMATCH` security alerts.
8. **ImageMetadataCleanerTest**: EXIF privacy risk level calculation (`HIGH`, `MEDIUM`, `LOW`) and output verification contract.
9. **StorageAnalyzerServiceTest**: StatFs physical disk volume capacity, ActivityManager system RAM monitoring, and storage health threshold status.
10. **FileBackupServiceTest**: Backup operation result contracts and SHA-256 destination checksum verification.

## End-to-End Workflow Verification Protocols
- **Automatic File Discovery**: Onboarding -> Permission Grant -> MediaStore indexing -> External file addition -> Real-time ContentObserver synchronization.
- **Password House Vault**: Master password setup -> PBKDF2 salt derivation -> Credential encryption -> 30s clipboard auto-clear.
- **File Decryption Safety**: Decryption streams to private `cacheDir` staging file -> GCM authentication tag verified -> Plaintext published.
- **Interrupted Operation Recovery**: Operations log checkpoints in `operation_checkpoints` -> Interruption -> Recovery scan cleans stale temporary files.
