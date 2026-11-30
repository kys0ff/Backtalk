package off.kys.backtalk.di

import androidx.room.Room
import off.kys.backtalk.common.lock.AppLockManager
import off.kys.backtalk.common.manager.AlarmScheduler
import off.kys.backtalk.common.pref.BacktalkPreferences
import off.kys.backtalk.common.registry.CaptionWordsRegistry
import off.kys.backtalk.data.local.dao.MessagesDao
import off.kys.backtalk.data.local.dao.ScheduledMessagesDao
import off.kys.backtalk.data.local.database.MessagesDatabase
import off.kys.backtalk.data.local.migrations.MIGRATION_1_2
import off.kys.backtalk.data.local.migrations.MIGRATION_2_3
import off.kys.backtalk.data.local.migrations.MIGRATION_3_4
import off.kys.backtalk.data.local.migrations.MIGRATION_4_5
import off.kys.backtalk.data.local.migrations.MIGRATION_5_6
import off.kys.backtalk.data.local.migrations.MIGRATION_6_7
import off.kys.backtalk.data.local.migrations.MIGRATION_7_8
import off.kys.backtalk.data.repository.BackupRepositoryImpl
import off.kys.backtalk.data.repository.ChangelogRepositoryImpl
import off.kys.backtalk.data.repository.MediaRepositoryImpl
import off.kys.backtalk.data.repository.MessagesRepositoryImpl
import off.kys.backtalk.data.repository.SyncRepositoryImpl
import off.kys.backtalk.domain.repository.BackupRepository
import off.kys.backtalk.domain.repository.ChangelogRepository
import off.kys.backtalk.domain.repository.MediaRepository
import off.kys.backtalk.domain.repository.MessagesRepository
import off.kys.backtalk.domain.repository.SyncRepository
import off.kys.backtalk.plugin.api.ApiLimits
import off.kys.backtalk.plugin.engine.LuaRuntimeFactory
import off.kys.backtalk.plugin.registry.AndroidPluginSourceReader
import off.kys.backtalk.plugin.registry.PluginImporter
import off.kys.backtalk.plugin.registry.PluginManifestIndexer
import off.kys.backtalk.plugin.registry.PluginManifestStore
import off.kys.backtalk.plugin.registry.PluginOptionStore
import off.kys.backtalk.plugin.registry.PluginRepository
import off.kys.backtalk.plugin.registry.PluginSourceReader
import off.kys.backtalk.domain.use_case.CancelScheduledMessage
import off.kys.backtalk.domain.use_case.CheckAppUpdate
import off.kys.backtalk.domain.use_case.CopyMessagesByIds
import off.kys.backtalk.domain.use_case.DeleteMessageById
import off.kys.backtalk.domain.use_case.ExportBackup
import off.kys.backtalk.domain.use_case.GetAllMessages
import off.kys.backtalk.domain.use_case.GetAllScheduledMessages
import off.kys.backtalk.domain.use_case.GetMessageById
import off.kys.backtalk.domain.use_case.ImportBackup
import off.kys.backtalk.domain.use_case.InsertMessage
import off.kys.backtalk.domain.use_case.RemoveImageFromMessage
import off.kys.backtalk.domain.use_case.RemoveImagesFromMessage
import off.kys.backtalk.domain.use_case.ScheduleMessageUseCase
import off.kys.backtalk.domain.use_case.SyncData
import off.kys.backtalk.domain.use_case.TogglePinMessage
import off.kys.backtalk.domain.use_case.WipeAppData
import off.kys.backtalk.domain.use_case_bundle.BackupUseCases
import off.kys.backtalk.domain.use_case_bundle.MessagesUseCases
import off.kys.backtalk.presentation.viewmodel.ChangelogViewModel
import off.kys.backtalk.presentation.viewmodel.InputBarViewModel
import off.kys.backtalk.presentation.viewmodel.MainViewModel
import off.kys.backtalk.presentation.viewmodel.MediaPickerViewModel
import off.kys.backtalk.presentation.viewmodel.MessagesViewModel
import off.kys.backtalk.presentation.viewmodel.OnboardingViewModel
import off.kys.backtalk.presentation.viewmodel.PluginOptionsViewModel
import off.kys.backtalk.presentation.viewmodel.RemindersViewModel
import off.kys.backtalk.presentation.viewmodel.SettingsViewModel
import off.kys.backtalk.presentation.viewmodel.SharedMediaViewModel
import off.kys.backtalk.presentation.screen.viewmode.components.PluginGlyphWarmer
import off.kys.backtalk.presentation.viewmodel.PluginsViewModel
import off.kys.backtalk.presentation.viewmodel.StatisticsViewModel
import off.kys.backtalk.presentation.viewmodel.ViewModeViewModel
import off.kys.backtalk.presentation.viewmodel.SyncViewModel
import off.kys.backtalk.sync.NsdHelper
import off.kys.backtalk.sync.SyncSocketManager
import off.kys.backtalk.util.AudioPlayer
import off.kys.backtalk.util.DateFormatter
import org.koin.android.ext.koin.androidApplication
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/**
 * Main Koin module for the application.
 *
 * This module aggregates all submodules required for dependency injection
 * across the app, including database, repositories, use cases, view models,
 * and system-level components.
 */
val appModule = module {
    databaseModule()
    repositoryModule()
    useCaseModule()
    viewModelModule()
    systemModule()
    pluginModule()
}

/**
 * Configures database-related dependencies.
 *
 * Provides a single instance of [MessagesDatabase] and its associated [MessagesDao].
 * Handles Room database creation and migration configurations.
 */
