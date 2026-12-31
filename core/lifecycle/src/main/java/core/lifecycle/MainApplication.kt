package core.lifecycle

import android.app.Activity
import android.app.Application
import android.appwidget.AppWidgetHost
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.util.Log
import android.view.Window
import android.view.accessibility.AccessibilityManager
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import core.data.accessibility.ILockScreenSource
import core.data.accessibility.ILockScreenSourceImpl
import core.data.appearance.IAppearanceSettingsRepository
import core.data.appearance.IAppearanceSettingsRepositoryImpl
import core.data.apps.IAppRepository
import core.data.apps.IAppRepositoryImpl
import core.data.apps.ILastKnownAppStore
import core.data.apps.ILastKnownAppStoreImpl
import core.data.backup.IBackupFileReader
import core.data.backup.IBackupFileReaderImpl
import core.data.backup.IBackupFileWriter
import core.data.backup.IBackupFileWriterImpl
import core.data.backup.IBackupRepository
import core.data.backup.IBackupRepositoryImpl
import core.data.backup.IRestoreSetupSwapper
import core.data.backup.IRestoreSetupSwapperImpl
import core.data.backup.recoverInterruptedBackupRestore
import core.data.battery.IBatterySource
import core.data.battery.IBatterySourceImpl
import core.data.calendar.ICalendarEventSource
import core.data.calendar.ICalendarEventSourceImpl
import core.data.calendar.ICalendarPermissionGate
import core.data.calendar.ICalendarPermissionGateImpl
import core.data.cleanup.FloatingButtonActionCleanupRow
import core.data.cleanup.HeaderTapTargetCleanupRow
import core.data.cleanup.IStaleKeyCleanup
import core.data.cleanup.IStaleKeyCleanupImpl
import core.data.cleanup.IStoredKeyClassifier
import core.data.cleanup.IStoredKeyClassifierImpl
import core.data.cleanup.PopupOwnerCleanupRow
import core.data.cleanup.favoriteCleanupRow
import core.data.cleanup.launchCountCleanupRow
import core.data.cleanup.launchableCustomizationCleanupRow
import core.data.cleanup.popupItemCleanupRow
import core.data.cleanup.searchHistoryCleanupRow
import core.data.cleanup.standaloneShortcutCleanupRow
import core.data.cleanup.stoppedSuggestionCleanupRow
import core.data.favorites.IFavoritesRepository
import core.data.favorites.IFavoritesRepositoryImpl
import core.data.files.IDownloadsFileWriter
import core.data.files.IDownloadsFileWriterImpl
import core.data.files.IOpenedFileKindResolver
import core.data.files.IOpenedFileKindResolverImpl
import core.data.folders.IFolderRepository
import core.data.folders.IFolderRepositoryImpl
import core.data.fonts.IImportedFontImporter
import core.data.fonts.IImportedFontImporterImpl
import core.data.fonts.IImportedFontStore
import core.data.fonts.IImportedFontStoreImpl
import core.data.homerole.IHomeRoleSource
import core.data.homerole.IHomeRoleSourceImpl
import core.data.icons.IHomeIconCache
import core.data.icons.IHomeIconCacheImpl
import core.data.icons.IIconImageImporter
import core.data.icons.IIconImageImporterImpl
import core.data.icons.IIconImageStore
import core.data.icons.IIconImageStoreImpl
import core.data.icons.IIconPackSource
import core.data.icons.IIconPackSourceImpl
import core.data.icons.IIconRepository
import core.data.icons.IIconRepositoryImpl
import core.data.icons.IconFetcher
import core.data.icons.IconKeyer
import core.data.launchables.ILaunchableRepository
import core.data.launchables.ILaunchableRepositoryImpl
import core.data.launches.ILaunchCountRepository
import core.data.launches.ILaunchCountRepositoryImpl
import core.data.media.IMediaSessionSource
import core.data.media.IMediaSessionSourceImpl
import core.data.media.MediaArtworkFetcher
import core.data.media.MediaArtworkKeyer
import core.data.media.MediaArtworkStore
import core.data.notifications.INotificationActionHandler
import core.data.notifications.INotificationActionHandlerImpl
import core.data.notifications.INotificationListenerRelay
import core.data.notifications.INotificationListenerRelayImpl
import core.data.notifications.INotificationShade
import core.data.notifications.INotificationShadeImpl
import core.data.notifications.INotificationSource
import core.data.notifications.INotificationSourceImpl
import core.data.popups.IPopupRepository
import core.data.popups.IPopupRepositoryImpl
import core.data.prefs.IFloatingButtonSettingsRepository
import core.data.prefs.IFloatingButtonSettingsRepositoryImpl
import core.data.prefs.IFloatingButtonTargetResolver
import core.data.prefs.IFloatingButtonTargetResolverImpl
import core.data.prefs.IPreferencesRepository
import core.data.prefs.IPreferencesRepositoryImpl
import core.data.prefs.ISearchSettings
import core.data.prefs.ISearchSettingsImpl
import core.data.profiles.IPrivateSpaceLock
import core.data.profiles.IPrivateSpaceLockImpl
import core.data.profiles.IPrivateSpaceStatus
import core.data.profiles.IPrivateSpaceStatusImpl
import core.data.profiles.IProfileSource
import core.data.profiles.IProfileSourceImpl
import core.data.room.AppDatabase
import core.data.room.LastKnownAppDatabase
import core.data.room.buildAppDatabase
import core.data.room.dao.AppearanceSettingsDao
import core.data.room.dao.CustomIconPackDao
import core.data.room.dao.EventSettingsDao
import core.data.room.dao.FavoriteDao
import core.data.room.dao.FloatingButtonSettingsDao
import core.data.room.dao.FolderDao
import core.data.room.dao.HeaderSettingsDao
import core.data.room.dao.LastKnownAppDao
import core.data.room.dao.LaunchCountDao
import core.data.room.dao.LaunchableCustomizationDao
import core.data.room.dao.LaunchablePackCustomIconDao
import core.data.room.dao.MediaPlayerSettingsDao
import core.data.room.dao.PackIconDao
import core.data.room.dao.PendingAppWidgetDao
import core.data.room.dao.PopupDao
import core.data.room.dao.SearchHistoryDao
import core.data.room.dao.SettingsDao
import core.data.room.dao.ShortcutPlaceholderMarkDao
import core.data.room.dao.StandaloneShortcutDao
import core.data.room.dao.StoppedSuggestionDao
import core.data.room.dao.ThemeDao
import core.data.room.dao.WidgetAreaDao
import core.data.room.dao.WidgetAreaSettingsDao
import core.data.search.IContactSearchSource
import core.data.search.IContactSearchSourceImpl
import core.data.search.ISearchHistoryRepository
import core.data.search.ISearchHistoryRepositoryImpl
import core.data.search.ISearchProjectionSource
import core.data.search.ISearchProjectionSourceImpl
import core.data.search.IShortcutSearchSource
import core.data.search.IShortcutSearchSourceImpl
import core.data.search.IStoppedSuggestionRepository
import core.data.search.IStoppedSuggestionRepositoryImpl
import core.data.search.IWebSuggestionSource
import core.data.search.IWebSuggestionSourceImpl
import core.data.shortcuts.IFloatingButtonShortcutPinSource
import core.data.shortcuts.IFloatingButtonShortcutPinSourceImpl
import core.data.shortcuts.IPopupShortcutPinSource
import core.data.shortcuts.IPopupShortcutPinSourceImpl
import core.data.shortcuts.IShortcutListener
import core.data.shortcuts.IShortcutListenerImpl
import core.data.shortcuts.IShortcutPickerSource
import core.data.shortcuts.IShortcutPickerSourceImpl
import core.data.shortcuts.IShortcutPinCoordinator
import core.data.shortcuts.IShortcutPinCoordinatorImpl
import core.data.shortcuts.IShortcutSource
import core.data.shortcuts.IShortcutSourceImpl
import core.data.shortcuts.IStandaloneShortcutPinSource
import core.data.shortcuts.IStandaloneShortcutPinSourceImpl
import core.data.shortcuts.IStandaloneShortcutRepository
import core.data.shortcuts.IStandaloneShortcutRepositoryImpl
import core.data.shortcuts.IStandaloneShortcutSource
import core.data.shortcuts.IStandaloneShortcutSourceImpl
import core.data.themes.IReadyMadeThemeRepository
import core.data.themes.IReadyMadeThemeRepositoryImpl
import core.data.themes.IThemeExportRepository
import core.data.themes.IThemeExportRepositoryImpl
import core.data.themes.IThemeFileWriter
import core.data.themes.IThemeFileWriterImpl
import core.data.themes.IThemeImportRepository
import core.data.themes.IThemeImportRepositoryImpl
import core.data.themes.IThemePreviewSource
import core.data.themes.IThemePreviewSourceImpl
import core.data.themes.IThemeRepository
import core.data.themes.IThemeRepositoryImpl
import core.data.time.IClockSource
import core.data.time.IClockSourceImpl
import core.data.time.IDatePatternSource
import core.data.time.IDatePatternSourceImpl
import core.data.wallpapers.IThemeWallpaperStore
import core.data.wallpapers.IThemeWallpaperStoreImpl
import core.data.wallpapers.IWallpaperSource
import core.data.wallpapers.IWallpaperSourceImpl
import core.data.widgets.AppWidgetHostCallbacks
import core.data.widgets.IAppWidgetHostSource
import core.data.widgets.IAppWidgetHostSourceImpl
import core.data.widgets.IHeaderSettingsActions
import core.data.widgets.IHeaderSettingsActionsImpl
import core.data.widgets.IPendingAppWidgetIds
import core.data.widgets.IPendingAppWidgetIdsImpl
import core.data.widgets.IRemoveAppWidget
import core.data.widgets.IRemoveAppWidgetImpl
import core.data.widgets.IRemoveOwnerWidgets
import core.data.widgets.IRemoveOwnerWidgetsImpl
import core.data.widgets.IWidgetAreaRepository
import core.data.widgets.IWidgetAreaRepositoryImpl
import core.data.widgets.IWidgetLifecycleReconciler
import core.data.widgets.IWidgetLifecycleReconcilerImpl
import core.data.widgets.IWidgetSettingsRepository
import core.data.widgets.IWidgetSettingsRepositoryImpl
import core.data.widgets.WidgetAreaSeedCallback
import core.lifecycle.startup.IHomeIconsDrawnImpl
import core.lifecycle.widgets.IAppWidgetViewCacheImpl
import core.lifecycle.widgets.RailAppWidgetHost
import core.ui.IHomeIconsDrawn
import core.ui.IPinShortcutNotifier
import core.ui.IPinShortcutNotifierImpl
import core.ui.agenda.AgendaFormatter
import core.ui.layout.HomeEditState
import core.ui.layout.HomeHeightState
import core.ui.layout.ListOffsets
import core.ui.model.data.LauncherInputState
import core.ui.model.data.LauncherSystemBars
import core.ui.popups.IIconPicker
import core.ui.popups.IIconPickerImpl
import core.ui.popups.IPopupCollaborators
import core.ui.popups.IPopupCollaboratorsImpl
import core.ui.popups.IPopupEditor
import core.ui.popups.IPopupEditorImpl
import core.ui.popups.IPopupFolderActions
import core.ui.popups.IPopupFolderActionsImpl
import core.ui.popups.IPopupPicker
import core.ui.popups.IPopupPickerImpl
import core.ui.popups.IPopupSession
import core.ui.popups.IPopupSessionImpl
import core.ui.widgets.AppWidgetResults
import core.ui.widgets.HeaderFormatter
import core.ui.widgets.IAppWidgetViewCache
import core.ui.widgets.IHeaderTapTargetResolver
import core.ui.widgets.IHeaderTapTargetResolverImpl
import core.ui.widgets.IWidgetAddController
import core.ui.widgets.IWidgetAddControllerImpl
import core.ui.widgets.IWidgetReconfigure
import core.ui.widgets.IWidgetReconfigureImpl
import core.ui.widgets.IWidgetResizeController
import core.ui.widgets.IWidgetResizeControllerImpl
import core.util.IAnnouncementDelay
import core.util.IAnnouncementDelayImpl
import core.util.IRailProcess
import core.util.IRailProcessImpl
import core.util.readAppVersionCode
import core.util.screenHeightPx
import feature.launcher.DefaultLauncherPromptState
import feature.launcher.LauncherViewModel
import feature.launcher.PinShortcutViewModel
import feature.launcher.PopupCardViewModel
import feature.launcher.agenda.AgendaViewModel
import feature.launcher.widgets.WidgetAreaViewModel
import feature.settings.IKeptThemeDraftStore
import feature.settings.IKeptThemeDraftStoreImpl
import feature.settings.PopupSettingsViewModel
import feature.settings.SettingsViewModel
import feature.settings.ThemeEditorViewModel
import feature.settings.ThemesViewModel
import feature.settings.WidgetSettingsViewModel
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import org.koin.core.context.startKoin
import org.koin.core.module.dsl.viewModel
import org.koin.core.parameter.parametersOf
import org.koin.core.qualifier.named
import org.koin.dsl.module
import timber.log.Timber

