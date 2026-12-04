package feature.settings

import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import core.data.backup.BackupState
import core.data.testing.TEST_SDK
import core.ui.R as CoreUiR
import core.ui.composables.getString
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val INPUT_VERSION_NAME: String = "9.8.7"
private const val INPUT_BACKUP_FILE_NAME: String = "rail-backup-2026-12-04-164712.rlb"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
class SettingsAdvancedSectionTest {
    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    @Test
    fun `given main Settings, when Licences is tapped, then the Licences screen is requested`() {
        var actualRequests: Int = 0
        setMainContent(toLicences = { actualRequests++ })
        composeRule.showSettingsLabel(getString(R.string.licences)).performClick()
        composeRule.runOnIdle { assertEquals(1, actualRequests) }
    }

    @Test
    fun `given main Settings, when Advanced loads, then its labelled rows and version are shown`() {
        setMainContent()
        composeRule.showSettingsLabel(getString(R.string.advanced))
        showAdvancedRow(getString(R.string.restart_rail))
        showAdvancedRow(getString(R.string.change_default_launcher))
        showAdvancedRow(getString(R.string.uninstall_rail))
        composeRule.showSettingsLabel(getString(CoreUiR.string.app_info))
        composeRule.onNode(
            hasText(getString(CoreUiR.string.app_info)) and hasText(INPUT_VERSION_NAME) and hasClickAction()
        ).assertIsDisplayed()
    }

    @Test
    fun `given Advanced settings, when the default launcher prompt loads, then it is shown on`() {
        setMainContent()
        showAdvancedRow(getString(R.string.default_launcher_prompt)).assertIsOn()
        composeRule.onNodeWithText(getString(R.string.default_launcher_prompt_summary)).assertIsDisplayed()
    }

    @Test
    fun `given Advanced settings, when the prompt is switched off, then the change is reported`() {
        var actualEnabled: Boolean? = null
        setMainContent(
            defaultLauncherPromptEnabled = true,
            advancedActions = createAdvancedActions(onDefaultLauncherPromptChange = { actualEnabled = it })
        )
        showAdvancedRow(getString(R.string.default_launcher_prompt)).performClick()
        composeRule.runOnIdle { assertEquals(false, actualEnabled) }
    }

    @Test
    fun `given Advanced settings, when the prompt is off, then its switch is shown off`() {
        setMainContent(defaultLauncherPromptEnabled = false)
        showAdvancedRow(getString(R.string.default_launcher_prompt)).assertIsOff()
    }

    @Test
    fun `given Advanced settings, when Replay onboarding is shown, then it has a labelled click action`() {
        setMainContent()
        showAdvancedRow(getString(R.string.replay_onboarding)).assertIsDisplayed()
    }

    @Test
    fun `given Advanced settings, when Replay onboarding is tapped, then onboarding is requested`() {
        var actualRequests: Int = 0
        setMainContent(advancedActions = createAdvancedActions(onReplayOnboarding = { actualRequests++ }))
        showAdvancedRow(getString(R.string.replay_onboarding)).performClick()
        composeRule.runOnIdle { assertEquals(1, actualRequests) }
    }

    @Test
    fun `given Advanced settings, when Restart Rail is tapped, then restart is requested`() {
        var actualRestarts: Int = 0
        setMainContent(advancedActions = createAdvancedActions(onRestartRail = { actualRestarts++ }))
        showAdvancedRow(getString(R.string.restart_rail)).performClick()
        composeRule.runOnIdle { assertEquals(1, actualRestarts) }
    }

    @Test
    fun `given Advanced settings, when Change default launcher is tapped, then the request is made`() {
        var actualRequests: Int = 0
        setMainContent(advancedActions = createAdvancedActions(onChangeDefaultLauncher = { actualRequests++ }))
        showAdvancedRow(getString(R.string.change_default_launcher)).performClick()
        composeRule.runOnIdle { assertEquals(1, actualRequests) }
    }

    @Test
    fun `given Advanced settings, when Uninstall Rail is tapped, then uninstall is requested`() {
        var actualRequests: Int = 0
        setMainContent(advancedActions = createAdvancedActions(onUninstallRail = { actualRequests++ }))
        showAdvancedRow(getString(R.string.uninstall_rail)).performClick()
        composeRule.runOnIdle { assertEquals(1, actualRequests) }
    }

