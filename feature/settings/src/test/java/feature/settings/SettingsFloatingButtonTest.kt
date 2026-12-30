package feature.settings

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import core.data.folders.Folder
import core.data.homerole.IHomeRoleSource
import core.data.launchables.model.LaunchableGroup
import core.data.prefs.FloatingButtonSettings
import core.data.prefs.TapAction
import core.data.shortcuts.AppShortcuts
import core.data.shortcuts.IShortcutSource
import core.data.shortcuts.ShortcutKey
import core.data.shortcuts.ShortcutResolution
import core.data.shortcuts.ShortcutsResult
import core.data.testing.TEST_SDK
import core.data.testing.createEnabledFloatingButtonSettings
import core.data.testing.createFloatingButtonTargetResolver
import core.data.testing.createShortcutSourceMock
import core.ui.R as CoreUiR
import core.ui.composables.getString
import core.ui.popups.PopupTestBase
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import org.junit.After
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

        composeRule.showSettingsLabel(getString(R.string.floating_button)).performClick()

        composeRule.waitUntil {
            composeRule.onAllNodes(hasText(getString(R.string.floating_button_tap_action))).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.showSettingsLabel(getString(R.string.floating_button)).assertIsOn()
        composeRule.onNodeWithText(getString(R.string.floating_button_tap_action)).assertIsDisplayed()
        composeRule.showSettingsLabel(getString(R.string.floating_button_swipe_up_action))
        composeRule.onNodeWithText(getString(R.string.floating_button_swipe_up_action)).assertIsDisplayed()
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
    fun `does not show None for the Floating button Tap action while its Shortcut resolves`() {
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
}
