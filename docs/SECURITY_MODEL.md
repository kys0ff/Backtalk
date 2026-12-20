# Security Model — iRemindMe

## Current Implementation (Phase 0 Baseline)
- **App lock**: Biometric prompt (`androidx.biometric`) via `common/lock/` (`AppLockManager`, `BiometricPromptManager`).
- **Backup encryption (`util/CryptoUtils.kt`)**:
  - Uses **`AES/CBC/PKCS5Padding`** (unauthenticated CBC mode — **must be replaced** in Phase 5).
  - Key derivation: `PBKDF2WithHmacSHA256`, **65,536 iterations**, 256-bit key, 16-byte random salt, 16-byte random IV.
  - Payload format: `salt || iv || ciphertext` (no magic header, no version byte, no HMAC/GCM tag).
- **Android Backup**: `android:allowBackup="false"` in `AndroidManifest.xml`; `backup_rules.xml` and `data_extraction_rules.xml` contain default template placeholders.
- **Permissions**: Requests `INTERNET`, `USE_BIOMETRIC`, `RECORD_AUDIO`, `CAMERA`, `READ_MEDIA_IMAGES`, `READ_MEDIA_VISUAL_USER_SELECTED`, `POST_NOTIFICATIONS`, `SCHEDULE_EXACT_ALARM`, `RECEIVE_BOOT_COMPLETED`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `CHANGE_WIFI_MULTICAST_STATE`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`.

## Target Security Architecture (Phase 5)
- Replace `AES/CBC/PKCS5Padding` with authenticated **AES-256-GCM** with unique 96-bit random nonces per encryption under a given key.
- Master encryption key protected locally by **Android Keystore** (hardware-backed where available).
- User-controlled recovery envelope (password/recovery phrase + strong KDF) enabling restore on replacement devices; document clearly that losing recovery credentials makes encrypted backups unrecoverable.
- Versioned encrypted backup format with authenticated metadata/AAD and integrity verification.
- Explicit `backup_rules.xml` and `data_extraction_rules.xml` excluding secrets, temp decrypted files, tokens, and non-recoverable keys.
- Review and minimize manifest permissions (e.g., evaluate whether `CHANGE_WIFI_MULTICAST_STATE` / `INTERNET` are needed when LAN sync/update checks are optional).
