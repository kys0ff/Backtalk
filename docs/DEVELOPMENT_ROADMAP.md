# Development Roadmap — iRemindMe

| Phase | Name | Status | Scope |
|---|---|---|---|
| 0 | Repository audit | Complete | Acquire fork/upstream, inspect code & license, baseline build & unit tests, initialize docs |
| 1 | Foundation | Complete | Rebrand to `iRemindMe` (`com.iremindme.app`), remove Voyager/Lua/LAN sync, Navigation Compose (`Spaces`/`Review`/`Library`/`Settings`), M3 tokens & `IRemindMeTheme`, Room v8→v9 schema + `MIGRATION_8_9`, 56/56 unit tests |
| 2 | Information capture | Next | Spaces switching/creation, conversation timeline on v9 entities, quick composer, full Markdown note editor, checklist/document attachments, expanded Share Sheet |
| 3 | Organization | Pending | Categories, tags, priorities, FTS search, Library, archive, trash, favorites |
| 4 | Reminder engine | Pending | Scheduling, notification actions, review state machine, adaptive resurfacing, batch/dormant queues, reboot/process-death recovery |
| 5 | Data security | Pending | Threat model, AES-256-GCM, Keystore + recovery envelope, local encrypted exports, restore testing |
| 6 | Google Drive | Pending | OAuth, encrypted backup/restore, versioning, failure recovery |
| 7 | Product polish | Pending | M3 Expressive refinement, motion, accessibility, adaptive layouts, widgets, perf |
| 8 | Release preparation | Pending | Regression tests, security/license review, privacy docs, release APK/AAB |
