package feature.settings

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import core.data.folders.IFolderRepository
import core.data.homerole.IHomeRoleSource
import core.data.launchables.ILaunchableRepository
import core.data.popups.IPopupRepository
import core.data.prefs.FloatingButtonSettings
import core.data.prefs.IFloatingButtonSettingsRepository
import core.data.prefs.IFloatingButtonTargetResolver
import core.data.prefs.IPreferencesRepository
import core.data.prefs.Settings
import core.data.shortcuts.IShortcutPickerSource
import core.data.testing.FakeLockScreenSource
import core.data.testing.createFavoritesRepositoryMock
import core.data.testing.createFloatingButtonSettingsRepositoryMock
import core.data.testing.createFloatingButtonTargetResolver
import core.data.testing.createLaunchableRepositoryMock
import core.data.testing.createPreferencesRepositoryMock
import core.data.testing.createShortcutPickerSourceMock
import core.ui.R as CoreUiR
import core.ui.composables.getString
import core.ui.layout.HomeHeightState
import core.ui.popups.IPopupCollaborators
import core.ui.popups.IPopupSession
import core.ui.popups.IPopupSessionImpl
import core.ui.testing.UI_WAIT_TIMEOUT_MILLIS
import core.ui.testing.createResolvedAppearance
import core.ui.theme.LocalResolvedAppearance
import core.util.IRailProcess
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import org.junit.Assert.assertEquals

/** Scrolls the Settings list to [label] and asserts it is shown. */
fun ComposeContentTestRule.showSettingsLabel(label: String): SemanticsNodeInteraction {
    onNode(hasScrollToNodeAction()).performScrollToNode(hasText(label))
    return onNodeWithText(label).assertIsDisplayed()
}

/** Types [name] into the open Save theme dialog and saves it. */
fun ComposeContentTestRule.enterThemeName(name: String) {
    onNode(hasSetTextAction()).performTextInput(name)
    onNode(hasText(getString(CoreUiR.string.save)) and hasAnyAncestor(isDialog())).performClick()
}

/** Asserts this node announces its changes politely to accessibility services. */
fun SemanticsNodeInteraction.assertPoliteLiveRegion(): SemanticsNodeInteraction =
    assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))

/** Waits until a node with [description] is composed and shown. */
fun ComposeContentTestRule.waitForContentDescription(description: String) {
    waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) {
        onAllNodes(hasContentDescription(description)).fetchSemanticsNodes().isNotEmpty()
    }
}

/** Composes [content] through [StateRestorationTester] with a remembered [LazyListState], reporting each state. */
internal fun StateRestorationTester.setRestorableListContent(
    onListState: (LazyListState) -> Unit,
    content: @Composable (LazyListState) -> Unit
) {
    setContent {
        val listState: LazyListState = rememberLazyListState()
        SideEffect { onListState(listState) }
        content(listState)
    }
}

/** Requests the Settings list at [index] and [offset], waits for layout and asserts where it landed. */
internal fun ComposeContentTestRule.scrollSettingsListTo(listState: LazyListState, index: Int, offset: Int = 0) {
    runOnIdle { listState.requestScrollToItem(index = index, scrollOffset = offset) }
    waitForIdle()
    assertEquals(index, listState.firstVisibleItemIndex)
    assertEquals(offset, listState.firstVisibleItemScrollOffset)
}

/** A remembered Settings list state that survives [StateRestorationTester] recreation. */
internal class RestorableSettingsList(
    private val restorationTester: StateRestorationTester,
    private val composeRule: ComposeContentTestRule,
    content: @Composable (LazyListState) -> Unit
) {
    private var actualListState: LazyListState? = null
    val listState: LazyListState get() = requireNotNull(actualListState)

    init {
        restorationTester.setRestorableListContent(
            onListState = { listState -> actualListState = listState }
        ) { listState ->
            content(listState)
        }
    }

    fun restore() {
        restorationTester.emulateSavedInstanceStateRestore()
        composeRule.waitForIdle()
    }
}

/** Sets the Settings NavHost at [startDestination], reporting its created [NavHostController]. */
fun ComposeContentTestRule.setSettingsScreenContent(
    startDestination: String,
    viewModel: SettingsViewModel,
    railProcess: IRailProcess,
    onNavControllerCreated: (NavHostController) -> Unit,
    extraDestinations: NavGraphBuilder.() -> Unit = {}
) {
    setContent {
        val navController: NavHostController = rememberNavController()
        SideEffect { onNavControllerCreated(navController) }
        NavHost(navController = navController, startDestination = startDestination) {
            extraDestinations()
            composable(
                route = settingsDestination.route,
                arguments = settingsDestination.arguments
            ) { backStackEntry ->
                SettingsScreen(
                    navController = navController,
                    backStackEntry = backStackEntry,
                    viewModel = viewModel,
                    railProcess = railProcess
                )
            }
        }
    }
}