internal const val APP_SCOPE_QUALIFIER: String = "appScope"
private const val RELEASE_LOG_TAG: String = "Rail"

/**
 * Builds the App Database with every migration Rail ships. It has no destructive fallback, so a
 * database Rail cannot migrate fails to open instead of wiping the user's setup. An interrupted
 * Restore is recovered first, before the live database opens.
 */
internal fun createAppDatabase(context: Context): AppDatabase {
    recoverInterruptedBackupRestore(context = context)
    return buildAppDatabase(context = context, name = AppDatabase.DATABASE_NAME) {
        addCallback(WidgetAreaSeedCallback())
    }
}

class MainApplication :
    Application(),
    SingletonImageLoader.Factory,
    KoinComponent {
    private val appScope: CoroutineScope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, throwable ->
            Timber.e(throwable, "Uncaught exception in the application scope")
        }
    )

    private val database by lazy { createAppDatabase(applicationContext) }

    private val lastKnownAppDatabase by lazy {
        Room.databaseBuilder(
            applicationContext,
            LastKnownAppDatabase::class.java,
            LastKnownAppDatabase.DATABASE_NAME
        )
            // The Last-known App list is fully rebuildable, so a schema change drops and rebuilds it.
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()
    }

    /**
     * A Koin module containing a reference to the MainApplication class.
     *
     * @property appModule Koin Module for the Application object
     */
    private val appModule = module {
        single<MainApplication> { this@MainApplication }
        single<IRailProcess> { IRailProcessImpl(context = androidContext()) }
        single<IAnnouncementDelay> {
            IAnnouncementDelayImpl(accessibilityManager = androidContext().getSystemService(AccessibilityManager::class.java))
        }
        single<IRestoreRestarter> {
            IRestoreRestarterImpl(
                backupRepository = get(),
                announcementDelay = get(),
                railProcess = get(),
                scope = get(named(APP_SCOPE_QUALIFIER))
            )
        }
        single<CoroutineScope>(named(APP_SCOPE_QUALIFIER)) { appScope }
        single { LauncherInputState() }
        single { LauncherSystemBars() }
    }

    /**
     * A Koin module containing references to Database Access Objects.
     *
     * @property daoModule Koin Module for the Application object
     */
    private val daoModule = module {
        single<ShortcutPlaceholderMarkDao> { database.getShortcutPlaceholderMarkDao() }
        single<CustomIconPackDao> { database.getCachedIconPackDao() }
        single<PackIconDao> { database.getPackIconDao() }
        single<LaunchableCustomizationDao> { database.getLaunchableCustomizationDao() }
        single<LaunchablePackCustomIconDao> { database.getLaunchablePackCustomIconDao() }
        single<SettingsDao> { database.getSettingsDao() }
        single<AppearanceSettingsDao> { database.getAppearanceSettingsDao() }
        single<HeaderSettingsDao> { database.getHeaderSettingsDao() }
        single<FloatingButtonSettingsDao> { database.getFloatingButtonSettingsDao() }
        single<EventSettingsDao> { database.getEventSettingsDao() }
        single<FavoriteDao> { database.getFavoriteDao() }
        single<LastKnownAppDao> { lastKnownAppDatabase.getLastKnownAppDao() }
        single<WidgetAreaDao> { database.getWidgetAreaDao() }
        single<WidgetAreaSettingsDao> { database.getWidgetAreaSettingsDao() }
        single<MediaPlayerSettingsDao> { database.getMediaPlayerSettingsDao() }
        single<PendingAppWidgetDao> { database.getPendingAppWidgetDao() }
        single<PopupDao> { database.getPopupDao() }
        single<FolderDao> { database.getFolderDao() }
        single<StandaloneShortcutDao> { database.getStandaloneShortcutDao() }
        single<SearchHistoryDao> { database.getSearchHistoryDao() }
        single<LaunchCountDao> { database.getLaunchCountDao() }
        single<StoppedSuggestionDao> { database.getStoppedSuggestionDao() }
        single<ThemeDao> { database.getThemeDao() }
    }

    /**
     * A Koin module containing references to each repository class used
     * throughout the project.
     *
     * @property repoModule Koin Module for Repositories
     */
    private val repoModule = module {
        single<IProfileSource> {
            IProfileSourceImpl(context = androidContext(), scope = get(named(APP_SCOPE_QUALIFIER)))
        }
        single<IPrivateSpaceLock> { IPrivateSpaceLockImpl(profileSource = get(), scope = get(named(APP_SCOPE_QUALIFIER))) }
        single<IPrivateSpaceStatus> {
            IPrivateSpaceStatusImpl(
                profileSource = get(),
                privateSpaceLock = get(),
                preferencesRepository = get(),
                scope = get(named(APP_SCOPE_QUALIFIER))
            )
        }
        single<ILastKnownAppStore> { ILastKnownAppStoreImpl(lastKnownAppDao = get()) }
        single<IAppRepository> {
            IAppRepositoryImpl(androidContext(), get(), get(), get(), get(named(APP_SCOPE_QUALIFIER)))
        }
        single<IRestoreSetupSwapper> {
            IRestoreSetupSwapperImpl(
                context = androidContext(),
                database = database,
                themeWallpaperStore = get()
            )
        }
        single<IBackupFileReader> {
            IBackupFileReaderImpl(context = androidContext())
        }
        single<IBackupFileWriter> {
            IBackupFileWriterImpl(
                context = androidContext(),
                database = database,
                railVersionCode = androidContext().readAppVersionCode()
            )
        }
        single<IDownloadsFileWriter> { IDownloadsFileWriterImpl(context = androidContext()) }
        single<IBackupRepository> {
            IBackupRepositoryImpl(
                context = androidContext(),
                clockSource = get(),
                restoreSwapper = get(),
                backupFileReader = get(),
                backupFileWriter = get(),
                downloadsFileWriter = get(),
                scope = get(named(APP_SCOPE_QUALIFIER))
            )
        }
        single<IIconPackSource> { IIconPackSourceImpl(context = androidContext()) }
        single<IIconImageStore> { IIconImageStoreImpl(context = androidContext()) }
        single<IHomeIconCache> {
            IHomeIconCacheImpl(
                context = androidContext(),
                profileSource = get(),
                appRepository = get(),
                scope = get(named(APP_SCOPE_QUALIFIER))
            )
        }
        single<IIconImageImporter> { IIconImageImporterImpl(context = androidContext(), imageStore = get()) }
        single<IImportedFontStore> { IImportedFontStoreImpl(context = androidContext()) }
        single<IImportedFontImporter> { IImportedFontImporterImpl(context = androidContext(), fontStore = get()) }
        single<IIconRepository> {
            IIconRepositoryImpl(
                context = androidContext(),
                iconPackDao = get(),
                iconDao = get(),
                iconPackSource = get(),
                imageStore = get(),
                profileSource = get(),
                preferencesRepository = get(),
                scope = get(named(APP_SCOPE_QUALIFIER))
            )
        }
        single<IFloatingButtonSettingsRepository> {
            IFloatingButtonSettingsRepositoryImpl(
                floatingButtonSettingsDao = get(),
                shortcutPinCoordinator = get(),
                shortcutPlaceholderMarkDao = get()
            )
        }
        single<IPreferencesRepository> {
            IPreferencesRepositoryImpl(
                get(),
                get(),
                get(),
                get(),
                get(named(APP_SCOPE_QUALIFIER)),
                accentColorArgb = get<IAppearanceSettingsRepository>().accentColorArgb,
                launchableStateProvider = { get<ILaunchableRepository>().launchableState }
            )
        }
        single<IAppearanceSettingsRepository> {
            IAppearanceSettingsRepositoryImpl(
                context = androidContext(),
                appearanceSettingsDao = get(),
                scope = get(named(APP_SCOPE_QUALIFIER))
            )
        }
        single<IHomeRoleSource> { IHomeRoleSourceImpl(androidContext()) }
        single<ILockScreenSource> {
            ILockScreenSourceImpl(
                context = androidContext(),
                serviceComponent = ComponentName(androidContext(), LockScreenAccessibilityService::class.java)
            )
        }
        single<IShortcutListener> { IShortcutListenerImpl(context = androidContext()) }
        single<IShortcutSource> {
            IShortcutSourceImpl(
                context = androidContext(),
                shortcutListener = get(),
                homeRoleSource = get(),
                preferencesRepository = get(),
                profileSource = get()
            )
        }
        single<IStoredKeyClassifier> {
            IStoredKeyClassifierImpl(
                launchableRepository = get(),
                shortcutSource = get(),
                shortcutPlaceholderMarkDao = get(),
                preferencesRepository = get()
            )
        }
        single<IFloatingButtonTargetResolver> {
            IFloatingButtonTargetResolverImpl(launchableRepository = get(), storedKeyClassifier = get())
        }
        single<IStandaloneShortcutSource> {
            IStandaloneShortcutSourceImpl(
                standaloneShortcutDao = get(),
                shortcutPlaceholderMarkDao = get(),
                shortcutSource = get(),
                profileSource = get()
            )
        }
        single<ILaunchableRepository> {
            ILaunchableRepositoryImpl(
                appRepository = get(),
                iconRepository = get(),
                profileSource = get(),
                preferencesRepository = get(),
                folderDao = get(),
                popupDao = get(),
                standaloneShortcutSource = get(),
                privateSpaceStatus = get(),
                launchCountRepository = get(),
                clockSource = get(),
                scope = get(named(APP_SCOPE_QUALIFIER))
            )
        }
        single<IFavoritesRepository> { IFavoritesRepositoryImpl(get(), get(), get(named(APP_SCOPE_QUALIFIER))) }
        single<ISearchHistoryRepository> { ISearchHistoryRepositoryImpl(searchHistoryDao = get(), clockSource = get()) }
        single<ILaunchCountRepository> { ILaunchCountRepositoryImpl(launchCountDao = get(), clockSource = get()) }
        single<IStoppedSuggestionRepository> { IStoppedSuggestionRepositoryImpl(stoppedSuggestionDao = get()) }
        single<IWallpaperSource> { IWallpaperSourceImpl(context = androidContext()) }
        single<IThemeWallpaperStore> {
            IThemeWallpaperStoreImpl(context = androidContext(), scope = get(named(APP_SCOPE_QUALIFIER)))
        }
        single<IKeptThemeDraftStore> { IKeptThemeDraftStoreImpl(wallpaperStore = get()) }
        single<IThemeRepository> {
            IThemeRepositoryImpl(
                themeDao = get(),
                appearanceSettingsDao = get(),
                settingsDao = get(),
                headerSettingsDao = get(),
                iconRepository = get(),
                importedFontStore = get(),
                wallpaperStore = get()
            )
        }
        single<IReadyMadeThemeRepository> {
            IReadyMadeThemeRepositoryImpl(
                context = androidContext(),
                themeDao = get(),
                iconRepository = get(),
                importedFontStore = get()
            )
        }
        single<IThemePreviewSource> {
            IThemePreviewSourceImpl(
                appRepository = get(),
                iconRepository = get(),
                importedFontStore = get()
            )
        }
        single<IThemeFileWriter> { IThemeFileWriterImpl() }
        single<IThemeExportRepository> {
            IThemeExportRepositoryImpl(
                clockSource = get(),
                importedFontStore = get(),
                themeFileWriter = get(),
                wallpaperStore = get(),
                downloadsFileWriter = get(),
                scope = get(named(APP_SCOPE_QUALIFIER))
            )
        }
        single<IThemeImportRepository> {
            IThemeImportRepositoryImpl(
                context = androidContext(),
                themeRepository = get(),
                importedFontStore = get(),
                iconRepository = get(),
                scope = get(named(APP_SCOPE_QUALIFIER))
            )
        }
        single<IOpenedFileKindResolver> {
            IOpenedFileKindResolverImpl(
                context = androidContext(),
                scope = get(named(APP_SCOPE_QUALIFIER))
            )
        }
        single<IShortcutPickerSource> { IShortcutPickerSourceImpl(shortcutSource = get(), launchableRepository = get()) }
        single<IShortcutSearchSource> { IShortcutSearchSourceImpl(shortcutPickerSource = get(), popupRepository = get()) }
        single<IContactSearchSource> {
            IContactSearchSourceImpl(context = androidContext(), preferencesRepository = get())
        }
        single<ISearchSettings> {
            ISearchSettingsImpl(preferencesRepository = get(), contactSearchSource = get())
        }
        single<IWebSuggestionSource> { IWebSuggestionSourceImpl(preferencesRepository = get()) }
        single<ISearchProjectionSource> {
            ISearchProjectionSourceImpl(
                searchHistoryRepository = get(),
                clockSource = get(),
                shortcutSearchSource = get(),
                contactSearchSource = get(),
                searchSettings = get(),
                webSuggestionSource = get()
            )
        }
        single<IPopupShortcutPinSource> { IPopupShortcutPinSourceImpl(popupDao = get()) }
        single<IStandaloneShortcutPinSource> { IStandaloneShortcutPinSourceImpl(standaloneShortcutDao = get()) }
        single<IFloatingButtonShortcutPinSource> { IFloatingButtonShortcutPinSourceImpl(floatingButtonSettingsDao = get()) }
        single<IShortcutPinCoordinator> {
            IShortcutPinCoordinatorImpl(
                shortcutSource = get(),
                launchableRepository = get(),
                privateSpaceStatus = get(),
                pinSources = listOf(
                    get<IPopupShortcutPinSource>(),
                    get<IStandaloneShortcutPinSource>(),
                    get<IFloatingButtonShortcutPinSource>()
                ),
                scope = get(named(APP_SCOPE_QUALIFIER))
            )
        }
        single<IStandaloneShortcutRepository> {
            IStandaloneShortcutRepositoryImpl(
                source = get(),
                standaloneShortcutDao = get(),
                shortcutPlaceholderMarkDao = get(),
                favoriteDao = get(),
                headerSettingsDao = get(),
                preferencesRepository = get(),
                shortcutSource = get(),
                profileSource = get(),
                shortcutPinCoordinator = get(),
                scope = get(named(APP_SCOPE_QUALIFIER))
            )
        }
        single<IPinShortcutNotifier> { IPinShortcutNotifierImpl(androidContext()) }
        single<IPopupRepository> {
            IPopupRepositoryImpl(
                popupDao = get(),
                launchableRepository = get(),
                storedKeyClassifier = get(),
                shortcutPinCoordinator = get(),
                shortcutPlaceholderMarkDao = get(),
                scope = get(named(APP_SCOPE_QUALIFIER)),
                widgetAreaRepository = get(),
                removeOwnerWidgets = get()
            )
        }
        single<IStaleKeyCleanup> {
            IStaleKeyCleanupImpl(classifier = get(), scope = get(named(APP_SCOPE_QUALIFIER)))
        }
        single<IFolderRepository> {
            IFolderRepositoryImpl(
                folderDao = get(),
                favoritesRepository = get(),
                popupRepository = get(),
                preferencesRepository = get(),
                launchableCustomizationDao = get(),
                iconRepository = get()
            )
        }
        single<IWidgetAreaRepository> { IWidgetAreaRepositoryImpl(get(), get(), get(), get(), get()) }
        single<IWidgetSettingsRepository> { IWidgetSettingsRepositoryImpl(get(), get(), get(), get()) }
        single { MediaArtworkStore() }
        single<IMediaSessionSource> {
            IMediaSessionSourceImpl(
                context = androidContext(),
                scope = get(named(APP_SCOPE_QUALIFIER)),
                artworkStore = get()
            )
        }
        single<INotificationListenerRelay> { INotificationListenerRelayImpl() }
        single<INotificationShade> { INotificationShadeImpl(androidContext()) }
        single<INotificationSource> {
            INotificationSourceImpl(
                context = androidContext(),
                scope = get(named(APP_SCOPE_QUALIFIER)),
                popupRepository = get(),
                preferencesRepository = get(),
                relay = get()
            )
        }
        single<INotificationActionHandler> { INotificationActionHandlerImpl(notificationSource = get()) }
        single { AppWidgetHostCallbacks() }
        single<AppWidgetHost> { RailAppWidgetHost(androidContext(), IAppWidgetHostSource.HOST_ID, get()) }
        single<AppWidgetResults> { AppWidgetResults() }
        single<IPendingAppWidgetIds> { IPendingAppWidgetIdsImpl(get()) }
        single<IWidgetLifecycleReconciler> {
            IWidgetLifecycleReconcilerImpl(dao = get(), host = get(), profileSource = get(), pendingIdStore = get())
        }
        factory<IWidgetReconfigure> {
            IWidgetReconfigureImpl(repository = get(), scope = get(named(APP_SCOPE_QUALIFIER)))
        }
        single<IAppWidgetHostSource> { IAppWidgetHostSourceImpl(androidContext(), get(), get(), get(), get(), get(), get()) }
        single<IAppWidgetViewCache> { IAppWidgetViewCacheImpl(androidContext(), get()) }
        single<IRemoveAppWidget> { IRemoveAppWidgetImpl(get(), get()) }
        single<IRemoveOwnerWidgets> { IRemoveOwnerWidgetsImpl(get(), get()) }
        single<ICalendarEventSource> { ICalendarEventSourceImpl(androidContext(), get()) }
        single<ICalendarPermissionGate> { ICalendarPermissionGateImpl(calendarEventSource = get()) }
        factory<IHeaderSettingsActions> {
            IHeaderSettingsActionsImpl(settingsRepository = get(), calendarPermissionGate = get())
        }
        single<IHeaderTapTargetResolver> { IHeaderTapTargetResolverImpl() }
        single { AgendaFormatter(get(), androidContext().resources) }
        factory<IWidgetAddController> { (savedStateHandle: SavedStateHandle) ->
            IWidgetAddControllerImpl(
                repository = get(),
                appWidgetHost = get(),
                homeEditState = get(),
                savedStateHandle = savedStateHandle,
                pendingIds = get()
            )
        }
        factory<IWidgetResizeController> {
            IWidgetResizeControllerImpl(
                repository = get(),
                appWidgetHost = get(),
                settingsRepository = get(),
                homeEditState = get()
            )
        }
        single<IDimWallpaperState> {
            IDimWallpaperStateImpl(
                appearanceSettingsRepository = get(),
                launcherSystemBars = get(),
                coroutineScope = get(named(APP_SCOPE_QUALIFIER))
            )
        }
        factory<IWindowStatusBar> { (window: Window) ->
            IWindowStatusBarImpl(window = window, insetsController = WindowInsetsControllerCompat(window, window.decorView))
        }
        factory<IStatusBarController> { (window: Window, activityScope: CoroutineScope) ->
            IStatusBarControllerImpl(
                windowStatusBar = get { parametersOf(window) },
                appearanceSettingsRepository = get(),
                launcherSystemBars = get(),
                coroutineScope = activityScope
            )
        }
        factory<IPopupSession> { IPopupSessionImpl() }
        factory<IPopupCollaborators> { (session: IPopupSession) ->
            IPopupCollaboratorsImpl(
                session = session,
                editor = get { parametersOf(session) },
                picker = get { parametersOf(session) },
                iconPicker = get { parametersOf(session) },
                folder = get { parametersOf(session) }
            )
        }
        factory<IPopupEditor> { (session: IPopupSession) ->
            IPopupEditorImpl(
                parentScope = get(named(APP_SCOPE_QUALIFIER)),
                launchableRepository = get(),
                shortcutSource = get(),
                popupRepository = get(),
                homeEditState = get(),
                session = session
            )
        }
        factory<IPopupPicker> { (session: IPopupSession) ->
            IPopupPickerImpl(
                parentScope = get(named(APP_SCOPE_QUALIFIER)),
                launchableRepository = get(),
                shortcutPickerSource = get(),
                popupRepository = get(),
                homeEditState = get(),
                session = session
            )
        }
        factory<IIconPicker> { (session: IPopupSession) ->
            IIconPickerImpl(
                parentScope = get(named(APP_SCOPE_QUALIFIER)),
                launchableRepository = get(),
                iconRepository = get(),
                imageImporter = get(),
                preferencesRepository = get(),
                homeEditState = get(),
                session = session
            )
        }
        factory<IPopupFolderActions> { (session: IPopupSession) ->
            IPopupFolderActionsImpl(
                parentScope = get(named(APP_SCOPE_QUALIFIER)),
                launchableRepository = get(),
                popupRepository = get(),
                folderRepository = get(),
                preferencesRepository = get(),
                homeEditState = get(),
                session = session
            )
        }
        single { HomeEditState() }
        single { HomeHeightState() }
        single { DefaultLauncherPromptState() }
        single<IClockSource> { IClockSourceImpl(androidContext(), get(named(APP_SCOPE_QUALIFIER))) }
        single<IBatterySource> { IBatterySourceImpl(androidContext(), get(named(APP_SCOPE_QUALIFIER))) }
        single<IDatePatternSource> { IDatePatternSourceImpl() }
        single { HeaderFormatter(get(), androidContext().resources) }
        single<IHomeIconsDrawn> { IHomeIconsDrawnImpl() }
    }

    /**
     * A Koin module containing references to each ViewModel class used
     * throughout the project.
     *
     * @property viewModelModule Koin Module for ViewModels
     */
    private val viewModelModule = module {
        factory { ListOffsets.forScreenHeight(screenHeightPx(androidContext())) }
        viewModel {
            PinShortcutViewModel(
                standaloneShortcutRepository = get(),
                scope = get(named(APP_SCOPE_QUALIFIER)),
                notifier = get()
            )
        }
        viewModel {
            LauncherViewModel(
                listOffsets = get(),
                launcherItemRepo = get(),
                prefsRepo = get(),
                floatingButtonSettingsRepository = get(),
                floatingButtonTargetResolver = get(),
                homeRoleSource = get(),
                defaultLauncherPromptState = get(),
                favoritesRepo = get(),
                folderRepo = get(),
                popupRepo = get(),
                notificationSource = get(),
                notificationActionHandler = get(),
                notificationShade = get(),
                homeEditState = get(),
                profileSource = get(),
                privateSpaceStatus = get(),
                privateSpaceLock = get(),
                standaloneShortcutRepository = get(),
                searchHistoryRepository = get(),
                launchCountRepository = get(),
                stoppedSuggestionRepository = get(),
                searchProjectionSource = get(),
                shortcutSearchSource = get(),
                searchSettings = get(),
                lockScreenSource = get(),
                clockSource = get()
            )
        }
        viewModel {
            AgendaViewModel(
                clockSource = get(),
                settingsRepository = get(),
                calendarEventSource = get(),
                calendarPermissionGate = get(),
                formatter = get()
            )
        }
        viewModel { (session: IPopupSession) ->
            val savedStateHandle: SavedStateHandle = get()
            PopupCardViewModel(
                launchableRepository = get(),
                shortcutSource = get(),
                popupRepository = get(),
                notificationSource = get(),
                notificationActionHandler = get(),
                clockSource = get(),
                homeEditState = get(),
                widgetRepository = get(),
                addFlowController = get { parametersOf(savedStateHandle) },
                widgetReconfigure = get(),
                resizeController = get(),
                appWidgetHost = get(),
                removeAppWidget = get(),
                widgetLifecycleReconciler = get(),
                widgetSettingsRepository = get(),
                savedStateHandle = savedStateHandle,
                session = session,
                collaborators = get { parametersOf(session) }
            )
        }
        viewModel {
            SettingsViewModel(
                prefsRepo = get(),
                floatingButtonSettingsRepository = get(),
                floatingButtonTargetResolver = get(),
                shortcutPickerSource = get(),
                iconRepo = get(),
                privateSpaceStatus = get(),
                searchSettings = get(),
                launchableRepo = get(),
                stoppedSuggestionRepo = get(),
                appearanceSettingsRepository = get(),
                importedFontStore = get(),
                importedFontImporter = get(),
                backupRepository = get(),
                lockScreenSource = get(),
                homeHeightState = get()
            )
        }
        viewModel {
            ThemesViewModel(
                themeRepository = get(),
                readyMadeThemeRepository = get(),
                importedFontStore = get(),
                themeExportRepository = get(),
                themeImportRepository = get(),
                wallpaperStore = get(),
                wallpaperSource = get(),
                keptDraftStore = get()
            )
        }
        viewModel {
            ThemeEditorViewModel(
                themeRepository = get(),
                iconRepository = get(),
                importedFontStore = get(),
                importedFontImporter = get(),
                wallpaperStore = get(),
                keptDraftStore = get(),
                clockSource = get(),
                formatter = get(),
                savedStateHandle = get()
            )
        }
        viewModel { (session: IPopupSession) ->
            PopupSettingsViewModel(
                folderRepository = get(),
                popupRepository = get(),
                preferencesRepository = get(),
                notificationSource = get(),
                favoritesRepository = get(),
                collaborators = get { parametersOf(session) }
            )
        }
        viewModel {
            WidgetSettingsViewModel(
                settingsRepository = get(),
                areaRepository = get(),
                clockSource = get(),
                formatter = get(),
                launchableRepository = get(),
                calendarEventSource = get(),
                appWidgetHost = get(),
                removeAppWidget = get(),
                homeHeightState = get(),
                mediaSessionSource = get(),
                headerSettingsActions = get(),
                tapTargetResolver = get()
            )
        }
        viewModel {
            val savedStateHandle: SavedStateHandle = get()
            WidgetAreaViewModel(
                repository = get(),
                clockSource = get(),
                formatter = get(),
                settingsRepository = get(),
                homeEditState = get(),
                launchableRepository = get(),
                calendarEventSource = get(),
                appWidgetHost = get(),
                batterySource = get(),
                removeAppWidget = get(),
                addFlowController = get { parametersOf(savedStateHandle) },
                widgetReconfigure = get(),
                widgetLifecycleReconciler = get(),
                homeHeightState = get(),
                mediaSessionSource = get(),
                headerSettingsActions = get(),
                tapTargetResolver = get(),
                resizeController = get()
            )
        }
    }

    override fun attachBaseContext(base: Context) {
        startKoin {
            androidContext(base)
            androidLogger()
            modules(appModule, daoModule, repoModule, viewModelModule)
        }
        super.attachBaseContext(base)
    }

    override fun onCreate() {
        super.onCreate()
        if (get<IRailProcess>().isRestartHelperProcess()) {
            return
        }
        // The startup benchmark times Home icons from Application creation to the frame that
        // draws them; the reporter closes the section at most once per process.
        get<IHomeIconsDrawn>().start()

        // Set up Timber
        when (BuildConfig.DEBUG) {
            true -> Timber.plant(Timber.DebugTree())
            false -> Timber.plant(ReleaseTree)
        }

        startWidgetLifecycle()
        startStaleKeyCleanup()
        get<IRestoreRestarter>().start()
    }

    private fun startStaleKeyCleanup() {
        val cleanup: IStaleKeyCleanup = get()
        cleanup.register(launchableCustomizationCleanupRow(preferencesRepository = get()))
        cleanup.register(favoriteCleanupRow(favoriteDao = get()))
        cleanup.register(
            PopupOwnerCleanupRow(
                popupDao = get(),
                widgetAreaRepository = get(),
                popupRepository = get()
            )
        )
        cleanup.register(popupItemCleanupRow(popupDao = get(), popupRepository = get()))
        cleanup.register(HeaderTapTargetCleanupRow(headerSettingsDao = get()))
        cleanup.register(FloatingButtonActionCleanupRow(floatingButtonSettingsRepository = get()))
        cleanup.register(searchHistoryCleanupRow(searchHistoryDao = get()))
        cleanup.register(launchCountCleanupRow(launchCountDao = get()))
        cleanup.register(stoppedSuggestionCleanupRow(stoppedSuggestionDao = get()))
        cleanup.register(
            standaloneShortcutCleanupRow(
                standaloneShortcutDao = get(),
                standaloneShortcutRepository = get()
            )
        )
    }

    private fun startWidgetLifecycle() {
        val reconciler: IWidgetLifecycleReconciler = get()
        val pendingIds: IPendingAppWidgetIds = get()
        val hostSource: IAppWidgetHostSource = get()
        val launchableRepository: ILaunchableRepository = get()
        val notificationSource: INotificationSource = get()
        registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            private var isReconciled: Boolean = false

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                if (isReconciled) {
                    return
                }
                isReconciled = true
                appScope.launch(Dispatchers.IO) {
                    reconciler.reconcileAtStartup(pendingIds = pendingIds.get())
                }
            }

            override fun onActivityStarted(activity: Activity) = Unit

            override fun onActivityResumed(activity: Activity) {
                notificationSource.refreshAccess()
            }

            override fun onActivityPaused(activity: Activity) = Unit

            override fun onActivityStopped(activity: Activity) = Unit

            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

            override fun onActivityDestroyed(activity: Activity) = Unit
        })
        appScope.launch(Dispatchers.IO) {
            reconciler.removeGoneProvidersWhenAppListReady(
                launchableState = launchableRepository.launchableState,
                providerChanges = hostSource.providerChanges
            )
        }
    }

    /** Release logcat sink. A Timber Tree is the layer that writes to [Log]. */
    private object ReleaseTree : Timber.Tree() {
        override fun log(priority: Int, tag: String?, message: String, t: Throwable?) {
            Log.println(priority, tag ?: RELEASE_LOG_TAG, message)
        }
    }

    override fun newImageLoader(context: PlatformContext) = ImageLoader.Builder(context)
        .components {
            add(IconKeyer(homeIconCache = get()))
            add(
                IconFetcher.Factory(
                    profileSource = get(),
                    homeIconCache = get(),
                    scope = get(named(APP_SCOPE_QUALIFIER))
                )
            )
            add(MediaArtworkKeyer())
            add(MediaArtworkFetcher.Factory(store = get()))
        }
        .build()
}
