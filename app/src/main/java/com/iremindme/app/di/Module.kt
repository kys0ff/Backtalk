package com.iremindme.app.di

import androidx.room.Room
import com.iremindme.app.common.lock.AppLockManager
import com.iremindme.app.common.manager.AlarmScheduler
import com.iremindme.app.common.pref.AppPreferences
import com.iremindme.app.common.registry.CaptionWordsRegistry
import com.iremindme.app.data.local.dao.AttachmentDao
import com.iremindme.app.data.local.dao.BackupManifestDao
import com.iremindme.app.data.local.dao.DraftDao
import com.iremindme.app.data.local.dao.InformationItemDao
import com.iremindme.app.data.local.dao.ItemTagDao
import com.iremindme.app.data.local.dao.MessagesDao
import com.iremindme.app.data.local.dao.NoteContentDao
import com.iremindme.app.data.local.dao.ReminderPolicyDao
import com.iremindme.app.data.local.dao.ReviewEventDao
import com.iremindme.app.data.local.dao.ScheduledMessagesDao
import com.iremindme.app.data.local.dao.SpaceDao
import com.iremindme.app.data.local.dao.SyncStateDao
import com.iremindme.app.data.local.dao.TagDao
import com.iremindme.app.data.local.database.MessagesDatabase
import com.iremindme.app.data.local.migrations.MIGRATION_1_2
import com.iremindme.app.data.local.migrations.MIGRATION_2_3
import com.iremindme.app.data.local.migrations.MIGRATION_3_4
import com.iremindme.app.data.local.migrations.MIGRATION_4_5
import com.iremindme.app.data.local.migrations.MIGRATION_5_6
import com.iremindme.app.data.local.migrations.MIGRATION_6_7
import com.iremindme.app.data.local.migrations.MIGRATION_7_8
import com.iremindme.app.data.local.migrations.MIGRATION_8_9
import com.iremindme.app.data.local.migrations.MIGRATION_9_10
import com.iremindme.app.data.local.migrations.MIGRATION_10_11
import com.iremindme.app.data.repository.AttachmentStorageRepositoryImpl
import com.iremindme.app.data.repository.BackupRepositoryImpl
import com.iremindme.app.data.repository.ChangelogRepositoryImpl
import com.iremindme.app.data.repository.DraftRepositoryImpl
import com.iremindme.app.data.repository.InformationItemRepositoryImpl
import com.iremindme.app.data.repository.MediaRepositoryImpl
import com.iremindme.app.data.repository.MessagesRepositoryImpl
import com.iremindme.app.data.repository.SpaceRepositoryImpl
import com.iremindme.app.data.share.ShareIntentParser
import com.iremindme.app.domain.repository.AttachmentStorageRepository
import com.iremindme.app.domain.repository.BackupRepository
import com.iremindme.app.domain.repository.ChangelogRepository
import com.iremindme.app.domain.repository.DraftRepository
import com.iremindme.app.domain.repository.InformationItemRepository
import com.iremindme.app.domain.repository.MediaRepository
import com.iremindme.app.domain.repository.MessagesRepository
import com.iremindme.app.domain.repository.SpaceRepository
import com.iremindme.app.domain.use_case.CancelScheduledMessage
import com.iremindme.app.domain.use_case.CaptureUseCases
import com.iremindme.app.domain.use_case.CheckAppUpdate
import com.iremindme.app.domain.use_case.CopyMessagesByIds
import com.iremindme.app.domain.use_case.DeleteMessageById
import com.iremindme.app.domain.use_case.ExportBackup
import com.iremindme.app.domain.use_case.GetAllMessages
import com.iremindme.app.domain.use_case.GetAllScheduledMessages
import com.iremindme.app.domain.use_case.GetMessageById
import com.iremindme.app.domain.use_case.ImportBackup
import com.iremindme.app.domain.use_case.InsertMessage
import com.iremindme.app.domain.use_case.OrganizationUseCases
import com.iremindme.app.domain.use_case.RemoveImageFromMessage
import com.iremindme.app.domain.use_case.RemoveImagesFromMessage
import com.iremindme.app.domain.use_case.ScheduleMessageUseCase
import com.iremindme.app.domain.use_case.SpaceUseCases
import com.iremindme.app.domain.use_case.TogglePinMessage
import com.iremindme.app.domain.use_case.WipeAppData
import com.iremindme.app.domain.use_case_bundle.BackupUseCases
import com.iremindme.app.domain.use_case_bundle.MessagesUseCases
import com.iremindme.app.presentation.viewmodel.ChangelogViewModel
import com.iremindme.app.presentation.viewmodel.InputBarViewModel
import com.iremindme.app.presentation.viewmodel.LibraryViewModel
import com.iremindme.app.presentation.viewmodel.MainViewModel
import com.iremindme.app.presentation.viewmodel.MediaPickerViewModel
import com.iremindme.app.presentation.viewmodel.MessagesViewModel
import com.iremindme.app.presentation.viewmodel.NoteEditorViewModel
import com.iremindme.app.presentation.viewmodel.OnboardingViewModel
import com.iremindme.app.presentation.viewmodel.RemindersViewModel
import com.iremindme.app.presentation.viewmodel.ReviewViewModel
import com.iremindme.app.presentation.viewmodel.SettingsViewModel
import com.iremindme.app.presentation.viewmodel.ShareCaptureViewModel
import com.iremindme.app.presentation.viewmodel.SharedMediaViewModel
import com.iremindme.app.presentation.viewmodel.SpaceTimelineViewModel
import com.iremindme.app.presentation.viewmodel.SpacesViewModel
import com.iremindme.app.presentation.viewmodel.StatisticsViewModel
import com.iremindme.app.util.AudioPlayer
import com.iremindme.app.util.DateFormatter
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
}

