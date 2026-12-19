# FileGuard Security & Cryptography Architecture

## Cryptographic Standards
- **Symmetric Cipher**: AES-256-GCM (`AES/GCM/NoPadding`) using 256-bit key, 96-bit (12-byte) random IV, and 128-bit authentication tag.
- **Key Derivation Function (KDF)**: PBKDF2-HMAC-SHA-256 with 100,000 iterations and 16-byte random salt.
- **Key Storage**: Android Keystore system (`AndroidKeyStore`) for master key protection.

## Security Controls
- **Staging Safety Rule**: Streaming decryption outputs to a private temporary file in `cacheDir` to verify GCM tag BEFORE publishing plaintext to destination.
- **Clipboard Protection**: Password House automatically clears copied credentials from Android Clipboard after 30 seconds.
- **Path Traversal Prevention**: Checksum Manifest import and file operations sanitize paths (`sanitizePath`) stripping `../` sequences.
- **FileProvider Isolation**: Secure file sharing uses `androidx.core.content.FileProvider` and temporary content URIs with `FLAG_GRANT_READ_URI_PERMISSION`. Raw absolute paths are never shared.
- **Baseline Integrity Protection**: Trusted baselines are NEVER automatically replaced when file modifications occur; explicit user approval is strictly required.
- **Binary Signature Inspection**: Validates binary magic bytes (PNG, JPEG, PDF, ZIP, ELF, SQLite, etc.) flagging `EXTENSION_MISMATCH` security alerts.
