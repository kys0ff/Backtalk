# Privacy Policy — iRemindMe

**Last updated:** December 25, 2026  
**Developer:** dheeraz  
**Repository:** https://github.com/dheeraz101/iRemindMe

iRemindMe is an offline-first personal information vault designed to keep your notes, files, links, and reminders private by default.

## 1. Data Stored Locally on Your Device
- All Spaces, messages, notes, checklists, attachments, tags, and reminder policies are stored locally inside Android app-private storage.
- iRemindMe does **not** require an account, does **not** include advertisements, and does **not** ship analytics, tracking SDKs, or behavioral telemetry.

## 2. Encryption & Backups
- Password-protected backups use versioned authenticated **AES-256-GCM** encryption (`IRMB` format) with PBKDF2-HMAC-SHA256 key derivation and unique nonces.
- Local encryption keys are protected using the Android Keystore where available.
- **Important:** Because we cannot access your password or recovery phrase, lost encryption credentials cannot be reset by the developer.
- Optional Google Drive backup uses the least-privilege `appDataFolder` scope only when explicitly configured and authorized by you. Backups are encrypted before upload.

## 3. Optional Link Previews & Safe View
- When link previews are enabled, opening a Space or tapping a link preview makes a direct HTTP/HTTPS request from your device to that URL to fetch its title, description, and preview image.
- The destination website will see your device IP address and the request User-Agent (`iRemindMe-LinkPreview/1.0`).
- Local, loopback, private-network, and unsupported URL schemes (`javascript:`, `file:`, `content:`, `intent:`) are blocked from fetching and opening.
- You can disable link warnings or clear the cached preview directory at any time in **Settings**.

## 4. Sharing, SMS & WhatsApp Integration
- When you choose **Share**, **WhatsApp**, or **SMS**, iRemindMe hands only the selected content (and optional attachments you approve) to the Android OS intent system (`ACTION_SEND`, `ACTION_SENDTO smsto:`, or `wa.me`).
- iRemindMe does **not** request `SEND_SMS` or `READ_CONTACTS` permissions and never reads your contact list or message history.

## 5. Android Permissions Used
| Permission | Purpose |
|---|---|
| `INTERNET` / `ACCESS_NETWORK_STATE` | Optional link previews, update checks, and user-initiated Drive backup |
| `POST_NOTIFICATIONS` / `SCHEDULE_EXACT_ALARM` | Delivering scheduled reminders |
| `RECEIVE_BOOT_COMPLETED` | Rescheduling reminders after device reboot |
| `USE_BIOMETRIC` | Optional app lock and per-Space lock |
| `CAMERA` / `RECORD_AUDIO` | Optional photo capture and voice memos |
| `READ_MEDIA_IMAGES` / `READ_EXTERNAL_STORAGE` (≤ API 32) | Optional gallery attachment picking |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Optional user-triggered reliability fix for reminders |
| `VIBRATE` | Optional haptic feedback |

## 6. Deleting or Exporting Your Data
- You may export or delete any item, empty Trash, clear cached link previews, or wipe all app data directly inside **Settings** or by uninstalling the app.

## 7. Changes & Contact
- Updates to this Privacy Policy are tracked in the repository history and shipped with app releases.
- For privacy questions or security disclosures, see `SECURITY.md` or open an issue at https://github.com/dheeraz101/iRemindMe/issues.
