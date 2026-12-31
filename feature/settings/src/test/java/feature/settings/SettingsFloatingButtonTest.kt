package feature.settings

import android.content.res.Configuration
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.LayoutDirection
import core.data.apps.model.App
import core.data.folders.Folder
import core.data.homerole.IHomeRoleSource
import core.data.launchables.ILaunchableRepository
import core.data.launchables.LaunchableState
import core.data.launchables.model.LaunchableGroup
import core.data.prefs.FloatingButtonCorner
import core.data.prefs.FloatingButtonSettings
import core.data.prefs.RailSide
import core.data.prefs.Settings
import core.data.prefs.TapAction
import core.data.shortcuts.AppShortcuts
import core.data.shortcuts.IShortcutSource
import core.data.shortcuts.ShortcutKey
import core.data.shortcuts.ShortcutResolution
import core.data.shortcuts.ShortcutsResult
import core.data.testing.TEST_SDK
import core.data.testing.createEnabledFloatingButtonSettings
import core.data.testing.createFloatingButtonTargetResolver
import core.data.testing.createLaunchableRepositoryMock
import core.data.testing.createLoadedLaunchableState
import core.data.testing.createLockedPrivateAppState
import core.data.testing.createPrivateApp
import core.data.testing.createShortcutSourceMock
import core.ui.R as CoreUiR
import core.ui.composables.getString
import core.ui.layout.HomeHeightState
import core.ui.popups.PopupTestBase
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
class SettingsFloatingButtonTest : PopupTestBase() {
    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    private val restorationTester: StateRestorationTester = StateRestorationTester(composeRule)

    private val testScope: TestScope = TestScope(mainDispatcherRule.dispatcher)

    @After
    fun tearDown() {
        testScope.cancel()
    }

