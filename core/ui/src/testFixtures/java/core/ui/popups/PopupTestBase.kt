package core.ui.popups

import android.os.UserHandle
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntRect
import core.data.apps.model.App
import core.data.folders.Folder
import core.data.folders.IFolderRepository
import core.data.icons.IIconImageImporter
import core.data.icons.IIconRepository
import core.data.icons.model.Icon
import core.data.icons.model.IconPack
import core.data.launchables.ILaunchableRepository
import core.data.launchables.LaunchableState
import core.data.launchables.model.Launchable
import core.data.launchables.model.LaunchableGroup
import core.data.launchables.model.RailLaunchable
import core.data.popups.IPopupRepository
import core.data.popups.PopupItem
import core.data.prefs.IPreferencesRepository
import core.data.profiles.ProfileKind
import core.data.profiles.ProfileToken
import core.data.shortcuts.AppShortcuts
import core.data.shortcuts.IShortcutPickerSource
import core.data.shortcuts.IShortcutSource
import core.data.shortcuts.ShortcutLaunchable
import core.data.shortcuts.ShortcutsResult
import core.data.testing.MainDispatcherRule
import core.data.testing.PopupRepositoryState
import core.data.testing.TEST_NOTIFICATION_PACKAGE_NAME
import core.data.testing.WORK_USER_ID
import core.data.testing.createApp
import core.data.testing.createFolderRepositoryMock
import core.data.testing.createIconImageImporterMock
import core.data.testing.createIconPackFlow
import core.data.testing.createIconRepositoryMock
import core.data.testing.createLaunchableRepositoryMock
import core.data.testing.createLaunchableState
import core.data.testing.createNotificationProfile
import core.data.testing.createPopupRepositoryMock
import core.data.testing.createPreferencesRepositoryMock
import core.data.testing.createProfileInfo
import core.data.testing.createShortcutPickerSourceMock
import core.data.testing.createShortcutSourceMock
import core.data.widgets.AppWidgetId
import core.ui.layout.HomeEditState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.TestScope
import org.junit.Rule

private const val TEST_INPUT_ROW_TOP_PX: Int = 400
private const val TEST_INPUT_ROW_BOTTOM_PX: Int = 464
private const val TEST_INPUT_ICON_CENTER_X_PX: Float = 32f
private const val TEST_INPUT_ICON_CENTER_Y_PX: Float = 432f

val TEST_INPUT_ANCHOR: PopupRowAnchor = PopupRowAnchor(
    row = PopupRow.Group,
    rowTop = TEST_INPUT_ROW_TOP_PX,
    rowBottom = TEST_INPUT_ROW_BOTTOM_PX,
    iconCenter = Offset(TEST_INPUT_ICON_CENTER_X_PX, TEST_INPUT_ICON_CENTER_Y_PX)
)

val TEST_INPUT_BUTTON_ANCHOR: PopupButtonAnchor = PopupButtonAnchor(
    bounds = IntRect(left = 16, top = 1748, right = 72, bottom = 1804)
)

/** The Pop-up fixtures and collaborator factories the feature tests build their sessions from. */
@OptIn(ExperimentalCoroutinesApi::class)
abstract class PopupTestBase {
    @get:Rule
    val mainDispatcherRule: MainDispatcherRule = MainDispatcherRule()

