# iRemindMe — Engineering Instructions

Offline-first Android personal information vault built as a fork of `kys0ff/Backtalk` (MIT License).
Core philosophy: **Capture effortlessly. Store securely. Remember automatically.**

## Working Agreements
- **Read before editing**: Check `docs/PROJECT_STATUS.md`, `docs/DECISIONS.md`, and `docs/KNOWN_ISSUES.md` before starting a phase.
- **Keep upstream clean**: Preserve `upstream` (`kys0ff/Backtalk`) and required MIT copyright/license notices (`LICENSE`). Work on feature/dev branches; never force-push or delete branches without authorization.
- **No destructive changes**: Never drop or silently wipe user data. Use explicit Room schema migrations with `exportSchema = true` and verify them with tests.
- **Security invariants**:
  - Never commit keys, signing credentials, or OAuth secrets.
  - Never log keys, tokens, recovery phrases, or note content.
  - Target authenticated encryption (`AES-256-GCM`) with unique nonces per key and Android Keystore protection for local key material. Do not extend legacy `AES/CBC/PKCS5Padding` for new backup formats.
- **Design System**: All UI work must consume `IRemindMeTheme` (`MaterialExpressiveTheme`), `Spacing`, `Shapes`, `MotionTokens`, `LocalReducedMotion`, `LocalAppHaptics`, and `presentation/components/expressive/` components per `docs/DESIGN_SYSTEM.md`. Do not hardcode ad-hoc theme tokens or skip 48dp touch targets.
- **Verification**: Always run Gradle build and relevant unit tests after edits before reporting success. Use `JAVA_HOME=D:\Android\jbr` and `ANDROID_HOME=D:\AndroidSDK` on this machine.
  - Debug build + unit tests: `.\gradlew.bat assembleGithubDebug testGithubDebugUnitTest --no-daemon`
- **Workflow per task**: Inspect → Plan → Implement → Build → Test → Document → Commit.
- **Phase discipline**: Do not execute multiple development phases in one pass unless instructed. Keep documentation concise and grounded in actual implementation.
