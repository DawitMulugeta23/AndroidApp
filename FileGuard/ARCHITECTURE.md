# FileGuard System Architecture

## Architectural Layers

```
+-----------------------------------------------------------------------+
|                         UI Layer (Fragments / XML)                    |
| HomeDashboardFragment | FileBrowserFragment | PasswordHouseFragment   |
| IntegrityCheckerFragment | StorageAnalyzerFragment | FileBackupFragment|
+-----------------------------------------------------------------------+
                                  |
+-----------------------------------------------------------------------+
|                    ViewModel & AppNavigator Layer                     |
| ImagePrivacyViewModel | FileMonitoringViewModel | StorageAnalyzerViewModel|
+-----------------------------------------------------------------------+
                                  |
+-----------------------------------------------------------------------+
|                      Domain Services & Engines                        |
| Sha256ChecksumService | FileCryptoEngine | FileSignatureDetector     |
| ImageMetadataCleaner | SecureFileSharingService | FileBackupService  |
+-----------------------------------------------------------------------+
                                  |
+-----------------------------------------------------------------------+
|                     Repositories & Data Storage                       |
| FileIntegrityRepositoryImpl | FileChangeRepositoryImpl | DatabaseHelper|
+-----------------------------------------------------------------------+
                                  |
+-----------------------------------------------------------------------+
|                 Android Hardware & System Integration                 |
| MediaStoreManager | ContentObserver | StorageAccessManager | StatFs   |
+-----------------------------------------------------------------------+
```

## Module Responsibilities
- `com.fileguard.app.activities`: MainActivity single-activity container and navigation entrypoint.
- `com.fileguard.app.fragments`: UI screen controllers managing user interactions.
- `com.fileguard.app.services`: Stateless domain logic for cryptography, hashing, signature detection, and file operations.
- `com.fileguard.app.repositories`: SQLite data access objects managing `fileguard.db`.
- `com.fileguard.app.workers`: WorkManager periodic and background tasks.
- `com.fileguard.app.storage`: System filesystem discovery, MediaStore indexing, and SAF tree URI helpers.
