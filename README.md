# iRemindMe

**Capture effortlessly. Store securely. Remember automatically.**

An offline-first personal information vault for Android built by **dheeraz** using **Kotlin**, **Jetpack Compose**, and **Material 3 Expressive** design.

## Features
- **Spaces**: Chat-style personal conversations (`Inbox`, `Personal`, `Work`, `Projects`, `Learning`, `Hobbies` + custom spaces) with pinning, archiving, reordering, icons/colors, and reminder defaults.
- **Dual Writing Experience**: Messaging-style quick capture composer with draft persistence + full Markdown note editor with undo/redo, autosave, checklists, inline attachments, and reading mode.
- **Managed Attachments & Share Sheet**: Streaming import with progress, cancellation, SHA-256 deduplication, and `ACTION_SEND` / `ACTION_SEND_MULTIPLE` support for text, links, images, audio, video, PDFs, and arbitrary files.
- **Library & Organization**: Multi-field search, type/status filter chips, priority levels (including `Dormant`), tag manager, favorites, archive, trash, and restore.
- **Adaptive Resurfacing**: Deterministic review state machine (6-deferral dormant weekly queue, critical-item protection, separate dismissal tracking) with reboot, app-update, timezone, and clock-change recovery.
- **Encrypted Storage**: Versioned `AES-256-GCM` (`IRMB`) backup encryption with PBKDF2-HMAC-SHA256 (210,000 iterations) and AAD-bound headers. Optional offline-safe Google Drive backup abstraction.
- **Material 3 Expressive & Material You**: Dynamic colors on Android 12+, vibrant expressive fallback palettes on older Android versions, AMOLED dark mode, asymmetric grouped card shapes, predictive back, and reduced-motion support.

## Building & Release Signing

```powershell
# Debug build + unit tests + androidTest compilation
$env:JAVA_HOME = "D:\Android\jbr"
$env:ANDROID_HOME = "D:\AndroidSDK"
.\gradlew.bat assembleGithubDebug testGithubDebugUnitTest compileGithubDebugAndroidTestKotlin --no-daemon
```

Release signing reads credentials from **environment variables only** (never commit keystores or passwords):

| Variable | Purpose |
|---|---|
| `IREMINDME_STORE_FILE` | Path to your `.jks` / `.keystore` file |
| `IREMINDME_STORE_PASSWORD` | Keystore password |
| `IREMINDME_KEY_ALIAS` | Signing key alias |
| `IREMINDME_KEY_PASSWORD` | Key password |

When these variables are unset, `.\gradlew.bat assembleGithubRelease --no-daemon` builds an unsigned release APK.

## Documentation
- [CONTRIBUTING.md](CONTRIBUTING.md)
- [SECURITY.md](SECURITY.md)
- [PRIVACY.md](PRIVACY.md)
- [Architecture & Roadmap](docs/PROJECT_STATUS.md)

## License & Author
Maintained by **dheeraz** — [github.com/dheeraz101/iRemindMe](https://github.com/dheeraz101/iRemindMe).
Licensed under the [MIT License](LICENSE).

---
<sub>Built upon core concepts and initial source code from [kys0ff/Backtalk](https://github.com/kys0ff/Backtalk) (MIT License).</sub>