    protected val profile: UserHandle = createNotificationProfile()
    protected val inputApp: App = createApp(name = "Example", packageName = TEST_NOTIFICATION_PACKAGE_NAME)
    protected val inputOtherApp: App = createApp(name = "Other", packageName = "com.example.other")
    protected val inputPausedApp: App = createApp(
        name = "Paused",
        packageName = "com.example.paused",
        profileInfo = createProfileInfo(userId = WORK_USER_ID, kind = ProfileKind.Work, isQuiet = true),
        badgedLabel = "Work Paused"
    )
    protected val inputRailLaunchable: RailLaunchable = RailLaunchable(
        defaultName = "Rail Settings",
        defaultIcon = Icon.RailIcon(resId = 0),
        deeplink = "rail-launcher://settings/main"
    )
    protected val inputFolder: Folder = Folder(folderId = 1L)
    protected val inputSecondFolder: Folder = Folder(folderId = 2L, name = "Work")
    protected val inputGroups: List<LaunchableGroup> = listOf(
        LaunchableGroup.Star,
        LaunchableGroup.InitialGroup(label = "E", items = listOf(inputApp)),
        LaunchableGroup.Builtin(items = listOf(inputRailLaunchable))
    )
    protected val inputShortcut: ShortcutLaunchable = ShortcutLaunchable(
        packageName = TEST_NOTIFICATION_PACKAGE_NAME,
        shortcutId = "shortcut-id",
        profile = profile,
        shortLabel = "Short label",
        longLabel = "Long label"
    )
    protected val inputOtherShortcut: ShortcutLaunchable = ShortcutLaunchable(
        packageName = inputOtherApp.packageName,
        shortcutId = "other-shortcut-id",
        profile = profile,
        shortLabel = "Other short label",
        longLabel = "Other long label"
    )
    protected val inputAppShortcuts: AppShortcuts = AppShortcuts(
        app = inputApp,
        result = ShortcutsResult.Available(shortcuts = listOf(inputShortcut))
    )
    protected val inputOtherAppShortcuts: AppShortcuts = AppShortcuts(
        app = inputOtherApp,
        result = ShortcutsResult.Available(shortcuts = listOf(inputOtherShortcut))
    )
    private val launchableState: MutableStateFlow<LaunchableState> = MutableStateFlow(
        createLaunchableState(groups = inputGroups, folders = listOf(inputFolder))
    )
    private val shortcutResult: MutableStateFlow<ShortcutsResult> = MutableStateFlow(
        ShortcutsResult.Available(shortcuts = emptyList())
    )
    private val shortcutsWithApps: MutableStateFlow<List<AppShortcuts>> = MutableStateFlow(emptyList())
    private val mockPopupRepositoryState: PopupRepositoryState = PopupRepositoryState()
    private val folders: MutableStateFlow<List<Folder>> = MutableStateFlow(listOf(inputFolder, inputSecondFolder))
    protected val iconPacks: MutableSharedFlow<Set<IconPack>> = createIconPackFlow()
    protected val mockLaunchableRepository: ILaunchableRepository = createLaunchableRepositoryMock(launchableState)
    protected val mockIconRepository: IIconRepository = createIconRepositoryMock(
        inputIcon = inputApp.defaultIcon,
        iconPacks = iconPacks
    )
    protected val mockShortcutSource: IShortcutSource = createShortcutSourceMock(shortcutsResult = shortcutResult)
    protected val mockShortcutPickerSource: IShortcutPickerSource = createShortcutPickerSourceMock(appsWithShortcuts = shortcutsWithApps)
    protected val mockPopupRepository: IPopupRepository = createPopupRepositoryMock(state = mockPopupRepositoryState)
    protected val mockFolderRepository: IFolderRepository = createFolderRepositoryMock(folders)
    protected val mockPreferencesRepository: IPreferencesRepository = createPreferencesRepositoryMock()
    protected val inputHomeEditState: HomeEditState = HomeEditState()

    protected fun setLaunchableGroups(
        groups: List<LaunchableGroup>,
        folders: List<Folder> = listOf(inputFolder),
        keptKeys: Set<ProfileToken> = emptySet()
    ) {
        launchableState.value = createLaunchableState(groups = groups, folders = folders, keptKeys = keptKeys)
    }

    protected fun setFolders(inputFolders: List<Folder>) {
        folders.value = inputFolders
    }

    protected fun setIconPacks(packs: Set<IconPack>) {
        iconPacks.tryEmit(packs)
    }

    protected fun setShortcutResult(result: ShortcutsResult) {
        shortcutResult.value = result
    }

    protected fun setAppsWithShortcuts(apps: List<AppShortcuts>) {
        shortcutsWithApps.value = apps
    }

