# Product Blueprint — iRemindMe

## Philosophy
**Capture effortlessly. Store securely. Remember automatically.**

iRemindMe is an offline-first personal information vault combining WhatsApp-style capture, Apple Notes-like writing, Material 3 Expressive design, adaptive reminder resurfacing, and encrypted recoverable storage.

## Current Baseline (Phase 0 — Fork of `kys0ff/Backtalk` v0.4.1)
Upstream Backtalk intentionally enforces a single immutable timeline with a 1-hour edit window and no folders. iRemindMe diverges deliberately from `PHILOSOPHY.md` to support multi-space organization, editable long-form notes, arbitrary attachments, adaptive reminders, and optional encrypted Google Drive backup.

## Target Systems
1. **Information capture engine** — text, notes, media, audio, PDFs/docs/files, links, checklists, Share Sheet. *(Baseline: text, images, camera, voice notes, basic text/image Share Sheet.)*
2. **Spaces & organization engine** — chat-style Spaces (default: Inbox, Personal, Work, Projects, Learning, Hobbies), tags, categories, priorities. *(Baseline: single flat timeline with `#hashtags` and pinning.)*
3. **Rich note editor** — quick composer + full note editor with undo/redo, autosave, reading mode. *(Baseline: single messaging composer with basic Markdown/clipboard helpers.)*
4. **Reminder & resurfacing engine** — per-item review policies, priority levels, adaptive deferral state machine (6 qualifying deferrals → dormant weekly queue), individual/batch/digest/dormant review modes. *(Baseline: one-shot scheduled messages via `AlarmManager` + `BootReceiver`.)*
5. **Information library** — unified browser across types, favorites, archive, trash, FTS search. *(Baseline: shared media view, search with debounce, statistics.)*
6. **Encrypted storage & recovery** — AES-256-GCM versioned backups, Android Keystore + user recovery envelope, optional Google Drive backup/restore. *(Baseline: `AES/CBC/PKCS5Padding` manual/auto export, local Wi-Fi sync.)*
