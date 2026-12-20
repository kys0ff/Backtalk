# Reminder & Resurfacing Engine — iRemindMe

## Current Implementation (Phase 0 Baseline)
- `AlarmScheduler.kt`: schedules one-shot `RTC_WAKEUP` alarms via `AlarmManager`. Uses `setExactAndAllowWhileIdle` when `canScheduleExactAlarms()` is true on Android 12+, falling back to `setAndAllowWhileIdle`.
- `AlarmReceiver.kt`: uses `goAsync()` to persist the delivered reminder into `messages`, remove it from `scheduled_messages`, and post a notification.
- `BootReceiver.kt`: listens only to `ACTION_BOOT_COMPLETED` and reschedules future alarms (`scheduledTimestamp > now`).
- `ReminderWorker.kt`: exists in `data/worker/` for background work.

## Baseline Gaps
- No overdue reconciliation on app launch or after reboot (`BootReceiver` skips past-due items).
- Does not listen to `MY_PACKAGE_REPLACED`, `TIMEZONE_CHANGED`, or `TIME_SET`.
- No recurring reminders, space-level defaults, or notification action buttons (Keep / Remind later / Priority / Reviewed / Archive / Delete / Disable).
- No priority levels (`Critical`, `High`, `Normal`, `Low`, `Dormant`).
- No adaptive resurfacing state machine (tracking deferrals/reviews/dismissals separately, moving items to dormant weekly review after 6 qualifying deferrals, protecting critical items).
- No review history (`ReviewEvent`) or batch/digest/dormant review modes.
- No duplicate/flood prevention beyond individual `hashCode()` request codes (note: `String`/`Long` hash collisions are possible — should use stable integer/DB IDs).
