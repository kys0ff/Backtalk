package com.iremindme.app.presentation.screen.preferences.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.iremindme.app.R
import com.iremindme.app.common.pref.AppPreferences
import com.iremindme.app.presentation.components.expressive.ExpressiveGroupedCard
import com.iremindme.app.presentation.theme.LocalAppHaptics
import com.iremindme.app.presentation.theme.Spacing
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Convenience wrapper backed directly by [AppPreferences].
 */
@Composable
fun NotificationsAndQuietHoursCard(
    preferences: AppPreferences,
    modifier: Modifier = Modifier
) {
    var neutralPreviews by remember(preferences) { mutableStateOf(preferences.neutralReminderPreviews) }
    var quietHoursEnabled by remember(preferences) { mutableStateOf(preferences.quietHoursEnabled) }
    var quietStartMinute by remember(preferences) { mutableIntStateOf(preferences.quietHoursStartMinute) }
    var quietEndMinute by remember(preferences) { mutableIntStateOf(preferences.quietHoursEndMinute) }
    var dailyCap by remember(preferences) { mutableIntStateOf(preferences.dailyReminderCap) }

    NotificationsAndQuietHoursCard(
        neutralReminderPreviews = neutralPreviews,
        onNeutralReminderPreviewsChange = { enabled ->
            neutralPreviews = enabled
            preferences.neutralReminderPreviews = enabled
        },
        quietHoursEnabled = quietHoursEnabled,
        onQuietHoursEnabledChange = { enabled ->
            quietHoursEnabled = enabled
            preferences.quietHoursEnabled = enabled
        },
        quietHoursStartMinute = quietStartMinute,
        onQuietHoursStartMinuteChange = { minute ->
            val clamped = wrapMinutesOfDay(minute)
            quietStartMinute = clamped
            preferences.quietHoursStartMinute = clamped
        },
        quietHoursEndMinute = quietEndMinute,
        onQuietHoursEndMinuteChange = { minute ->
            val clamped = wrapMinutesOfDay(minute)
            quietEndMinute = clamped
            preferences.quietHoursEndMinute = clamped
        },
        dailyReminderCap = dailyCap,
        onDailyReminderCapChange = { cap ->
            val clamped = cap.coerceIn(0, MAX_DAILY_CAP)
            dailyCap = clamped
            preferences.dailyReminderCap = clamped
        },
        modifier = modifier
    )
}

/**
 * Material 3 Expressive settings card for reminder notification privacy,
 * quiet hours, and optional daily reminder cap.
 */
@Composable
fun NotificationsAndQuietHoursCard(
    neutralReminderPreviews: Boolean,
    onNeutralReminderPreviewsChange: (Boolean) -> Unit,
    quietHoursEnabled: Boolean,
    onQuietHoursEnabledChange: (Boolean) -> Unit,
    quietHoursStartMinute: Int,
    onQuietHoursStartMinuteChange: (Int) -> Unit,
    quietHoursEndMinute: Int,
    onQuietHoursEndMinuteChange: (Int) -> Unit,
    dailyReminderCap: Int,
    onDailyReminderCapChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalAppHaptics.current

    ExpressiveGroupedCard(
        index = 0,
        count = 1,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                Icon(
                    painter = painterResource(R.drawable.round_notifications_24),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Notifications & Quiet Hours",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            // Neutral / redacted reminder previews
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = Spacing.sm)) {
                    Text(
                        text = "Neutral reminder previews",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Hide note titles and sensitive text in lock-screen notifications.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = neutralReminderPreviews,
                    onCheckedChange = {
                        haptics.performSelection()
                        onNeutralReminderPreviewsChange(it)
                    }
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Quiet hours toggle + start/end steppers
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = Spacing.sm)) {
                    Text(
                        text = "Quiet hours",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (quietHoursEnabled) {
                            "Defer non-critical reminders from ${formatMinutesOfDay(quietHoursStartMinute)} to ${formatMinutesOfDay(quietHoursEndMinute)}."
                        } else {
                            "Deliver reminders at any hour."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = quietHoursEnabled,
                    onCheckedChange = {
                        haptics.performSelection()
                        onQuietHoursEnabledChange(it)
                    }
                )
            }

            if (quietHoursEnabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    HourStepperTile(
                        label = "Start",
                        minuteOfDay = quietHoursStartMinute,
                        onDecrement = {
                            haptics.performSelection()
                            onQuietHoursStartMinuteChange(wrapMinutesOfDay(quietHoursStartMinute - 60))
                        },
                        onIncrement = {
                            haptics.performSelection()
                            onQuietHoursStartMinuteChange(wrapMinutesOfDay(quietHoursStartMinute + 60))
                        },
                        modifier = Modifier.weight(1f)
                    )
                    HourStepperTile(
                        label = "End",
                        minuteOfDay = quietHoursEndMinute,
                        onDecrement = {
                            haptics.performSelection()
                            onQuietHoursEndMinuteChange(wrapMinutesOfDay(quietHoursEndMinute - 60))
                        },
                        onIncrement = {
                            haptics.performSelection()
                            onQuietHoursEndMinuteChange(wrapMinutesOfDay(quietHoursEndMinute + 60))
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Optional daily reminder cap
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Daily reminder cap",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        color = if (dailyReminderCap > 0) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        shape = RoundedCornerShape(percent = 50)
                    ) {
                        Text(
                            text = if (dailyReminderCap == 0) "Off" else "$dailyReminderCap / day",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (dailyReminderCap > 0) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (dailyReminderCap == 0) {
                        "Off by default. All scheduled reminders fire on time."
                    } else {
                        "After $dailyReminderCap reminders in a day, additional non-critical reminders are deferred to the next day instead of dropped."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(
                    value = dailyReminderCap.toFloat(),
                    onValueChange = { value ->
                        onDailyReminderCapChange(value.roundToInt().coerceIn(0, MAX_DAILY_CAP))
                    },
                    valueRange = 0f..MAX_DAILY_CAP.toFloat(),
                    steps = MAX_DAILY_CAP - 1,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun HourStepperTile(
    label: String,
    minuteOfDay: Int,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(
                    onClick = onDecrement,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.round_keyboard_arrow_down_24),
                        contentDescription = "Earlier $label hour"
                    )
                }
                Text(
                    text = formatMinutesOfDay(minuteOfDay),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(
                    onClick = onIncrement,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.round_keyboard_arrow_up_24),
                        contentDescription = "Later $label hour"
                    )
                }
            }
        }
    }
}

private const val MINUTES_PER_DAY = 24 * 60
private const val MAX_DAILY_CAP = 20

private fun wrapMinutesOfDay(minute: Int): Int {
    val mod = minute % MINUTES_PER_DAY
    return if (mod < 0) mod + MINUTES_PER_DAY else mod
}

private fun formatMinutesOfDay(minuteOfDay: Int): String {
    val normalized = wrapMinutesOfDay(minuteOfDay)
    val hour = normalized / 60
    val minute = normalized % 60
    return String.format(Locale.ROOT, "%02d:%02d", hour, minute)
}
