package com.iremindme.app.common.pref

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.core.content.edit
import com.iremindme.app.BuildConfig
import com.iremindme.app.common.AppDateFormat
import com.iremindme.app.common.AppTimeFormat
import com.iremindme.app.common.ImageCompressionLevel
import com.iremindme.app.common.RepeatFrequency
import com.iremindme.app.common.ThemeMode
import com.iremindme.app.common.pref.base.PreferenceItem
import com.iremindme.app.common.pref.model.BooleanPreferenceItem
import com.iremindme.app.common.pref.model.EnumPreferenceItem
import com.iremindme.app.common.pref.model.IntPreferenceItem
import com.iremindme.app.common.pref.model.LongPreferenceItem
import com.iremindme.app.common.pref.model.StringPreferenceItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/**
 * Manages the persistent storage and retrieval of application-wide settings using [SharedPreferences].
 *
 * This class acts as a single source of truth for user preferences, wrapping the boilerplate of
 * key management and type casting into clean, observable properties.
 *
 * @param context The context used to access the private shared preferences file.
 */
class AppPreferences(private val context: Context) {
    /** The [SharedPreferences] instance used for persistence. */
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).also { target ->
            migrateLegacyPreferencesIfNeeded(context, target)
        }

    private val registry = mutableMapOf<String, PreferenceItem<*>>()

    /**
     * Registers a [PreferenceItem] and returns a delegate that handles getting and setting its value.
     */
    private fun <T, P : PreferenceItem<T>> preference(item: P): ReadWriteProperty<AppPreferences, T> {
        registry[item.key] = item
        return object : ReadWriteProperty<AppPreferences, T> {
            override fun getValue(thisRef: AppPreferences, property: KProperty<*>): T = item.value
            override fun setValue(thisRef: AppPreferences, property: KProperty<*>, value: T) {
                item.value = value
                if (item.key == KEY_SPACE_SETTINGS_JSON) {
                    _spaceSettingsFlow.value = (value as? String) ?: "{}"
                }
            }
        }
    }

    /** The number of milliseconds the app can remain in the background before locking. */
    var lockTimeoutMillis by preference(LongPreferenceItem(prefs, KEY_LOCK_TIMEOUT_MILLIS, 0L))

    /** Whether the app should lock immediately when the screen is turned off. */
    var lockOnScreenOff by preference(BooleanPreferenceItem(prefs, KEY_LOCK_ON_SCREEN_OFF, false))

    /** Whether the application-level biometric or PIN lock is active. */
    var lockEnabled by preference(BooleanPreferenceItem(prefs, KEY_LOCK_ENABLED, false))

    /** The visual theme strategy for the application (Light, Dark, or System Auto). */
    var themeMode by preference(
        EnumPreferenceItem(prefs, KEY_THEME_MODE, ThemeMode.AUTO, ThemeMode::class.java)
    )

    /** Whether AMOLED (pure black) dark mode is enabled. */
    var amoledMode by preference(BooleanPreferenceItem(prefs, KEY_AMOLED_MODE, false))

    /** Whether Material You dynamic color extraction is enabled. */
    var dynamicColorEnabled by preference(
        BooleanPreferenceItem(prefs, KEY_DYNAMIC_COLOR, Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
    )

    /** If enabled, prevents the app's content from appearing in screenshots or the recent apps switcher. */
    var secureScreenEnabled by preference(BooleanPreferenceItem(prefs, KEY_SECURE_SCREEN, false))

    /** Whether the app should periodically poll for new versions in the background. */
    var autoUpdateEnabled by preference(BooleanPreferenceItem(prefs, KEY_AUTO_UPDATE, false))

    /** Whether the app should automatically export backups. */
    var autoExportEnabled by preference(BooleanPreferenceItem(prefs, KEY_AUTO_EXPORT_ENABLED, false))

    /** Whether reminders are enabled. */
    var remindersEnabled by preference(BooleanPreferenceItem(prefs, KEY_REMINDERS_ENABLED, false))

    /** The interval at which reminders should occur. */
    var reminderInterval by preference(
        EnumPreferenceItem(prefs, KEY_REMINDER_INTERVAL, RepeatFrequency.DAILY, RepeatFrequency::class.java)
    )

    /** Whether reminder notifications use neutral/redacted previews on the lock screen. */
    var neutralReminderPreviews by preference(
        BooleanPreferenceItem(prefs, KEY_NEUTRAL_REMINDER_PREVIEWS, true)
    )

    /** Whether quiet hours defer non-critical reminder notifications. */
    var quietHoursEnabled by preference(
        BooleanPreferenceItem(prefs, KEY_QUIET_HOURS_ENABLED, false)
    )

    /** Quiet hours start time in minutes since midnight (default 22:00). */
    var quietHoursStartMinute by preference(
        IntPreferenceItem(prefs, KEY_QUIET_HOURS_START_MINUTE, 22 * 60)
    )

    /** Quiet hours end time in minutes since midnight (default 07:00). */
    var quietHoursEndMinute by preference(
        IntPreferenceItem(prefs, KEY_QUIET_HOURS_END_MINUTE, 7 * 60)
    )

    /** Optional daily reminder cap; 0 disables the cap (off by default). */
    var dailyReminderCap by preference(
        IntPreferenceItem(prefs, KEY_DAILY_REMINDER_CAP, 0)
    )

    /** The date format for displaying dates throughout the app. */
    var dateFormat by preference(
        EnumPreferenceItem(prefs, KEY_DATE_FORMAT, AppDateFormat.SYSTEM, AppDateFormat::class.java)
    )

    /** The time format for displaying times throughout the app. */
    var timeFormat by preference(
        EnumPreferenceItem(prefs, KEY_TIME_FORMAT, AppTimeFormat.SYSTEM, AppTimeFormat::class.java)
    )

    /** The custom date format pattern. */
    var customDateFormat by preference(StringPreferenceItem(prefs, KEY_CUSTOM_DATE_FORMAT, "MMM d, yyyy"))

    /** The persistable URI of the directory where auto-exports are saved. */
    var autoExportUri by preference(StringPreferenceItem(prefs, KEY_AUTO_EXPORT_URI, null))

    /** The interval at which auto-exports should occur. */
    var autoRepeatFrequency by preference(
        EnumPreferenceItem(prefs, KEY_AUTO_EXPORT_INTERVAL, RepeatFrequency.DAILY, RepeatFrequency::class.java)
    )

    /** Whether auto-exports should be encrypted. */
    var autoExportEncrypted by preference(BooleanPreferenceItem(prefs, KEY_AUTO_EXPORT_ENCRYPTED, false))

    /** The maximum number of auto-exports to keep. 0 means unlimited. */
    var autoExportMaxCount by preference(LongPreferenceItem(prefs, KEY_AUTO_EXPORT_MAX_COUNT, 10L))

    /** The password used for auto-export encryption. */
    var autoExportPassword by preference(StringPreferenceItem(prefs, KEY_AUTO_EXPORT_PASSWORD, null))

    /** Whether haptic feedback (vibration) is enabled for user interactions. */
    var hapticFeedbackEnabled by preference(BooleanPreferenceItem(prefs, KEY_HAPTIC_FEEDBACK, true))

    /** Whether the screen should stay on while the app is in use. */
    var keepScreenOn by preference(BooleanPreferenceItem(prefs, KEY_KEEP_SCREEN_ON, BuildConfig.DEBUG))

    /** Whether developer mode is enabled, revealing hidden settings. */
    var devModeEnabled by preference(BooleanPreferenceItem(prefs, KEY_DEV_MODE_ENABLED, BuildConfig.DEBUG))

    /** Whether to show a warning before opening external links. */
    var externalLinkWarningEnabled by preference(BooleanPreferenceItem(prefs, KEY_EXTERNAL_LINK_WARNING, true))

    /** Whether to trim sent messages by default. */
    var trimMessagesEnabled by preference(BooleanPreferenceItem(prefs, KEY_TRIM_MESSAGES, false))

    /** Whether to show a preview of the first link in a message. */
    var linkPreviewEnabled by preference(BooleanPreferenceItem(prefs, KEY_LINK_PREVIEW_ENABLED, false))

    /** Whether the keyboard's enter key should trigger a send action instead of a new line. */
    var sendWithEnter by preference(BooleanPreferenceItem(prefs, KEY_SEND_WITH_ENTER, false))

    /** Whether to remove metadata from sent images. */
    var removeImageMetadataEnabled by preference(BooleanPreferenceItem(prefs, KEY_REMOVE_IMAGE_METADATA, false))

    /** The compression level for sent images. */
    var imageCompressionLevel by preference(
        EnumPreferenceItem(
            prefs,
            KEY_IMAGE_COMPRESSION_LEVEL,
            ImageCompressionLevel.ORIGINAL,
            ImageCompressionLevel::class.java
        )
    )

    /** Whether to use smart pointing for image paths instead of duplicating them. */
    var smartImagePointingEnabled by preference(BooleanPreferenceItem(prefs, KEY_SMART_IMAGE_POINTING, false))

    /** Whether the hashtags bar is shown at the top of the messages list. */
    var showTagsBar by preference(BooleanPreferenceItem(prefs, KEY_SHOW_TAGS_BAR, true))

    /** Whether the context menu on long click in messages list is disabled. */
    var disableContextMenuOnLongClick by preference(BooleanPreferenceItem(prefs, KEY_DISABLE_CONTEXT_MENU, false))

    /** Whether the swipe-to-action hint has been shown. */
    var swipeHintShown by preference(BooleanPreferenceItem(prefs, KEY_SWIPE_HINT_SHOWN, false))

    /** Whether it's the first time the app is being launched. */
    var firstLaunch by preference(BooleanPreferenceItem(prefs, KEY_FIRST_LAUNCH, true))

    /** The last version of the app for which the changelog was seen. */
    var lastSeenChangelogVersion by preference(StringPreferenceItem(prefs, KEY_LAST_SEEN_CHANGELOG_VERSION, ""))

    /** JSON-serialized map of per-space preferences (pin state & reminder defaults). */
    var spaceSettingsJson by preference(StringPreferenceItem(prefs, KEY_SPACE_SETTINGS_JSON, "{}"))

    private val _spaceSettingsFlow = MutableStateFlow(spaceSettingsJson ?: "{}")

    /** Reactive stream of the JSON-serialized per-space settings map. */
    val spaceSettingsFlow: StateFlow<String> = _spaceSettingsFlow.asStateFlow()

    /** JSON-serialized map of itemId -> list of reaction keys. */
    var itemReactionsJson by preference(StringPreferenceItem(prefs, KEY_ITEM_REACTIONS_JSON, "{}"))

    private val _itemReactionsFlow = MutableStateFlow(itemReactionsJson ?: "{}")

    /** Reactive stream of the JSON-serialized item reactions map. */
    val itemReactionsFlow: StateFlow<String> = _itemReactionsFlow.asStateFlow()

    // --- Initialization Logic and Listeners ---

    private val internalListener = SharedPreferences.OnSharedPreferenceChangeListener { p, key ->
        if (key == null) {
            refreshAll()
        } else {
            registry[key]?.refresh()
        }
        if (key == null || key == KEY_SPACE_SETTINGS_JSON) {
            _spaceSettingsFlow.value = spaceSettingsJson ?: "{}"
        }
        if (key == null || key == KEY_ITEM_REACTIONS_JSON) {
            _itemReactionsFlow.value = itemReactionsJson ?: "{}"
        }
        listener?.onSharedPreferenceChanged(p, key)
    }

    private var listener: SharedPreferences.OnSharedPreferenceChangeListener? = null

    init {
        prefs.registerOnSharedPreferenceChangeListener(internalListener)
    }

    private fun refreshAll() {
        registry.values.forEach { it.refresh() }
    }

    companion object {
        const val PREFS_NAME = "iremindme_settings"
        internal const val LEGACY_PREFS_NAME = "backtalk_settings"

        @Suppress("UNCHECKED_CAST")
        private fun migrateLegacyPreferencesIfNeeded(context: Context, target: SharedPreferences) {
            if (target.all.isNotEmpty()) return
            val legacy = context.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
            val legacyEntries = legacy.all
            if (legacyEntries.isEmpty()) return
            target.edit {
                legacyEntries.forEach { (key, value) ->
                    when (value) {
                        is Boolean -> putBoolean(key, value)
                        is Int -> putInt(key, value)
                        is Long -> putLong(key, value)
                        is Float -> putFloat(key, value)
                        is String -> putString(key, value)
                        is Set<*> -> putStringSet(key, value.filterIsInstance<String>().toSet())
                    }
                }
            }
        }

        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_AMOLED_MODE = "amoled_mode"
        const val KEY_DYNAMIC_COLOR = "dynamic_color"
        const val KEY_LOCK_ENABLED = "lock_enabled"
        const val KEY_LOCK_ON_SCREEN_OFF = "lock_on_screen_off"
        const val KEY_LOCK_TIMEOUT_MILLIS = "lock_timeout_millis"
        const val KEY_SECURE_SCREEN = "secure_screen"
        const val KEY_AUTO_UPDATE = "auto_update"
        const val KEY_AUTO_EXPORT_ENABLED = "auto_export_enabled"
        const val KEY_REMINDERS_ENABLED = "reminders_enabled"
        const val KEY_REMINDER_INTERVAL = "reminder_interval"
        const val KEY_NEUTRAL_REMINDER_PREVIEWS = "neutral_reminder_previews"
        const val KEY_QUIET_HOURS_ENABLED = "quiet_hours_enabled"
        const val KEY_QUIET_HOURS_START_MINUTE = "quiet_hours_start_minute"
        const val KEY_QUIET_HOURS_END_MINUTE = "quiet_hours_end_minute"
        const val KEY_DAILY_REMINDER_CAP = "daily_reminder_cap"
        const val KEY_DATE_FORMAT = "date_format"
        const val KEY_TIME_FORMAT = "time_format"
        const val KEY_CUSTOM_DATE_FORMAT = "custom_date_format"
        const val KEY_AUTO_EXPORT_URI = "auto_export_uri"
        const val KEY_AUTO_EXPORT_INTERVAL = "auto_export_interval"
        const val KEY_AUTO_EXPORT_ENCRYPTED = "auto_export_encrypted"
        const val KEY_AUTO_EXPORT_MAX_COUNT = "auto_export_max_count"
        const val KEY_AUTO_EXPORT_PASSWORD = "auto_export_password"
        const val KEY_HAPTIC_FEEDBACK = "haptic_feedback"
        const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
        const val KEY_DEV_MODE_ENABLED = "dev_mode_enabled"
        const val KEY_EXTERNAL_LINK_WARNING = "external_link_warning"
        const val KEY_TRIM_MESSAGES = "trim_messages"
        const val KEY_LINK_PREVIEW_ENABLED = "link_preview_enabled"
        const val KEY_SEND_WITH_ENTER = "send_with_enter"
        const val KEY_REMOVE_IMAGE_METADATA = "remove_image_metadata"
        const val KEY_IMAGE_COMPRESSION_LEVEL = "image_compression_level"
        const val KEY_SMART_IMAGE_POINTING = "smart_image_pointing"
        const val KEY_SHOW_TAGS_BAR = "show_tags_bar"
        const val KEY_DISABLE_CONTEXT_MENU = "disable_context_menu"
        const val KEY_SWIPE_HINT_SHOWN = "swipe_hint_shown"
        const val KEY_FIRST_LAUNCH = "first_launch"
        const val KEY_LAST_SEEN_CHANGELOG_VERSION = "last_seen_changelog_version"
        const val KEY_SPACE_SETTINGS_JSON = "space_settings_json"
        const val KEY_ITEM_REACTIONS_JSON = "item_reactions_json"
    }

    fun getExportablePreferences(): Map<String, String> {
        // KEY_AUTO_EXPORT_PASSWORD must never leave the device: it is the key that unlocks the
        // encrypted backups this very file is written into.
        val excludedKeys = setOf(
            KEY_AUTO_EXPORT_URI,
            KEY_AUTO_EXPORT_PASSWORD,
            KEY_FIRST_LAUNCH
        )
        return registry.filter { it.key !in excludedKeys }
            .mapValues { it.value.serialize() ?: "" }
    }

    fun importPreferences(data: Map<String, String>) {
        data.forEach { (key, value) ->
            registry[key]?.deserialize(value)
        }
        _spaceSettingsFlow.value = spaceSettingsJson ?: "{}"
        _itemReactionsFlow.value = itemReactionsJson ?: "{}"
    }

    fun clearAll() {
        prefs.edit { clear() }
        refreshAll()
        _spaceSettingsFlow.value = spaceSettingsJson ?: "{}"
        _itemReactionsFlow.value = itemReactionsJson ?: "{}"
    }
}