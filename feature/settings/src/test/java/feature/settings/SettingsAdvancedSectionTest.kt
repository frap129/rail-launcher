package feature.settings

import androidx.compose.ui.test.SemanticsNodeInteraction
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
import core.data.backup.BackupCounts
import core.data.backup.BackupFileFormat
import core.data.backup.BackupPreviewResult
import core.data.backup.BackupRejection
import core.data.backup.BackupRestoreState
import core.data.backup.BackupState
import core.data.testing.TEST_BACKUP_PREVIEW
import core.data.testing.TEST_SDK
import core.ui.R as CoreUiR
import core.ui.composables.getString
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val INPUT_VERSION_NAME: String = "9.8.7"
private const val INPUT_BACKUP_FILE_NAME: String = "rail-backup-2026-12-04-164712" + BackupFileFormat.FILE_EXTENSION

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
    fun `given main Settings, when Themes is tapped, then the Themes screen is requested`() {
        var actualRequests: Int = 0
        setMainContent(toThemes = { actualRequests++ })
        composeRule.showSettingsLabel(getString(R.string.themes)).performClick()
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
        assertRowActionRequests(getString(R.string.replay_onboarding)) { onAction ->
            createAdvancedActions(onReplayOnboarding = onAction)
        }
    }

    @Test
    fun `given Advanced settings, when Restart Rail is tapped, then restart is requested`() {
        assertRowActionRequests(getString(R.string.restart_rail)) { onAction ->
            createAdvancedActions(onRestartRail = onAction)
        }
    }

    @Test
    fun `given Advanced settings, when Change default launcher is tapped, then the request is made`() {
        assertRowActionRequests(getString(R.string.change_default_launcher)) { onAction ->
            createAdvancedActions(onChangeDefaultLauncher = onAction)
        }
    }

    @Test
    fun `given Advanced settings, when Uninstall Rail is tapped, then uninstall is requested`() {
        assertRowActionRequests(getString(R.string.uninstall_rail)) { onAction ->
            createAdvancedActions(onUninstallRail = onAction)
        }
    }

    @Test
    fun `given Advanced settings, when Create backup is tapped, then a backup is requested`() {
        assertRowActionRequests(getString(R.string.create_backup)) { onAction ->
            createAdvancedActions(onCreateBackup = onAction)
        }
    }

    @Test
    fun `given Advanced settings, when Share backup is tapped, then a share is requested`() {
        assertRowActionRequests(getString(R.string.share_backup)) { onAction ->
            createAdvancedActions(onShareBackup = onAction)
        }
    }

    @Test
    fun `given Advanced settings, when Restore backup is tapped, then the picker is requested`() {
        assertRowActionRequests(getString(R.string.restore_backup)) { onAction ->
            createAdvancedActions(onRestoreBackup = onAction)
        }
    }

    @Test
    fun `given a checked backup, when its preview loads, then its date, version, counts and warning are shown and announced`() {
        val expectedYear: String = TEST_BACKUP_PREVIEW.createdAt.atOffset(ZoneOffset.UTC).year.toString()
        setMainContent(backupPreview = BackupPreviewResult.Ready(preview = TEST_BACKUP_PREVIEW))
        composeRule.onNodeWithText(getString(R.string.backup_preview_title)).assertIsDisplayed()
        composeRule.onNode(hasText(expectedYear, substring = true)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(R.string.backup_preview_rail_version, TEST_BACKUP_PREVIEW.railVersionCode))
            .assertIsDisplayed()
        composeRule.onNodeWithText("3 Favorites · 1 Folder · 2 widgets · 4 Themes").assertIsDisplayed()
        composeRule.onNodeWithText(getString(R.string.backup_preview_warning)).assertPoliteLiveRegion()
    }

    @Test
    fun `given a checked backup, when Restore is tapped, then the restore is requested`() {
        var actualRequests: Int = 0
        setMainContent(
            backupPreview = BackupPreviewResult.Ready(preview = TEST_BACKUP_PREVIEW),
            advancedActions = createAdvancedActions(onConfirmRestoreBackup = { actualRequests++ })
        )
        composeRule.onNodeWithText(getString(R.string.restore_confirm)).performClick()
        composeRule.runOnIdle { assertEquals(1, actualRequests) }
    }

    @Test
    fun `given a checked backup with no Themes, when its preview loads, then it shows zero Themes`() {
        assertBackupCounts(
            counts = BackupCounts(favorites = 0, folders = 0, widgets = 0, themes = 0),
            expectedText = "0 Favorites · 0 Folders · 0 widgets · 0 Themes"
        )
    }

    @Test
    fun `given a checked backup with one Theme, when its preview loads, then it shows one Theme`() {
        assertBackupCounts(
            counts = BackupCounts(favorites = 2, folders = 1, widgets = 3, themes = 1),
            expectedText = "2 Favorites · 1 Folder · 3 widgets · 1 Theme"
        )
    }

    @Test
    fun `given a rejected backup, when its rejection loads, then the reason is shown and announced`() {
        setMainContent(backupPreview = BackupPreviewResult.Rejected(rejection = BackupRejection.MADE_BY_NEWER_RAIL))
        composeRule.onNodeWithText(getString(R.string.backup_rejected_title)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(R.string.backup_rejected_made_by_newer_rail)).assertPoliteLiveRegion()
    }

    @Test
    fun `given a backup with an unreadable wallpaper, when its rejection loads, then the reason is shown and announced`() {
        setMainContent(backupPreview = BackupPreviewResult.Rejected(rejection = BackupRejection.UNLOADABLE_WALLPAPER))
        composeRule.onNodeWithText(getString(R.string.backup_rejected_unloadable_wallpaper)).assertPoliteLiveRegion()
    }

    @Test
    fun `given a backup being checked, when Advanced settings load, then the check is announced`() {
        setMainContent(isReadingBackupPreview = true)
        assertAnnouncedAsLiveRegion(text = getString(R.string.backup_checking))
    }

    @Test
    fun `given a backup preview, when Cancel is tapped, then the preview is dismissed`() {
        var actualDismissals: Int = 0
        setMainContent(
            backupPreview = BackupPreviewResult.Ready(preview = TEST_BACKUP_PREVIEW),
            advancedActions = createAdvancedActions(onDismissBackupPreview = { actualDismissals++ })
        )
        composeRule.onNodeWithText(getString(CoreUiR.string.cancel)).performClick()
        composeRule.runOnIdle { assertEquals(1, actualDismissals) }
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
        assertAnnouncedAsLiveRegion(text = getString(R.string.saved_to_downloads, INPUT_BACKUP_FILE_NAME))
    }

    @Test
    fun `given a saved backup, when Advanced settings load, then no progress is shown`() {
        setMainContent(backupState = BackupState.Written(displayName = INPUT_BACKUP_FILE_NAME))
        composeRule.onNodeWithTag(BACKUP_PROGRESS_TEST_TAG).assertDoesNotExist()
    }

    @Test
    fun `given a failed backup, when Advanced settings load, then no progress is shown`() {
        setMainContent(backupState = BackupState.Failed)
        composeRule.onNodeWithTag(BACKUP_PROGRESS_TEST_TAG).assertDoesNotExist()
    }

    @Test
    fun `given a failed backup, when Advanced settings load, then the failure is shown and announced`() {
        setMainContent(backupState = BackupState.Failed)
        assertAnnouncedAsLiveRegion(text = getString(R.string.backup_failed))
    }

    @Test
    fun `given a failed share, when Advanced settings load, then the failure is shown and announced`() {
        setMainContent(backupState = BackupState.ShareFailed)
        assertAnnouncedAsLiveRegion(text = getString(R.string.backup_share_failed))
    }

    @Test
    fun `given a running backup, when Advanced settings load, then the backup rows are disabled`() {
        setMainContent(backupState = BackupState.Running)
        composeRule.showSettingsLabel(getString(R.string.create_backup)).assertIsNotEnabled()
        composeRule.showSettingsLabel(getString(R.string.share_backup)).assertIsNotEnabled()
    }

    @Test
    fun `given a running restore, when Advanced settings load, then progress is shown and announced`() {
        setMainContent(restoreState = BackupRestoreState.Running)
        assertAnnouncedAsLiveRegion(text = getString(R.string.restore_running))
        composeRule.onNodeWithTag(RESTORE_PROGRESS_TEST_TAG).assertExists()
    }

    @Test
    fun `given a running restore, when Advanced settings load, then backup rows are disabled`() {
        setMainContent(restoreState = BackupRestoreState.Running)
        composeRule.showSettingsLabel(getString(R.string.create_backup)).assertIsNotEnabled()
        composeRule.showSettingsLabel(getString(R.string.share_backup)).assertIsNotEnabled()
        composeRule.showSettingsLabel(getString(R.string.restore_backup)).assertIsNotEnabled()
    }

    @Test
    fun `given a failed restore, when Advanced settings load, then the failure is shown and announced`() {
        setMainContent(restoreState = BackupRestoreState.Failed)
        assertAnnouncedAsLiveRegion(text = getString(R.string.restore_failed))
    }

    @Test
    fun `given a completed restore, when Advanced settings load, then the success is announced`() {
        setMainContent(restoreState = BackupRestoreState.Restored)
        assertAnnouncedAsLiveRegion(text = getString(R.string.restore_succeeded))
    }

    @Test
    fun `given a completed restore, when Advanced settings load, then no progress is shown`() {
        setMainContent(restoreState = BackupRestoreState.Restored)
        composeRule.onNodeWithTag(RESTORE_PROGRESS_TEST_TAG).assertDoesNotExist()
    }

    @Test
    fun `given a rejected restore, when Advanced settings load, then no progress is shown`() {
        setMainContent(restoreState = BackupRestoreState.Rejected(rejection = BackupRejection.MADE_BY_NEWER_RAIL))
        composeRule.onNodeWithTag(RESTORE_PROGRESS_TEST_TAG).assertDoesNotExist()
    }

    @Test
    fun `given Advanced settings, when App info is tapped, then Rail's App info is requested`() {
        assertRowActionRequests(getString(CoreUiR.string.app_info)) { onAction ->
            createAdvancedActions(onOpenAppInfo = onAction)
        }
    }

    private fun assertRowActionRequests(label: String, createActions: (onAction: () -> Unit) -> SettingsAdvancedActions) {
        var actualRequests: Int = 0
        setMainContent(advancedActions = createActions { actualRequests++ })
        showAdvancedRow(label).performClick()
        composeRule.runOnIdle { assertEquals(1, actualRequests) }
    }

    private fun assertAnnouncedAsLiveRegion(text: String) {
        composeRule.showSettingsLabel(label = text).assertPoliteLiveRegion()
    }

    private fun showAdvancedRow(label: String): SemanticsNodeInteraction {
        composeRule.showSettingsLabel(label)
        return composeRule.onNode(hasText(label) and hasClickAction()).assertIsDisplayed()
    }

    private fun createAdvancedActions(
        onCreateBackup: () -> Unit = {},
        onShareBackup: () -> Unit = {},
        onRestoreBackup: () -> Unit = {},
        onConfirmRestoreBackup: () -> Unit = {},
        onDismissBackupPreview: () -> Unit = {},
        onRestartRail: () -> Unit = {},
        onDefaultLauncherPromptChange: (Boolean) -> Unit = {},
        onReplayOnboarding: () -> Unit = {},
        onChangeDefaultLauncher: () -> Unit = {},
        onUninstallRail: () -> Unit = {},
        onOpenAppInfo: () -> Unit = {}
    ): SettingsAdvancedActions = SettingsAdvancedActions(
        onDefaultLauncherPromptChange = onDefaultLauncherPromptChange,
        onCreateBackup = onCreateBackup,
        onShareBackup = onShareBackup,
        onRestoreBackup = onRestoreBackup,
        onConfirmRestoreBackup = onConfirmRestoreBackup,
        onDismissBackupPreview = onDismissBackupPreview,
        onReplayOnboarding = onReplayOnboarding,
        onRestartRail = onRestartRail,
        onChangeDefaultLauncher = onChangeDefaultLauncher,
        onUninstallRail = onUninstallRail,
        onOpenAppInfo = onOpenAppInfo
    )

    private fun assertBackupCounts(counts: BackupCounts, expectedText: String) {
        setMainContent(
            backupPreview = BackupPreviewResult.Ready(preview = TEST_BACKUP_PREVIEW.copy(counts = counts))
        )
        composeRule.onNodeWithText(expectedText).assertIsDisplayed()
    }

    private fun setMainContent(
        versionName: String = INPUT_VERSION_NAME,
        defaultLauncherPromptEnabled: Boolean = true,
        backupState: BackupState = BackupState.Idle,
        restoreState: BackupRestoreState = BackupRestoreState.Idle,
        backupPreview: BackupPreviewResult? = null,
        isReadingBackupPreview: Boolean = false,
        advancedActions: SettingsAdvancedActions = createAdvancedActions(),
        toLicences: () -> Unit = {},
        toThemes: () -> Unit = {}
    ) {
        composeRule.setContent {
            SettingsMainScreen(
                hidePrivateSpaceWhenLocked = false,
                isPrivateSpaceAvailable = false,
                toAppearance = {},
                toThemes = toThemes,
                toWidgets = {},
                toPopups = {},
                toSearch = {},
                toHiddenApps = {},
                toLicences = toLicences,
                onHidePrivateSpaceWhenLockedChange = {},
                defaultLauncherPromptEnabled = defaultLauncherPromptEnabled,
                versionName = versionName,
                backupState = backupState,
                restoreState = restoreState,
                backupPreview = backupPreview,
                isReadingBackupPreview = isReadingBackupPreview,
                advancedActions = advancedActions
            )
        }
    }
}