/** The repositories a composed Settings Gestures and Pop-ups screen stores its settings through, and the composable that renders it. */
internal data class SettingsPopupsContent(
    val mockPreferencesRepository: IPreferencesRepository,
    val mockFloatingButtonSettingsRepository: IFloatingButtonSettingsRepository,
    val content: @Composable (section: String?, listState: LazyListState, fontScale: Float) -> Unit
)

/** The repositories, ViewModels and Pop-up session a composed Gestures and Pop-ups Settings screen runs on. */
internal data class SettingsPopupsTestWiring(
    val mockPreferencesRepository: IPreferencesRepository,
    val mockFloatingButtonSettingsRepository: IFloatingButtonSettingsRepository,
    val settingsViewModel: SettingsViewModel,
    val popupSettingsViewModel: PopupSettingsViewModel,
    val popupSession: IPopupSession
)

/** Creates the repositories, ViewModels and Pop-up session shared by the Gestures and Pop-ups Settings screen tests. */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun createSettingsPopupsTestWiring(
    testScope: TestScope,
    accessGranted: Boolean = true,
    inputSettings: Settings = Settings(),
    inputSettingsFlow: Flow<Settings> = MutableStateFlow(inputSettings),
    floatingButtonSettingsFlow: MutableStateFlow<FloatingButtonSettings> = MutableStateFlow(FloatingButtonSettings()),
    mockLockScreenSource: FakeLockScreenSource = FakeLockScreenSource(),
    mockFolderRepository: IFolderRepository,
    mockPopupRepository: IPopupRepository,
    mockLaunchableRepository: ILaunchableRepository = createLaunchableRepositoryMock(),
    mockFloatingButtonTargetResolver: IFloatingButtonTargetResolver =
        createFloatingButtonTargetResolver(launchableRepository = mockLaunchableRepository),
    mockShortcutPickerSource: IShortcutPickerSource = createShortcutPickerSourceMock(),
    homeHeightState: HomeHeightState = HomeHeightState(),
    collaborators: IPopupCollaborators
): SettingsPopupsTestWiring {
    val mockPreferencesRepository: IPreferencesRepository = createPreferencesRepositoryMock(
        settings = inputSettings,
        settingsFlow = inputSettingsFlow
    )
    val mockFloatingButtonSettingsRepository: IFloatingButtonSettingsRepository =
        createFloatingButtonSettingsRepositoryMock(floatingButtonSettingsFlow)
    val popupSettingsViewModel: PopupSettingsViewModel = createPopupSettingsViewModel(
        scope = testScope.backgroundScope,
        collaborators = collaborators,
        mockPreferencesRepository = mockPreferencesRepository,
        accessCheck = { accessGranted },
        mockFolderRepository = mockFolderRepository,
        mockPopupRepository = mockPopupRepository,
        mockFavoritesRepository = createFavoritesRepositoryMock()
    )
    val settingsViewModel: SettingsViewModel = createSettingsViewModel(
        mockPreferencesRepository = mockPreferencesRepository,
        mockFloatingButtonSettingsRepository = mockFloatingButtonSettingsRepository,
        mockLaunchableRepository = mockLaunchableRepository,
        mockFloatingButtonTargetResolver = mockFloatingButtonTargetResolver,
        mockShortcutPickerSource = mockShortcutPickerSource,
        mockLockScreenSource = mockLockScreenSource,
        homeHeightState = homeHeightState
    )
    return SettingsPopupsTestWiring(
        mockPreferencesRepository = mockPreferencesRepository,
        mockFloatingButtonSettingsRepository = mockFloatingButtonSettingsRepository,
        settingsViewModel = settingsViewModel,
        popupSettingsViewModel = popupSettingsViewModel,
        popupSession = IPopupSessionImpl()
    )
}

