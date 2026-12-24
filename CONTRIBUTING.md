# Contributing to iRemindMe

Thank you for contributing to **iRemindMe**!

## Workflow
1. Fork and clone [dheeraz101/iRemindMe](https://github.com/dheeraz101/iRemindMe).
2. Create a feature branch from `dev`.
3. Follow existing Kotlin, Jetpack Compose, Material 3, and MVVM conventions.
4. Never commit signing keys, keystores, OAuth client secrets, or personal data.
5. Run verification before opening a pull request:
   ```powershell
   .\gradlew.bat assembleGithubDebug testGithubDebugUnitTest compileGithubDebugAndroidTestKotlin --no-daemon
   ```
6. Open a pull request against `dev` describing what changed and how you verified it.