    @Test
    fun `turning the Floating button on in Gestures shows its Tap and Swipe-up action rows`() {
        composeRule.setSettingsPopupsContent(
            testScope = testScope,
            floatingButtonSettings = FloatingButtonSettings(enabled = false),
            mockFolderRepository = mockFolderRepository,
            mockPopupRepository = mockPopupRepository,
            collaborators = testScope.createCollaborators()
        )

        composeRule.showSettingsLabel(getString(R.string.floating_button)).assertIsOff()
        composeRule.onNodeWithText(getString(R.string.floating_button_tap_action)).assertDoesNotExist()
        composeRule.onNodeWithText(getString(R.string.floating_button_swipe_up_action)).assertDoesNotExist()
        composeRule.onNodeWithText(getString(R.string.floating_button_corner)).assertDoesNotExist()
        composeRule.onNodeWithText(getString(R.string.floating_button_height)).assertDoesNotExist()

        composeRule.showSettingsLabel(getString(R.string.floating_button)).performClick()

        composeRule.waitUntil {
            composeRule.onAllNodes(hasText(getString(R.string.floating_button_tap_action))).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.showSettingsLabel(getString(R.string.floating_button)).assertIsOn()
        composeRule.onNodeWithText(getString(R.string.floating_button_tap_action)).assertIsDisplayed()
        composeRule.showSettingsLabel(getString(R.string.floating_button_swipe_up_action))
        composeRule.onNodeWithText(getString(R.string.floating_button_swipe_up_action)).assertIsDisplayed()
        composeRule.showSettingsLabel(getString(R.string.floating_button_corner))
        composeRule.onNodeWithText(getString(R.string.floating_button_corner)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(R.string.floating_button_bottom_left)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(R.string.floating_button_bottom_right)).assertIsDisplayed()
        composeRule.showSettingsLabel(getString(R.string.floating_button_height))
        composeRule.onNodeWithText(getString(R.string.floating_button_height)).assertIsDisplayed()
        composeRule.onAllNodesWithText(getString(R.string.none)).assertCountEquals(2)
    }

    @Test
    fun `picks an App, Standalone shortcut or Folder for the Floating button Tap action`() {
        setLaunchableGroups(
            groups = listOf(
                LaunchableGroup.InitialGroup(label = "E", items = listOf(inputApp, inputShortcut)),
                LaunchableGroup.Builtin(items = listOf(inputRailLaunchable))
            )
        )
        composeRule.setSettingsPopupsContent(
            testScope = testScope,
            floatingButtonSettings = FloatingButtonSettings(
                enabled = true,
                tapAction = TapAction.Launchable(key = inputApp.key)
            ),
            mockFolderRepository = mockFolderRepository,
            mockPopupRepository = mockPopupRepository,
            mockLaunchableRepository = mockLaunchableRepository,
            collaborators = testScope.createCollaborators()
        )

        composeRule.showSettingsLabel(getString(R.string.floating_button_tap_action))
        composeRule.onNode(hasText(getString(R.string.floating_button_tap_action)) and hasClickAction()).performClick()

        composeRule.waitUntil {
            composeRule.onAllNodes(hasText(inputShortcut.name)).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodesWithText(inputApp.name).onFirst().assertIsDisplayed()
        composeRule.onNodeWithText(inputShortcut.name).assertIsDisplayed()
        composeRule.onNodeWithText(inputRailLaunchable.name).assertDoesNotExist()
        composeRule.onAllNodesWithText(inputFolder.name).onFirst().assertIsDisplayed()

        composeRule.onNodeWithText(inputShortcut.name).performClick()

        composeRule.waitUntil {
            composeRule.onAllNodesWithText(inputApp.name).fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithText(inputShortcut.name).assertIsDisplayed()
    }

    @Test
    fun `picks a Folder for the Floating button Tap action and names it in the Tap action row`() {
        val inputActionFolder: Folder = Folder(folderId = 9L, name = "Hobbies")
        setLaunchableGroups(
            groups = listOf(LaunchableGroup.InitialGroup(label = "E", items = listOf(inputApp))),
            folders = listOf(inputActionFolder)
        )
        composeRule.setSettingsPopupsContent(
            testScope = testScope,
            floatingButtonSettings = FloatingButtonSettings(enabled = true),
            mockFolderRepository = mockFolderRepository,
            mockPopupRepository = mockPopupRepository,
            mockLaunchableRepository = mockLaunchableRepository,
            collaborators = testScope.createCollaborators()
        )
        composeRule.showSettingsLabel(getString(R.string.floating_button_tap_action))
        composeRule.onNode(hasText(getString(R.string.floating_button_tap_action)) and hasClickAction()).performClick()
        composeRule.waitUntil {
            composeRule.onAllNodes(hasText(inputActionFolder.name)).fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText(inputActionFolder.name).performClick()

        composeRule.waitUntil {
            composeRule.onAllNodes(hasText(getString(CoreUiR.string.open_search))).fetchSemanticsNodes().isEmpty() &&
                composeRule.onAllNodes(hasText(inputActionFolder.name)).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodesWithText(inputActionFolder.name).onFirst().assertIsDisplayed()
    }

    @Test
    fun `lists the Floating button fixed choices above its Launchables and saves the chosen one`() {
        setLaunchableGroups(groups = listOf(LaunchableGroup.InitialGroup(label = "E", items = listOf(inputApp))))
        composeRule.setSettingsPopupsContent(
            testScope = testScope,
            floatingButtonSettings = FloatingButtonSettings(enabled = true),
            mockFolderRepository = mockFolderRepository,
            mockPopupRepository = mockPopupRepository,
            mockLaunchableRepository = mockLaunchableRepository,
            collaborators = testScope.createCollaborators()
        )
        composeRule.showSettingsLabel(getString(R.string.floating_button_tap_action))
        composeRule.onNode(hasText(getString(R.string.floating_button_tap_action)) and hasClickAction()).performClick()

        composeRule.waitUntil {
            composeRule.onAllNodes(hasText(inputApp.name)).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodesWithText(getString(R.string.none)).assertCountEquals(1)
        val actualSearchTop = composeRule.onNodeWithText(getString(CoreUiR.string.open_search))
            .assertIsDisplayed().getUnclippedBoundsInRoot().top
        val actualAppListTop = composeRule.onNodeWithText(getString(CoreUiR.string.open_app_list))
            .assertIsDisplayed().getUnclippedBoundsInRoot().top
        val actualAgendaTop = composeRule.onNodeWithText(getString(CoreUiR.string.open_agenda))
            .assertIsDisplayed().getUnclippedBoundsInRoot().top
        val actualLaunchableTop = composeRule.onNodeWithText(inputApp.name)
            .assertIsDisplayed().getUnclippedBoundsInRoot().top
        assertTrue(actualSearchTop < actualAppListTop)
        assertTrue(actualAppListTop < actualAgendaTop)
        assertTrue(actualAgendaTop < actualLaunchableTop)

        composeRule.onNodeWithText(getString(CoreUiR.string.open_search)).performClick()

        composeRule.waitUntil {
            composeRule.onAllNodesWithText(inputApp.name).fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithText(getString(CoreUiR.string.open_search)).assertIsDisplayed()
    }

    @Test
    fun `chooses a Shortcut for the Floating button Tap action through the Shortcut picker`() {
        assertPicksShortcutForFloatingButtonAction(actionRowLabel = getString(R.string.floating_button_tap_action))
    }

    @Test
    fun `chooses a Shortcut for the Floating button Swipe-up action through the Shortcut picker`() {
        assertPicksShortcutForFloatingButtonAction(actionRowLabel = getString(R.string.floating_button_swipe_up_action))
    }

    @Test
    fun `clears the Floating button Swipe-up action with None while keeping its Tap action`() {
        setLaunchableGroups(groups = listOf(LaunchableGroup.InitialGroup(label = "E", items = listOf(inputApp))))
        composeRule.setSettingsPopupsContent(
            testScope = testScope,
            floatingButtonSettings = FloatingButtonSettings(
                enabled = true,
                tapAction = TapAction.OpenAgenda,
                swipeUpAction = TapAction.OpenSearch
            ),
            mockFolderRepository = mockFolderRepository,
            mockPopupRepository = mockPopupRepository,
            mockLaunchableRepository = mockLaunchableRepository,
            collaborators = testScope.createCollaborators()
        )
        composeRule.showSettingsLabel(getString(R.string.floating_button_swipe_up_action))
        composeRule.onNode(hasText(getString(R.string.floating_button_swipe_up_action)) and hasClickAction()).performClick()
        composeRule.waitUntil {
            composeRule.onAllNodes(hasText(inputApp.name)).fetchSemanticsNodes().isNotEmpty()
        }
        val actualNoneTop = composeRule.onNodeWithText(getString(R.string.none))
            .assertIsDisplayed().getUnclippedBoundsInRoot().top
        val actualSearchTop = composeRule.onAllNodesWithText(getString(CoreUiR.string.open_search)).onLast()
            .assertIsDisplayed().getUnclippedBoundsInRoot().top
        val actualAppListTop = composeRule.onNodeWithText(getString(CoreUiR.string.open_app_list))
            .assertIsDisplayed().getUnclippedBoundsInRoot().top
        val actualAgendaTop = composeRule.onAllNodesWithText(getString(CoreUiR.string.open_agenda)).onLast()
            .assertIsDisplayed().getUnclippedBoundsInRoot().top
        val actualLaunchableTop = composeRule.onNodeWithText(inputApp.name)
            .assertIsDisplayed().getUnclippedBoundsInRoot().top
        assertTrue(actualNoneTop < actualSearchTop)
        assertTrue(actualSearchTop < actualAppListTop)
        assertTrue(actualAppListTop < actualAgendaTop)
        assertTrue(actualAgendaTop < actualLaunchableTop)

        composeRule.onNodeWithText(getString(R.string.none)).performClick()

        composeRule.waitUntil {
            composeRule.onAllNodesWithText(getString(CoreUiR.string.open_search)).fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithText(getString(R.string.floating_button_swipe_up_action)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(CoreUiR.string.open_agenda)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(R.string.none)).assertIsDisplayed()
    }

    @Test
    fun `shows the bottom corner opposite a Start Rail while no corner is chosen`() {
        composeRule.setSettingsPopupsContent(
            testScope = testScope,
            inputSettings = Settings(railSide = RailSide.START),
            floatingButtonSettings = FloatingButtonSettings(enabled = true),
            mockFolderRepository = mockFolderRepository,
            mockPopupRepository = mockPopupRepository,
            collaborators = testScope.createCollaborators()
        )

        composeRule.showSettingsLabel(getString(R.string.floating_button_corner))
        composeRule.onNodeWithText(getString(R.string.floating_button_bottom_right)).assertIsSelected()
    }

    @Test
    fun `shows the physical bottom corner opposite a Start Rail in right-to-left`() {
        composeRule.setSettingsPopupsContent(
            testScope = testScope,
            inputSettings = Settings(railSide = RailSide.START),
            floatingButtonSettings = FloatingButtonSettings(enabled = true),
            mockFolderRepository = mockFolderRepository,
            mockPopupRepository = mockPopupRepository,
            layoutDirection = LayoutDirection.Rtl,
            collaborators = testScope.createCollaborators()
        )

        composeRule.showSettingsLabel(getString(R.string.floating_button_corner))
        composeRule.onNodeWithText(getString(R.string.floating_button_bottom_left)).assertIsSelected()
    }

    @Test
    fun `persists the chosen Floating button corner and shows it selected`() {
        val content: SettingsPopupsContent = composeRule.setSettingsPopupsContent(
            testScope = testScope,
            inputSettings = Settings(railSide = RailSide.START),
            floatingButtonSettings = FloatingButtonSettings(enabled = true),
            mockFolderRepository = mockFolderRepository,
            mockPopupRepository = mockPopupRepository,
            collaborators = testScope.createCollaborators()
        )

        composeRule.showSettingsLabel(getString(R.string.floating_button_corner))
        composeRule.onNodeWithText(getString(R.string.floating_button_bottom_left)).performClick()

        composeRule.waitUntil {
            composeRule.onAllNodes(hasText(getString(R.string.floating_button_bottom_left)) and isSelected())
                .fetchSemanticsNodes().isNotEmpty()
        }
        coVerify(exactly = 1) { content.mockFloatingButtonSettingsRepository.setCorner(FloatingButtonCorner.BOTTOM_LEFT) }
    }

    @Test
    fun `shows the Floating button vertical offset and announces it`() {
        composeRule.setSettingsPopupsContent(
            testScope = testScope,
            floatingButtonSettings = FloatingButtonSettings(enabled = true, verticalOffsetDp = 40),
            mockFolderRepository = mockFolderRepository,
            mockPopupRepository = mockPopupRepository,
            collaborators = testScope.createCollaborators()
        )
        val expectedValue: String = getString(CoreUiR.string.dp_value, 40)

        composeRule.showSettingsLabel(getString(R.string.floating_button_height))
        composeRule.onNodeWithText(expectedValue).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(getString(R.string.floating_button_height))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, expectedValue))
    }

    @Test
    @Config(sdk = [TEST_SDK], qualifiers = "w320dp-h800dp-mdpi")
    fun `shows the clamped vertical offset when Home has not reported a content height and keeps it stored`() {
        val content: SettingsPopupsContent = composeRule.setSettingsPopupsContent(
            testScope = testScope,
            floatingButtonSettings = FloatingButtonSettings(enabled = true, verticalOffsetDp = 400),
            mockFolderRepository = mockFolderRepository,
            mockPopupRepository = mockPopupRepository,
            collaborators = testScope.createCollaborators()
        )

        composeRule.showSettingsLabel(getString(R.string.floating_button_height))
        composeRule.onNodeWithText(getString(CoreUiR.string.dp_value, 296)).assertIsDisplayed()
        coVerify(exactly = 0) { content.mockFloatingButtonSettingsRepository.setVerticalOffset(any()) }
    }

    @Test
    @Config(sdk = [TEST_SDK], qualifiers = "w640dp-h360dp-land-mdpi")
    fun `scales the reported Floating button content height to the current landscape orientation`() {
        val content: SettingsPopupsContent = composeRule.setSettingsPopupsContent(
            testScope = testScope,
            floatingButtonSettings = FloatingButtonSettings(enabled = true, verticalOffsetDp = 29),
            mockFolderRepository = mockFolderRepository,
            mockPopupRepository = mockPopupRepository,
            homeHeightState = createHomeHeightState(
                contentHeightDp = 267,
                homeHeightDp = 800,
                orientation = Configuration.ORIENTATION_PORTRAIT
            ),
            collaborators = testScope.createCollaborators()
        )

        composeRule.showSettingsLabel(getString(R.string.floating_button_height))
        composeRule.onNodeWithText(getString(CoreUiR.string.dp_value, 0)).assertIsDisplayed()
        coVerify(exactly = 0) { content.mockFloatingButtonSettingsRepository.setVerticalOffset(any()) }
    }

    @Test
    fun `persists the chosen Floating button vertical offset`() {
        val content: SettingsPopupsContent = composeRule.setSettingsPopupsContent(
            testScope = testScope,
            floatingButtonSettings = FloatingButtonSettings(enabled = true, verticalOffsetDp = 40),
            mockFolderRepository = mockFolderRepository,
            mockPopupRepository = mockPopupRepository,
            collaborators = testScope.createCollaborators()
        )

        composeRule.showSettingsLabel(getString(R.string.floating_button_height))
        composeRule.onNodeWithContentDescription(getString(R.string.floating_button_height))
            .performSemanticsAction(SemanticsActions.SetProgress) { setProgress -> setProgress(64f) }

        composeRule.waitUntil {
            composeRule.onAllNodesWithText(getString(CoreUiR.string.dp_value, 64)).fetchSemanticsNodes().isNotEmpty()
        }
        coVerify(exactly = 1) { content.mockFloatingButtonSettingsRepository.setVerticalOffset(offsetDp = 64) }
    }

    @Test
    fun `bounds the Floating button vertical offset by Home's reported content height in the capped layout`() {
        assertSliderMaximum(
            homeHeightState = createHomeHeightState(contentHeightDp = 512, homeHeightDp = 640),
            expectedMaxOffsetDp = 152
        )
    }

    @Test
    fun `bounds the Floating button vertical offset by Home's reported content height in the uncapped layout`() {
        assertSliderMaximum(
            homeHeightState = createHomeHeightState(contentHeightDp = 640, homeHeightDp = 640),
            expectedMaxOffsetDp = 216
        )
    }

    @Test
    @Config(sdk = [TEST_SDK], qualifiers = "w320dp-h800dp-mdpi")
    fun `bounds the Floating button vertical offset by the display height when Home has not reported one`() {
        assertSliderMaximum(homeHeightState = HomeHeightState(), expectedMaxOffsetDp = 296)
    }

    private fun assertSliderMaximum(homeHeightState: HomeHeightState, expectedMaxOffsetDp: Int) {
        val content: SettingsPopupsContent = composeRule.setSettingsPopupsContent(
            testScope = testScope,
            floatingButtonSettings = FloatingButtonSettings(enabled = true),
            mockFolderRepository = mockFolderRepository,
            mockPopupRepository = mockPopupRepository,
            homeHeightState = homeHeightState,
            collaborators = testScope.createCollaborators()
        )

        composeRule.showSettingsLabel(getString(R.string.floating_button_height))
        composeRule.onNodeWithContentDescription(getString(R.string.floating_button_height))
            .performSemanticsAction(SemanticsActions.SetProgress) { setProgress -> setProgress(1000f) }

        composeRule.waitUntil {
            composeRule.onAllNodesWithText(getString(CoreUiR.string.dp_value, expectedMaxOffsetDp))
                .fetchSemanticsNodes().isNotEmpty()
        }
        coVerify(exactly = 1) { content.mockFloatingButtonSettingsRepository.setVerticalOffset(offsetDp = expectedMaxOffsetDp) }
    }

    private fun assertPicksShortcutForFloatingButtonAction(actionRowLabel: String) {
        setLaunchableGroups(groups = listOf(LaunchableGroup.InitialGroup(label = "E", items = listOf(inputApp))))
        setAppsWithShortcuts(apps = listOf(inputAppShortcuts))
        val inputShortcutKey: ShortcutKey = checkNotNull(ShortcutKey.parse(inputShortcut.key))
        composeRule.setSettingsPopupsContent(
            testScope = testScope,
            floatingButtonSettings = FloatingButtonSettings(enabled = true),
            mockFolderRepository = mockFolderRepository,
            mockPopupRepository = mockPopupRepository,
            mockLaunchableRepository = mockLaunchableRepository,
            mockFloatingButtonTargetResolver = createFloatingButtonTargetResolver(
                launchableRepository = mockLaunchableRepository,
                shortcutSource = createShortcutSourceMock(
                    resolution = MutableStateFlow(ShortcutResolution(shortcuts = mapOf(inputShortcutKey to inputShortcut)))
                )
            ),
            mockShortcutPickerSource = mockShortcutPickerSource,
            collaborators = testScope.createCollaborators()
        )
        composeRule.showSettingsLabel(actionRowLabel)
        composeRule.onNode(hasText(actionRowLabel) and hasClickAction()).performClick()
        composeRule.waitUntil {
            composeRule.onAllNodes(hasText(getString(CoreUiR.string.shortcuts))).fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText(getString(CoreUiR.string.shortcuts)).performClick()
        composeRule.waitUntil {
            composeRule.onAllNodes(hasText(inputApp.name)).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(inputApp.name).performClick()
        composeRule.waitUntil {
            composeRule.onAllNodes(hasText(inputShortcut.longLabel)).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(inputShortcut.longLabel).performClick()
        composeRule.waitUntil {
            composeRule.onAllNodes(hasText(inputApp.name)).fetchSemanticsNodes().isEmpty() &&
                composeRule.onAllNodes(hasText(inputShortcut.longLabel)).fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onAllNodesWithText(inputShortcut.longLabel).onFirst().assertIsDisplayed()
        composeRule.onNodeWithText(actionRowLabel).assertIsDisplayed()
    }

    @Test
    fun `does not show None or Unavailable for the Floating button Tap action while its Shortcut resolves`() {
        val resolutionFlow: MutableSharedFlow<ShortcutResolution> = MutableSharedFlow()
        val mockShortcutSource: IShortcutSource = mockk()
        every { mockShortcutSource.resolve(any()) } returns resolutionFlow
        composeRule.setSettingsPopupsContent(
            testScope = testScope,
            floatingButtonSettings = createEnabledFloatingButtonSettings(key = inputShortcut.key)
                .copy(swipeUpAction = TapAction.OpenSearch),
            mockFolderRepository = mockFolderRepository,
            mockPopupRepository = mockPopupRepository,
            mockLaunchableRepository = mockLaunchableRepository,
            mockFloatingButtonTargetResolver = createFloatingButtonTargetResolver(
                launchableRepository = mockLaunchableRepository,
                shortcutSource = mockShortcutSource
            ),
            collaborators = testScope.createCollaborators()
        )
        composeRule.showSettingsLabel(getString(R.string.floating_button_tap_action))
        composeRule.onNodeWithText(getString(R.string.floating_button_tap_action)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(R.string.none)).assertDoesNotExist()
        composeRule.onNodeWithText(getString(CoreUiR.string.unavailable)).assertDoesNotExist()
    }

    @Test
    fun `shows Unavailable for both Floating button actions while the Private Space is Locked and names the App when Unlocked`() {
        val inputPrivateApp: App = createPrivateApp(name = "Secret")
        val inputState: MutableStateFlow<LaunchableState> = MutableStateFlow(
            createLockedPrivateAppState(app = inputPrivateApp)
        )
        val mockLaunchableRepository: ILaunchableRepository = createLaunchableRepositoryMock(state = inputState)
        composeRule.setSettingsPopupsContent(
            testScope = testScope,
            floatingButtonSettings = FloatingButtonSettings(
                enabled = true,
                tapAction = TapAction.Launchable(key = inputPrivateApp.key),
                swipeUpAction = TapAction.Launchable(key = inputPrivateApp.key)
            ),
            mockFolderRepository = mockFolderRepository,
            mockPopupRepository = mockPopupRepository,
            mockLaunchableRepository = mockLaunchableRepository,
            collaborators = testScope.createCollaborators()
        )

        composeRule.showSettingsLabel(getString(R.string.floating_button_tap_action))
        composeRule.onNodeWithText(getString(R.string.floating_button_tap_action)).assertIsDisplayed()
        composeRule.showSettingsLabel(getString(R.string.floating_button_swipe_up_action))
        composeRule.onNodeWithText(getString(R.string.floating_button_swipe_up_action)).assertIsDisplayed()
        composeRule.onAllNodesWithText(getString(CoreUiR.string.unavailable)).assertCountEquals(2)
        composeRule.onAllNodesWithText(inputPrivateApp.name).assertCountEquals(0)
        composeRule.onAllNodesWithText(inputPrivateApp.packageName).assertCountEquals(0)
        composeRule.onAllNodesWithContentDescription(inputPrivateApp.name).assertCountEquals(0)
        composeRule.onAllNodesWithContentDescription(inputPrivateApp.packageName).assertCountEquals(0)

        composeRule.runOnIdle {
            inputState.value = createLoadedLaunchableState(launchables = listOf(inputPrivateApp))
        }
        composeRule.waitUntil {
            composeRule.onAllNodesWithText(inputPrivateApp.name).fetchSemanticsNodes().size == 2
        }
        composeRule.onAllNodesWithText(getString(CoreUiR.string.unavailable)).assertCountEquals(0)
        composeRule.onAllNodesWithText(inputPrivateApp.packageName).assertCountEquals(0)
    }

    @Test
    fun `offers the Home role request in the Floating button Shortcut picker`() {
        setLaunchableGroups(groups = listOf(LaunchableGroup.InitialGroup(label = "E", items = listOf(inputApp))))
        setAppsWithShortcuts(apps = listOf(AppShortcuts(app = inputApp, result = ShortcutsResult.Unavailable)))
        val mockHomeRoleSource: IHomeRoleSource = mockk(relaxed = true)
        composeRule.setSettingsPopupsContent(
            testScope = testScope,
            floatingButtonSettings = FloatingButtonSettings(enabled = true),
            mockFolderRepository = mockFolderRepository,
            mockPopupRepository = mockPopupRepository,
            mockLaunchableRepository = mockLaunchableRepository,
            mockShortcutPickerSource = mockShortcutPickerSource,
            mockHomeRoleSource = mockHomeRoleSource,
            collaborators = testScope.createCollaborators()
        )
        composeRule.showSettingsLabel(getString(R.string.floating_button_tap_action))
        composeRule.onNode(hasText(getString(R.string.floating_button_tap_action)) and hasClickAction()).performClick()
        composeRule.waitUntil {
            composeRule.onAllNodes(hasText(getString(CoreUiR.string.shortcuts))).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(getString(CoreUiR.string.shortcuts)).performClick()
        composeRule.waitUntil {
            composeRule.onAllNodes(hasText(getString(CoreUiR.string.set_rail_as_home))).fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText(getString(CoreUiR.string.set_rail_as_home)).performClick()

        verify(exactly = 1) { mockHomeRoleSource.createHomeRoleRequestIntent() }
    }

    @Test
    @Config(sdk = [TEST_SDK], qualifiers = "w320dp-h800dp-mdpi")
    fun `opens the Floating button section at its rows in portrait`() {
        assertFloatingButtonSectionAtRows()
    }

    @Test
    @Config(sdk = [TEST_SDK], qualifiers = "w640dp-h360dp-land-mdpi")
    fun `opens the Floating button section at its rows in landscape`() {
        assertFloatingButtonSectionAtRows()
    }

    @Test
    @Config(sdk = [TEST_SDK], qualifiers = "w320dp-h800dp-mdpi")
    fun `opens the Floating button section at its rows at a large font scale`() {
        assertFloatingButtonSectionAtRows(fontScale = 2f)
    }

    @Test
    fun `keeps the plain Gestures and Pop-ups screen at the top`() {
        val inputListState: LazyListState = LazyListState()
        setFloatingButtonSectionContent(section = null, inputListState = inputListState)
        composeRule.waitForIdle()

        assertEquals(0, inputListState.firstVisibleItemIndex)
        composeRule.onNodeWithText(getString(R.string.gestures)).assertIsDisplayed()
    }

    @Test
    @Config(sdk = [TEST_SDK], qualifiers = "w640dp-h360dp-land-mdpi")
    fun `keeps the Floating button switch on screen when it is off at load and turning it on does not move the list`() {
        val inputSettingsFlow: MutableStateFlow<FloatingButtonSettings> = MutableStateFlow(FloatingButtonSettings(enabled = false))
        val inputListState: LazyListState = LazyListState()
        setFloatingButtonSectionContent(
            inputListState = inputListState,
            floatingButtonSettingsFlow = inputSettingsFlow
        )
        composeRule.waitForIdle()

        assertEquals(4, inputListState.firstVisibleItemIndex)
        composeRule.onNodeWithText(getString(R.string.floating_button)).assertIsDisplayed()

        composeRule.runOnIdle { inputSettingsFlow.value = FloatingButtonSettings(enabled = true) }
        composeRule.waitUntil {
            composeRule.onAllNodes(hasText(getString(R.string.floating_button_tap_action))).fetchSemanticsNodes().isNotEmpty()
        }

        assertEquals(4, inputListState.firstVisibleItemIndex)
        composeRule.onNodeWithText(getString(R.string.floating_button)).assertIsDisplayed()
    }

    @Test
    fun `lands on the Floating button rows when the settings load after the first frame`() {
        val inputSettingsFlow: MutableSharedFlow<Settings> = MutableSharedFlow(extraBufferCapacity = 1)
        val inputListState: LazyListState = LazyListState()
        setFloatingButtonSectionContent(
            inputListState = inputListState,
            inputSettingsFlow = inputSettingsFlow
        )
        composeRule.waitForIdle()
        assertEquals(0, inputListState.firstVisibleItemIndex)
        composeRule.onNodeWithText(getString(R.string.floating_button_tap_action)).assertDoesNotExist()

        composeRule.runOnIdle { inputSettingsFlow.tryEmit(Settings()) }
        composeRule.waitUntil {
            composeRule.onAllNodes(hasText(getString(R.string.floating_button_tap_action))).fetchSemanticsNodes().isNotEmpty()
        }

        assertEquals(5, inputListState.firstVisibleItemIndex)
        assertFloatingButtonRowsShown()
    }

    @Test
    fun `does not scroll back after the user scrolls away and a setting changes`() {
        val inputSettingsFlow: MutableStateFlow<FloatingButtonSettings> = MutableStateFlow(FloatingButtonSettings(enabled = true))
        val inputListState: LazyListState = LazyListState()
        setFloatingButtonSectionContent(
            inputListState = inputListState,
            floatingButtonSettingsFlow = inputSettingsFlow
        )
        composeRule.waitForIdle()
        assertEquals(5, inputListState.firstVisibleItemIndex)

        composeRule.scrollSettingsListTo(listState = inputListState, index = 0)

        composeRule.runOnIdle { inputSettingsFlow.value = inputSettingsFlow.value.copy(corner = FloatingButtonCorner.BOTTOM_LEFT) }
        composeRule.waitForIdle()

        assertEquals(0, inputListState.firstVisibleItemIndex)
    }

    @Test
    fun `does not scroll back after the user scrolls away and the screen recomposes`() {
        val inputListState: LazyListState = LazyListState()
        val inputFontScale: MutableState<Float> = mutableStateOf(1f)
        val inputContent: SettingsPopupsContent = createFloatingButtonSectionContent()
        composeRule.setContent {
            inputContent.content("floating_button", inputListState, inputFontScale.value)
        }
        composeRule.waitForIdle()
        assertEquals(5, inputListState.firstVisibleItemIndex)

        composeRule.scrollSettingsListTo(listState = inputListState, index = 0)

        composeRule.runOnIdle { inputFontScale.value = 1.2f }
        composeRule.waitForIdle()

        assertEquals(0, inputListState.firstVisibleItemIndex)
    }

    @Test
    fun `does not scroll back after the user scrolls away and the screen rotates`() {
        val inputRestoration = RestorableFloatingButtonContent()
        composeRule.waitForIdle()
        assertEquals(5, inputRestoration.listState.firstVisibleItemIndex)

        composeRule.scrollSettingsListTo(listState = inputRestoration.listState, index = 0)
        inputRestoration.restore()

        assertEquals(0, inputRestoration.listState.firstVisibleItemIndex)
    }

    @Test
    @Config(sdk = [TEST_SDK], qualifiers = "w320dp-h800dp-mdpi")
    fun `restores the Floating button rows after process recreation with fresh settings loading later`() {
        val inputRestoration = RestorableFloatingButtonContent()
        composeRule.waitForIdle()
        assertEquals(5, inputRestoration.listState.firstVisibleItemIndex)
        assertEquals(0, inputRestoration.listState.firstVisibleItemScrollOffset)

        inputRestoration.restoreWithFreshSettingsLoadingLater()

        assertEquals(5, inputRestoration.listState.firstVisibleItemIndex)
        assertEquals(0, inputRestoration.listState.firstVisibleItemScrollOffset)
        assertFloatingButtonRowsShown()
    }

    @Test
    @Config(sdk = [TEST_SDK], qualifiers = "w320dp-h800dp-mdpi")
    fun `restores the scrolled position and offset after process recreation with fresh settings loading later`() {
        val inputRestoration = RestorableFloatingButtonContent()
        composeRule.waitForIdle()
        composeRule.scrollSettingsListTo(listState = inputRestoration.listState, index = 5, offset = 24)

        inputRestoration.restoreWithFreshSettingsLoadingLater()

        assertEquals(5, inputRestoration.listState.firstVisibleItemIndex)
        assertEquals(24, inputRestoration.listState.firstVisibleItemScrollOffset)
    }

    private inner class RestorableFloatingButtonContent {
        private var currentContent: SettingsPopupsContent = createFloatingButtonSectionContent()
        private val restoration: RestorableSettingsList = RestorableSettingsList(restorationTester, composeRule) { listState ->
            currentContent.content("floating_button", listState, 1f)
        }
        val listState: LazyListState get() = restoration.listState

        fun restore() = restoration.restore()

        fun restoreWithFreshSettingsLoadingLater() {
            val freshSettingsFlow: MutableSharedFlow<Settings> = MutableSharedFlow(extraBufferCapacity = 1)
            currentContent = createFloatingButtonSectionContent(inputSettingsFlow = freshSettingsFlow)
            restore()
            composeRule.runOnIdle { freshSettingsFlow.tryEmit(Settings()) }
            composeRule.waitUntil {
                composeRule.onAllNodes(hasText(getString(R.string.floating_button_tap_action))).fetchSemanticsNodes().isNotEmpty()
            }
        }
    }

    private fun createFloatingButtonSectionContent(
        inputSettingsFlow: Flow<Settings> = MutableStateFlow(Settings())
    ): SettingsPopupsContent = createSettingsPopupsContent(
        testScope = testScope,
        inputSettingsFlow = inputSettingsFlow,
        floatingButtonSettingsFlow = MutableStateFlow(FloatingButtonSettings(enabled = true)),
        mockFolderRepository = mockFolderRepository,
        mockPopupRepository = mockPopupRepository,
        collaborators = testScope.createCollaborators()
    )

    private fun setFloatingButtonSectionContent(
        section: String? = "floating_button",
        inputListState: LazyListState = LazyListState(),
        inputSettingsFlow: Flow<Settings> = MutableStateFlow(Settings()),
        floatingButtonSettingsFlow: MutableStateFlow<FloatingButtonSettings> =
            MutableStateFlow(FloatingButtonSettings(enabled = true)),
        fontScale: Float = 1f
    ): SettingsPopupsContent = composeRule.setSettingsPopupsContent(
        testScope = testScope,
        inputSettingsFlow = inputSettingsFlow,
        floatingButtonSettingsFlow = floatingButtonSettingsFlow,
        mockFolderRepository = mockFolderRepository,
        mockPopupRepository = mockPopupRepository,
        collaborators = testScope.createCollaborators(),
        section = section,
        inputListState = inputListState,
        fontScale = fontScale
    )

    private fun assertFloatingButtonSectionAtRows(fontScale: Float = 1f) {
        val inputListState: LazyListState = LazyListState()
        setFloatingButtonSectionContent(inputListState = inputListState, fontScale = fontScale)
        composeRule.waitForIdle()

        assertEquals(5, inputListState.firstVisibleItemIndex)
        assertFloatingButtonRowsShown()
    }

    private fun assertFloatingButtonRowsShown() {
        composeRule.onNodeWithText(getString(R.string.floating_button_tap_action)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(R.string.floating_button_swipe_up_action)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(R.string.floating_button_corner)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(R.string.floating_button_height)).assertIsDisplayed()
    }
}
