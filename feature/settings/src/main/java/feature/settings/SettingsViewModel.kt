package feature.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import core.data.accessibility.DoubleTapToSleepState
import core.data.accessibility.ILockScreenSource
import core.data.accessibility.doubleTapToSleepState
import core.data.appearance.AccentColor
import core.data.appearance.AppearanceSettings
import core.data.appearance.DimLevel
import core.data.appearance.FontId
import core.data.appearance.IAppearanceSettingsRepository
import core.data.appearance.IconSize
import core.data.appearance.TextColor
import core.data.appearance.TextSize
import core.data.appearance.ThemeMode
import core.data.backup.BackupPreviewResult
import core.data.backup.BackupRestoreState
import core.data.backup.BackupState
import core.data.backup.IBackupRepository
import core.data.files.FileShareRequest
import core.data.fonts.IImportedFontImporter
import core.data.fonts.IImportedFontStore
import core.data.fonts.ImportedFont
import core.data.icons.IIconRepository
import core.data.icons.model.DotColor
import core.data.icons.model.IconPack
import core.data.icons.model.IconShape
import core.data.icons.model.IconStyle
import core.data.icons.model.selectedIconPack
import core.data.launchables.ILaunchableRepository
import core.data.launchables.model.Launchable
import core.data.prefs.AppListOrder
import core.data.prefs.FloatingButtonActionSlot
import core.data.prefs.FloatingButtonCorner
import core.data.prefs.FloatingButtonResolution
import core.data.prefs.FloatingButtonSettings
import core.data.prefs.FloatingButtonTarget
import core.data.prefs.IFloatingButtonSettingsRepository
import core.data.prefs.IFloatingButtonTargetResolver
import core.data.prefs.IPreferencesRepository
import core.data.prefs.ISearchSettings
import core.data.prefs.RailSide
import core.data.prefs.ScrubEdges
import core.data.prefs.SearchEngine
import core.data.prefs.Settings
import core.data.prefs.TapAction
import core.data.prefs.actionFor
import core.data.prefs.isContactResultsEnabled
import core.data.prefs.isFloatingButtonActionTarget
import core.data.prefs.isUnset
import core.data.prefs.shortcutKey
import core.data.prefs.targetFor
import core.data.profiles.IPrivateSpaceStatus
import core.data.search.IStoppedSuggestionRepository
import core.data.shortcuts.IShortcutPickerSource
import core.ui.R as CoreUiR
import core.ui.layout.FloatingButtonContentHeight
import core.ui.layout.HomeHeightState
import core.ui.model.data.POPUPS_SETTINGS_KEY
import core.ui.model.data.SEARCH_SETTINGS_KEY
import core.ui.model.data.SETTINGS_MAIN_KEY
import core.ui.model.data.THEMES_SETTINGS_KEY
import core.ui.popups.createShortcutPickerState
import core.ui.search.SearchContactsUiEvent
import core.ui.search.SearchContactsUiEvents
import core.ui.settings.FontImportFailure
import core.ui.settings.FontsUiState
import core.ui.settings.IAppearanceActions
import core.ui.settings.createFontsUiState
import core.ui.settings.importFont
import core.ui.widgets.TapActionPickerState
import core.ui.widgets.TapActionPickerStateHolder
import core.ui.widgets.fixedChoiceLabelResource
import core.util.WHILE_SUBSCRIBED_TIMEOUT_MS
import core.util.launchLogged
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import timber.log.Timber

private val defaultSettings: Settings = Settings()

enum class SettingsScreen(val key: String) {
    Main(SETTINGS_MAIN_KEY),
    Appearance("appearance"),
    Themes(THEMES_SETTINGS_KEY),
    Widgets("widgets"),
    Popups(POPUPS_SETTINGS_KEY),
    Search(SEARCH_SETTINGS_KEY),
    HiddenApps("hidden_apps"),
    Licences("licences")
}

/**
 * The stored Appearance settings as the Appearance screen shows them, with [fonts] null until the
 * Imported fonts load and the last import failure.
 */
data class AppearanceUiState(val settings: AppearanceSettings, val fonts: FontsUiState?, val fontImportFailure: FontImportFailure?)