private fun Module.databaseModule() {
    single {
        @Suppress("SpellCheckingInspection")
        Room.databaseBuilder(
            androidContext(),
            MessagesDatabase::class.java,
            "msgs_db"
        )
            .addMigrations(
                MIGRATION_1_2,
                MIGRATION_2_3,
                MIGRATION_3_4,
                MIGRATION_4_5,
                MIGRATION_5_6,
                MIGRATION_6_7,
                MIGRATION_7_8
            )
            .build()
    }

    single<MessagesDao> { get<MessagesDatabase>().messagesDao() }
    single<ScheduledMessagesDao> { get<MessagesDatabase>().scheduledMessagesDao() }
}

/**
 * Configures repository dependencies.
 *
 * Provides the [MessagesRepository] implementation used by the domain layer.
 */
private fun Module.repositoryModule() {
    single<MessagesRepository> { MessagesRepositoryImpl(get(), get()) }
    single<BackupRepository> { BackupRepositoryImpl(get()) }
    single<SyncRepository> { SyncRepositoryImpl(get(), get(), get(), get(), get()) }
    single<ChangelogRepository> { ChangelogRepositoryImpl(androidContext()) }
    single<MediaRepository> { MediaRepositoryImpl(androidContext()) }
}

/**
 * Configures use case dependencies.
 *
 * Provides individual business logic use cases and a [MessagesUseCases]
 * wrapper class for simplified injection into ViewModels.
 */
private fun Module.useCaseModule() {
    single { GetAllMessages(get()) }
    single { GetMessageById(get()) }
    single { InsertMessage(get()) }
    single { DeleteMessageById(get()) }
    single { CopyMessagesByIds(get(), get()) }
    single { ScheduleMessageUseCase(get(), get()) }
    single { TogglePinMessage(get()) }
    single { RemoveImageFromMessage(get()) }
    single { RemoveImagesFromMessage(get()) }
    single { GetAllScheduledMessages(get()) }
    single { CancelScheduledMessage(get(), get()) }
    single { CheckAppUpdate() }
    single { WipeAppData(androidContext(), get(), get(), get(), get(), get()) }
    single { ExportBackup(get(), get(), get()) }
    single { ImportBackup(get(), get(), get(), get()) }
    single { SyncData(get()) }
    single {
        MessagesUseCases(
            getAllMessages = get(),
            getMessageById = get(),
            insertMessage = get(),
            deleteMessageById = get(),
            copyMessagesByIds = get(),
            scheduleMessage = get(),
            getAllScheduledMessages = get(),
            cancelScheduledMessage = get(),
            togglePinMessage = get(),
            removeImageFromMessage = get(),
            removeImagesFromMessage = get()
        )
    }
    single {
        BackupUseCases(
            exportBackup = get(),
            importBackup = get(),
            backupRepository = get()
        )
    }
}

/**
 * Configures ViewModel dependencies.
 *
 * Registers ViewModels for injection into UI components, ensuring they are
 * scoped correctly to their respective lifecycles.
 */
private fun Module.viewModelModule() {
    viewModel { MainViewModel(get(), get(), get()) }
    viewModel { MessagesViewModel(get(), get(), androidApplication()) }
    viewModel { SettingsViewModel(androidApplication(), get(), get(), get()) }
    viewModel { SyncViewModel(get()) }
    viewModel { OnboardingViewModel(androidApplication(), get(), get()) }
    viewModel { StatisticsViewModel(get(), androidApplication()) }
    viewModel { PluginsViewModel(androidApplication(), get(), get(), get()) }
    viewModel {
        PluginOptionsViewModel(
            pluginId = it.get(),
            plugins = get(),
            store = get()
        )
    }
    viewModel {
        ViewModeViewModel(
            pluginId = it.get(),
            focusId = it.get<String>().takeIf(String::isNotEmpty),
            useCases = get(),
            plugins = get(),
            store = get(),
            glyphs = get(),
            limits = get()
        )
    }
    viewModel { RemindersViewModel(get()) }
    viewModel { ChangelogViewModel(get()) }
    viewModel { SharedMediaViewModel(get(), get()) }
    viewModel { MediaPickerViewModel(get(), get()) }
    viewModel {
        InputBarViewModel(
            application = androidApplication(),
            preferences = get(),
            audioPlayer = get(),
            onMessageSend = it.get(),
            onVoiceSend = it.get(),
            onMessageSchedule = it.get(),
            onSharedImageSendAction = it.get(),
            onAttachClickAction = it.get(),
            onCancelReplyAction = it.get(),
            onCancelEditAction = it.get()
        )
    }
}

/**
 * Configures system-level dependencies.
 *
 * Provides utilities for handling app preferences, vibration, and other
 * low-level Android system interactions.
 */
private fun Module.systemModule() {
    singleOf(::CaptionWordsRegistry)
    single { AudioPlayer() }
    single { BacktalkPreferences(get()) }
    single { DateFormatter(get(), get()) }
    single { AppLockManager(androidContext(), get()) }
    single { AlarmScheduler(get()) }
    single { NsdHelper(get()) }
    single { SyncSocketManager() }
}

/**
 * Configures the Lua view-mode plugin engine.
 *
 * Every entry here is a factory or a lazily used registry: no plugin source is read and no LuaJ
 * runtime is created until a view mode screen or the plugin list asks for one.
 */
private fun Module.pluginModule() {
    single<PluginSourceReader> { AndroidPluginSourceReader(androidContext()) }
    single { ApiLimits() }
    single { LuaRuntimeFactory(get(), get()) }
    single { PluginManifestStore(get()) }
    single { PluginManifestIndexer(get(), get(), get()) }
    single { PluginOptionStore(get(), get()) }
    single { PluginRepository(get(), get(), get(), get()) }
    single { PluginGlyphWarmer(androidContext(), get()) }
    single {
        PluginImporter(
            sources = get(),
            factory = get(),
            repository = get()
        )
    }
}
