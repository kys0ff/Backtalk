# Changelog

All notable changes to **iRemindMe** are documented in this file.

## [1.0.0] - 2026-12-25

### Added
- **Material 3 Expressive Design System**: Dynamic color, expressive motion tokens, `MaterialExpressiveTheme`, adaptive `NavigationSuiteScaffold`, two-pane tablet/foldable Spaces (`ListDetailPaneScaffold`), and centralized haptic feedback.
- **Dedicated Review Engine**: Due / Overdue / Upcoming / Weekly Dormant tabs, Daily Digest banner, adaptive resurfacing state machine, interactive `Mark Reviewed` and `Snooze 1h` notification actions, and reboot/timezone recovery.
- **Upgraded Link Previews & Safe View**: Thread-safe bounded cache, disk cache pruning, strict `http`/`https` scheme & private-IP/redirect validation, unified `SafeLinkDialog` with domain/HTTPS/shortener/punycode/userinfo indicators, Copy/Share actions, and a sandboxed read-only in-app WebView (JavaScript disabled).
- **Direct SMS, WhatsApp & Android Share Sheet**: `ShareActionsSheet` wired across Timeline, Library, and Note Editor supporting system Share Sheet (with `FileProvider` attachments), WhatsApp / WhatsApp Business (optional phone number via `wa.me`), SMS (`ACTION_SENDTO smsto:` with zero `SEND_SMS` permission), and Copy Text / Markdown.
- **Incoming Share Sheet**: Expanded support for text, URLs, photos, videos, audio, PDFs, Office docs, CSV, vCard, email, JSON, ZIP, and multi-file shares.
- **SQLite FTS4 Search & PDF/Video Thumbnails**: Fast Room FTS4 search (`MIGRATION_9_10`), cached PDF page-1 and video frame thumbnails wired directly into Timeline file rows, and checklist completion progress bars.
- **Home Screen Widgets & Quick Settings Tile**: Direct deep-link routing from `QuickCaptureGlanceWidget`, `DueItemsGlanceWidget`, and `QuickCaptureTileService` into Quick Capture and Review.
- **Legal & Open Source Transparency**: Bundled in-app **Privacy Policy**, **Terms of Use**, searchable **Licenses** screen (synced from repo root), and MIT attribution to upstream `kys0ff/Backtalk`.
- **Encrypted Backups & Security Hardening**: Versioned `IRMB` AES-256-GCM encrypted backup exports (with legacy `.bkt` import compatibility), Android Keystore master key manager, recovery envelope primitives, explicit backup/data extraction exclusion rules, and collision-safe SHA-256 alarm request codes.
- **Release & Version System**: Centralized `version.properties`, `scripts/bump-version.ps1`, `scripts/check-release.ps1`, CI workflow, and release/phone testing checklists.

---

*Prior historical baseline (v0.1.0–v0.4.1) originates from the MIT-licensed [kys0ff/Backtalk](https://github.com/kys0ff/Backtalk) repository.*
