package core.ui.popups

import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import core.data.launchables.model.LaunchableGroup
import core.data.shortcuts.AppShortcuts
import core.data.shortcuts.ShortcutsResult
import core.data.testing.TEST_SDK
import core.data.testing.createApp
import core.data.testing.createShortcut
import core.ui.R as CoreUiR
import core.ui.composables.RowTestContent
import core.ui.composables.getString
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
class ShortcutPickerSheetTest {
    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    private val inputApp = createApp(name = "Messages", packageName = "com.example.messages")
    private val inputShortcut = createShortcut(packageName = inputApp.packageName, longLabel = "New message")
    private val inputState: ShortcutPickerState.Picking = ShortcutPickerState.Picking(
        groups = listOf(
            ShortcutPickerGroup(
                launchableGroup = LaunchableGroup.InitialGroup(label = "M", items = listOf(inputApp)),
                apps = listOf(AppShortcuts(app = inputApp, result = ShortcutsResult.Available(shortcuts = listOf(inputShortcut))))
            )
        ),
        selectedKeys = emptySet(),
        shortcutsUnavailable = false
    )

    @Test
    fun `chooses one Shortcut as soon as it is tapped`() {
        val actualSelectedKeys: MutableList<String> = mutableListOf()
        composeRule.setContent {
            RowTestContent {
                ShortcutPickerSheet(
                    state = inputState,
                    onRequestHomeRole = {},
                    mode = ShortcutPickerMode.Single { key -> actualSelectedKeys += key },
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithText(inputApp.name).performClick()
        composeRule.onNodeWithText("New message").performClick()

        composeRule.runOnIdle { assertEquals(listOf(inputShortcut.key), actualSelectedKeys) }
        composeRule.onNodeWithText(getString(CoreUiR.string.add)).assertDoesNotExist()
    }

    @Test
    fun `confirms several Shortcuts in multiple mode`() {
        val actualConfirmedKeys: MutableList<List<String>> = mutableListOf()
        composeRule.setContent {
            RowTestContent {
                ShortcutPickerSheet(
                    state = inputState,
                    onRequestHomeRole = {},
                    mode = ShortcutPickerMode.Multiple { keys -> actualConfirmedKeys += keys },
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithText(inputApp.name).performClick()
        composeRule.onNodeWithText("New message").performClick()
        composeRule.onNodeWithText(getString(CoreUiR.string.add)).performClick()

        composeRule.runOnIdle { assertEquals(listOf(listOf(inputShortcut.key)), actualConfirmedKeys) }
    }
}
