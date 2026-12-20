# Known Issues & Baseline Technical Debt

1. **Unauthenticated backup encryption (`CryptoUtils.kt`)**: Uses `AES/CBC/PKCS5Padding` with PBKDF2 (65,536 iterations) and no version header or integrity tag. Must migrate to versioned `AES-256-GCM` in Phase 5 (keeping legacy decrypt-only support if importing old Backtalk `.bkt` files).
2. **Incomplete reminder recovery (`BootReceiver.kt`)**: Only handles `ACTION_BOOT_COMPLETED` and skips overdue items (`scheduledTimestamp <= now`). Does not handle `MY_PACKAGE_REPLACED`, `TIMEZONE_CHANGED`, or `TIME_SET`.
3. **PendingIntent request code collisions (`AlarmScheduler.kt`)**: Uses `id.value.hashCode()` for alarm request codes; replace with collision-safe stable keys/URIs.
4. **Heuristic encryption detection (`BackupRepositoryImpl.kt`)**: Checks only the first 1–2 bytes (`{` / `PK`) instead of a versioned magic header.
5. **Theme recomposition overhead (`Theme.kt`)**: Animates all 35+ `ColorScheme` tokens individually with `animateColorAsState`, ignoring reduced-motion preferences.
6. **Sample backup XMLs**: `backup_rules.xml` and `data_extraction_rules.xml` contain default template comments (mitigated currently by `android:allowBackup="false"`).
7. **Limited Share Sheet MIME types (`AndroidManifest.xml`)**: Only accepts `text/plain` and `image/*`; PDFs, audio, video, and arbitrary documents are not yet handled.
8. **Extra manifest permissions**: `CHANGE_WIFI_MULTICAST_STATE`, `ACCESS_WIFI_STATE`, and `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` are inherited from upstream LAN sync / reminders and should be reviewed in Phase 1.
9. **Local environment**: `JAVA_HOME` is not set globally; `D:\Android\jbr` (OpenJDK 25) works for Gradle 9.6.0.
10. **Timezone-fragile unit tests (`DateFormatterTest.kt:66,76`)**: Both `formatTime` tests assert `result.contains(":30")` using the system default timezone, failing on half-hour offset timezones (e.g., IST `UTC+05:30`). Pin `TimeZone` in tests.
11. **Minor Kotlin compiler warnings**: Unnecessary casts at `DocumentTokenMappingTest.kt:172,174`.
