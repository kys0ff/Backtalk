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
import com.iremindme.app.data.local.dao.NoteContentDao
import com.iremindme.app.data.local.dao.ReminderPolicyDao
import com.iremindme.app.data.local.dao.ReviewEventDao
import com.iremindme.app.data.local.dao.SpaceDao
import com.iremindme.app.data.local.dao.SyncStateDao
import com.iremindme.app.data.local.dao.TagDao
import com.iremindme.app.data.local.attachments.AttachmentEncryptionCoordinator
import com.iremindme.app.data.local.attachments.AttachmentEncryptionStore
import com.iremindme.app.data.local.attachments.AttachmentFileStore
import com.iremindme.app.data.local.database.DatabaseEncryptionCoordinator
import com.iremindme.app.data.local.database.DatabaseKeyStore
import com.iremindme.app.data.local.database.MessagesDatabase
import com.iremindme.app.data.local.migrations.MessagesDatabaseMigrations
import com.iremindme.app.data.repository.AttachmentStorageRepositoryImpl
import com.iremindme.app.data.repository.BackupRepositoryImpl
import com.iremindme.app.data.repository.ChangelogRepositoryImpl
import com.iremindme.app.data.repository.DraftRepositoryImpl
import com.iremindme.app.data.repository.InformationItemRepositoryImpl
import com.iremindme.app.data.repository.MediaRepositoryImpl
import com.iremindme.app.data.repository.SpaceRepositoryImpl
import com.iremindme.app.data.share.ShareIntentParser
import com.iremindme.app.domain.repository.AttachmentStorageRepository
import com.iremindme.app.domain.repository.BackupRepository
import com.iremindme.app.domain.repository.ChangelogRepository
import com.iremindme.app.domain.repository.DraftRepository
import com.iremindme.app.domain.repository.InformationItemRepository
import com.iremindme.app.domain.repository.MediaRepository
import com.iremindme.app.domain.repository.SpaceRepository
import com.iremindme.app.domain.use_case.CaptureUseCases
import com.iremindme.app.domain.use_case.CheckAppUpdate
import com.iremindme.app.domain.use_case.ExportBackup
import com.iremindme.app.domain.use_case.ImportBackup
import com.iremindme.app.domain.use_case.OrganizationUseCases
import com.iremindme.app.domain.use_case.SpaceUseCases
import com.iremindme.app.domain.use_case.WipeAppData
import com.iremindme.app.domain.use_case_bundle.BackupUseCases
import com.iremindme.app.presentation.viewmodel.ChangelogViewModel
import com.iremindme.app.presentation.viewmodel.GoogleSyncViewModel
import com.iremindme.app.presentation.viewmodel.InputBarViewModel
import com.iremindme.app.presentation.viewmodel.LibraryViewModel
import com.iremindme.app.presentation.viewmodel.MainViewModel
import com.iremindme.app.presentation.viewmodel.MediaPickerViewModel
import com.iremindme.app.presentation.viewmodel.MessagesHubViewModel
import com.iremindme.app.presentation.viewmodel.NoteEditorViewModel
import com.iremindme.app.presentation.viewmodel.OnboardingViewModel
import com.iremindme.app.presentation.viewmodel.PastItemsViewModel
import com.iremindme.app.presentation.viewmodel.PaymentsViewModel
import com.iremindme.app.presentation.viewmodel.ReviewViewModel
import com.iremindme.app.presentation.viewmodel.SettingsViewModel
import com.iremindme.app.presentation.viewmodel.ShareCaptureViewModel
import com.iremindme.app.presentation.viewmodel.SpaceTimelineViewModel
import com.iremindme.app.presentation.viewmodel.SpacesViewModel
import com.iremindme.app.presentation.viewmodel.StatisticsViewModel
import com.iremindme.app.util.AudioPlayer
import com.iremindme.app.util.DateFormatter
import com.iremindme.app.App
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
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
    single { AttachmentFileStore(androidContext()) }
    single<AttachmentEncryptionStore> { get<AttachmentFileStore>() }
    single { AttachmentEncryptionCoordinator(androidContext(), get()) }

    single {
        (androidApplication() as App).databaseEncryptionCoordinator
    }

    single {
        @Suppress("SpellCheckingInspection")
        val databaseKey = runBlocking(Dispatchers.IO) {
            get<DatabaseEncryptionCoordinator>().awaitReady()
        }
        val passphrase = DatabaseKeyStore(androidContext()).sqlCipherPassphrase(databaseKey)
        databaseKey.fill(0)

        Room.databaseBuilder(
            androidContext(),
            MessagesDatabase::class.java,
            MessagesDatabase.DATABASE_NAME
        )
            .openHelperFactory(SupportOpenHelperFactory(passphrase))
            .addMigrations(
                *MessagesDatabaseMigrations.all
            )
            .addCallback(MessagesDatabase.seedCallback())
            .build()
    }

    single<SpaceDao> { get<MessagesDatabase>().spaceDao() }
    single<com.iremindme.app.data.local.dao.SpacePolicyDao> { get<MessagesDatabase>().spacePolicyDao() }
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
    single<com.iremindme.app.data.local.dao.MessageRuleDao> { get<MessagesDatabase>().messageRuleDao() }
    single<com.iremindme.app.data.local.dao.CommandRouteDao> { get<MessagesDatabase>().commandRouteDao() }
    single<com.iremindme.app.data.local.dao.RecurringPaymentDao> { get<MessagesDatabase>().recurringPaymentDao() }
    single<com.iremindme.app.data.local.dao.GoogleSyncDao> { get<MessagesDatabase>().googleSyncDao() }
}

