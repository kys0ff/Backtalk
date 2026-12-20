package com.iremindme.app.presentation.screen.spaces.components

import androidx.annotation.DrawableRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.iremindme.app.R
import com.iremindme.app.domain.model.SpaceReminderDefault
import com.iremindme.app.domain.model.SpaceReminderFrequency
import java.util.Locale
import kotlin.math.ln
import kotlin.math.pow

@Immutable
data class SpaceIconOption(
    val key: String,
    val label: String,
    @DrawableRes val iconRes: Int
)

@Immutable
data class SpaceColorOption(
    val token: String,
    val label: String
)

@Immutable
data class SpaceColorPalette(
    val container: Color,
    val content: Color,
    val accent: Color
)

object SpaceIconMapper {

    val availableIcons: List<SpaceIconOption> = listOf(
        SpaceIconOption("inbox", "Inbox", R.drawable.round_pinboard_24),
        SpaceIconOption("folder", "Folder", R.drawable.round_folder_24),
        SpaceIconOption("person", "Personal", R.drawable.round_person_24),
        SpaceIconOption("work", "Work", R.drawable.round_build_24),
        SpaceIconOption("school", "Learning", R.drawable.round_docs_24),
        SpaceIconOption("palette", "Creative", R.drawable.round_palette_24),
        SpaceIconOption("star", "Star", R.drawable.round_star_24),
        SpaceIconOption("code", "Code", R.drawable.round_code_24),
        SpaceIconOption("note", "Notes", R.drawable.round_description_24),
        SpaceIconOption("chat", "Journal", R.drawable.round_chat_bubble_outline_24),
        SpaceIconOption("globe", "Web", R.drawable.round_language_24),
        SpaceIconOption("calendar", "Schedule", R.drawable.round_calendar_today_24),
    )

    val availableColors: List<SpaceColorOption> = listOf(
        SpaceColorOption("primary", "Cobalt"),
        SpaceColorOption("secondary", "Slate"),
        SpaceColorOption("tertiary", "Sage"),
        SpaceColorOption("indigo", "Indigo"),
        SpaceColorOption("amber", "Amber"),
        SpaceColorOption("emerald", "Emerald"),
        SpaceColorOption("error", "Crimson"),
    )

    @DrawableRes
    fun iconResFor(key: String?): Int = when (key?.lowercase(Locale.ROOT)) {
        "inbox" -> R.drawable.round_pinboard_24
        "person" -> R.drawable.round_person_24
        "work" -> R.drawable.round_build_24
        "school" -> R.drawable.round_docs_24
        "palette" -> R.drawable.round_palette_24
        "star" -> R.drawable.round_star_24
        "code" -> R.drawable.round_code_24
        "note" -> R.drawable.round_description_24
        "chat" -> R.drawable.round_chat_bubble_outline_24
        "globe" -> R.drawable.round_language_24
        "calendar" -> R.drawable.round_calendar_today_24
        else -> R.drawable.round_folder_24
    }

    @Composable
    fun paletteFor(colorToken: String?): SpaceColorPalette {
        val scheme = MaterialTheme.colorScheme
        return when (colorToken?.lowercase(Locale.ROOT)) {
            "secondary" -> SpaceColorPalette(
                container = scheme.secondaryContainer,
                content = scheme.onSecondaryContainer,
                accent = scheme.secondary
            )
            "tertiary" -> SpaceColorPalette(
                container = scheme.tertiaryContainer,
                content = scheme.onTertiaryContainer,
                accent = scheme.tertiary
            )
            "error" -> SpaceColorPalette(
                container = scheme.errorContainer,
                content = scheme.onErrorContainer,
                accent = scheme.error
            )
            "indigo" -> {
                val accent = Color(0xFF4F46E5)
                SpaceColorPalette(
                    container = accent.copy(alpha = 0.16f),
                    content = scheme.onSurface,
                    accent = accent
                )
            }
            "amber" -> {
                val accent = Color(0xFFD97706)
                SpaceColorPalette(
                    container = accent.copy(alpha = 0.16f),
                    content = scheme.onSurface,
                    accent = accent
                )
            }
            "emerald" -> {
                val accent = Color(0xFF059669)
                SpaceColorPalette(
                    container = accent.copy(alpha = 0.16f),
                    content = scheme.onSurface,
                    accent = accent
                )
            }
            else -> SpaceColorPalette(
                container = scheme.primaryContainer,
                content = scheme.onPrimaryContainer,
                accent = scheme.primary
            )
        }
    }

    fun formatReminderRule(rule: SpaceReminderDefault?): String? {
        if (rule == null || rule.frequency == SpaceReminderFrequency.NONE) return null
        val time = String.format(Locale.getDefault(), "%02d:%02d", rule.hourOfDay, rule.minute)
        return when (rule.frequency) {
            SpaceReminderFrequency.NONE -> null
            SpaceReminderFrequency.DAILY -> "Daily · $time"
            SpaceReminderFrequency.WEEKLY -> "Weekly · $time"
            SpaceReminderFrequency.CUSTOM_DAYS -> "Every ${rule.intervalDays.coerceAtLeast(1)}d · $time"
        }
    }

    fun formatFileSize(bytes: Long?): String {
        if (bytes == null || bytes <= 0L) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB")
        val digitGroup = (ln(bytes.toDouble()) / ln(1024.0)).toInt().coerceIn(0, units.lastIndex)
        val value = bytes / 1024.0.pow(digitGroup.toDouble())
        return if (digitGroup == 0) {
            "$bytes B"
        } else {
            String.format(Locale.getDefault(), "%.1f %s", value, units[digitGroup])
        }
    }
}