    @Test
    fun `given Advanced settings, when Create backup is tapped, then a backup is requested`() {
        var actualRequests: Int = 0
        setMainContent(advancedActions = createAdvancedActions(onCreateBackup = { actualRequests++ }))
        showAdvancedRow(getString(R.string.create_backup)).performClick()
        composeRule.runOnIdle { assertEquals(1, actualRequests) }
    }

    @Test
    fun `given a running backup, when Advanced settings load, then progress is shown and announced`() {
        setMainContent(backupState = BackupState.Running)
        assertAnnouncedAsLiveRegion(text = getString(R.string.backup_creating))
        composeRule.onNodeWithTag(BACKUP_PROGRESS_TEST_TAG).assertExists()
    }

    @Test
    fun `given a saved backup, when Advanced settings load, then its file name is shown and announced`() {
        setMainContent(backupState = BackupState.Written(displayName = INPUT_BACKUP_FILE_NAME))
        assertAnnouncedAsLiveRegion(text = getString(R.string.backup_saved, INPUT_BACKUP_FILE_NAME))
    }

    @Test
    fun `given a failed backup, when Advanced settings load, then the failure is shown and announced`() {
        setMainContent(backupState = BackupState.Failed)
        assertAnnouncedAsLiveRegion(text = getString(R.string.backup_failed))
    }

    @Test
    fun `given a running backup, when Advanced settings load, then Create backup is disabled`() {
        setMainContent(backupState = BackupState.Running)
        composeRule.showSettingsLabel(getString(R.string.create_backup)).assertIsNotEnabled()
    }

    @Test
    fun `given Advanced settings, when App info is tapped, then Rail's App info is requested`() {
        var actualRequests: Int = 0
        setMainContent(advancedActions = createAdvancedActions(onOpenAppInfo = { actualRequests++ }))
        showAdvancedRow(getString(CoreUiR.string.app_info)).performClick()
        composeRule.runOnIdle { assertEquals(1, actualRequests) }
    }

    private fun assertAnnouncedAsLiveRegion(text: String) {
        composeRule.showSettingsLabel(label = text)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
    }

    private fun showAdvancedRow(label: String): SemanticsNodeInteraction {
        composeRule.showSettingsLabel(label)
        return composeRule.onNode(hasText(label) and hasClickAction()).assertIsDisplayed()
    }

    private fun createAdvancedActions(
        onCreateBackup: () -> Unit = {},
        onRestartRail: () -> Unit = {},
        onDefaultLauncherPromptChange: (Boolean) -> Unit = {},
        onReplayOnboarding: () -> Unit = {},
        onChangeDefaultLauncher: () -> Unit = {},
        onUninstallRail: () -> Unit = {},
        onOpenAppInfo: () -> Unit = {}
    ): SettingsAdvancedActions = SettingsAdvancedActions(
        onDefaultLauncherPromptChange = onDefaultLauncherPromptChange,
        onCreateBackup = onCreateBackup,
        onReplayOnboarding = onReplayOnboarding,
        onRestartRail = onRestartRail,
        onChangeDefaultLauncher = onChangeDefaultLauncher,
        onUninstallRail = onUninstallRail,
        onOpenAppInfo = onOpenAppInfo
    )

    private fun setMainContent(
        versionName: String = INPUT_VERSION_NAME,
        defaultLauncherPromptEnabled: Boolean = true,
        backupState: BackupState = BackupState.Idle,
        advancedActions: SettingsAdvancedActions = createAdvancedActions(),
        toLicences: () -> Unit = {}
    ) {
        composeRule.setContent {
            SettingsMainScreen(
                hidePrivateSpaceWhenLocked = false,
                isPrivateSpaceAvailable = false,
                toAppearance = {},
                toWidgets = {},
                toPopups = {},
                toSearch = {},
                toHiddenApps = {},
                toLicences = toLicences,
                onHidePrivateSpaceWhenLockedChange = {},
                defaultLauncherPromptEnabled = defaultLauncherPromptEnabled,
                versionName = versionName,
                backupState = backupState,
                advancedActions = advancedActions
            )
        }
    }
}
