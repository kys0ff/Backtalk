<p align="center">
  <img src="docs/assets/hero-banner.png" alt="iRemindMe — Capture once. Store securely. Remember automatically." width="100%" />
</p>

<p align="center">
  <a href="https://github.com/dheeraz101/iRemindMe/actions/workflows/android-ci.yml">
    <img src="https://github.com/dheeraz101/iRemindMe/actions/workflows/android-ci.yml/badge.svg" alt="Android CI" />
  </a>
  <a href="https://github.com/dheeraz101/iRemindMe/releases">
    <img src="https://img.shields.io/github/v/release/dheeraz101/iRemindMe?label=Release&color=0A84FF" alt="Latest Release" />
  </a>
  <img src="https://img.shields.io/badge/Platform-Android%207.0%2B%20(API%2024)-3DDC84?logo=android&logoColor=white" alt="Android 7.0+" />
  <img src="https://img.shields.io/badge/Kotlin-Compose%20%7C%20M3%20Expressive-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin & Compose" />
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/License-MIT-blue.svg" alt="MIT License" />
  </a>
</p>

<p align="center">
  An offline-first personal memory and reminder vault for Android.<br />
  Built by <strong>Dheeraz</strong> with Kotlin, Jetpack Compose, and Material 3 Expressive.
</p>

---

## Why iRemindMe?

Modern apps scatter important notes, reminders, links, receipts, and messages across a dozen chats. **iRemindMe** keeps everything in one calm, encrypted, local-first vault on your device — no account required, no analytics, no ads.

## Highlights

| Area | What it does |
|---|---|
| **Spaces & Inbox** | Chat-style personal spaces (`Inbox`, `Personal`, `Work`, `Projects`, `Learning`, `Hobbies`, plus custom spaces) with pinning, archiving, reordering, and default reminder policies. |
| **Fast Capture & Markdown** | Quick capture composer with draft persistence plus a full Markdown editor with undo/redo, autosave, checklists, inline attachments, and reading mode. |
| **Tiered Review & Reminders** | Stage-aware queue (`Today`, `This week`, `Later`, `Monthly review`, `Overdue`) with one-stage demotion, **Keep in Library**, **Done → Past**, **Undo**, bulk-apply preview, and on-device learned schedules. |
| **Messages Hub & Rules** | Consent-gated capture, deterministic local routing rules (exclusions override includes, reorderable, `Create rule from this message`), opt-in live `P1`/`P2`/`P3` commands, star sync, and date-range SMS import with progress/cancel. |
| **Unified Offline Search** | Search across vault notes/items, captured messages (body/sender/conversation), and **Past** items with source/status filters and **Relevance** / **Newest** sorting. |
| **Payments & Renewals** | Manual, local-only subscription and recurring bill tracker with receipt text prefill, privacy-safe suggestions, editable countdown presets (`7,1` days), and card-number rejection guards. Never stores card numbers, CVVs, PINs, or OTPs. |
| **Encrypted at Rest** | **SQLCipher** Community database encryption (AES-256-CBC + HMAC-SHA512), chunked **AES-256-GCM** (`IRMA` v1) attachments/thumbnails with Android Keystore-wrapped keys, and **AES-256-GCM** (`IRMB`) backups. |
| **Optional Google Sync** | Core app works 100% offline. Optional least-privilege Google Drive (`appDataFolder`), Tasks (`tasks`), and Calendar (`calendar.events`) offline-outbox sync — payment details excluded by default. |
| **Honest Compatibility** | Built-in **App Compatibility** catalogue clearly distinguishing *Supported now*, *Share / import available*, *Planned*, and *Platform-limited* integrations. |
| **Material 3 Expressive** | Dynamic colors (Android 12+), AMOLED dark mode, adaptive icon + monochrome themed icon, grouped card shapes, predictive back, and reduced-motion support. |

## Build & Verify

Requirements: JDK 17+, Android SDK (`compileSdk 37`, `minSdk 24`).

```powershell
# Windows (PowerShell)
$env:JAVA_HOME = "D:\Android\jbr"
$env:ANDROID_HOME = "D:\AndroidSDK"

# Debug build + unit tests + androidTest compile
.\gradlew.bat assembleGithubDebug testGithubDebugUnitTest compileGithubDebugAndroidTestKotlin --no-daemon

# Minified R8 release APK
.\gradlew.bat assembleGithubRelease --no-daemon
```

```bash
# Linux / macOS
./gradlew assembleGithubDebug testGithubDebugUnitTest compileGithubDebugAndroidTestKotlin --no-daemon
```

## Release Signing (Local & GitHub Actions)

Signing credentials are **never committed** to this repository.

**Local builds** read environment variables:

| Variable | Purpose |
|---|---|
| `IREMINDME_STORE_FILE` | Path to your `.jks` / `.keystore` file |
| `IREMINDME_STORE_PASSWORD` | Keystore password |
| `IREMINDME_KEY_ALIAS` | Signing key alias |
| `IREMINDME_KEY_PASSWORD` | Key password |

**GitHub Actions releases** (`.github/workflows/release.yml`, triggered on `v*` tags or manual dispatch) automatically sign and publish APKs with SHA-256 checksums when these repository secrets are configured:

| Secret | Value |
|---|---|
| `IREMINDME_KEYSTORE_BASE64` | Base64-encoded `.jks` / `.keystore` file |
| `IREMINDME_STORE_PASSWORD` | Keystore password |
| `IREMINDME_KEY_ALIAS` | Signing key alias |
| `IREMINDME_KEY_PASSWORD` | Key password |

When signing secrets are unset, CI safely builds and uploads an unsigned APK artifact.

## Documentation

- [Project Status & Architecture](docs/PROJECT_STATUS.md)
- [Architecture Decision Records (ADRs)](docs/DECISIONS.md)
- [Known Issues & Open Items](docs/KNOWN_ISSUES.md)
- [Privacy Policy](PRIVACY.md)
- [Security Policy](SECURITY.md)
- [Contributing Guide](CONTRIBUTING.md)

## License & Attribution

Maintained by **Dheeraz** — [github.com/dheeraz101/iRemindMe](https://github.com/dheeraz101/iRemindMe).
Licensed under the [MIT License](LICENSE).

<sub>Built upon core concepts and initial source code from [kys0ff/Backtalk](https://github.com/kys0ff/Backtalk) (MIT License).</sub>