    protected fun setHiddenShortcuts(ownerKey: String, shortcutIds: Set<String>) {
        mockPopupRepositoryState.hiddenIdsByOwner.update { current -> current + (ownerKey to shortcutIds) }
    }

    protected fun setPopupItems(ownerKey: String, items: List<PopupItem>) {
        mockPopupRepositoryState.itemsByOwner.update { current -> current + (ownerKey to items) }
    }

    protected fun setPopupLaunchables(ownerKey: String, launchables: List<Launchable>) {
        setPopupItems(ownerKey = ownerKey, items = launchables.map { launchable -> PopupItem.Launchable(launchable) })
    }

    protected fun setNotificationsEnabled(enabled: Boolean) {
        mockPopupRepositoryState.notificationsEnabled.value = enabled
    }

    protected fun emitRemovedWidget(appWidgetId: AppWidgetId) {
        mockPopupRepositoryState.removedWidgetIds.tryEmit(appWidgetId)
    }

    protected fun deleteFolder(folder: Folder) {
        folders.value = folders.value.filterNot { existing -> existing.key == folder.key }
    }

    protected fun TestScope.createEditor(
        session: IPopupSession = IPopupSessionImpl(),
        homeEditState: HomeEditState = inputHomeEditState
    ): IPopupEditor = IPopupEditorImpl(
        parentScope = backgroundScope,
        launchableRepository = mockLaunchableRepository,
        shortcutSource = mockShortcutSource,
        popupRepository = mockPopupRepository,
        homeEditState = homeEditState,
        session = session
    )

    protected fun TestScope.createPicker(
        session: IPopupSession = IPopupSessionImpl(),
        homeEditState: HomeEditState = inputHomeEditState
    ): IPopupPicker = IPopupPickerImpl(
        parentScope = backgroundScope,
        launchableRepository = mockLaunchableRepository,
        shortcutPickerSource = mockShortcutPickerSource,
        popupRepository = mockPopupRepository,
        homeEditState = homeEditState,
        session = session
    )

    protected fun TestScope.createIconPicker(
        session: IPopupSession = IPopupSessionImpl(),
        homeEditState: HomeEditState = inputHomeEditState,
        mockIconRepository: IIconRepository = this@PopupTestBase.mockIconRepository,
        mockImageImporter: IIconImageImporter = createIconImageImporterMock()
    ): IIconPicker = IIconPickerImpl(
        parentScope = backgroundScope,
        launchableRepository = mockLaunchableRepository,
        iconRepository = mockIconRepository,
        imageImporter = mockImageImporter,
        preferencesRepository = mockPreferencesRepository,
        homeEditState = homeEditState,
        session = session
    )

    protected fun TestScope.createFolder(
        session: IPopupSession = IPopupSessionImpl(),
        homeEditState: HomeEditState = inputHomeEditState,
        mockFolderRepository: IFolderRepository = this@PopupTestBase.mockFolderRepository
    ): IPopupFolderActions = IPopupFolderActionsImpl(
        parentScope = backgroundScope,
        launchableRepository = mockLaunchableRepository,
        popupRepository = mockPopupRepository,
        folderRepository = mockFolderRepository,
        preferencesRepository = mockPreferencesRepository,
        homeEditState = homeEditState,
        session = session
    )

    protected fun TestScope.createCollaborators(
        session: IPopupSession = IPopupSessionImpl(),
        homeEditState: HomeEditState = inputHomeEditState,
        mockImageImporter: IIconImageImporter = createIconImageImporterMock()
    ): IPopupCollaborators = IPopupCollaboratorsImpl(
        session = session,
        editor = createEditor(session = session, homeEditState = homeEditState),
        picker = createPicker(session = session, homeEditState = homeEditState),
        iconPicker = createIconPicker(session = session, homeEditState = homeEditState, mockImageImporter = mockImageImporter),
        folder = createFolder(session = session, homeEditState = homeEditState)
    )
}
