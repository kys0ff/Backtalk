# Architectural Decisions — iRemindMe

## ADR-001: Fork `kys0ff/Backtalk` as Phase 0 Foundation
- **Date**: 2026-12-20
- **Decision**: Fork `kys0ff/Backtalk` (`origin`: `dheeraz101/Backtalk`, `upstream`: `kys0ff/Backtalk`) and build iRemindMe on top of it.
- **Rationale**: Actively maintained (latest push 2026-11-30), permissive MIT License, modern Kotlin/Compose/Room/Koin/WorkManager/CameraX stack, existing unit + migration test suites, biometric lock, self-chat timeline UI, voice notes, and `AlarmManager` scheduling.
- **Trade-offs**: Backtalk uses Voyager (not Navigation Compose), `SharedPreferences` (not DataStore), `AES/CBC/PKCS5Padding` (must upgrade to `AES-256-GCM`), and includes a Lua plugin engine + LAN sync that should be reviewed for pruning/isolation in Phase 1.

## ADR-002: Preserve MIT License & Upstream Remote
- **Date**: 2026-12-20
- **Decision**: Retain `LICENSE` (MIT, Copyright © 2026 kys0ff) and keep `upstream` pointing to `kys0ff/Backtalk`. Create a dedicated development branch before making source modifications.
