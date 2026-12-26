# Privacy Policy — iRemindMe

**Last updated:** December 26, 2026  
**Developer:** Dheeraz
**Repository:** https://github.com/dheeraz101/iRemindMe

iRemindMe is an offline-first personal information vault designed to keep your notes, files, links, and reminders private by default.

## 1. Data Stored Locally on Your Device
- All Spaces, messages, notes, checklists, attachments, tags, reminder policies, message rules, command routes, and recurring payment entries are stored locally inside Android app-private storage.
- iRemindMe does **not** require an account, does **not** include advertisements, and does **not** ship analytics, tracking SDKs, or behavioral telemetry.

## 2. Encryption & Backups
- Password-protected backups use versioned authenticated **AES-256-GCM** encryption (`IRMB` format) with PBKDF2-HMAC-SHA256 key derivation and unique nonces.
- The live Room database is encrypted at rest with SQLCipher for Android Community edition (AES-256-CBC page encryption with HMAC-SHA512 authentication). Existing plaintext databases are migrated before the vault opens; the encrypted copy is checked before the original is removed. If migration fails, the app blocks vault access rather than falling back to plaintext.
- Managed attachments and cached document/video thumbnails are encrypted at rest with chunked **AES-256-GCM** (`IRMA` v1 format, 64 KiB chunks, 12-byte nonces, 16-byte authentication tags, with the header and chunk index authenticated as AAD). Their random content key is wrapped by Android Keystore and stored in app-private, no-backup storage. Existing managed files are verified after encryption before their plaintext originals are removed; the app blocks vault access if migration fails.
- On Android 8.0 and newer, managed attachments are streamed to readers through an authenticated content provider without writing a persistent plaintext copy. Android 7.x uses a temporary app-private compatibility cache for readers that require seekable files; these temporary access copies are cleared when iRemindMe starts again.
- Attachment images are not written to Coil's disk cache. Sharing or opening an attachment in another app intentionally provides that selected file's plaintext through a temporary, permission-granted content URI.
- Because database and attachment keys are device-bound, recovery after device loss or reinstall requires an explicitly created password-protected backup. Exported backups contain decrypted attachment content only inside the backup archive; protect the archive with a password when exporting sensitive files.
- **Important:** Because we cannot access your password or recovery phrase, lost encryption credentials cannot be reset by the developer.

## 3. Optional Google Drive, Tasks & Calendar Integration
- Optional **Google Drive** backup uses the least-privilege `appDataFolder` scope only when explicitly configured and authorized by you. Backups are encrypted before upload.
- Optional **Google Tasks** (`https://www.googleapis.com/auth/tasks`) and **Google Calendar** (`https://www.googleapis.com/auth/calendar.events`) sync use an offline-safe local outbox and least-privilege scopes only when explicitly enabled and authorized by you. Neither is required to use iRemindMe.
- By default, outbound Tasks and Calendar sync payloads **exclude** payment amounts, payment method labels, receipt text, and source message bodies unless you explicitly opt in (`includePaymentDetails`).
- Sync does not silently overwrite local edits on conflict or delete local items when a remote task/event is missing.

## 4. Optional Link Previews & Safe View
- When link previews are enabled, opening a Space or tapping a link preview makes a direct HTTP/HTTPS request from your device to that URL to fetch its title, description, and preview image.
- The destination website will see your device IP address and the request User-Agent (`iRemindMe-LinkPreview/1.0`).
- Local, loopback, private-network, and unsupported URL schemes (`javascript:`, `file:`, `content:`, `intent:`) are blocked from fetching and opening.
- You can disable link warnings or clear the cached preview directory at any time in **Settings**.

## 5. Sharing, SMS, WhatsApp, Rules & Live Commands
- When you choose **Share**, **WhatsApp**, or **SMS**, iRemindMe hands only the selected content (and optional attachments you approve) to the Android OS intent system (`ACTION_SEND`, `ACTION_SENDTO smsto:`, or `wa.me`).
- If you grant Android's special **Notification access**, iRemindMe stores message text and related details that Android includes in notifications from supported apps (WhatsApp, WhatsApp Business, and your device's default SMS app). You can revoke this access at any time in Android Settings. iRemindMe does not read WhatsApp's private database or import WhatsApp chat history.
- If you grant `READ_SMS` and explicitly start an SMS inbox import, iRemindMe reads messages only for that user-initiated import (supporting configurable date ranges or a recent-message limit). It does not continuously scan the SMS inbox in the background. Note: distribution builds may restrict `READ_SMS` depending on store policy (e.g., Play Store vs F-Droid/sideloaded builds).
- **Message rules & `P1`/`P2`/`P3` commands** are evaluated **strictly on your device**. Example rules start disabled, exclusions override includes, and opt-in `P1`/`P2`/`P3` live command routing applies only to explicitly configured routes.
- iRemindMe does **not** request `SEND_SMS` or `READ_CONTACTS` permissions and does not read your contact list.

## 6. Local Payments & Subscription Renewal Tracker
- The Payments / subscription renewal tracker is **100% local-only** and manual. It does **not** scan bank apps, UPI apps, or financial SMS messages automatically.
- It stores only renewal metadata you enter (such as service name, optional amount/currency, billing cadence, next renewal date, and optional label).
- iRemindMe **never** asks for or stores credit/debit card numbers, CVVs, PINs, bank credentials, or OTPs. Input validation rejects card-like digit sequences on payment method labels and notes.

## 7. Android Permissions Used
| Permission | Purpose |
|---|---|
| `INTERNET` / `ACCESS_NETWORK_STATE` | Optional link previews, update checks, and user-initiated Google Drive/Tasks/Calendar sync |
| `POST_NOTIFICATIONS` / `SCHEDULE_EXACT_ALARM` | Delivering scheduled reminders |
| `RECEIVE_BOOT_COMPLETED` | Rescheduling reminders after device reboot |
| `READ_SMS` | Reading SMS messages only when you grant permission and start a user-initiated inbox import |
| Notification access (special access) | Capturing supported messaging notification content while enabled; currently WhatsApp, WhatsApp Business, and the default SMS app |
| `USE_BIOMETRIC` | Optional app lock and per-Space lock |
| `CAMERA` / `RECORD_AUDIO` | Optional photo capture and voice memos |
| `READ_MEDIA_IMAGES` / `READ_EXTERNAL_STORAGE` (≤ API 32) | Optional gallery attachment picking |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Optional user-triggered reliability fix for reminders |
| `VIBRATE` | Optional haptic feedback |

## 8. Deleting or Exporting Your Data
- You may export or delete any item, empty Trash, clear cached link previews, or wipe all app data directly inside **Settings** or by uninstalling the app.

## 9. Changes & Contact
- Updates to this Privacy Policy are tracked in the repository history and shipped with app releases.
- For privacy questions or security disclosures, see `SECURITY.md` or open an issue at https://github.com/dheeraz101/iRemindMe/issues.
