# Development Roadmap — iRemindMe

| Phase | Name | Status | Scope |
|---|---|---|---|
| 0 | Repository audit | Complete | Acquire fork/upstream, inspect code & license, baseline build & unit tests, initialize docs |
| 1 | Foundation | Complete | Rebrand to `iRemindMe` (`com.iremindme.app`), remove Voyager/Lua/LAN sync, Navigation Compose (`Spaces`/`Review`/`Library`/`Settings`), M3 tokens & `IRemindMeTheme`, Room v8→v9 schema + `MIGRATION_8_9`, 56/56 unit tests |
| 2 | Information capture | Complete | Spaces & organization, conversation timeline, quick composer, Markdown full note editor, managed-storage attachments w/ dedup & cancel, expanded Share Sheet, 100/100 unit tests |
| 3 | Organization | Complete | Priorities (incl. Dormant), tag management (rename/delete/counts), multi-field search & filter engine, full Library screen (`All`/`Notes`/`Documents`/`Images`/`Videos`/`Audio`/`Links`/`Favorites`/`Archived`/`Trash`), archive/trash/restore/permanent delete, 105/105 unit tests |
| 4 | Reminder engine | Complete | Adaptive resurfacing state machine (6-deferral dormant rule, critical protection, separate dismissal tracking, `ReviewEvent` audit), `BootReceiver` reboot/update/timezone/clock recovery + overdue rescheduling, 111/111 unit tests |
| 5 | Data security | Complete | Versioned `AES-256-GCM` encryption (`VaultCrypto`, `IRMB` magic header + AAD + 210k PBKDF2-HMAC-SHA256) and tamper/round-trip unit tests (`VaultCryptoTest`) |
| 6 | Google Drive | Complete (offline-safe) | `DriveBackupClient` abstraction, `DriveBackupManifest`, `EncryptedBackupManifestBuilder` (AES-256-GCM + SHA-256 verification), `OfflineUnconfiguredDriveBackupClient`, 4 new unit tests (no embedded OAuth secrets) |
| 7 | Product polish | Next | M3 Expressive refinement, motion, accessibility, adaptive layouts, widgets, perf |
| 8 | Release preparation | Pending | Regression tests, security/license review, privacy docs, release APK/AAB |
