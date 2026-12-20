# Database Schema — iRemindMe

## Current Implementation (Phase 0 Baseline)
Database: `MessagesDatabase` (`msgs_db`), Room 2.8.4, **version 8**, `exportSchema = true` (schemas exported to `app/schemas/`).
Explicit migrations exist for `1→2`, `2→3`, `3→4`, `4→5`, `5→6`, `6→7`, `7→8`, with `MigrationTest.kt` in `androidTest`.

### Existing Tables
1. `messages` (`MessageEntity`)
   - `id` (`MessageId`, PK)
   - `text` (`String`)
   - `timestamp` (`Long`)
   - `repliedToId` (`MessageId?`, embedded)
   - `editedText` (`String?`), `editedAt` (`Long?`)
   - `voicePath` (`String?`), `voiceDuration` (`Long?`), `waveformData` (`List<Float>?`, JSON)
   - `isReminder` (`Boolean`), `originalCreationTimestamp` (`Long?`), `scheduledTimestamp` (`Long?`)
   - `isPinned` (`Boolean`)
   - `mediaPath` (`String?`), `mediaPaths` (`List<String>?`, JSON), `mediaType` (`String?`)
2. `scheduled_messages` (`ScheduledMessageEntity`)
   - `id` (`MessageId`, PK)
   - `text` (`String`)
   - `creationTimestamp` (`Long`), `scheduledTimestamp` (`Long`)
   - `repliedToId` (`MessageId?`, embedded)
   - `mediaPath` (`String?`), `mediaPaths` (`List<String>?`, JSON), `mediaType` (`String?`)

## Target Entities (Phase 1+)
Additive, non-destructive migrations to introduce:
- `Space`
- `InformationItem` (with foreign keys, indexes, priority, review/archive/delete status)
- `NoteContent`
- `Attachment` (metadata + app-private storage path, no large blobs in SQLite)
- `Tag` & `ItemTag`
- `ReminderPolicy`
- `ReviewEvent`
- `Draft`
- `BackupManifest`
- `SyncState`
- SQLite FTS virtual table for fast local search
