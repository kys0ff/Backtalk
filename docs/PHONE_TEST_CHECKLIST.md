# iRemindMe Personal Phone Testing Checklist

Use this checklist when testing on your physical Android device before tagging a public release.

## Capture & Sharing
- [ ] Share a **URL** from Chrome → iRemindMe capture sheet opens → save to Space.
- [ ] Share **single & multiple images** from Photos/Gallery → import progress, dedup, thumbnails.
- [ ] Share a **PDF / DOCX / ZIP / vCard** from Files → opens cleanly from Timeline.
- [ ] From **Timeline**, **Library**, and **Note Editor**: open **Share / WhatsApp / SMS**.
  - [ ] **Share via Android Sheet** includes text + optional attachments.
  - [ ] **WhatsApp** opens contact picker (blank phone) and `wa.me` chat (with phone number).
  - [ ] **WhatsApp Business** button appears only if installed and routes properly.
  - [ ] **SMS** opens default SMS app pre-filled with recipient & body.
  - [ ] **Copy Text** and **Copy Markdown** copy expected text.

## Link Previews & Safe View
- [ ] Paste an `https://` link → preview card loads title, description, thumbnail.
- [ ] Tap **inline link** AND tap **LinkPreviewCard** → **both** open `SafeLinkDialog`.
- [ ] Verify HTTPS lock badge, Copy, Share, **Open in Safe View (JS off)**, and Open Externally.
- [ ] Test an `http://` link and a shortener (`https://bit.ly/...`) → caution badges appear.
- [ ] Verify Safe View blocks JavaScript and blocks unsafe schemes.

## Widgets, Tile & Reminders
- [ ] Add **Quick Capture** widget → tap opens Quick Capture Note Editor in Inbox.
- [ ] Add **Due Today** widget → tap opens Review tab.
- [ ] Add **Quick Settings Tile** → tap opens Quick Capture.
- [ ] Trigger a reminder notification → verify **Mark Reviewed** and **Snooze 1h** actions work without opening app.
- [ ] Reboot device → verify scheduled reminders remain intact.

## Legal, Settings & Reliability
- [ ] **Settings → Privacy Policy** renders full offline Markdown cleanly + Copy works.
- [ ] **Settings → Terms of Use** renders full offline Markdown cleanly + Copy works.
- [ ] **Settings → Open Source Licenses** shows iRemindMe MIT header, search filter, Material 3 Expressive 1.5.0, and `kys0ff/Backtalk` credit.
- [ ] **Settings → Version** shows `1.0.0 (100)`.
- [ ] **Settings → Export Backup** exports `.irmb` file with AES-256-GCM encryption; verify re-import works.
- [ ] Verify Dynamic Color, Light, Dark, AMOLED themes, Predictive Back, 130%+ font scaling, and landscape/tablet layout.
