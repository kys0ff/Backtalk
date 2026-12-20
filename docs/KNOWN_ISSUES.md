# Known Issues & Baseline Technical Debt

## Resolved in Phase 1
- ~~**Theme recomposition overhead (`Theme.kt`)**~~: **Resolved** — Replaced `BacktalkTheme` with `IRemindMeTheme`, removed all 35+ `animateColorAsState` wrappers, and added `LocalReducedMotion` / `MotionTokens` reading `ANIMATOR_DURATION_SCALE`.
- ~~**Timezone-fragile unit tests (`DateFormatterTest.kt:66,76`)**~~: **Resolved** — Pinned/restored `TimeZone` (`UTC`) and `Locale` (`US`) in `@Before`/`@After`.
- ~~**Extra LAN sync manifest permissions (`AndroidManifest.xml`)**~~: **Resolved** — Removed `CHANGE_WIFI_MULTICAST_STATE` and `ACCESS_WIFI_STATE` alongside LAN sync removal.
- ~~**Gradle asset build churn (`caption_strings.txt`, `changelog.txt`)**~~: **Resolved** — Sorted `values*` directories deterministically in `GenerateCaptionStringsAssetTask`, removed `git fetch --tags` from `GenerateChangelogAssetTask`, and routed generated `github` changelog assets to `app/build/generated/changelogAssets/github/`.
- ~~**Lua plugin compiler warnings (`DocumentTokenMappingTest.kt:172,174`)**~~: **Resolved** — Removed with the Lua plugin engine.

## Open Technical Debt (Phases 2–8)
1. **Unauthenticated backup encryption (`CryptoUtils.kt`)**: Uses `AES/CBC/PKCS5Padding` with PBKDF2 (65,536 iterations) and no version header or integrity tag. Must migrate to versioned `AES-256-GCM` in Phase 5 (keeping legacy decrypt-only support for old Backtalk `.bkt` files).
2. **Incomplete reminder recovery (`BootReceiver.kt`)**: Only handles `ACTION_BOOT_COMPLETED` and skips overdue items (`scheduledTimestamp <= now`). Does not handle `MY_PACKAGE_REPLACED`, `TIMEZONE_CHANGED`, or `TIME_SET` (Phase 4).
3. **PendingIntent request code collisions (`AlarmScheduler.kt`)**: Uses `id.value.hashCode()` for alarm request codes; replace with collision-safe stable keys/URIs (Phase 4).
4. **Heuristic encryption detection (`BackupRepositoryImpl.kt`)**: Checks only the first 1–2 bytes (`{` / `PK`) instead of a versioned magic header (Phase 5).
5. **Sample backup XMLs**: `backup_rules.xml` and `data_extraction_rules.xml` contain default template comments (mitigated currently by `android:allowBackup="false"`).
6. **Limited Share Sheet MIME types (`AndroidManifest.xml`)**: Only accepts `text/plain` and `image/*`; PDFs, audio, video, and arbitrary documents are deferred to Phase 2.
7. **Retained battery-optimization permission**: `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` remains in `AndroidManifest.xml` for exact reminder delivery reliability; review Play policy justification before release (Phase 8).
8. **Legacy `messages` / `scheduled_messages` tables & `SharedPreferences`**: Retained in Room v9 and `AppPreferences` (`"backtalk_settings"`) during Phase 1 for zero-regression compatibility; repositories will transition to v9 vault entities in Phases 2–5.
9. **Local environment**: `JAVA_HOME` is not set globally; `D:\Android\jbr` (OpenJDK 25) works for Gradle 9.6.0.
10. **Minor deprecation warning (`ThemeTokensTest.kt:32`)**: Uses `androidx.compose.ui.test.junit4.createComposeRule` rather than `junit4.v2.createComposeRule`.
