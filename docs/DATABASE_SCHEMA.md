# Database Schema — iRemindMe

## Current Implementation (Phase 1 — Room v9)
Database: `MessagesDatabase` (`msgs_db`), Room 2.8.4, **version 9**, `exportSchema = true` (schemas `8.json` and `9.json` tracked in `app/schemas/com.iremindme.app.data.local.database.MessagesDatabase/`).
Explicit migrations exist for `1→2`, `2→3`, `3→4`, `4→5`, `5→6`, `6→7`, `7→8`, and `8→9` (`MIGRATION_8_9.kt`), verified by `Migration8To9Test.kt`, `Migration8To9EdgeCasesTest.kt`, and `androidTest/.../MigrationTest.kt`.

### Legacy Tables Retained for Phase 1 Compatibility
1. `messages` (`MessageEntity`, DAO: `MessagesDao`)
2. `scheduled_messages` (`ScheduledMessageEntity`, DAO: `ScheduledMessagesDao`)

### Conceptual Vault Tables Added in v9 (`data/local/entity/` & `data/local/dao/`)
All 11 new entities are wired into `MessagesDatabase`, provided via Koin `Module.kt`, and use `@Upsert` / `@Transaction` DAOs:
1. `spaces` (`SpaceEntity`, `SpaceDao`) — Default spaces (`inbox`, `personal`, `work`, `projects`, `learning`, `hobbies`) seeded by `MessagesDatabase.seedDefaultSpaces` in both `MIGRATION_8_9` and `seedCallback().onCreate`.
2. `information_items` (`InformationItemEntity`, `InformationItemDao`) — Core vault item with `spaceId` FK (`ON DELETE CASCADE`), `legacyMessageId`, self-referential `replyToItemId` FK (`ON DELETE SET NULL`), `priority`, `status`, `isPinned`, `isFavorite`, and `@Transaction upsertItemWithDetails(...)`.
3. `note_contents` (`NoteContentEntity`, `NoteContentDao`) — Markdown/plain text, `checklistJson`, and `wordCount` (`ON DELETE CASCADE` to `information_items`).
4. `attachments` (`AttachmentEntity`, `AttachmentDao`) — Voice (`durationMs`, `waveformJson`) and media/file metadata + app-private `localPath` (`sha256`, `sortOrder`, `ON DELETE CASCADE`).
5. `tags` (`TagEntity`, `TagDao`) — Unique lowercase tag `name`.
6. `item_tags` (`ItemTagEntity`, `ItemTagDao`) — Many-to-many join with composite PK `(itemId, tagId)` and `@Transaction replaceItemTags(...)`.
7. `reminder_policies` (`ReminderPolicyEntity`, `ReminderPolicyDao`) — Unique `itemId` FK, `scheduleType`, `nextTriggerAt`, `recurrenceRule`, `deferralCount`, `reviewCount`, `dismissalCount`, `isDormant`, `isEnabled`.
8. `review_events` (`ReviewEventEntity`, `ReviewEventDao`) — Audit log of review actions with `@Transaction recordReviewAndUpdatePolicy(...)`.
9. `drafts` (`DraftEntity`, `DraftDao`) — Unsent composer drafts per `spaceId` / optional `targetItemId`.
10. `backup_manifests` (`BackupManifestEntity`, `BackupManifestDao`) — Backup metadata, encryption scheme, SHA-256 checksum, counts, and status.
11. `sync_state` (`SyncStateEntity`, `SyncStateDao`) — Provider sync cursor and last manifest FK (`ON DELETE SET NULL`).

### Non-Destructive `MIGRATION_8_9` Behavior (API 23+ Safe)
- Implemented via Kotlin cursor iteration + parameterized SQL (`minSdk = 23` compatible; no `json_each` or SQL regex needed).
- Performs two-pass insertion into `information_items` (`replyToItemId = NULL` first, then `EXISTS` check on `'msg_' || value`) so out-of-order or orphaned replies never violate foreign keys.
- Backfills `note_contents`, deduplicated voice/image `attachments`, lowercase `#hashtag` `tags`/`item_tags`, delivered reminders (`isReminder = 1`), and active `scheduled_messages` into `reminder_policies`.

## Planned Additions (Phase 3+)
- SQLite FTS virtual table (`FTS4`/`FTS5`) for fast local search across `note_contents` and titles.
- Eventual retirement of legacy `messages` / `scheduled_messages` tables after Phases 2–5 migrate repositories onto the v9 schema.
