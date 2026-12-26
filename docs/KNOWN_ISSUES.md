# Known Issues & Baseline Technical Debt

## Resolved in Phase 1
- ~~**Theme recomposition overhead (`Theme.kt`)**~~: **Resolved** — Replaced `BacktalkTheme` with `IRemindMeTheme`, removed all 35+ `animateColorAsState` wrappers, and added `LocalReducedMotion` / `MotionTokens` reading `ANIMATOR_DURATION_SCALE`.
- ~~**Timezone-fragile unit tests (`DateFormatterTest.kt:66,76`)**~~: **Resolved** — Pinned/restored `TimeZone` (`UTC`) and `Locale` (`US`) in `@Before`/`@After`.
- ~~**Extra LAN sync manifest permissions (`AndroidManifest.xml`)**~~: **Resolved** — Removed `CHANGE_WIFI_MULTICAST_STATE` and `ACCESS_WIFI_STATE` alongside LAN sync removal.
- ~~**Gradle asset build churn (`caption_strings.txt`, `changelog.txt`)**~~: **Resolved** — Sorted `values*` directories deterministically in `GenerateCaptionStringsAssetTask`, removed `git fetch --tags` from `GenerateChangelogAssetTask`, and routed generated `github` changelog assets to `app/build/generated/changelogAssets/github/`.
- ~~**Lua plugin compiler warnings (`DocumentTokenMappingTest.kt:172,174`)**~~: **Resolved** — Removed with the Lua plugin engine.

## Resolved in Phase 2
- ~~**Limited Share Sheet MIME types (`AndroidManifest.xml`)**~~: **Resolved** — Expanded `MainActivity` `ACTION_SEND` and `ACTION_SEND_MULTIPLE` intent filters to accept `text/*`, `image/*`, `audio/*`, `video/*`, `application/pdf`, Office/document MIME types, `text/csv`, `application/json`, `application/zip`, and `*/*`, routed through `ShareIntentParser`, `ShareCaptureViewModel`, and `ShareCaptureBottomSheet`. Also configured `FileProvider` (`${applicationId}.provider` + `res/xml/file_paths.xml`) for external attachment viewing.

## Resolved in Security Follow-up
- ~~**SQLCipher migration runtime verification**~~: **Resolved on the Pixel 10a API 37 emulator** — Existing Room data migration and reopen, rollback when Room validation fails, and fail-closed behavior when the wrapped key is missing all pass instrumentation tests. The migration has not been run against Dheeraz's personal installation; create and verify a password-protected backup before installing an update that migrates that data.
- ~~**Managed attachment plaintext at rest**~~: **Resolved on the Pixel 10a API 37 emulator** — Managed files and generated PDF/video thumbnails are migrated to chunked AES-256-GCM, with fail-closed key handling and provider-backed reads. Android 7.x retains a temporary app-private plaintext compatibility cache until the next app start.

## Open Technical Debt (Phases 3–8)
1. **Unauthenticated backup encryption (`CryptoUtils.kt`)**: Uses `AES/CBC/PKCS5Padding` with PBKDF2 (65,536 iterations) and no version header or integrity tag. Must migrate to versioned `AES-256-GCM` in Phase 5 (keeping legacy decrypt-only support for old Backtalk `.bkt` files).
2. **Incomplete reminder recovery (`BootReceiver.kt`)**: Only handles `ACTION_BOOT_COMPLETED` and skips overdue items (`scheduledTimestamp <= now`). Does not handle `MY_PACKAGE_REPLACED`, `TIMEZONE_CHANGED`, or `TIME_SET` (Phase 4).
3. **PendingIntent request code collisions (`AlarmScheduler.kt`)**: Uses `id.value.hashCode()` for alarm request codes; replace with collision-safe stable keys/URIs (Phase 4).
4. **Heuristic encryption detection (`BackupRepositoryImpl.kt`)**: Checks only the first 1–2 bytes (`{` / `PK`) instead of a versioned magic header (Phase 5).
5. **Sample backup XMLs**: `backup_rules.xml` and `data_extraction_rules.xml` contain default template comments (mitigated currently by `android:allowBackup="false"`).
6. **Retained battery-optimization permission**: `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` remains in `AndroidManifest.xml` for exact reminder delivery reliability; review Play policy justification before release (Phase 8).
7. **Legacy `messages` / `scheduled_messages` tables & `SharedPreferences`**: Room v9 vault repositories now power Spaces, Timeline, Note Editor, and Share Capture, while legacy `messages` / `scheduled_messages` tables and `AppPreferences` (`"backtalk_settings"`) remain active for Phase 1 flows and the Review tab until Phases 3–5 complete the migration.
8. **Local environment**: `JAVA_HOME` is not set globally; `D:\Android\jbr` (OpenJDK 25) works for Gradle 9.6.0.
9. **Minor deprecation warning (`ThemeTokensTest.kt:32`)**: Uses `androidx.compose.ui.test.junit4.createComposeRule` rather than `junit4.v2.createComposeRule`.

## Open Items from Room v14 & Optional Integrations
1. **Live Google OAuth client ID configuration**: Google Tasks, Calendar, and Drive clients use runtime token providers with least-privilege scopes and no embedded secrets. Real-device Google sync requires configuring OAuth client IDs and verifying live consent/refresh/conflict flows before general release.
2. **Play Store vs F-Droid `READ_SMS` policy gating**: Google Play restricts `READ_SMS` to approved use cases; distribution builds targeting Play Store must gate or remove `READ_SMS` while keeping manual share/export import available.
3. **v14 feature wiring & unified test pass**: The message rules engine, `P1`/`P2`/`P3` parser, Google sync outbox, Payments renewal tracker, Upcoming apps catalogue, and Past items screen still need final `AppRoutes`/`AppNavHost`/`di/Module.kt` wiring and a unified build/unit-test pass.
4. **Tiered reminder UI wiring**: Review and Space screens still invoke the legacy `ResurfacingStateMachine.apply(...)` path in places; full UI wiring for tiered controls and bulk-apply preview dialogs remains pending.
5. **Personal installation migration**: SQLCipher DB and `IRMA` attachment migrations pass on the Pixel 10a API 37 emulator, but have not been applied to Dheeraz's personal installation; create and verify a password-protected backup before updating.
