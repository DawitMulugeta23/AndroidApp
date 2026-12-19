# FileGuard — Advanced Offline-First Android File Management & Security Suite

FileGuard is an advanced, offline-first native Android application written in Java and built using standard XML layouts, Material Design 3, SQLite local persistence, and Android System APIs.

## Key System Modules
1. **Advanced File Browser & Automatic Discovery**: Real-time storage discovery using `MediaStoreManager`, `ContentResolver`, SAF tree URIs, and `ContentObserver` system-wide filesystem synchronization.
2. **Advanced Duplicate & Similarity Engine**: SHA-256 streaming exact content matching, cross-extension classification, dHash perceptual image similarity, and normalized Levenshtein text edit distance with custom similarity threshold sliders.
3. **Password House Credential Vault**: Master password derivation (PBKDF2-HMAC-SHA-256), 24-character high-entropy recovery key, AES-256-GCM credential storage, custom key-value fields, 30s auto-clearing clipboard, biometric unlock integration, and encrypted `.fgvlt` backup/restore.
4. **File Encryption & Decryption**: AES-256-GCM streaming encryption/decryption with versioned `.fgenc` binary headers and temporary file staging for tag verification.
5. **Private File Vault**: Hardware app-private protected storage (`getFilesDir()/private_vault/`) with Master Password verification.
6. **File Integrity & Checksum Manifest Generator**: Incremental SHA-256 baselines, trusted baseline protection, and portable `.json` Checksum Manifest export/import with path traversal sanitization.
7. **File Change Monitoring & Signature Engine**: Real-time `ContentObserver` + WorkManager periodic reconciliation, and binary magic bytes format detector flagging `EXTENSION_MISMATCH` alerts.
8. **Image Metadata Cleaner & Secure Sharing**: EXIF metadata inspection (GPS, camera, capture tags), metadata stripping & output verification, and `FileProvider` Content URI secure sharing.
9. **Advanced Storage Analyzer**: `StatFs` physical volume capacity, `ActivityManager` system RAM monitoring, Large File Finder, and evidence-based cleanup recommendations.
10. **Backup, Smart Recycle Bin, Version History & Recovery**: Incremental backups, verified copy-and-delete Smart Recycle Bin, SHA-256 versioning, verified restore, and interrupted operation recovery.

## Technology Stack
- **Language**: Java 11 (Android SDK API 26–35)
- **UI Framework**: XML Layouts, Material Design 3 Components, ViewBinding / findViewById
- **Database**: SQLite (`fileguard.db`) via `DatabaseHelper` and `DatabaseContract`
- **Background Processing**: AndroidX WorkManager, ExecutorService single-threaded background queues
- **Security**: AES-256-GCM (`AES/GCM/NoPadding`), PBKDF2WithHmacSHA256, Android Keystore, AndroidX BiometricPrompt

## Build & Test Instructions
```bash
# Compile debug APK
./gradlew app:assembleDebug

# Execute Unit Test Suite
./gradlew test
```