data class SettingsUiState(
    val iconPacks: Set<IconPack>,
    val selectedIconPack: IconPack,
    val iconShape: IconShape,
    val reshapeOldIcons: Boolean,
    val iconStyle: IconStyle,
    val dotColor: DotColor,
    val autoFill: Boolean,
    val appearance: AppearanceUiState?,
    val hidePrivateSpaceWhenLocked: Boolean,
    val isPrivateSpaceAvailable: Boolean,
    val scrubEdges: ScrubEdges,
    val railSide: RailSide,
    val appListOrder: AppListOrder,
    val rankFoldersByUse: Boolean,
    val showRecentlyInstalled: Boolean,
    val railHaptics: Boolean,
    val showRail: Boolean,
    val suggestOftenUsedApps: Boolean,
    val rotateHome: Boolean?,
    val defaultLauncherPromptEnabled: Boolean,
    val expandNotificationsOnSwipeDown: Boolean,
    val openSearchOnSwipeUp: Boolean,
    val openSearchOnHomePress: Boolean,
    val searchSuggestions: Boolean,
    val searchShowHiddenApps: Boolean,
    val searchAutoLaunch: Boolean,
    val searchBottomAnchoredResults: Boolean,
    val searchCalculatorRow: Boolean,
    val searchWebRow: Boolean,
    val searchPlayStoreRow: Boolean,
    val searchWebSuggestions: Boolean,
    val searchContacts: Boolean,
    val searchEngine: SearchEngine,
    val searchEngineTemplate: String?,
    val doubleTapToSleep: DoubleTapToSleepState,
    val floatingButtonEnabled: Boolean = false,
    val floatingButtonTapAction: TapAction? = null,
    val floatingButtonTapActionLabel: TapActionLabel? = null,
    val floatingButtonSwipeUpAction: TapAction? = null,
    val floatingButtonSwipeUpActionLabel: TapActionLabel? = null,
    val floatingButtonCorner: FloatingButtonCorner? = null,
    val floatingButtonVerticalOffsetDp: Int = 0,
    val floatingButtonContentHeight: FloatingButtonContentHeight? = null
) {
    /** The stored Floating button action [slot] names. */
    fun floatingButtonActionFor(slot: FloatingButtonActionSlot): TapAction? =
        slot.select(tap = floatingButtonTapAction, swipeUp = floatingButtonSwipeUpAction)
}

/** The icon packs the Appearance screen offers and the selected one. */
private data class IconPacksInputs(val iconPacks: Set<IconPack>, val selectedIconPack: IconPack)

/** The stored Appearance settings, the Imported fonts the Font choices offer and the last import failure. */
private data class SettingsAppearanceInputs(
    val appearanceSettings: AppearanceSettings?,
    val importedFonts: List<ImportedFont>?,
    val fontImportFailure: FontImportFailure?
)

/** The stored Gesture settings with Double-tap to sleep's armed state and the Floating button resolution. */
private data class GestureInputs(
    val settings: Settings,
    val doubleTapToSleep: DoubleTapToSleepState,
    val floatingButtonResolution: FloatingButtonResolution,
    val floatingButtonContentHeight: FloatingButtonContentHeight?
)

/** These Settings as the screen state, with the icon packs, Private Space status and Contacts permission the screen also shows. */
private fun Settings.toSettingsUiState(
    iconPacks: IconPacksInputs,
    appearanceInputs: SettingsAppearanceInputs,
    isPrivateSpaceAvailable: Boolean,
    hasContactPermission: Boolean,
    doubleTapToSleep: DoubleTapToSleepState,
    floatingButtonResolution: FloatingButtonResolution,
    floatingButtonContentHeight: FloatingButtonContentHeight?
): SettingsUiState = SettingsUiState(
    iconPacks = iconPacks.iconPacks,
    selectedIconPack = iconPacks.selectedIconPack,
    iconShape = iconShape,
    reshapeOldIcons = reshapeOldIcons,
    iconStyle = iconStyle,
    dotColor = dotColor,
    autoFill = autoFill,
    appearance = appearanceInputs.toAppearanceUiState(),
    hidePrivateSpaceWhenLocked = hidePrivateSpaceWhenLocked,
    isPrivateSpaceAvailable = isPrivateSpaceAvailable,
    scrubEdges = scrubEdges,
    railSide = railSide,
    appListOrder = appListOrder,
    rankFoldersByUse = rankFoldersByUse,
    showRecentlyInstalled = showRecentlyInstalled,
    railHaptics = railHaptics,
    showRail = showRail,
    suggestOftenUsedApps = suggestOftenUsedApps,
    rotateHome = rotateHome,
    defaultLauncherPromptEnabled = defaultLauncherPromptEnabled,
    expandNotificationsOnSwipeDown = expandNotificationsOnSwipeDown,
    openSearchOnSwipeUp = openSearchOnSwipeUp,
    openSearchOnHomePress = openSearchOnHomePress,
    searchSuggestions = searchSuggestions,
    searchShowHiddenApps = searchShowHiddenApps,
    searchAutoLaunch = searchAutoLaunch,
    searchBottomAnchoredResults = searchBottomAnchoredResults,
    searchCalculatorRow = searchCalculatorRow,
    searchWebRow = searchWebRow,
    searchPlayStoreRow = searchPlayStoreRow,
    searchWebSuggestions = searchWebSuggestions,
    searchContacts = isContactResultsEnabled(hasContactsPermission = hasContactPermission),
    searchEngine = searchEngine,
    searchEngineTemplate = searchEngineTemplate,
    doubleTapToSleep = doubleTapToSleep,
    floatingButtonEnabled = floatingButtonResolution.settings.enabled,
    floatingButtonTapAction = floatingButtonResolution.settings.tapAction,
    floatingButtonTapActionLabel = floatingButtonResolution.toActionLabel(slot = FloatingButtonActionSlot.Tap),
    floatingButtonSwipeUpAction = floatingButtonResolution.settings.swipeUpAction,
    floatingButtonSwipeUpActionLabel = floatingButtonResolution.toActionLabel(slot = FloatingButtonActionSlot.SwipeUp),
    floatingButtonCorner = floatingButtonResolution.settings.corner,
    floatingButtonVerticalOffsetDp = floatingButtonResolution.settings.verticalOffsetDp,
    floatingButtonContentHeight = floatingButtonContentHeight
)

