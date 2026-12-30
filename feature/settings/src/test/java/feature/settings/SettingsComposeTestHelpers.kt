package feature.settings

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.LayoutDirection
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
import kotlinx.coroutines.test.TestScope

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

/** Sets the Settings NavHost at [startDestination], reporting its created [NavHostController]. */
fun ComposeContentTestRule.setSettingsScreenContent(
    startDestination: String,
    viewModel: SettingsViewModel,
    railProcess: IRailProcess,
    onNavControllerCreated: (NavHostController) -> Unit
) {
    setContent {
        val navController: NavHostController = rememberNavController()
        SideEffect { onNavControllerCreated(navController) }
        NavHost(navController = navController, startDestination = startDestination) {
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

/** The repositories a composed Settings Gestures and Pop-ups screen stores its settings through. */
internal data class SettingsPopupsContent(
    val mockPreferencesRepository: IPreferencesRepository,
    val mockFloatingButtonSettingsRepository: IFloatingButtonSettingsRepository
)

/** Composes the Gestures and Pop-ups Settings screen over the given preferences, Launchables and collaborators. */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun ComposeContentTestRule.setSettingsPopupsContent(
    testScope: TestScope,
    accessGranted: Boolean = true,
    inputSettings: Settings = Settings(),
    floatingButtonSettings: FloatingButtonSettings = FloatingButtonSettings(),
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
    val mockPreferencesRepository: IPreferencesRepository = createPreferencesRepositoryMock(settings = inputSettings)
    val mockFloatingButtonSettingsRepository: IFloatingButtonSettingsRepository =
        createFloatingButtonSettingsRepositoryMock(floatingButtonSettings)
    val inputPopupSettingsViewModel: PopupSettingsViewModel = createPopupSettingsViewModel(
        scope = testScope.backgroundScope,
        collaborators = collaborators,
        mockPreferencesRepository = mockPreferencesRepository,
        accessCheck = { accessGranted },
        mockFolderRepository = mockFolderRepository,
        mockPopupRepository = mockPopupRepository,
        mockFavoritesRepository = createFavoritesRepositoryMock()
    )
    val inputSettingsViewModel: SettingsViewModel = createSettingsViewModel(
        mockPreferencesRepository = mockPreferencesRepository,
        mockFloatingButtonSettingsRepository = mockFloatingButtonSettingsRepository,
        mockLaunchableRepository = mockLaunchableRepository,
        mockFloatingButtonTargetResolver = mockFloatingButtonTargetResolver,
        mockShortcutPickerSource = mockShortcutPickerSource,
        mockLockScreenSource = mockLockScreenSource,
        homeHeightState = homeHeightState
    )
    val inputPopupSession: IPopupSession = IPopupSessionImpl()
    setContent {
        CompositionLocalProvider(
            LocalResolvedAppearance provides createResolvedAppearance(),
            LocalLayoutDirection provides layoutDirection
        ) {
            SettingsPopupsScreen(
                settingsViewModel = inputSettingsViewModel,
                popupSession = inputPopupSession,
                homeRoleSource = mockHomeRoleSource,
                lockScreenSource = mockLockScreenSource,
                viewModel = inputPopupSettingsViewModel
            )
        }
    }
    return SettingsPopupsContent(
        mockPreferencesRepository = mockPreferencesRepository,
        mockFloatingButtonSettingsRepository = mockFloatingButtonSettingsRepository
    )
}
