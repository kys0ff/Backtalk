# Backup & Recovery — iRemindMe

## Current Implementation (Phase 0 Baseline)
- `BackupRepositoryImpl.kt` reads/writes backup files via Storage Access Framework (`ContentResolver` + `DocumentFile`).
- Supports `.bkt` and `.json` files in a user-selected directory.
- `isEncrypted(uri)` heuristically inspects the first 1–2 bytes (`{` for JSON, `PK` for ZIP).
- `AutoExportWorker.kt` schedules periodic local backups via WorkManager.
- Existing backups use unauthenticated `AES/CBC/PKCS5Padding` (see `SECURITY_MODEL.md`).
- No Google Drive API integration exists yet.

## Target Architecture (Phases 5–6)
1. **Versioned encrypted local export** (AES-256-GCM + authenticated header + attachment manifest).
2. **Recovery envelope** so backups restore cleanly on a new device without relying on Android Keystore portability.
3. **Atomic/interrupted-restore safety**: verify checksum/AEAD tag before mutating live database; stage restore and swap transactionally.
4. **Google Drive integration (optional)**: least-privilege OAuth scope, no embedded client secrets, encrypted manifests and attachment blobs, resumable uploads, backup versioning, retry/failure recovery, full offline operation when expired/disconnected.
