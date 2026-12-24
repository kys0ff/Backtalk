# iRemindMe Public Release Checklist

## 1. Repository & Remote Hygiene
- Confirm `upstream` still points to `https://github.com/kys0ff/Backtalk.git`.
- When ready to publish, rename/create your GitHub repo and update `origin`:
  ```powershell
  git remote set-url origin https://github.com/dheeraz101/iRemindMe.git
  ```
- Confirm `LICENSE` preserves both `Copyright (c) 2026 kys0ff` and `Copyright (c) 2026 dheeraz`.
- Confirm zero keystores (`*.jks`, `*.keystore`), passwords, or OAuth secrets are tracked by git.

## 2. Signing Setup (Environment Variables Only)
Set these in your local shell or CI secrets before building a signed public release:
```powershell
$env:IREMINDME_STORE_FILE="C:\secure\iremindme-release.jks"
$env:IREMINDME_STORE_PASSWORD="<store-password>"
$env:IREMINDME_KEY_ALIAS="<key-alias>"
$env:IREMINDME_KEY_PASSWORD="<key-password>"
```
> Keep an offline backup of your keystore and passwords. Losing the upload/signing key prevents upgrading existing user installs.

## 3. Version Bump & Verification
1. Bump version if needed:
   ```powershell
   .\scripts\bump-version.ps1 -Part patch
   ```
2. Update `CHANGELOG.md` for the new version.
3. Run full automated verification:
   ```powershell
   .\scripts\check-release.ps1
   ```
4. Complete real-device testing using `docs/PHONE_TEST_CHECKLIST.md`.

## 4. Tag & Publish
1. Commit changes cleanly on `dev` (or merge to release branch).
2. Create an annotated local tag:
   ```powershell
   git tag -a v1.0.0 -m "iRemindMe v1.0.0"
   ```
3. Archive `app/build/outputs/mapping/githubRelease/mapping.txt` for crash deobfuscation.
4. Push branch and tag only when ready to publish publicly.