/** Composes the Gestures and Pop-ups Settings screen over the given preferences, Launchables and collaborators. */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun ComposeContentTestRule.setSettingsPopupsContent(
    testScope: TestScope,
    accessGranted: Boolean = true,
    inputSettings: Settings = Settings(),
    inputSettingsFlow: Flow<Settings> = MutableStateFlow(inputSettings),
    floatingButtonSettings: FloatingButtonSettings = FloatingButtonSettings(),
    floatingButtonSettingsFlow: MutableStateFlow<FloatingButtonSettings> = MutableStateFlow(floatingButtonSettings),
    mockLockScreenSource: FakeLockScreenSource = FakeLockScreenSource(),
    mockFolderRepository: IFolderRepository,
    mockPopupRepository: IPopupRepository,
    mockLaunchableRepository: ILaunchableRepository = createLaunchableRepositoryMock(),
    mockFloatingButtonTargetResolver: IFloatingButtonTargetResolver =
        createFloatingButtonTargetResolver(launchableRepository = mockLaunchableRepository),
    mockShortcutPickerSource: IShortcutPickerSource = createShortcutPickerSourceMock(),
    mockHomeRoleSource: IHomeRoleSource = mockk(relaxed = true),
    layoutDirection: LayoutDirection = LayoutDirection.Ltr,
    homeHeightState: HomeHeightState = HomeHeightState(),
    collaborators: IPopupCollaborators,
    section: String? = null,
    inputListState: LazyListState? = null,
    fontScale: Float = 1f
): SettingsPopupsContent {
    val content: SettingsPopupsContent = createSettingsPopupsContent(
        testScope = testScope,
        accessGranted = accessGranted,
        inputSettings = inputSettings,
        inputSettingsFlow = inputSettingsFlow,
        floatingButtonSettingsFlow = floatingButtonSettingsFlow,
        mockLockScreenSource = mockLockScreenSource,
        mockFolderRepository = mockFolderRepository,
        mockPopupRepository = mockPopupRepository,
        mockLaunchableRepository = mockLaunchableRepository,
        mockFloatingButtonTargetResolver = mockFloatingButtonTargetResolver,
        mockShortcutPickerSource = mockShortcutPickerSource,
        mockHomeRoleSource = mockHomeRoleSource,
        layoutDirection = layoutDirection,
        homeHeightState = homeHeightState,
        collaborators = collaborators
    )
    setContent {
        val actualListState: LazyListState = inputListState ?: rememberLazyListState()
        content.content(section, actualListState, fontScale)
    }
    return content
}

/** Creates the Gestures and Pop-ups Settings content and its repositories for tests that control composition. */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun createSettingsPopupsContent(
    testScope: TestScope,
    accessGranted: Boolean = true,
    inputSettings: Settings = Settings(),
    inputSettingsFlow: Flow<Settings> = MutableStateFlow(inputSettings),
    floatingButtonSettingsFlow: MutableStateFlow<FloatingButtonSettings> = MutableStateFlow(FloatingButtonSettings()),
    mockLockScreenSource: FakeLockScreenSource = FakeLockScreenSource(),
    mockFolderRepository: IFolderRepository,
    mockPopupRepository: IPopupRepository,
    mockLaunchableRepository: ILaunchableRepository = createLaunchableRepositoryMock(),
    mockFloatingButtonTargetResolver: IFloatingButtonTargetResolver =
        createFloatingButtonTargetResolver(launchableRepository = mockLaunchableRepository),
    mockShortcutPickerSource: IShortcutPickerSource = createShortcutPickerSourceMock(),
    mockHomeRoleSource: IHomeRoleSource = mockk(relaxed = true),
    layoutDirection: LayoutDirection = LayoutDirection.Ltr,
    homeHeightState: HomeHeightState = HomeHeightState(),
    collaborators: IPopupCollaborators
): SettingsPopupsContent {
    val wiring: SettingsPopupsTestWiring = createSettingsPopupsTestWiring(
        testScope = testScope,
        accessGranted = accessGranted,
        inputSettings = inputSettings,
        inputSettingsFlow = inputSettingsFlow,
        floatingButtonSettingsFlow = floatingButtonSettingsFlow,
        mockLockScreenSource = mockLockScreenSource,
        mockFolderRepository = mockFolderRepository,
        mockPopupRepository = mockPopupRepository,
        mockLaunchableRepository = mockLaunchableRepository,
        mockFloatingButtonTargetResolver = mockFloatingButtonTargetResolver,
        mockShortcutPickerSource = mockShortcutPickerSource,
        homeHeightState = homeHeightState,
        collaborators = collaborators
    )
    val content: @Composable (String?, LazyListState, Float) -> Unit = { section, listState, fontScale ->
        val density: Density = LocalDensity.current
        CompositionLocalProvider(
            LocalResolvedAppearance provides createResolvedAppearance(),
            LocalLayoutDirection provides layoutDirection,
            LocalDensity provides Density(density = density.density, fontScale = fontScale)
        ) {
            SettingsPopupsScreen(
                section = section,
                settingsViewModel = wiring.settingsViewModel,
                popupSession = wiring.popupSession,
                homeRoleSource = mockHomeRoleSource,
                lockScreenSource = mockLockScreenSource,
                viewModel = wiring.popupSettingsViewModel,
                listState = listState
            )
        }
    }
    return SettingsPopupsContent(
        mockPreferencesRepository = wiring.mockPreferencesRepository,
        mockFloatingButtonSettingsRepository = wiring.mockFloatingButtonSettingsRepository,
        content = content
    )
}