/**
 * Configures repository dependencies for the vault domain layer.
 */
private fun Module.repositoryModule() {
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
 * Configures use case dependencies for the vault domain layer.
 */
private fun Module.useCaseModule() {
    single { CheckAppUpdate() }
    single {
        WipeAppData(
            context = androidContext(),
            alarmScheduler = get(),
            preferences = get(),
            database = get(),
            reminderPolicyDao = get()
        )
    }
    single { SpaceUseCases(get()) }
    single { CaptureUseCases(get(), get(), get()) }
    single { OrganizationUseCases(get()) }
    single {
        ExportBackup(
            spaceDao = get(),
            informationItemDao = get(),
            tagDao = get(),
            itemTagDao = get(),
            reminderPolicyDao = get(),
            reviewEventDao = get(),
            capturedMessageDao = get(),
            preferences = get(),
            backupRepository = get(),
            attachmentStorageRepository = get()
        )
    }
    single {
        ImportBackup(
            context = androidContext(),
            database = get(),
            spaceDao = get(),
            informationItemDao = get(),
            noteContentDao = get(),
            attachmentDao = get(),
            tagDao = get(),
            itemTagDao = get(),
            reminderPolicyDao = get(),
            reviewEventDao = get(),
            capturedMessageDao = get(),
            preferences = get(),
            backupRepository = get(),
            attachmentStorageRepository = get()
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
    viewModel { SettingsViewModel(androidApplication(), get(), get(), get()) }
    viewModel { OnboardingViewModel(androidApplication(), get(), get()) }
    viewModel { StatisticsViewModel(get(), get(), androidApplication()) }
    viewModel { ReviewViewModel(get(), get(), get(), spacePolicyDao = get(), informationItemDao = get()) }
    viewModel { ChangelogViewModel(get()) }
    viewModel { MediaPickerViewModel(get(), get()) }
    viewModel { SpacesViewModel(androidApplication(), get(), get(), get()) }
    viewModel { LibraryViewModel(get(), get(), capturedMessageDao = get()) }
    viewModel { SpaceTimelineViewModel(it.get(), androidApplication(), get(), get(), get(), get()) }
    viewModel { NoteEditorViewModel(it.get(), get(), get()) }
    viewModel { ShareCaptureViewModel(get(), get()) }
    viewModel {
        MessagesHubViewModel(
            application = androidApplication(),
            capturedMessageDao = get(),
            captureUseCases = get(),
            alarmScheduler = get(),
            messageRuleDao = get(),
            commandRouteDao = get(),
            informationItemDao = get()
        )
    }
    viewModel { PaymentsViewModel(get(), informationItemDao = get(), reminderPolicyDao = get()) }
    viewModel { PastItemsViewModel(get()) }
    viewModel { GoogleSyncViewModel(get(), get()) }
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
    single { AudioPlayer(androidContext()) }
    single { AppPreferences(get()) }
    single { DateFormatter(get(), get()) }
    single { AppLockManager(androidContext(), get()) }
    single { AlarmScheduler(get()) }
}
