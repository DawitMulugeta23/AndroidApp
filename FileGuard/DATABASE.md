# FileGuard Database Specification (`fileguard.db`)

SQLite Database Version: `1`

## Key Tables
1. `scanned_files`: System-wide indexed files cache.
2. `duplicate_groups` & `duplicate_group_items`: Stored duplicate and similarity scan results.
3. `password_vault_config` & `password_entries`: PBKDF2 parameters, Master Password verification blob, and AES-256-GCM encrypted credentials.
4. `private_vault_files` & `private_vault_folders`: Hardware app-private protected storage records (`getFilesDir()/private_vault/`).
5. `file_integrity_baselines` & `file_integrity_checks`: Trusted SHA-256 baselines and verification check execution records.
6. `checksum_manifests` & `checksum_manifest_items`: Portable JSON Checksum Manifest records.
7. `file_change_events` & `file_signature_results`: Filesystem change logs and magic bytes detection results.
8. `image_metadata_scans`, `image_cleaning_operations`, `file_share_operations`: EXIF metadata and secure sharing logs.
9. `storage_volume_snapshots`, `device_ram_snapshots`: Historical StatFs capacity and ActivityManager RAM snapshots.
10. `backup_plans`, `backup_records`, `backup_file_records`: Full and Incremental backup manifests.
11. `recycle_bin_items`: Smart Recycle Bin verified copy-and-delete records.
12. `file_versions`: SHA-256 content-based version tracking history.
13. `file_operation_history` & `operation_checkpoints`: Operation audit trail and interrupted operation recovery state.
