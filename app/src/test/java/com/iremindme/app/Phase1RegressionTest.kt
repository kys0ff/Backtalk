package com.iremindme.app

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import com.iremindme.app.common.AppDateFormat
import com.iremindme.app.common.AppTimeFormat
import com.iremindme.app.common.RepeatFrequency
import com.iremindme.app.common.ThemeMode
import com.iremindme.app.common.lock.AppLockManager
import com.iremindme.app.common.manager.AlarmScheduler
import com.iremindme.app.common.pref.AppPreferences
import com.iremindme.app.common.registry.CaptionWordsRegistry
import com.iremindme.app.data.local.dao.AttachmentDao
import com.iremindme.app.data.local.dao.BackupManifestDao
import com.iremindme.app.data.local.dao.DraftDao
import com.iremindme.app.data.local.dao.InformationItemDao
import com.iremindme.app.data.local.dao.ItemTagDao
import com.iremindme.app.data.local.dao.NoteContentDao
import com.iremindme.app.data.local.dao.ReminderPolicyDao
import com.iremindme.app.data.local.dao.ReviewEventDao
import com.iremindme.app.data.local.dao.SpaceDao
import com.iremindme.app.data.local.dao.SyncStateDao
import com.iremindme.app.data.local.dao.TagDao
import com.iremindme.app.data.local.database.MessagesDatabase
import com.iremindme.app.data.local.migrations.MessagesDatabaseMigrations
import com.iremindme.app.di.appModule
import com.iremindme.app.domain.repository.BackupRepository
import com.iremindme.app.domain.repository.ChangelogRepository
import com.iremindme.app.domain.repository.MediaRepository
import com.iremindme.app.domain.use_case.CheckAppUpdate
import com.iremindme.app.domain.use_case.WipeAppData
import com.iremindme.app.domain.use_case_bundle.BackupUseCases
import com.iremindme.app.presentation.viewmodel.ChangelogViewModel
import com.iremindme.app.presentation.viewmodel.InputBarViewModel
import com.iremindme.app.presentation.viewmodel.MainViewModel
import com.iremindme.app.presentation.viewmodel.MediaPickerViewModel
import com.iremindme.app.presentation.viewmodel.OnboardingViewModel
import com.iremindme.app.presentation.viewmodel.SettingsViewModel
import com.iremindme.app.presentation.viewmodel.StatisticsViewModel
import com.iremindme.app.util.AudioPlayer
import com.iremindme.app.util.DateFormatter
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class Phase1RegressionTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var originalTimeZone: TimeZone
    private lateinit var originalLocale: Locale

    private val context: Application
        get() = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        originalTimeZone = TimeZone.getDefault()
        originalLocale = Locale.getDefault()
        Dispatchers.setMain(testDispatcher)
        stopKoin()
        context.getSharedPreferences("backtalk_settings", Context.MODE_PRIVATE)
            .edit(commit = true) { clear() }
        if (!WorkManager.isInitialized()) {
            WorkManager.initialize(context, Configuration.Builder().build())
        }
    }

    @After
    fun tearDown() {
        stopKoin()
        Dispatchers.resetMain()
        TimeZone.setDefault(originalTimeZone)
        Locale.setDefault(originalLocale)
    }

    @Test
    fun `DateFormatter formats accurately in negative and positive half-hour timezones`() {
        Locale.setDefault(Locale.US)
        val prefs = mockk<AppPreferences>(relaxed = true)
        every { prefs.dateFormat } returns AppDateFormat.YMD_DASH
        val formatter = DateFormatter(context, prefs)

        // 2024-06-02 11:00 UTC
        val juneMorningUtc = 1717326000000L
        // 2024-06-02 20:00 UTC (crosses midnight in Asia/Kolkata)
        val juneEveningUtc = 1717326000000L + (9L * 3600_000L)
        // 2024-01-15 12:00 UTC (NST UTC-03:30 in St. John's)
        val janNoonUtc = 1705320000000L

        // Positive half-hour offset: Asia/Kolkata (UTC+05:30)
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"))
        every { prefs.timeFormat } returns AppTimeFormat.TWENTY_FOUR_HOUR
        assertEquals("2024-06-02, 16:30", formatter.formatDateTime(juneMorningUtc))
        assertEquals("2024-06-03, 01:30", formatter.formatDateTime(juneEveningUtc))

        every { prefs.timeFormat } returns AppTimeFormat.TWELVE_HOUR
        assertEquals("4:30 PM", formatter.formatTime(juneMorningUtc))
        assertEquals("1:30 AM", formatter.formatTime(juneEveningUtc))

        // Negative half-hour offset: America/St_Johns (UTC-02:30 DST in June, UTC-03:30 in Jan)
        TimeZone.setDefault(TimeZone.getTimeZone("America/St_Johns"))
        every { prefs.timeFormat } returns AppTimeFormat.TWENTY_FOUR_HOUR
        assertEquals("2024-06-02, 08:30", formatter.formatDateTime(juneMorningUtc))
        assertEquals("2024-06-02, 17:30", formatter.formatDateTime(juneEveningUtc))
        assertEquals("2024-01-15, 08:30", formatter.formatDateTime(janNoonUtc))

        every { prefs.timeFormat } returns AppTimeFormat.TWELVE_HOUR
        assertEquals("8:30 AM", formatter.formatTime(juneMorningUtc))
        assertEquals("5:30 PM", formatter.formatTime(juneEveningUtc))
        assertEquals("8:30 AM", formatter.formatTime(janNoonUtc))
    }

    @Test
    fun `AppPreferences preserves legacy backtalk_settings keys, ignores removed keys, and falls back on unknown enums`() {
        val rawPrefs = context.getSharedPreferences("backtalk_settings", Context.MODE_PRIVATE)
        rawPrefs.edit(commit = true) {
            putString(AppPreferences.KEY_THEME_MODE, "UNKNOWN_FUTURE_THEME")
            putBoolean(AppPreferences.KEY_AMOLED_MODE, true)
            putString(AppPreferences.KEY_DATE_FORMAT, AppDateFormat.YMD_DASH.name)
            putString(AppPreferences.KEY_TIME_FORMAT, AppTimeFormat.TWENTY_FOUR_HOUR.name)
            putString(AppPreferences.KEY_CUSTOM_DATE_FORMAT, "dd MMM")
            putBoolean(AppPreferences.KEY_FIRST_LAUNCH, false)
            putBoolean(AppPreferences.KEY_REMINDERS_ENABLED, true)
            putString(AppPreferences.KEY_REMINDER_INTERVAL, RepeatFrequency.WEEKLY.name)
            putBoolean(AppPreferences.KEY_SHOW_TAGS_BAR, false)
            putLong(AppPreferences.KEY_AUTO_EXPORT_MAX_COUNT, 25L)
            putString(AppPreferences.KEY_AUTO_EXPORT_URI, "content://secret/tree")
            putString(AppPreferences.KEY_AUTO_EXPORT_PASSWORD, "top-secret")
            // Legacy Backtalk plugin & LAN sync keys that must not crash or leak into exports
            putBoolean("plugin_enabled", true)
            putString("paired_devices", "[{\"id\":\"legacy\"}]")
            putString("device_id", "legacy-device-123")
        }

        val appPrefs = AppPreferences(context)

        assertEquals(ThemeMode.AUTO, appPrefs.themeMode)
        assertTrue(appPrefs.amoledMode)
        assertEquals(AppDateFormat.YMD_DASH, appPrefs.dateFormat)
        assertEquals(AppTimeFormat.TWENTY_FOUR_HOUR, appPrefs.timeFormat)
        assertEquals("dd MMM", appPrefs.customDateFormat)
        assertFalse(appPrefs.firstLaunch)
        assertTrue(appPrefs.remindersEnabled)
        assertEquals(RepeatFrequency.WEEKLY, appPrefs.reminderInterval)
        assertFalse(appPrefs.showTagsBar)
        assertEquals(25L, appPrefs.autoExportMaxCount)

        val exported = appPrefs.getExportablePreferences()
        assertEquals("true", exported[AppPreferences.KEY_AMOLED_MODE])
        assertEquals("YMD_DASH", exported[AppPreferences.KEY_DATE_FORMAT])
        assertEquals("25", exported[AppPreferences.KEY_AUTO_EXPORT_MAX_COUNT])
        assertFalse(exported.containsKey(AppPreferences.KEY_AUTO_EXPORT_URI))
        assertFalse(exported.containsKey(AppPreferences.KEY_AUTO_EXPORT_PASSWORD))
        assertFalse(exported.containsKey(AppPreferences.KEY_FIRST_LAUNCH))
        assertFalse(exported.containsKey("plugin_enabled"))
        assertFalse(exported.containsKey("paired_devices"))
        assertFalse(exported.containsKey("device_id"))
    }

    @Test
    fun `Koin appModule resolves all Phase 1 singletons, DAOs, repositories, use cases, and ViewModels`() {
        val testDatabaseModule = module {
            single<MessagesDatabase> {
                Room.databaseBuilder(
                    context,
                    MessagesDatabase::class.java,
                    TEST_DATABASE_NAME
                )
                    .openHelperFactory(FrameworkSQLiteOpenHelperFactory())
                    .addMigrations(*MessagesDatabaseMigrations.all)
                    .addCallback(MessagesDatabase.seedCallback())
                    .allowMainThreadQueries()
                    .build()
            }
        }
        val koinApp = startKoin {
            allowOverride(true)
            androidContext(context)
            modules(appModule, testDatabaseModule)
        }
        val koin = koinApp.koin
        var database: MessagesDatabase? = null
        val createdViewModels = mutableListOf<androidx.lifecycle.ViewModel>()

        try {
            database = koin.get<MessagesDatabase>()
            assertNotNull(database)

            // Active vault DAOs
            assertNotNull(koin.get<SpaceDao>())
            assertNotNull(koin.get<InformationItemDao>())
            assertNotNull(koin.get<NoteContentDao>())
            assertNotNull(koin.get<AttachmentDao>())
            assertNotNull(koin.get<TagDao>())
            assertNotNull(koin.get<ItemTagDao>())
            assertNotNull(koin.get<ReminderPolicyDao>())
            assertNotNull(koin.get<ReviewEventDao>())
            assertNotNull(koin.get<DraftDao>())
            assertNotNull(koin.get<BackupManifestDao>())
            assertNotNull(koin.get<SyncStateDao>())

            // Repositories & UseCases
            assertNotNull(koin.get<BackupRepository>())
            assertNotNull(koin.get<ChangelogRepository>())
            assertNotNull(koin.get<MediaRepository>())
            assertNotNull(koin.get<BackupUseCases>())
            assertNotNull(koin.get<CheckAppUpdate>())
            assertNotNull(koin.get<WipeAppData>())

            // System singletons
            assertNotNull(koin.get<CaptionWordsRegistry>())
            assertNotNull(koin.get<AudioPlayer>())
            assertNotNull(koin.get<AppPreferences>())
            assertNotNull(koin.get<DateFormatter>())
            assertNotNull(koin.get<AppLockManager>())
            assertNotNull(koin.get<AlarmScheduler>())

            // Active ViewModels
            createdViewModels += koin.get<MainViewModel>()
            createdViewModels += koin.get<SettingsViewModel>()
            createdViewModels += koin.get<OnboardingViewModel>()
            createdViewModels += koin.get<StatisticsViewModel>()
            createdViewModels += koin.get<ChangelogViewModel>()
            createdViewModels += koin.get<MediaPickerViewModel>()
            createdViewModels += koin.get<InputBarViewModel> {
                parametersOf(
                    { _: String -> },
                    { _: String, _: Long, _: List<Float>, _: String -> },
                    { _: String, _: Long -> },
                    { _: List<String>, _: String -> },
                    {},
                    {},
                    {}
                )
            }
            assertEquals(7, createdViewModels.size)
        } finally {
            createdViewModels.forEach { it.viewModelScope.cancel() }
            database?.close()
            context.deleteDatabase(TEST_DATABASE_NAME)
        }
    }

    private companion object {
        const val TEST_DATABASE_NAME = "phase1_koin_test_database"
    }
}