/**
 * Configures database-related dependencies.
 *
 * Provides a single instance of [MessagesDatabase] and its associated DAOs.
 * Handles Room database creation, seeding, and migration configurations.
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
                MIGRATION_7_8,
                MIGRATION_8_9,
                MIGRATION_9_10,
                MIGRATION_10_11
            )
            .addCallback(MessagesDatabase.seedCallback())
            .build()
    }

    single<MessagesDao> { get<MessagesDatabase>().messagesDao() }
    single<ScheduledMessagesDao> { get<MessagesDatabase>().scheduledMessagesDao() }
    single<SpaceDao> { get<MessagesDatabase>().spaceDao() }
    single<InformationItemDao> { get<MessagesDatabase>().informationItemDao() }
    single<NoteContentDao> { get<MessagesDatabase>().noteContentDao() }
    single<AttachmentDao> { get<MessagesDatabase>().attachmentDao() }
    single<TagDao> { get<MessagesDatabase>().tagDao() }
    single<ItemTagDao> { get<MessagesDatabase>().itemTagDao() }
    single<ReminderPolicyDao> { get<MessagesDatabase>().reminderPolicyDao() }
    single<ReviewEventDao> { get<MessagesDatabase>().reviewEventDao() }
    single<DraftDao> { get<MessagesDatabase>().draftDao() }
    single<BackupManifestDao> { get<MessagesDatabase>().backupManifestDao() }
    single<SyncStateDao> { get<MessagesDatabase>().syncStateDao() }
    single<com.iremindme.app.data.local.dao.CapturedMessageDao> { get<MessagesDatabase>().capturedMessageDao() }
}

/**
 * Configures repository dependencies.
 *
 * Provides the [MessagesRepository] implementation used by the domain layer.
 */
private fun Module.repositoryModule() {
    single<MessagesRepository> { MessagesRepositoryImpl(get(), get()) }
    single<BackupRepository> { BackupRepositoryImpl(get()) }
    single<ChangelogRepository> { ChangelogRepositoryImpl(androidContext()) }
    single<MediaRepository> { MediaRepositoryImpl(androidContext()) }
    single<SpaceRepository> { SpaceRepositoryImpl(get(), get(), get(), get(), get(), get()) }
    single<AttachmentStorageRepository> {
        AttachmentStorageRepositoryImpl(androidContext(), get(), get(), get(), get())
    }
    single<DraftRepository> { DraftRepositoryImpl(get(), get()) }
    single<InformationItemRepository> {
        InformationItemRepositoryImpl(get(), get(), get(), get(), get(), get(), get(), get(), get(), get())
    }
    single { ShareIntentParser(androidContext()) }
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
    single {
        WipeAppData(
            context = androidContext(),
            messagesDao = get(),
            scheduledMessagesDao = get(),
            alarmScheduler = get(),
            preferences = get(),
            database = get(),
            reminderPolicyDao = get()
        )
    }
    single { SpaceUseCases(get()) }
    single { CaptureUseCases(get(), get(), get()) }
    single { OrganizationUseCases(get()) }
    single { ExportBackup(get(), get(), get()) }
    single { ImportBackup(get(), get(), get(), get()) }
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
    viewModel { OnboardingViewModel(androidApplication(), get(), get()) }
    viewModel { StatisticsViewModel(get(), androidApplication()) }
    viewModel { RemindersViewModel(get()) }
    viewModel { ReviewViewModel(get(), get(), get()) }
    viewModel { ChangelogViewModel(get()) }
    viewModel { SharedMediaViewModel(get(), get()) }
    viewModel { MediaPickerViewModel(get(), get()) }
    viewModel { SpacesViewModel(androidApplication(), get(), get(), get()) }
    viewModel { LibraryViewModel(get(), get()) }
    viewModel { SpaceTimelineViewModel(it.get(), androidApplication(), get(), get(), get(), get()) }
    viewModel { NoteEditorViewModel(it.get(), get(), get()) }
    viewModel { ShareCaptureViewModel(get(), get()) }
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
    single { AppPreferences(get()) }
    single { DateFormatter(get(), get()) }
    single { AppLockManager(androidContext(), get()) }
    single { AlarmScheduler(get()) }
}