/**
 * The Settings label for [slot]: a resolved Launchable's name, Unavailable when its stored
 * action cannot resolve, null while loading, or the stored fixed or unset action's label.
 */
private fun FloatingButtonResolution.toActionLabel(slot: FloatingButtonActionSlot): TapActionLabel? =
    when (val resolved: FloatingButtonTarget = targetFor(slot = slot)) {
        is FloatingButtonTarget.LaunchableTarget -> TapActionLabel.Launchable(name = resolved.launchable.name)

        FloatingButtonTarget.Loading -> null

        FloatingButtonTarget.Placeholder -> TapActionLabel.Resource(CoreUiR.string.unavailable)

        FloatingButtonTarget.NotLaunchable -> {
            val storedAction: TapAction? = settings.actionFor(slot = slot)
            val label: Int = if (slot.isOptional && storedAction.isUnset()) {
                R.string.none
            } else {
                storedAction.fixedChoiceLabelResource(defaultResource = R.string.none)
            }
            TapActionLabel.Resource(label)
        }
    }

/** These inputs as the Appearance screen state, or null until the Appearance settings load. */
private fun SettingsAppearanceInputs.toAppearanceUiState(): AppearanceUiState? = appearanceSettings?.let { settings ->
    AppearanceUiState(
        settings = settings,
        fonts = importedFonts?.let { fonts ->
            createFontsUiState(
                fontId = settings.fontId,
                decorativeFontId = settings.decorativeFontId,
                importedFonts = fonts
            )
        },
        fontImportFailure = fontImportFailure
    )
}

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModel(
    private val prefsRepo: IPreferencesRepository,
    private val floatingButtonSettingsRepository: IFloatingButtonSettingsRepository,
    private val floatingButtonTargetResolver: IFloatingButtonTargetResolver,
    private val shortcutPickerSource: IShortcutPickerSource,
    private val iconRepo: IIconRepository,
    private val privateSpaceStatus: IPrivateSpaceStatus,
    private val searchSettings: ISearchSettings,
    private val launchableRepo: ILaunchableRepository,
    private val stoppedSuggestionRepo: IStoppedSuggestionRepository,
    private val appearanceSettingsRepository: IAppearanceSettingsRepository,
    private val importedFontStore: IImportedFontStore,
    private val importedFontImporter: IImportedFontImporter,
    private val backupRepository: IBackupRepository,
    private val lockScreenSource: ILockScreenSource,
    private val homeHeightState: HomeHeightState
) : ViewModel(),
    IAppearanceActions {
    private val searchContactsUiEvents: SearchContactsUiEvents = SearchContactsUiEvents()

    /** The permission prompts and denials the Contact results row must show. */
    val events: Flow<SearchContactsUiEvent> = searchContactsUiEvents.events

    private val fontImportFailure: MutableStateFlow<FontImportFailure?> = MutableStateFlow(null)
    private val backupPreviewResult: MutableStateFlow<BackupPreviewResult?> = MutableStateFlow(null)
    private val isReadingBackupPreviewState: MutableStateFlow<Boolean> = MutableStateFlow(false)
    private var pickedBackupUri: Uri? = null
    private var backupPreviewJob: Job? = null

    /** Whether a Backup file is being written, and the last one Advanced created, shared or failed. */
    val backupState: StateFlow<BackupState> = backupRepository.state

    /** The Backup files Advanced must show in the system share sheet. */
    val backupShareRequests: Flow<FileShareRequest> = backupRepository.shareRequests

    /** Whether a Backup file is being restored, and why the last Restore was refused or failed. */
    val restoreState: StateFlow<BackupRestoreState> = backupRepository.restoreState

    /** The picked Backup file's preview or rejection, or null before one is picked. */
    val backupPreview: StateFlow<BackupPreviewResult?> = backupPreviewResult.asStateFlow()

    /** Whether Rail is reading the picked Backup file. */
    val isReadingBackupPreview: StateFlow<Boolean> = isReadingBackupPreviewState.asStateFlow()

    init {
        loadImportedFonts(importedFontStore = importedFontStore)
        viewModelScope.launchLogged(message = "Failed to follow the Restore result") {
            backupRepository.restoreState.collect { state: BackupRestoreState ->
                if (state is BackupRestoreState.Rejected) {
                    backupPreviewResult.value = BackupPreviewResult.Rejected(rejection = state.rejection)
                }
            }
        }
    }

    /** The Hidden apps the Hidden apps screen lists, by resolved name, or null until the Launchable State loads. */
    val hiddenApps: StateFlow<List<Launchable>?> = launchableRepo.launchableState
        .map { state -> state.takeIf { current -> current.isAppListReady }?.hiddenApps }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(WHILE_SUBSCRIBED_TIMEOUT_MS),
            null
        )

    /** Whether the user stopped suggesting any Launchable on Home, so the reset row has something to reset. */
    val hasStoppedSuggestions: StateFlow<Boolean> = stoppedSuggestionRepo.keys
        .map { keys -> keys.isNotEmpty() }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(WHILE_SUBSCRIBED_TIMEOUT_MS),
            false
        )

    private val floatingButtonActionPickerHolder: TapActionPickerStateHolder<FloatingButtonActionSlot> =
        TapActionPickerStateHolder(
            launchableState = launchableRepo.launchableState,
            offers = { launchable -> launchable.isFloatingButtonActionTarget() },
            scope = viewModelScope
        )

    /** The open Floating button action picker for its Tap or Swipe-up action, with every fixed choice, offered Launchable and the Shortcut picker entry. */
    val floatingButtonActionPicker: StateFlow<TapActionPickerState<FloatingButtonActionSlot>?> =
        floatingButtonActionPickerHolder.state

    private val floatingButtonShortcutPickerSlot: MutableStateFlow<FloatingButtonActionSlot?> = MutableStateFlow(null)

    /** The Floating button's Shortcut picker, open from its action picker for the slot it serves and listing every App's Shortcuts. */
    val floatingButtonShortcutPicker: StateFlow<FloatingButtonShortcutPickerState> = floatingButtonShortcutPickerSlot
        .flatMapLatest { slot: FloatingButtonActionSlot? ->
            if (slot == null) {
                flowOf(FloatingButtonShortcutPickerState.Closed)
            } else {
                combine(
                    launchableRepo.launchableState,
                    shortcutPickerSource.appsWithShortcuts(),
                    floatingButtonSettingsRepository.settings
                ) { state, apps, settings ->
                    if (!state.isAppListReady) {
                        FloatingButtonShortcutPickerState.Closed
                    } else {
                        FloatingButtonShortcutPickerState.Picking(
                            slot = slot,
                            picker = createShortcutPickerState(
                                launchableState = state,
                                appsWithShortcuts = apps,
                                ownerKey = null,
                                selectedKeys = settings.actionFor(slot = slot).shortcutKey?.format()?.let { key -> setOf(key) }.orEmpty()
                            )
                        )
                    }
                }
            }
        }
        .onEach { picker ->
            if (picker is FloatingButtonShortcutPickerState.Picking) {
                floatingButtonActionPickerHolder.close()
            }
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(WHILE_SUBSCRIBED_TIMEOUT_MS),
            FloatingButtonShortcutPickerState.Closed
        )

    private val selectedIconPack: Flow<IconPack> = iconRepo.iconPacks.combine(prefsRepo.settings) { iconPacks, settings ->
        iconPacks.selectedIconPack(packageName = settings.iconPack)
    }

    private val iconPacksInputs: Flow<IconPacksInputs> = combine(iconRepo.iconPacks, selectedIconPack) { iconPacks, selected ->
        IconPacksInputs(iconPacks = iconPacks, selectedIconPack = selected)
    }

    private val appearanceInputs: Flow<SettingsAppearanceInputs> = combine(
        appearanceSettingsRepository.appearanceSettings,
        importedFontStore.importedFonts,
        fontImportFailure
    ) { appearanceSettings, importedFonts, importFailure ->
        SettingsAppearanceInputs(
            appearanceSettings = appearanceSettings,
            importedFonts = importedFonts,
            fontImportFailure = importFailure
        )
    }

    private val floatingButtonResolution: Flow<FloatingButtonResolution> =
        floatingButtonTargetResolver.observe(settings = floatingButtonSettingsRepository.settings)

    private val gestureInputs: Flow<GestureInputs> = combine(
        prefsRepo.settings,
        lockScreenSource.doubleTapToSleepState(settings = prefsRepo.settings),
        floatingButtonResolution,
        homeHeightState.floatingButtonContentHeight
    ) { settings, doubleTapToSleep, floatingButtonResolution, floatingButtonContentHeight ->
        GestureInputs(
            settings = settings,
            doubleTapToSleep = doubleTapToSleep,
            floatingButtonResolution = floatingButtonResolution,
            floatingButtonContentHeight = floatingButtonContentHeight
        )
    }

    val uiState: StateFlow<SettingsUiState> = combine(
        iconPacksInputs,
        gestureInputs,
        privateSpaceStatus.status,
        searchSettings.hasContactsPermission,
        appearanceInputs
    ) { iconPacks, gestures, status, hasContactPermission, appearance ->
        gestures.settings.toSettingsUiState(
            iconPacks = iconPacks,
            appearanceInputs = appearance,
            isPrivateSpaceAvailable = status.profile != null,
            hasContactPermission = hasContactPermission,
            doubleTapToSleep = gestures.doubleTapToSleep,
            floatingButtonResolution = gestures.floatingButtonResolution,
            floatingButtonContentHeight = gestures.floatingButtonContentHeight
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(WHILE_SUBSCRIBED_TIMEOUT_MS),
        defaultSettings.toSettingsUiState(
            iconPacks = IconPacksInputs(iconPacks = setOf(IconPack.SystemIconPack), selectedIconPack = IconPack.SystemIconPack),
            appearanceInputs = SettingsAppearanceInputs(
                appearanceSettings = null,
                importedFonts = null,
                fontImportFailure = null
            ),
            isPrivateSpaceAvailable = privateSpaceStatus.currentStatus().profile != null,
            hasContactPermission = searchSettings.hasContactsPermission.value,
            doubleTapToSleep = DoubleTapToSleepState.INITIAL,
            floatingButtonResolution = FloatingButtonResolution(
                settings = FloatingButtonSettings(),
                tapTarget = FloatingButtonTarget.NotLaunchable,
                swipeUpTarget = FloatingButtonTarget.NotLaunchable
            ),
            floatingButtonContentHeight = null
        )
    )

    override fun setIconPack(iconPack: IconPack) = prefsRepo.setIconPack(iconPack)

    /** Persists the Icon shape every icon draws in, or the system default. */
    override fun setIconShape(iconShape: IconShape) = prefsRepo.setIconShape(iconShape)

    /** Persists whether non-adaptive icons fit onto a tinted plate in the Icon shape. */
    override fun setReshapeOldIcons(enabled: Boolean) = prefsRepo.setReshapeOldIcons(enabled = enabled)

    /** Persists the Icon style every icon draws in: the icon itself, or a coloured dot. */
    override fun setIconStyle(iconStyle: IconStyle) = prefsRepo.setIconStyle(iconStyle = iconStyle)

    /** Persists how a dot draws its colour: the icon's dominant colour, or the Accent colour. */
    override fun setDotColor(dotColor: DotColor) = prefsRepo.setDotColor(dotColor = dotColor)

    /** Persists whether Apps the Icon pack does not cover fill from the other installed Icon packs. */
    override fun setAutoFill(enabled: Boolean) = prefsRepo.setAutoFill(enabled = enabled)

    /** Persists the Theme mode that chooses Rail's light or dark colour scheme. */
    override fun setThemeMode(themeMode: ThemeMode) {
        viewModelScope.launchLogged(message = "Failed to store the Theme mode") {
            appearanceSettingsRepository.setThemeMode(themeMode)
        }
    }

    /** Persists the Text colour, or Automatic to pick the legible option for the wallpaper. */
    override fun setTextColor(textColor: TextColor) {
        viewModelScope.launchLogged(message = "Failed to store the Text colour") {
            appearanceSettingsRepository.setTextColor(textColor)
        }
    }

    /** Persists the Text size that scales Rail's text over the system font size. */
    override fun setTextSize(textSize: TextSize) {
        viewModelScope.launchLogged(message = "Failed to store the Text size") {
            appearanceSettingsRepository.setTextSize(textSize)
        }
    }

    /** Persists the Icon size that scales a Launchable's icon and its row. */
    override fun setIconSize(iconSize: IconSize) {
        viewModelScope.launchLogged(message = "Failed to store the Icon size") {
            appearanceSettingsRepository.setIconSize(iconSize)
        }
    }

    /** Persists whether Rail hides the status bar on Home and the App List. */
    override fun setHideStatusBar(hideStatusBar: Boolean) {
        viewModelScope.launchLogged(message = "Failed to store the Hide status bar setting") {
            appearanceSettingsRepository.setHideStatusBar(hideStatusBar = hideStatusBar)
        }
    }

    /** Persists the Dim level of the scrim behind the App List and Search. */
    override fun setDimLevel(dimLevel: DimLevel) {
        viewModelScope.launchLogged(message = "Failed to store the Dim level") {
            appearanceSettingsRepository.setDimLevel(dimLevel = dimLevel)
        }
    }

    /** Persists the Font Rail draws its text in, or the system font. */
    override fun setFont(fontId: FontId) {
        viewModelScope.launchLogged(message = "Failed to store the Font") {
            appearanceSettingsRepository.setFont(fontId = fontId)
        }
    }

    /** Persists whether the Header and group marks draw in a Decorative font while the rest keeps the main Font. */
    override fun setTwoFontMode(enabled: Boolean) {
        viewModelScope.launchLogged(message = "Failed to store Two-font mode") {
            appearanceSettingsRepository.setTwoFontMode(enabled = enabled)
        }
    }

    /** Persists the Decorative font Two-font mode draws the Header and group marks in. */
    override fun setDecorativeFont(fontId: FontId) {
        viewModelScope.launchLogged(message = "Failed to store the decorative Font") {
            appearanceSettingsRepository.setDecorativeFont(fontId = fontId)
        }
    }

    /** Imports the picked .ttf or .otf file as an Imported font, recording why it failed when Rail cannot use it. */
    override fun importFont(uri: Uri) {
        viewModelScope.launchLogged(message = "Failed to import a font") {
            fontImportFailure.importFont(importer = importedFontImporter, uri = uri)
        }
    }

    /** Removes an Imported font, returning the main Font to the system font and the Decorative font to unset. */
    fun removeImportedFont(importedFont: ImportedFont) {
        viewModelScope.launchLogged(message = "Failed to remove an Imported font") {
            val isChosenFont: Boolean = uiState.value.appearance?.fonts?.font?.fontId == importedFont.fontId
            val isDecorativeFont: Boolean = uiState.value.appearance?.settings?.decorativeFontId == importedFont.fontId
            importedFontStore.deleteFont(fontId = importedFont.fontId)
            if (isChosenFont) {
                appearanceSettingsRepository.setFont(fontId = FontId.SYSTEM)
            }
            if (isDecorativeFont) {
                appearanceSettingsRepository.setDecorativeFont(fontId = null)
            }
        }
    }

    /** Persists the Accent colour, or Material You to follow the wallpaper. */
    override fun setAccentColor(accentColor: AccentColor) {
        viewModelScope.launchLogged(message = "Failed to store the Accent colour") {
            appearanceSettingsRepository.setAccentColor(accentColor)
        }
    }

    /** Restores every Appearance setting to its default. */
    fun resetAppearance() {
        viewModelScope.launchLogged(message = "Failed to reset the appearance settings") {
            appearanceSettingsRepository.reset()
        }
    }

    /** Clears every Custom icon while keeping custom names. */
    fun resetCustomIcons() = prefsRepo.resetCustomIcons()

    /** Shows [item] in the App List again, keeping its custom name and Custom icon. */
    fun unhide(item: Launchable) = prefsRepo.setHidden(item = item, hidden = false)

    /** Persists whether Rail hides a Locked Private Space container. */
    fun setHidePrivateSpaceWhenLocked(hide: Boolean) = prefsRepo.setHidePrivateSpaceWhenLocked(hide)

    /** Persists which screen edges scrub the Rail. */
    fun setScrubEdges(edges: ScrubEdges) = prefsRepo.setScrubEdges(edges)

    /** Persists the screen side where the Rail is drawn. */
    fun setRailSide(side: RailSide) = prefsRepo.setRailSide(side)

    /** Persists how the App List orders the Launchables inside each group. */
    fun setAppListOrder(order: AppListOrder) = prefsRepo.setAppListOrder(order)

    /** Persists whether the App List ranks Folders by use instead of keeping them last in their group. */
    fun setRankFoldersByUse(enabled: Boolean) = prefsRepo.setRankFoldersByUse(enabled)

    /** Persists whether the App List shows the Recently installed section. */
    fun setShowRecentlyInstalled(enabled: Boolean) = prefsRepo.setShowRecentlyInstalled(enabled)

    /** Persists whether the Rail plays its tick haptics while scrubbing. */
    fun setRailHaptics(enabled: Boolean) = prefsRepo.setRailHaptics(enabled)

    /** Persists whether the Rail draws its marks. */
    fun setShowRail(enabled: Boolean) = prefsRepo.setShowRail(enabled)

    /** Persists whether double-tapping the Rail, a Rail scrub strip or an empty area of Home, the App List or Search locks the screen. */
    fun setDoubleTapToSleep(enabled: Boolean) = prefsRepo.setDoubleTapToSleep(enabled)

    /** Persists whether Home shows the Floating button. */
    fun setFloatingButtonEnabled(enabled: Boolean) {
        viewModelScope.launchLogged(message = "Failed to change whether the Floating button shows") {
            floatingButtonSettingsRepository.setEnabled(enabled)
        }
    }

    /** Persists the physical [corner] the Floating button sits in. */
    fun setFloatingButtonCorner(corner: FloatingButtonCorner) {
        viewModelScope.launchLogged(message = "Failed to change the Floating button corner") {
            floatingButtonSettingsRepository.setCorner(corner)
        }
    }

    /** Persists the Floating button's vertical offset of [offsetDp] above its default bottom position. */
    fun setFloatingButtonVerticalOffset(offsetDp: Int) {
        viewModelScope.launchLogged(message = "Failed to change the Floating button vertical offset") {
            floatingButtonSettingsRepository.setVerticalOffset(offsetDp)
        }
    }

    /** Opens the Floating button action picker for [slot] with an empty query. */
    fun openFloatingButtonActionPicker(slot: FloatingButtonActionSlot) {
        floatingButtonShortcutPickerSlot.value = null
        floatingButtonActionPickerHolder.open(target = slot)
    }

    /** Requests the Floating button Shortcut picker for [slot], keeping its action picker up until it is ready. */
    fun openFloatingButtonShortcutPicker(slot: FloatingButtonActionSlot) {
        floatingButtonShortcutPickerSlot.value = slot
    }

    /** Closes the Floating button action picker and cancels any pending Shortcut picker. */
    fun closeFloatingButtonActionPicker() {
        floatingButtonShortcutPickerSlot.value = null
        floatingButtonActionPickerHolder.close()
    }

    /** Closes the Floating button Shortcut picker for [slot] and returns to its action picker. */
    fun dismissFloatingButtonShortcutPicker(slot: FloatingButtonActionSlot) {
        floatingButtonShortcutPickerSlot.value = null
        floatingButtonActionPickerHolder.open(target = slot)
    }

    /** Updates the Floating button action picker query. */
    fun setFloatingButtonActionQuery(query: String) {
        floatingButtonActionPickerHolder.setQuery(query)
    }

    /** Persists [action] for the Floating button's [slot] and closes its pickers. */
    fun setFloatingButtonAction(slot: FloatingButtonActionSlot, action: TapAction) {
        viewModelScope.launchLogged(message = "Failed to change the Floating button action") {
            floatingButtonSettingsRepository.setAction(slot = slot, action = action)
        }
        closeFloatingButtonActionPicker()
    }

    /** Persists whether Home shows the Home suggestions. */
    fun setSuggestOftenUsedApps(enabled: Boolean) = prefsRepo.setSuggestOftenUsedApps(enabled)

    /** Persists whether Home may rotate with the system. */
    fun setRotateHome(enabled: Boolean) = prefsRepo.setRotateHome(enabled)

    /** Persists whether Home asks to become the default Home app. */
    fun setDefaultLauncherPromptEnabled(enabled: Boolean) = prefsRepo.setDefaultLauncherPromptEnabled(enabled)

    /** Lets Home suggest every Launchable the user stopped suggesting again. */
    fun resetStoppedSuggestions() {
        viewModelScope.launchLogged(message = "Failed to reset the stopped suggestions") { stoppedSuggestionRepo.reset() }
    }

    /** Writes a Backup file of the stored setup to Downloads, unless one is already being written. */
    fun createBackup() = backupRepository.createBackup()

    /** Writes a Backup file of the stored setup to Downloads and asks the screen to share it, unless one is already being written. */
    fun shareBackup() = backupRepository.shareBackup()

    /** Shows that the written Backup file could not be shared, keeping the file in Downloads. */
    fun reportShareFailure() = backupRepository.reportShareFailure()

    /** Reads the Backup file [uri] the user picked, showing its preview or why Rail rejected it. */
    fun previewBackup(uri: Uri) {
        backupPreviewJob?.cancel()
        pickedBackupUri = uri
        backupPreviewResult.value = null
        isReadingBackupPreviewState.value = true
        backupPreviewJob = viewModelScope.launchLogged(message = "Failed to read the Backup file") {
            try {
                val result: BackupPreviewResult = backupRepository.previewBackup(uri = uri)
                if (pickedBackupUri == uri) {
                    backupPreviewResult.value = result
                }
            } finally {
                if (pickedBackupUri == uri) {
                    isReadingBackupPreviewState.value = false
                }
            }
        }
    }

    /** Restores the previewed Backup file, replacing the stored setup and restarting Rail. */
    fun restoreBackup() {
        val uri: Uri = pickedBackupUri ?: run {
            Timber.w("No Backup file was picked to restore")
            return
        }
        backupPreviewJob?.cancel()
        backupPreviewJob = null
        backupPreviewResult.value = null
        backupRepository.restoreBackup(uri = uri)
    }

    /** Closes the Backup preview. */
    fun dismissBackupPreview() {
        backupPreviewJob?.cancel()
        backupPreviewJob = null
        pickedBackupUri = null
        backupPreviewResult.value = null
        isReadingBackupPreviewState.value = false
    }

    /** Persists whether swiping down on Home expands the notification shade. */
    fun setExpandNotificationsOnSwipeDown(enabled: Boolean) = prefsRepo.setExpandNotificationsOnSwipeDown(enabled)

    /** Persists whether swiping up on Home opens Search. */
    fun setOpenSearchOnSwipeUp(enabled: Boolean) = searchSettings.setOpenSearchOnSwipeUp(enabled)

    /** Persists whether pressing Home on Home opens Search. */
    fun setOpenSearchOnHomePress(enabled: Boolean) = prefsRepo.setOpenSearchOnHomePress(enabled)

    /** Persists whether Search shows Search suggestions before typing. */
    fun setSearchSuggestions(enabled: Boolean) = searchSettings.setSearchSuggestions(enabled)

    /** Persists whether Search shows Hidden apps in its results. */
    fun setSearchShowHiddenApps(enabled: Boolean) = searchSettings.setSearchShowHiddenApps(enabled)

    /** Persists whether Auto-launch opens the only matching Launchable. */
    fun setSearchAutoLaunch(enabled: Boolean) = prefsRepo.setSearchAutoLaunch(enabled)

    /** Persists whether Search anchors its results at the bottom. */
    fun setSearchBottomAnchoredResults(enabled: Boolean) = prefsRepo.setSearchBottomAnchoredResults(enabled)

    /** Persists whether Search shows the Calculator row. */
    fun setSearchCalculatorRow(enabled: Boolean) = searchSettings.setSearchCalculatorRow(enabled)

    /** Persists whether Search shows the typed-URL and Web search rows. */
    fun setSearchWebRow(enabled: Boolean) = prefsRepo.setSearchWebRow(enabled)

    /** Persists whether Search shows the Play Store row. */
    fun setSearchPlayStoreRow(enabled: Boolean) = prefsRepo.setSearchPlayStoreRow(enabled)

    /** Persists whether Search fetches Web suggestions from the Search engine while typing. */
    fun setSearchWebSuggestions(enabled: Boolean) = searchSettings.setSearchWebSuggestions(enabled)

    /** Persists whether Search shows Contact rows, asking for the Contacts permission first when it turns on. */
    fun setSearchContacts(enabled: Boolean) {
        searchContactsUiEvents.report(searchSettings.setSearchContacts(enabled))
    }

    /** Persists the Contact results switch from the permission result and reports a permanent denial. */
    fun onContactsPermissionResult(granted: Boolean, canAskAgain: Boolean) {
        searchContactsUiEvents.report(searchSettings.onContactsPermissionResult(granted = granted, canAskAgain = canAskAgain))
    }

    /** Rechecks the Contacts permission so the Contact results switch follows a change made outside Rail. */
    fun refreshContactsPermission() = searchSettings.refreshContactsPermission()

    /** Persists the Search engine the Web search row uses. */
    fun setSearchEngine(engine: SearchEngine) = prefsRepo.setSearchEngine(engine)

    /** Persists the custom Search engine template and makes it the Search engine. */
    fun setCustomSearchEngineTemplate(template: String) = prefsRepo.setCustomSearchEngineTemplate(template)
}
