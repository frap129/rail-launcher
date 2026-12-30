package core.ui.composables

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Clock
import core.data.icons.model.Icon
import core.data.prefs.TapAction
import core.data.testing.APP_NAME
import core.data.testing.TEST_RAIL_ICON_RES_ID
import core.data.testing.TEST_SDK
import core.ui.R as CoreUiR
import core.ui.widgets.TapActionFixedChoice
import core.ui.widgets.TapActionLaunchable
import core.ui.widgets.TapActionPickerContent
import core.ui.widgets.TapActionPickerState
import core.ui.widgets.TapActionPickerUi
import core.ui.widgets.TapActionShortcutEntry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val APP_KEY: String = "Maps"
private const val DEPENDENCY_SUMMARY: String = "Needs another setting"
private const val SETTINGS_ROW_TITLE: String = "Name"
private const val SWITCH_ROW_TITLE: String = "On Home"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsRowsTest {
    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    private val inputPickerUi: TapActionPickerUi = TapActionPickerUi(
        selected = TapAction.SystemDefault,
        fixedChoices = listOf(
            TapActionFixedChoice(
                action = TapAction.SystemDefault,
                label = CoreUiR.string.system_default,
                leadingIcon = FontAwesomeIcons.Solid.Clock
            ),
            TapActionFixedChoice(action = TapAction.Nothing, label = CoreUiR.string.tap_action_nothing),
            TapActionFixedChoice(action = TapAction.OpenAgenda, label = CoreUiR.string.open_agenda)
        ),
        onSelect = {}
    )
    private val inputPickerState: TapActionPickerState<String> = TapActionPickerState(
        target = "header time",
        isLoaded = true,
        launchables = listOf(
            TapActionLaunchable(
                action = TapAction.Launchable(key = APP_KEY),
                name = APP_NAME,
                icon = Icon.RailIcon(resId = TEST_RAIL_ICON_RES_ID)
            )
        )
    )

    @Test
    fun `paints every tap action picker row with the sheet container colour`() {
        composeRule.assertRowsPaintSheetColor(
            content = { TapActionRows() },
            labels = {
                listOf(
                    composeRule.onNodeWithText(getString(CoreUiR.string.system_default)),
                    composeRule.onNodeWithText(getString(CoreUiR.string.tap_action_nothing)),
                    composeRule.onNodeWithText(getString(CoreUiR.string.open_agenda)),
                    composeRule.onNodeWithText(APP_NAME)
                )
            }
        )
    }

    @Test
    fun `leaves the search field on the background behind it`() {
        composeRule.setContent {
            RowTestContent {
                TapActionRows()
            }
        }

        composeRule.onNodeWithText(getString(CoreUiR.string.search), useUnmergedTree = true)
            .assertPaintsTopEdge(rowTestBackgroundColor)
    }

    @Test
    fun `keeps settings rows on the settings container colour outside sheets`() {
        composeRule.assertRowsPaintColor(
            expectedColor = { MaterialTheme.colorScheme.surface },
            content = {
                SettingsActionRow(title = SETTINGS_ROW_TITLE, onClick = {})
                SettingsSwitchRow(title = SWITCH_ROW_TITLE, checked = true, onCheckedChange = {})
                SettingsDestructiveRow(title = getString(CoreUiR.string.delete_folder), onClick = {})
            },
            labels = {
                listOf(
                    composeRule.onNodeWithText(SETTINGS_ROW_TITLE),
                    composeRule.onNodeWithText(SWITCH_ROW_TITLE),
                    composeRule.onNodeWithText(getString(CoreUiR.string.delete_folder))
                )
            }
        )
    }

    @Test
    fun `disables a switch and shows the summary of its unmet dependency`() {
        setDependencySwitchContent(
            dependency = SettingsSwitchDependency(isMet = false, supportingText = DEPENDENCY_SUMMARY)
        )

        composeRule.onNode(hasText(SWITCH_ROW_TITLE) and hasText(DEPENDENCY_SUMMARY))
            .assertIsDisplayed()
            .assertIsNotEnabled()
    }

    @Test
    fun `disables a switch without a summary when its dependency is met`() {
        setDependencySwitchContent(
            dependency = SettingsSwitchDependency(isMet = true, supportingText = DEPENDENCY_SUMMARY),
            enabled = false
        )

        composeRule.onNodeWithText(SWITCH_ROW_TITLE).assertIsNotEnabled()
        composeRule.onNodeWithText(DEPENDENCY_SUMMARY).assertDoesNotExist()
    }

    @Test
    fun `enables a switch without a summary when its dependency is met`() {
        setDependencySwitchContent(
            dependency = SettingsSwitchDependency(isMet = true, supportingText = DEPENDENCY_SUMMARY)
        )

        composeRule.onNodeWithText(SWITCH_ROW_TITLE).assertIsEnabled()
        composeRule.onNodeWithText(DEPENDENCY_SUMMARY).assertDoesNotExist()
    }

    private fun setDependencySwitchContent(dependency: SettingsSwitchDependency, enabled: Boolean = true) {
        composeRule.setContent {
            SettingsSwitchRow(
                title = SWITCH_ROW_TITLE,
                checked = false,
                onCheckedChange = {},
                enabled = enabled,
                dependency = dependency
            )
        }
    }

    @Test
    fun `lists only the fixed choices and Launchables its owner supplies`() {
        composeRule.setContent {
            TapActionPickerContent(
                state = inputPickerState.copy(target = "custom"),
                pickerUi = inputPickerUi.copy(
                    selected = TapAction.Nothing,
                    fixedChoices = inputPickerUi.fixedChoices.filterNot { choice -> choice.action == TapAction.SystemDefault }
                ),
                onQueryChange = {}
            )
        }

        composeRule.onNodeWithText(getString(CoreUiR.string.tap_action_nothing)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(CoreUiR.string.open_agenda)).assertIsDisplayed()
        composeRule.onNodeWithText(APP_NAME).assertIsDisplayed()
        composeRule.onNodeWithText(getString(CoreUiR.string.system_default)).assertDoesNotExist()
        composeRule.onNodeWithText(getString(CoreUiR.string.shortcuts)).assertDoesNotExist()
    }

    @Test
    fun `opens the Shortcut picker only when the owner supplies its entry`() {
        var actualOpened: Int = 0
        composeRule.setContent {
            TapActionPickerContent(
                state = inputPickerState,
                pickerUi = inputPickerUi.copy(
                    shortcutEntry = TapActionShortcutEntry(
                        label = CoreUiR.string.shortcuts,
                        onClick = { actualOpened++ }
                    )
                ),
                onQueryChange = {}
            )
        }

        composeRule.onNodeWithText(getString(CoreUiR.string.shortcuts)).performClick()

        composeRule.runOnIdle { assertEquals(1, actualOpened) }
    }

    @Composable
    private fun TapActionRows() {
        TapActionPickerContent(
            state = inputPickerState,
            pickerUi = inputPickerUi,
            onQueryChange = {}
        )
    }
}
