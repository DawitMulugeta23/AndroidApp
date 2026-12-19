# FileGuard Android Permissions & Scoped-Storage Architecture

## Declared Android Permissions (`AndroidManifest.xml`)

| Permission Name | API Range | Justification & Usage |
| :--- | :--- | :--- |
| `READ_EXTERNAL_STORAGE` | API 26–32 | Legacy storage access for discovering user media and document files. |
| `WRITE_EXTERNAL_STORAGE` | API 26–28 | Legacy storage write permissions for file operations. |
| `READ_MEDIA_IMAGES` | API 33+ | Scoped storage access to device image collections. |
| `READ_MEDIA_VIDEO` | API 33+ | Scoped storage access to device video collections. |
| `READ_MEDIA_AUDIO` | API 33+ | Scoped storage access to device audio collections. |
| `USE_BIOMETRIC` | API 28+ | Hardware fingerprint and face recognition authentication for Password House and Vault. |
| `POST_NOTIFICATIONS` | API 33+ | Password expiration reminders and background task notifications. |

## Scoped Storage & SAF Integration
- **MediaStore Queries**: Queries `MediaStore.Images`, `MediaStore.Video`, `MediaStore.Audio`, and `MediaStore.Files.getContentUri("external")` for automatic device filesystem discovery.
- **Storage Access Framework (SAF)**: `Intent.ACTION_OPEN_DOCUMENT_TREE` and `Intent.ACTION_OPEN_DOCUMENT` with `takePersistableUriPermission` grant persistent tree URIs for user-selected folders.
- **FileProvider Sharing**: Native file sharing uses `androidx.core.content.FileProvider` (`com.fileguard.app.fileprovider`) with temporary `FLAG_GRANT_READ_URI_PERMISSION` flags. Raw filesystem paths are never exposed to external applications.
