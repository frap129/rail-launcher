package feature.settings

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import android.net.Uri
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import core.data.appearance.IconSize
import core.data.appearance.TextSize
import core.data.appearance.ThemeMode
import core.data.prefs.ClockStyle
import core.data.prefs.HeaderSize
import core.data.prefs.TimeFormat
import core.data.testing.MainDispatcherRule
import core.data.testing.TEST_ICON_PACK_PACKAGE
import core.data.testing.TEST_IMPORTED_FONT_NAME
import core.data.testing.TEST_OTHER_THEME_NAME
import core.data.testing.TEST_SDK
import core.data.testing.TEST_SECOND_IMPORTED_FONT_NAME
import core.data.testing.TEST_THEME_FILE_NAME
import core.data.testing.TEST_THEME_IMPORT_PREVIEW
import core.data.testing.TEST_THEME_NAME
import core.data.testing.TEST_THEME_URI
import core.data.testing.TEST_WALLPAPER_STORED_NAME
import core.data.testing.TimberLogRecorder
import core.data.testing.createTheme
import core.data.testing.createThemeImportRepositoryMock
import core.data.testing.createThemeWallpaperStoreMock
import core.data.testing.createTruncatedJpeg
import core.data.testing.createWallpaperImageFile
import core.data.testing.createWallpaperSourceRecording
import core.data.themes.FIRST_THEME_COPY_NUMBER
import core.data.themes.IThemeImportRepository
import core.data.themes.IThemeRepository
import core.data.themes.ReadyMadeTheme
import core.data.themes.Theme
import core.data.themes.ThemeDuplicateNameFormatter
import core.data.themes.ThemeExportState
import core.data.themes.ThemeImportCommitResult
import core.data.themes.ThemeImportPreview
import core.data.themes.ThemeImportPreviewResult
import core.data.themes.ThemeImportRejection
import core.data.themes.ThemeSnapshot
import core.data.themes.ThemeWallpaper
import core.data.wallpapers.IThemeWallpaperStore
import core.data.wallpapers.IWallpaperSource
import core.data.wallpapers.WallpaperTarget
import core.ui.R as CoreUiR
import core.ui.composables.LifecycleFixture
import core.ui.composables.createLifecycleFixture
import core.ui.composables.getString
import core.ui.model.data.THEME_IMPORT_OPEN_REQUEST_KEY
import core.ui.testing.ActivityResultRegistryContent
import core.ui.testing.BOUNDS_TOLERANCE_DP
import core.ui.testing.KoinRule
import core.ui.testing.RecordingActivityResultRegistry
import core.ui.testing.UI_WAIT_TIMEOUT_MILLIS
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val LONGER_THAN_SNACKBAR_MILLIS: Long = 20_000L
private const val MAX_FONT_COUNT: Int = 64
private const val LONG_FONT_NAME_LENGTH: Int = 60
private const val MAX_ICON_PACK_LENGTH: Int = 255

private class ReadyMadeThemesScreenSetup(
    val context: Context,
    val shippedId: String,
    val shippedName: String,
    val shippedTheme: ReadyMadeTheme,
    val mockThemeRepository: IThemeRepository,
    val viewModel: ThemesViewModel
)

private class NamedReadyMadeThemeResources(private val base: Resources, private val namedResourceId: Int, private val name: () -> String) :
    Resources(base.assets, base.displayMetrics, base.configuration) {
    override fun getIdentifier(name: String?, defType: String?, defPackage: String?): Int = base.getIdentifier(name, defType, defPackage)

    override fun getString(id: Int): String = if (id == namedResourceId) name() else base.getString(id)

    override fun getString(id: Int, vararg formatArgs: Any?): String = base.getString(id, *formatArgs)
}

private class NamedReadyMadeThemeContext(base: Context, namedResourceId: Int, name: () -> String) : ContextWrapper(base) {
    private val namedResources: Resources = NamedReadyMadeThemeResources(
        base = base.resources,
        namedResourceId = namedResourceId,
        name = name
    )

    override fun getResources(): Resources = namedResources
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ThemesScreenTest {
    @get:Rule
    val mainDispatcherRule: MainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    private val restorationTester: StateRestorationTester = StateRestorationTester(composeRule)

    private val inputTheme: Theme = createTheme()
    private val inputOtherTheme: Theme = createTheme(
        id = 2L,
        name = TEST_OTHER_THEME_NAME,
        snapshot = ThemeSnapshot(themeMode = ThemeMode.LIGHT),
        isCurrent = false
    )

    @get:Rule
    val koinRule: KoinRule = KoinRule(listOf(createThemePreviewKoinModule()))

    @Test
    fun `announces each theme card with its name, current state and preview action`() {
        setContent(themes = listOf(inputTheme, inputOtherTheme))

        val expectedCurrentDescription: String = getString(R.string.theme_current_description, TEST_THEME_NAME)
        val actualCurrentCard = composeRule.onNodeWithContentDescription(expectedCurrentDescription)
        actualCurrentCard.assertIsDisplayed().assertHasClickAction()
        assertEquals(
            listOf(expectedCurrentDescription),
            actualCurrentCard.fetchSemanticsNode().config[SemanticsProperties.ContentDescription]
        )
        assertEquals(
            getString(R.string.preview_theme),
            actualCurrentCard.fetchSemanticsNode().config[SemanticsActions.OnClick].label
        )
        composeRule.onNodeWithContentDescription(getString(R.string.theme_not_current_description, TEST_OTHER_THEME_NAME))
            .assertIsDisplayed()
    }

    @Test
    fun `opens the theme preview with an Apply action instead of applying on tap`() {
        var actualAppliedName: String? = null
        var actualAppliedSnapshot: ThemeSnapshot? = null
        setContent(
            themes = listOf(inputTheme),
            onApplyTheme = { name: String, snapshot: ThemeSnapshot, _ ->
                actualAppliedName = name
                actualAppliedSnapshot = snapshot
            }
        )

        clickThemeCard(inputTheme)

        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.preview_of, TEST_THEME_NAME)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(R.string.apply)).assertIsDisplayed().assertHasClickAction()
        composeRule.runOnIdle {
            assertNull(actualAppliedName)
            assertNull(actualAppliedSnapshot)
        }
    }

    @Test
    @Config(sdk = [TEST_SDK], qualifiers = "w320dp-h480dp")
    fun `keeps overflowing preview content between the title row and Apply`() {
        val inputLargeTheme: Theme = createTheme(
            snapshot = ThemeSnapshot(
                clockStyle = ClockStyle.CLASSIC,
                timeFormat = TimeFormat.H24,
                headerSize = HeaderSize.EXTRA_LARGE,
                textSize = TextSize(130),
                iconSize = IconSize.EXTRA_LARGE
            )
        )
        setContent(themes = listOf(inputLargeTheme))

        clickThemeCard(inputLargeTheme)

        val previewNode = composeRule.onNodeWithContentDescription(getString(CoreUiR.string.preview_of, TEST_THEME_NAME))
        previewNode.assertIsDisplayed()
        val previewBounds = previewNode.getUnclippedBoundsInRoot()
        val backBounds = composeRule.onNodeWithContentDescription(getString(CoreUiR.string.back)).getUnclippedBoundsInRoot()
        val applyNode = composeRule.onNodeWithText(getString(R.string.apply))
        applyNode.assertIsDisplayed()
        val applyBounds = applyNode.getUnclippedBoundsInRoot()
        val lastLabelBounds = composeRule.onAllNodesWithText("Delta", useUnmergedTree = true).onFirst().getUnclippedBoundsInRoot()

        assertTrue(previewBounds.top.value >= backBounds.bottom.value - BOUNDS_TOLERANCE_DP)
        assertTrue(previewBounds.bottom.value <= applyBounds.top.value + BOUNDS_TOLERANCE_DP)
        assertTrue(lastLabelBounds.bottom > previewBounds.bottom)
    }

    @Test
    fun `applies the previewed theme when Apply is tapped`() {
        var actualAppliedName: String? = null
        var actualAppliedSnapshot: ThemeSnapshot? = null
        setContent(
            themes = listOf(inputTheme, inputOtherTheme),
            onApplyTheme = { name: String, snapshot: ThemeSnapshot, _ ->
                actualAppliedName = name
                actualAppliedSnapshot = snapshot
            }
        )

        clickThemeCard(inputOtherTheme)
        composeRule.onNodeWithText(getString(R.string.apply)).performClick()

        composeRule.runOnIdle {
            assertEquals(TEST_OTHER_THEME_NAME, actualAppliedName)
            assertEquals(inputOtherTheme.snapshot, actualAppliedSnapshot)
        }
        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.preview_of, TEST_OTHER_THEME_NAME)).assertDoesNotExist()
    }

    @Test
    fun `leaving the preview without applying changes nothing`() {
        var actualAppliedName: String? = null
        setContent(themes = listOf(inputTheme), onApplyTheme = { name: String, _, _ -> actualAppliedName = name })

        clickThemeCard(inputTheme)
        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.back)).performClick()

        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.preview_of, TEST_THEME_NAME)).assertDoesNotExist()
        composeRule.runOnIdle { assertNull(actualAppliedName) }
    }

    @Test
    fun `opening and leaving a theme preview writes nothing`() {
        val mockThemeRepository: IThemeRepository = createThemeRepositoryMock(MutableStateFlow(listOf(inputTheme)))
        val viewModel: ThemesViewModel = createThemesViewModel(themeRepository = mockThemeRepository)
        setThemesScreenContent(viewModel = viewModel)
        val expectedDescription: String = getString(R.string.theme_current_description, TEST_THEME_NAME)
        composeRule.waitForContentDescription(description = expectedDescription)

        composeRule.onNodeWithContentDescription(expectedDescription).performClick()
        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.preview_of, TEST_THEME_NAME)).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.back)).performClick()
        composeRule.waitForIdle()

        coVerify(exactly = 0) { mockThemeRepository.applyTheme(snapshot = any<ThemeSnapshot>()) }
        coVerify(exactly = 0) { mockThemeRepository.saveTheme(any()) }
        coVerify(exactly = 0) { mockThemeRepository.renameTheme(any(), any()) }
        coVerify(exactly = 0) { mockThemeRepository.duplicateTheme(theme = any<Theme>(), formatDuplicateName = any()) }
        coVerify(exactly = 0) { mockThemeRepository.deleteTheme(any()) }
        coVerify(exactly = 0) { mockThemeRepository.undoApply(any()) }
    }

    @Test
    fun `shows the empty state when no themes are saved`() {
        setContent(themes = emptyList())

        composeRule.onNodeWithText(getString(R.string.no_themes)).assertIsDisplayed()
    }

    @Test
    fun `requires a name and reports the entered theme name`() {
        var actualName: String? = null
        setContent(themes = emptyList(), onSaveTheme = { name -> actualName = name })

        composeRule.onNodeWithText(getString(R.string.save_current_look)).performClick()
        composeRule.onNodeWithText(getString(CoreUiR.string.save_theme_title)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(CoreUiR.string.save)).assertIsNotEnabled()
        composeRule.enterThemeName(name = TEST_THEME_NAME)

        composeRule.runOnIdle { assertEquals(TEST_THEME_NAME, actualName) }
    }

    @Test
    fun `offers Undo after applying a theme and restores the look before on Undo`() {
        val inputPreviousLook: ThemeSnapshot = ThemeSnapshot(themeMode = ThemeMode.LIGHT)
        val mockThemeRepository: IThemeRepository = createThemeRepositoryMock(MutableStateFlow(listOf(inputTheme)))
        coEvery { mockThemeRepository.applyTheme(snapshot = inputTheme.snapshot) } returns inputPreviousLook
        coEvery { mockThemeRepository.undoApply(previousLook = inputPreviousLook) } just Runs
        val viewModel: ThemesViewModel = createThemesViewModel(themeRepository = mockThemeRepository)
        setThemesScreenContent(viewModel = viewModel)
        val expectedDescription: String = getString(R.string.theme_current_description, TEST_THEME_NAME)

        applyThemeAndUndo(expectedDescription = expectedDescription, expectedThemeName = TEST_THEME_NAME)

        coVerify(exactly = 1) { mockThemeRepository.undoApply(previousLook = inputPreviousLook) }
    }

    @Test
    fun `replaces the showing Undo Snackbar with the newest Theme and undoes its apply`() {
        val inputFirstPreviousLook: ThemeSnapshot = ThemeSnapshot(themeMode = ThemeMode.DARK)
        val inputSecondPreviousLook: ThemeSnapshot = ThemeSnapshot(themeMode = ThemeMode.LIGHT)
        val mockThemeRepository: IThemeRepository = createThemeRepositoryMock(MutableStateFlow(listOf(inputTheme, inputOtherTheme)))
        coEvery { mockThemeRepository.applyTheme(snapshot = inputTheme.snapshot) } returns inputFirstPreviousLook
        coEvery { mockThemeRepository.applyTheme(snapshot = inputOtherTheme.snapshot) } returns inputSecondPreviousLook
        coEvery { mockThemeRepository.undoApply(any()) } just Runs
        val viewModel: ThemesViewModel = createThemesViewModel(themeRepository = mockThemeRepository)
        setThemesScreenContent(viewModel = viewModel)
        val currentDescription: String = getString(R.string.theme_current_description, TEST_THEME_NAME)
        val otherDescription: String = getString(R.string.theme_not_current_description, TEST_OTHER_THEME_NAME)

        applyThemeAndWaitForSnackbar(expectedDescription = currentDescription, expectedThemeName = TEST_THEME_NAME)
        applyThemeAndWaitForSnackbar(expectedDescription = otherDescription, expectedThemeName = TEST_OTHER_THEME_NAME)
        composeRule.onAllNodesWithText(getString(R.string.theme_applied, TEST_THEME_NAME)).assertCountEquals(0)
        composeRule.waitForIdle()
        composeRule.runOnIdle { assertEquals(TEST_OTHER_THEME_NAME, viewModel.themeAppliedState.value?.themeName) }
        clickUndo()

        coVerify(exactly = 1) { mockThemeRepository.undoApply(previousLook = inputSecondPreviousLook) }
        coVerify(exactly = 0) { mockThemeRepository.undoApply(previousLook = inputFirstPreviousLook) }
    }

    @Test
    fun `offers Edit, Rename, Duplicate and Delete from each theme's actions button`() {
        setContent(themes = listOf(inputTheme, inputOtherTheme))
        val currentActionsDescription: String = getString(R.string.theme_actions, TEST_THEME_NAME)
        val otherActionsDescription: String = getString(R.string.theme_actions, TEST_OTHER_THEME_NAME)

        composeRule.onNodeWithContentDescription(currentActionsDescription).assertIsDisplayed().assertHasClickAction()
        composeRule.onNodeWithContentDescription(otherActionsDescription).assertIsDisplayed().assertHasClickAction()
        composeRule.onNodeWithContentDescription(otherActionsDescription).performClick()

        composeRule.onNodeWithText(TEST_OTHER_THEME_NAME).assertIsDisplayed()
        composeRule.onNodeWithText(getString(R.string.edit_theme)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(R.string.rename_theme)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(R.string.duplicate_theme)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(R.string.delete_theme)).assertIsDisplayed()
    }

    @Test
    fun `reports Create theme from the Themes screen`() {
        var actualRequests: Int = 0
        setContent(themes = emptyList(), onCreateTheme = { actualRequests++ })

        composeRule.onNodeWithText(getString(R.string.create_theme)).performClick()

        composeRule.runOnIdle { assertEquals(1, actualRequests) }
    }

    @Test
    fun `reports Edit theme for the chosen theme`() {
        var actualEditedThemeId: Long? = null
        setContent(themes = listOf(inputTheme, inputOtherTheme), onEditTheme = { themeId -> actualEditedThemeId = themeId })

        clickThemeAction(themeName = TEST_OTHER_THEME_NAME, actionLabel = getString(R.string.edit_theme))

        composeRule.runOnIdle { assertEquals(inputOtherTheme.id, actualEditedThemeId) }
    }

    @Test
    fun `lists ready-made themes under their own heading separately from My themes`() {
        val inputReadyMadeTheme: ReadyMadeTheme = createReadyMadeTheme(isCurrent = true)

        setContent(
            themes = emptyList(),
            readyMadeThemes = mapOf(inputReadyMadeTheme to TEST_READY_MADE_THEME_NAME)
        )

        composeRule.onNodeWithText(getString(R.string.my_themes)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(R.string.no_themes)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(R.string.ready_made_themes)).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(getString(R.string.theme_current_description, TEST_READY_MADE_THEME_NAME))
            .assertIsDisplayed()
    }

    @Test
    fun `does not show the ready-made themes heading when no ready-made themes can be listed`() {
        setContent(themes = emptyList(), readyMadeThemes = emptyMap())

        composeRule.onNodeWithText(getString(R.string.ready_made_themes)).assertDoesNotExist()
    }

    @Test
    fun `opens the ready-made theme preview with Apply instead of applying on tap`() {
        val inputReadyMadeTheme: ReadyMadeTheme = createReadyMadeTheme()
        var actualAppliedName: String? = null
        var actualAppliedSnapshot: ThemeSnapshot? = null
        setContent(
            themes = emptyList(),
            readyMadeThemes = mapOf(inputReadyMadeTheme to TEST_READY_MADE_THEME_NAME),
            onApplyTheme = { name: String, snapshot: ThemeSnapshot, _ ->
                actualAppliedName = name
                actualAppliedSnapshot = snapshot
            }
        )

        composeRule.onNodeWithContentDescription(getString(R.string.theme_not_current_description, TEST_READY_MADE_THEME_NAME))
            .performClick()

        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.preview_of, TEST_READY_MADE_THEME_NAME)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(R.string.apply)).assertIsDisplayed().assertHasClickAction()
        composeRule.runOnIdle {
            assertNull(actualAppliedName)
            assertNull(actualAppliedSnapshot)
        }
        composeRule.onNodeWithText(getString(R.string.apply)).performClick()

        composeRule.runOnIdle {
            assertEquals(TEST_READY_MADE_THEME_NAME, actualAppliedName)
            assertEquals(inputReadyMadeTheme.snapshot, actualAppliedSnapshot)
        }
        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.preview_of, TEST_READY_MADE_THEME_NAME)).assertDoesNotExist()
    }

    @Test
    fun `offers only Edit in the ready-made theme actions`() {
        val inputReadyMadeTheme: ReadyMadeTheme = createReadyMadeTheme()
        var actualEditedTheme: ReadyMadeTheme? = null
        var actualEditedName: String? = null
        var actualFormatter: ThemeDuplicateNameFormatter? = null
        setContent(
            themes = emptyList(),
            readyMadeThemes = mapOf(inputReadyMadeTheme to TEST_READY_MADE_THEME_NAME),
            onEditReadyMadeTheme = { theme, name, formatter ->
                actualEditedTheme = theme
                actualEditedName = name
                actualFormatter = formatter
            }
        )

        composeRule.onNodeWithContentDescription(getString(R.string.theme_actions, TEST_READY_MADE_THEME_NAME)).performClick()

        composeRule.onNodeWithText(TEST_READY_MADE_THEME_NAME).assertIsDisplayed()
        composeRule.onNodeWithText(getString(R.string.edit_theme)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(R.string.save_theme_to_file)).assertDoesNotExist()
        composeRule.onNodeWithText(getString(R.string.share_theme)).assertDoesNotExist()
        composeRule.onNodeWithText(getString(R.string.rename_theme)).assertDoesNotExist()
        composeRule.onNodeWithText(getString(R.string.duplicate_theme)).assertDoesNotExist()
        composeRule.onNodeWithText(getString(R.string.delete_theme)).assertDoesNotExist()
        composeRule.onNodeWithText(getString(R.string.edit_theme)).performClick()

        composeRule.runOnIdle {
            assertEquals(inputReadyMadeTheme, actualEditedTheme)
            assertEquals(TEST_READY_MADE_THEME_NAME, actualEditedName)
            assertEquals(
                getString(R.string.theme_duplicate_name, TEST_READY_MADE_THEME_NAME),
                actualFormatter?.invoke(TEST_READY_MADE_THEME_NAME, FIRST_THEME_COPY_NUMBER)
            )
        }
    }

    @Test
    fun `offers Undo after applying a ready-made theme and restores the look before on Undo`() {
        val inputSetup: ReadyMadeThemesScreenSetup = createReadyMadeThemesScreenSetup()
        val inputPreviousLook: ThemeSnapshot = ThemeSnapshot(themeMode = ThemeMode.DARK)
        coEvery {
            inputSetup.mockThemeRepository.applyTheme(snapshot = inputSetup.shippedTheme.snapshot)
        } returns inputPreviousLook
        coEvery { inputSetup.mockThemeRepository.undoApply(previousLook = inputPreviousLook) } just Runs
        setThemesScreenContent(viewModel = inputSetup.viewModel)
        val expectedDescription: String = getString(R.string.theme_not_current_description, inputSetup.shippedName)

        applyThemeAndUndo(expectedDescription = expectedDescription, expectedThemeName = inputSetup.shippedName)

        coVerify(exactly = 1) { inputSetup.mockThemeRepository.undoApply(previousLook = inputPreviousLook) }
    }

    @Test
    fun `opens the editor on the duplicated saved theme after editing a ready-made theme`() {
        val inputSetup: ReadyMadeThemesScreenSetup = createReadyMadeThemesScreenSetup()
        val inputDuplicateId: Long = 77L
        coEvery {
            inputSetup.mockThemeRepository.duplicateTheme(
                theme = inputSetup.shippedTheme,
                sourceName = inputSetup.shippedName,
                formatDuplicateName = any()
            )
        } returns inputDuplicateId
        var actualOpenedThemeId: Long? = null
        setThemesScreenContent(viewModel = inputSetup.viewModel, onEditTheme = { themeId -> actualOpenedThemeId = themeId })
        val actionsDescription: String = getString(R.string.theme_actions, inputSetup.shippedName)
        composeRule.waitForContentDescription(description = actionsDescription)

        composeRule.onNodeWithContentDescription(actionsDescription).performClick()
        composeRule.onNodeWithText(getString(R.string.edit_theme)).performClick()
        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) { actualOpenedThemeId != null }

        composeRule.runOnIdle { assertEquals(inputDuplicateId, actualOpenedThemeId) }
    }

    @Test
    fun `skips and logs a ready-made theme with no name string`() {
        val inputSetup: ReadyMadeThemesScreenSetup = createReadyMadeThemesScreenSetup(
            additionalReadyMadeThemes = listOf(createReadyMadeTheme(id = TEST_MISSING_READY_MADE_THEME_ID))
        )
        val logRecorder: TimberLogRecorder = TimberLogRecorder()

        logRecorder.record {
            setThemesScreenContent(viewModel = inputSetup.viewModel)
            composeRule.waitForContentDescription(description = getString(R.string.theme_not_current_description, inputSetup.shippedName))
        }

        composeRule.onNodeWithContentDescription(getString(R.string.theme_not_current_description, inputSetup.shippedName))
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription(getString(R.string.theme_actions, TEST_MISSING_READY_MADE_THEME_ID))
            .assertDoesNotExist()
        logRecorder.assertLogged(TEST_MISSING_READY_MADE_THEME_ID)
    }

    @Test
    fun `resolves a ready-made theme name again when the configuration and context change`() {
        val inputSetup: ReadyMadeThemesScreenSetup = createReadyMadeThemesScreenSetup()
        val inputNameResourceId: Int = inputSetup.context.resources.getIdentifier(
            READY_MADE_THEME_NAME_RESOURCE_PREFIX + inputSetup.shippedId,
            "string",
            inputSetup.context.packageName
        )
        var inputNextName: String = inputSetup.shippedName
        val inputContextBefore: Context = NamedReadyMadeThemeContext(
            base = inputSetup.context,
            namedResourceId = inputNameResourceId,
            name = { inputNextName }
        )
        val inputConfigurationBefore: Configuration = Configuration(inputSetup.context.resources.configuration).apply {
            setLocale(Locale.US)
        }
        val inputConfigurationAfter: Configuration = Configuration(inputSetup.context.resources.configuration).apply {
            setLocale(Locale.FRANCE)
        }
        val inputContextState = mutableStateOf(inputContextBefore)
        val inputConfigurationState = mutableStateOf(inputConfigurationBefore)
        val inputSavedStateHandle: SavedStateHandle = SavedStateHandle()
        val mockActivityResultRegistry: RecordingActivityResultRegistry = RecordingActivityResultRegistry()
        composeRule.setContent {
            CompositionLocalProvider(
                LocalContext provides inputContextState.value,
                LocalConfiguration provides inputConfigurationState.value
            ) {
                TestThemesScreen(
                    viewModel = inputSetup.viewModel,
                    inputSavedStateHandle = inputSavedStateHandle,
                    mockActivityResultRegistry = mockActivityResultRegistry
                )
            }
        }
        val expectedInitialDescription: String = getString(R.string.theme_not_current_description, inputSetup.shippedName)
        composeRule.waitForContentDescription(description = expectedInitialDescription)
        composeRule.onNodeWithContentDescription(expectedInitialDescription).assertIsDisplayed()

        composeRule.runOnIdle {
            inputNextName = "Name after"
            inputConfigurationState.value = inputConfigurationAfter
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription(getString(R.string.theme_not_current_description, "Name after"))
            .assertIsDisplayed()

        composeRule.runOnIdle {
            inputContextState.value = NamedReadyMadeThemeContext(
                base = inputSetup.context,
                namedResourceId = inputNameResourceId,
                name = { "Name from new context" }
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription(getString(R.string.theme_not_current_description, "Name from new context"))
            .assertIsDisplayed()
    }

    @Test
    fun `duplicates a theme with the localized copy name formatter`() {
        var actualDuplicated: Theme? = null
        var actualFormatter: ThemeDuplicateNameFormatter? = null
        setContent(
            themes = listOf(inputTheme, inputOtherTheme),
            onDuplicateTheme = { theme, formatter ->
                actualDuplicated = theme
                actualFormatter = formatter
            }
        )

        clickThemeAction(themeName = TEST_OTHER_THEME_NAME, actionLabel = getString(R.string.duplicate_theme))

        composeRule.runOnIdle {
            assertEquals(inputOtherTheme, actualDuplicated)
            assertEquals(
                getString(R.string.theme_duplicate_name, TEST_OTHER_THEME_NAME),
                actualFormatter?.invoke(TEST_OTHER_THEME_NAME, FIRST_THEME_COPY_NUMBER)
            )
            assertEquals(
                getString(R.string.theme_duplicate_name_numbered, TEST_OTHER_THEME_NAME, FIRST_THEME_COPY_NUMBER + 1),
                actualFormatter?.invoke(TEST_OTHER_THEME_NAME, FIRST_THEME_COPY_NUMBER + 1)
            )
        }
    }

    @Test
    fun `renames a theme from its actions and does not accept a blank name`() {
        var actualRenamedTheme: Theme? = null
        var actualName: String? = null
        setContent(
            themes = listOf(inputTheme, inputOtherTheme),
            onRenameTheme = { theme, name ->
                actualRenamedTheme = theme
                actualName = name
            }
        )
        val renameTitle: String = getString(R.string.rename_theme)
        val doneLabel: String = getString(CoreUiR.string.done)

        clickThemeAction(themeName = TEST_OTHER_THEME_NAME, actionLabel = renameTitle)

        composeRule.onNode(hasText(renameTitle) and hasAnyAncestor(isDialog())).assertIsDisplayed()
        composeRule.onNode(hasSetTextAction()).assertTextContains(TEST_OTHER_THEME_NAME)
        composeRule.onNode(hasSetTextAction()).performTextReplacement("   ")
        composeRule.onNodeWithText(doneLabel).assertIsNotEnabled()
        composeRule.onNode(hasSetTextAction()).performTextReplacement(TEST_THEME_NAME)
        composeRule.onNodeWithText(doneLabel).assertIsEnabled().performClick()

        composeRule.runOnIdle {
            assertEquals(inputOtherTheme, actualRenamedTheme)
            assertEquals(TEST_THEME_NAME, actualName)
        }
    }

    @Test
    fun `deletes a theme only after confirmation`() {
        var actualDeleted: Theme? = null
        setContent(themes = listOf(inputTheme, inputOtherTheme), onDeleteTheme = { theme -> actualDeleted = theme })
        val deleteTitle: String = getString(CoreUiR.string.delete_title, TEST_OTHER_THEME_NAME)
        val deleteLabel: String = getString(R.string.delete_theme)

        clickThemeAction(themeName = TEST_OTHER_THEME_NAME, actionLabel = deleteLabel)
        composeRule.onNode(hasText(deleteTitle) and hasAnyAncestor(isDialog())).assertIsDisplayed()
        composeRule.onNodeWithText(getString(CoreUiR.string.cancel)).performClick()
        composeRule.runOnIdle { assertNull(actualDeleted) }
        clickThemeAction(themeName = TEST_OTHER_THEME_NAME, actionLabel = deleteLabel)
        composeRule.onNode(hasText(deleteLabel) and hasAnyAncestor(isDialog())).performClick()

        composeRule.runOnIdle { assertEquals(inputOtherTheme, actualDeleted) }
    }

    @Test
    fun `offers Save to file and Share on a saved theme and reports the chosen theme`() {
        var actualSaved: Theme? = null
        var actualShared: Theme? = null
        setContent(
            themes = listOf(inputTheme, inputOtherTheme),
            onSaveThemeToFile = { theme -> actualSaved = theme },
            onShareTheme = { theme -> actualShared = theme }
        )

        clickThemeAction(themeName = TEST_OTHER_THEME_NAME, actionLabel = getString(R.string.save_theme_to_file))
        composeRule.runOnIdle { assertEquals(inputOtherTheme, actualSaved) }
        clickThemeAction(themeName = TEST_OTHER_THEME_NAME, actionLabel = getString(R.string.share_theme))
        composeRule.runOnIdle { assertEquals(inputOtherTheme, actualShared) }
    }

    @Test
    fun `shows and announces progress while a theme file is being saved`() {
        setContent(themes = emptyList(), exportState = ThemeExportState.Running)

        composeRule.onNodeWithText(getString(R.string.theme_export_saving)).assertIsDisplayed().assertPoliteLiveRegion()
        composeRule.onNodeWithTag(THEME_EXPORT_PROGRESS_TEST_TAG).assertExists()
    }

    @Test
    fun `shows the saved theme file name when a theme file is written`() {
        setContent(
            themes = emptyList(),
            exportState = ThemeExportState.Written(
                displayName = TEST_THEME_FILE_NAME,
                leftOutFontNames = emptyList(),
                isWallpaperLeftOut = false
            )
        )

        composeRule.onNodeWithText(
            getString(R.string.saved_to_downloads, TEST_THEME_FILE_NAME)
        ).assertIsDisplayed().assertPoliteLiveRegion()
        composeRule.onNodeWithTag(THEME_EXPORT_PROGRESS_TEST_TAG).assertDoesNotExist()
    }

    @Test
    fun `tells the user which fonts were left out when a theme file is written`() {
        setContent(
            themes = emptyList(),
            exportState = ThemeExportState.Written(
                displayName = TEST_THEME_FILE_NAME,
                leftOutFontNames = listOf("Test Font", "Other Font"),
                isWallpaperLeftOut = false
            )
        )

        composeRule.onNodeWithText(
            getString(R.string.theme_export_saved_with_left_out, TEST_THEME_FILE_NAME, "fonts: Test Font, Other Font")
        ).assertIsDisplayed().assertPoliteLiveRegion()
    }

    @Test
    fun `shows a clear message when a theme file cannot be saved`() {
        setContent(themes = emptyList(), exportState = ThemeExportState.Failed)

        composeRule.onNodeWithText(getString(R.string.theme_save_failed)).assertIsDisplayed().assertPoliteLiveRegion()
        composeRule.onNodeWithTag(THEME_EXPORT_PROGRESS_TEST_TAG).assertDoesNotExist()
    }

    @Test
    fun `shows a clear message when a theme file cannot be shared`() {
        setContent(
            themes = emptyList(),
            exportState = ThemeExportState.ShareFailed(leftOutFontNames = emptyList(), isWallpaperLeftOut = false)
        )

        composeRule.onNodeWithText(getString(R.string.theme_export_share_failed)).assertIsDisplayed().assertPoliteLiveRegion()
    }

    @Test
    fun `tells the user which fonts were left out when a theme file cannot be shared`() {
        setContent(
            themes = emptyList(),
            exportState = ThemeExportState.ShareFailed(leftOutFontNames = listOf("Test Font"), isWallpaperLeftOut = false)
        )

        composeRule.onNodeWithText(
            getString(R.string.theme_export_share_failed_with_left_out, "fonts: Test Font")
        ).assertIsDisplayed().assertPoliteLiveRegion()
    }

    @Test
    fun `shows the export failure while scrolled to the last theme`() {
        val inputThemes: List<Theme> = createThemesForScrolling()
        setContent(themes = inputThemes, exportState = ThemeExportState.Failed)

        scrollToLastTheme()

        composeRule.onNodeWithText(getString(R.string.theme_save_failed)).assertIsDisplayed().assertPoliteLiveRegion()
    }

    @Test
    fun `tells the user which fonts were left out while scrolled to the last theme`() {
        val inputThemes: List<Theme> = createThemesForScrolling()
        setContent(
            themes = inputThemes,
            exportState = ThemeExportState.Written(
                displayName = TEST_THEME_FILE_NAME,
                leftOutFontNames = listOf("Test Font", "Other Font"),
                isWallpaperLeftOut = false
            )
        )

        scrollToLastTheme()

        composeRule.onNodeWithText(
            getString(R.string.theme_export_saved_with_left_out, TEST_THEME_FILE_NAME, "fonts: Test Font, Other Font")
        ).assertIsDisplayed().assertPoliteLiveRegion()
    }

    @Test
    fun `offers Import theme and opens the document picker for zip and generic files`() {
        val mockThemeImportRepository: IThemeImportRepository = createThemeImportRepositoryMock()
        val viewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = createThemeRepositoryMock(),
            themeImportRepository = mockThemeImportRepository
        )
        val mockActivityResultRegistry: RecordingActivityResultRegistry = RecordingActivityResultRegistry()
        setThemesScreenContent(viewModel = viewModel, mockActivityResultRegistry = mockActivityResultRegistry)

        composeRule.onNodeWithText(getString(R.string.import_theme)).performClick()

        composeRule.runOnIdle {
            assertEquals(listOf("application/zip", "application/octet-stream"), mockActivityResultRegistry.actualLaunchedMimeTypes)
        }
    }

    @Test
    fun `opens the import preview with its notices and adds the Theme to My themes`() {
        val mockThemeImportRepository: IThemeImportRepository = createThemeImportRepositoryMock()
        val viewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = createThemeRepositoryMock(),
            themeImportRepository = mockThemeImportRepository
        )
        val mockActivityResultRegistry: RecordingActivityResultRegistry = RecordingActivityResultRegistry()
        setThemesScreenContent(viewModel = viewModel, mockActivityResultRegistry = mockActivityResultRegistry)

        openImportPreview(mockRegistry = mockActivityResultRegistry, themeName = TEST_THEME_NAME)

        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.preview_of, TEST_THEME_NAME)).assertIsDisplayed()
        composeRule.onNodeWithText(
            getString(R.string.theme_import_missing_icon_pack, TEST_ICON_PACK_PACKAGE)
        ).assertIsDisplayed().assertPoliteLiveRegion()
        composeRule.onNodeWithText(
            getString(R.string.theme_import_missing_fonts, "$TEST_IMPORTED_FONT_NAME, $TEST_SECOND_IMPORTED_FONT_NAME")
        ).assertIsDisplayed().assertPoliteLiveRegion()
        composeRule.onNodeWithText(getString(R.string.theme_import_add_to_my_themes)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(R.string.theme_import_add_and_apply)).assertIsDisplayed()

        composeRule.onNodeWithText(getString(R.string.theme_import_add_to_my_themes)).performClick()

        composeRule.waitForIdle()
        coVerify(exactly = 1) { mockThemeImportRepository.importPreviewedTheme(apply = false) }
        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.preview_of, TEST_THEME_NAME)).assertDoesNotExist()
        composeRule.onNodeWithText(getString(R.string.theme_import_added, TEST_THEME_NAME))
            .assertIsDisplayed()
            .assertPoliteLiveRegion()
    }

    @Test
    fun `adds and applies the previewed Theme and undoes it from the Snackbar`() {
        val inputPreviousLook: ThemeSnapshot = ThemeSnapshot(themeMode = ThemeMode.LIGHT)
        val mockThemeRepository: IThemeRepository = createThemeRepositoryMock()
        coEvery { mockThemeRepository.undoApply(previousLook = inputPreviousLook) } just Runs
        val mockThemeImportRepository: IThemeImportRepository = createThemeImportRepositoryMock(
            commitResult = ThemeImportCommitResult.Imported(
                themeName = TEST_THEME_NAME,
                previousLook = inputPreviousLook,
                wallpaper = null
            )
        )
        val viewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = mockThemeRepository,
            themeImportRepository = mockThemeImportRepository
        )
        val mockActivityResultRegistry: RecordingActivityResultRegistry = RecordingActivityResultRegistry()
        setThemesScreenContent(viewModel = viewModel, mockActivityResultRegistry = mockActivityResultRegistry)

        openImportPreview(mockRegistry = mockActivityResultRegistry, themeName = TEST_THEME_NAME)
        composeRule.onNodeWithText(getString(R.string.theme_import_add_and_apply)).performClick()

        val appliedMessage: String = getString(R.string.theme_applied, TEST_THEME_NAME)
        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) {
            composeRule.onAllNodesWithText(appliedMessage).fetchSemanticsNodes().isNotEmpty()
        }
        coVerify(exactly = 1) { mockThemeImportRepository.importPreviewedTheme(apply = true) }
        composeRule.onNodeWithText(appliedMessage).assertIsDisplayed()
        composeRule.onNodeWithText(getString(CoreUiR.string.undo)).performClick()
        coVerify(exactly = 1) { mockThemeRepository.undoApply(previousLook = inputPreviousLook) }
    }

    @Test
    fun `disables the import actions and ignores a second Add while importing`() {
        val deferredCommit: CompletableDeferred<ThemeImportCommitResult> = CompletableDeferred()
        val mockThemeImportRepository: IThemeImportRepository = createThemeImportRepositoryMock()
        coEvery { mockThemeImportRepository.importPreviewedTheme(apply = false) } coAnswers { deferredCommit.await() }
        val viewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = createThemeRepositoryMock(),
            themeImportRepository = mockThemeImportRepository
        )
        val mockActivityResultRegistry: RecordingActivityResultRegistry = RecordingActivityResultRegistry()
        setThemesScreenContent(viewModel = viewModel, mockActivityResultRegistry = mockActivityResultRegistry)
        openImportPreview(mockRegistry = mockActivityResultRegistry, themeName = TEST_THEME_NAME)

        composeRule.onNodeWithText(getString(R.string.theme_import_add_to_my_themes)).performClick()

        composeRule.onNodeWithText(getString(R.string.theme_import_adding)).assertIsDisplayed().assertPoliteLiveRegion()
        composeRule.onNodeWithTag(THEME_IMPORT_PROGRESS_TEST_TAG).assertExists()
        composeRule.onNodeWithText(getString(R.string.theme_import_add_to_my_themes)).assertIsNotEnabled()
        composeRule.onNodeWithText(getString(R.string.theme_import_add_and_apply)).assertIsNotEnabled()
        composeRule.runOnIdle { viewModel.addThemeImport(apply = false, wallpaperTarget = null) }
        coVerify(exactly = 1) { mockThemeImportRepository.importPreviewedTheme(apply = false) }
        deferredCommit.complete(ThemeImportCommitResult.Imported(themeName = TEST_THEME_NAME, previousLook = null, wallpaper = null))
        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) {
            composeRule.onAllNodesWithText(getString(R.string.theme_import_added, TEST_THEME_NAME))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag(THEME_IMPORT_PROGRESS_TEST_TAG).assertDoesNotExist()
    }

    @Test
    fun `keeps the import preview open when the composition is recreated with the ViewModel retained`() {
        val mockThemeImportRepository: IThemeImportRepository = createThemeImportRepositoryMock()
        var viewModelCreations: Int = 0
        val mockViewModelFactory: ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                viewModelCreations++
                return createThemesViewModel(
                    themeRepository = createThemeRepositoryMock(),
                    themeImportRepository = mockThemeImportRepository
                ) as T
            }
        }
        val mockViewModelStoreOwner: ViewModelStoreOwner = object : ViewModelStoreOwner {
            override val viewModelStore: ViewModelStore = ViewModelStore()
        }
        val mockActivityResultRegistry: RecordingActivityResultRegistry = RecordingActivityResultRegistry()
        val compositionGeneration: MutableState<Int> = mutableStateOf(0)
        val inputSavedStateHandle: SavedStateHandle = SavedStateHandle()
        composeRule.setContent {
            key(compositionGeneration.value) {
                val viewModel: ThemesViewModel = ViewModelProvider(
                    mockViewModelStoreOwner,
                    mockViewModelFactory
                )[ThemesViewModel::class.java]
                TestThemesScreen(
                    viewModel = viewModel,
                    mockActivityResultRegistry = mockActivityResultRegistry,
                    inputSavedStateHandle = inputSavedStateHandle
                )
            }
        }
        openImportPreview(mockRegistry = mockActivityResultRegistry, themeName = TEST_THEME_NAME)

        composeRule.runOnIdle { compositionGeneration.value = 1 }
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.preview_of, TEST_THEME_NAME)).assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(1, viewModelCreations) }
    }

    @Test
    fun `cancelling the import preview discards it without storing anything`() {
        val mockThemeImportRepository: IThemeImportRepository = createThemeImportRepositoryMock()
        val viewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = createThemeRepositoryMock(),
            themeImportRepository = mockThemeImportRepository
        )
        val mockActivityResultRegistry: RecordingActivityResultRegistry = RecordingActivityResultRegistry()
        setThemesScreenContent(viewModel = viewModel, mockActivityResultRegistry = mockActivityResultRegistry)
        openImportPreview(mockRegistry = mockActivityResultRegistry, themeName = TEST_THEME_NAME)

        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.back)).performClick()

        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.preview_of, TEST_THEME_NAME)).assertDoesNotExist()
        verify(exactly = 1) { mockThemeImportRepository.discardPreviewedTheme() }
        coVerify(exactly = 0) { mockThemeImportRepository.importPreviewedTheme(any()) }
    }

    @Test
    fun `shows and announces every Theme import rejection message`() {
        val expectedMessages: List<Pair<ThemeImportRejection, Int>> = listOf(
            ThemeImportRejection.NOT_A_THEME_FILE to R.string.theme_import_rejected_not_a_theme,
            ThemeImportRejection.MALFORMED_MANIFEST to R.string.theme_import_rejected_malformed_manifest,
            ThemeImportRejection.UNSUPPORTED_VERSION to R.string.theme_import_rejected_unsupported_version,
            ThemeImportRejection.MADE_BY_NEWER_RAIL to R.string.theme_import_rejected_made_by_newer_rail,
            ThemeImportRejection.UNSAFE_PATH to R.string.theme_import_rejected_unsafe_path,
            ThemeImportRejection.ENTRY_TOO_LARGE to R.string.theme_import_rejected_entry_too_large,
            ThemeImportRejection.TOO_LARGE to R.string.theme_import_rejected_too_large,
            ThemeImportRejection.TRUNCATED to R.string.theme_import_rejected_truncated,
            ThemeImportRejection.UNLOADABLE_FONT to R.string.theme_import_rejected_unloadable_font,
            ThemeImportRejection.UNLOADABLE_WALLPAPER to R.string.theme_import_rejected_unloadable_wallpaper,
            ThemeImportRejection.READ_FAILED to R.string.theme_import_rejected_read_failed
        )
        val inputRejections: ArrayDeque<ThemeImportRejection> = ArrayDeque(expectedMessages.map { (rejection, _) -> rejection })
        val mockThemeImportRepository: IThemeImportRepository = createThemeImportRepositoryMock()
        coEvery { mockThemeImportRepository.previewTheme(any()) } answers {
            ThemeImportPreviewResult.Rejected(rejection = inputRejections.removeFirst())
        }
        val viewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = createThemeRepositoryMock(),
            themeImportRepository = mockThemeImportRepository
        )
        val mockActivityResultRegistry: RecordingActivityResultRegistry = RecordingActivityResultRegistry()
        setThemesScreenContent(viewModel = viewModel, mockActivityResultRegistry = mockActivityResultRegistry)

        expectedMessages.forEach { (_, messageResource: Int) ->
            composeRule.onNodeWithText(getString(R.string.import_theme)).performClick()
            composeRule.runOnIdle { mockActivityResultRegistry.deliverResult(TEST_THEME_URI) }
            composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) {
                composeRule.onAllNodesWithText(getString(messageResource)).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText(getString(messageResource)).assertIsDisplayed().assertPoliteLiveRegion()
        }
    }

    @Test
    fun `shows an import rejection while scrolled to the last theme`() {
        val inputThemes: List<Theme> = createThemesForScrolling()
        setContent(
            themes = inputThemes,
            themeImportState = ThemeImportState.Rejected(rejection = ThemeImportRejection.MADE_BY_NEWER_RAIL)
        )

        scrollToLastTheme()

        composeRule.onNodeWithText(getString(R.string.theme_import_rejected_made_by_newer_rail))
            .assertIsDisplayed()
            .assertPoliteLiveRegion()
    }

    @Test
    fun `opens the Theme import preview for a Theme file received from another App`() {
        val mockThemeImportRepository: IThemeImportRepository = createThemeImportRepositoryMock()
        val viewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = createThemeRepositoryMock(),
            themeImportRepository = mockThemeImportRepository
        )
        val inputSavedStateHandle: SavedStateHandle = SavedStateHandle(
            mapOf(THEME_IMPORT_OPEN_REQUEST_KEY to TEST_THEME_URI)
        )
        setThemesScreenContent(viewModel = viewModel, inputSavedStateHandle = inputSavedStateHandle)

        composeRule.waitForContentDescription(description = getString(CoreUiR.string.preview_of, TEST_THEME_NAME))

        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.preview_of, TEST_THEME_NAME)).assertIsDisplayed()
        composeRule.runOnIdle {
            assertNull(inputSavedStateHandle.get<Uri>(THEME_IMPORT_OPEN_REQUEST_KEY))
            coVerify(exactly = 1) { mockThemeImportRepository.previewTheme(uri = TEST_THEME_URI) }
        }
    }

    @Test
    fun `shows and announces Theme import progress`() {
        setContent(themes = emptyList(), themeImportState = ThemeImportState.Reading)
        composeRule.onNodeWithText(getString(R.string.theme_import_checking)).assertIsDisplayed().assertPoliteLiveRegion()
        composeRule.onNodeWithTag(THEME_IMPORT_PROGRESS_TEST_TAG).assertExists()
    }

    @Test
    fun `shows and announces a failed Theme import`() {
        setContent(themes = emptyList(), themeImportState = ThemeImportState.Failed)

        composeRule.onNodeWithText(getString(R.string.theme_import_failed)).assertIsDisplayed().assertPoliteLiveRegion()
        composeRule.onNodeWithTag(THEME_IMPORT_PROGRESS_TEST_TAG).assertDoesNotExist()
    }

    @Test
    fun `asks Home only or Both before applying a theme with a wallpaper`() {
        val inputWallpaper: ThemeWallpaper.Stored = ThemeWallpaper.Stored(fileName = TEST_WALLPAPER_STORED_NAME)
        val inputWallpaperTheme: Theme = createTheme(wallpaper = inputWallpaper)
        var actualAppliedName: String? = null
        var actualAppliedWallpaper: ThemeWallpaper.Stored? = null
        var actualAppliedTarget: WallpaperTarget? = null
        setContent(
            themes = listOf(inputWallpaperTheme),
            onApplyTheme = { name: String, _, wallpaperApplication: ThemeWallpaperApplication ->
                actualAppliedName = name
                if (wallpaperApplication is ThemeWallpaperApplication.ToTarget) {
                    actualAppliedWallpaper = wallpaperApplication.wallpaper
                    actualAppliedTarget = wallpaperApplication.target
                }
            },
            wallpaperStore = createThemeWallpaperStoreMock(file = { createWallpaperFile() })
        )

        clickThemeCard(inputWallpaperTheme)
        composeRule.onNodeWithText(getString(R.string.apply)).performClick()

        composeRule.onNodeWithText(getString(R.string.wallpaper_target_title)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(R.string.wallpaper_target_home_only)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(R.string.both)).assertIsDisplayed()
        composeRule.runOnIdle { assertNull(actualAppliedName) }
        composeRule.onNodeWithText(getString(R.string.wallpaper_target_home_only)).performClick()

        composeRule.runOnIdle {
            assertEquals(TEST_THEME_NAME, actualAppliedName)
            assertEquals(inputWallpaper, actualAppliedWallpaper)
            assertEquals(WallpaperTarget.HOME, actualAppliedTarget)
        }
    }

    @Test
    fun `applies a theme with a wallpaper to both screens from the target dialog`() {
        val inputWallpaper: ThemeWallpaper.Stored = ThemeWallpaper.Stored(fileName = TEST_WALLPAPER_STORED_NAME)
        val inputWallpaperTheme: Theme = createTheme(wallpaper = inputWallpaper)
        var actualAppliedTarget: WallpaperTarget? = null
        setContent(
            themes = listOf(inputWallpaperTheme),
            onApplyTheme = { _: String, _: ThemeSnapshot, wallpaperApplication: ThemeWallpaperApplication ->
                actualAppliedTarget = (wallpaperApplication as? ThemeWallpaperApplication.ToTarget)?.target
            },
            wallpaperStore = createThemeWallpaperStoreMock(file = { createWallpaperFile() })
        )

        clickThemeCard(inputWallpaperTheme)
        composeRule.onNodeWithText(getString(R.string.apply)).performClick()
        composeRule.onNodeWithText(getString(R.string.both)).performClick()

        composeRule.runOnIdle { assertEquals(WallpaperTarget.BOTH, actualAppliedTarget) }
    }

    @Test
    fun `tells the user the wallpaper stays when undoing an applied theme with a wallpaper`() {
        val inputWallpaperFile: File = createWallpaperFile()
        val inputWallpaperTheme: Theme = createTheme(wallpaper = ThemeWallpaper.Stored(fileName = TEST_WALLPAPER_STORED_NAME))
        val inputPreviousLook: ThemeSnapshot = ThemeSnapshot(themeMode = ThemeMode.LIGHT)
        val mockThemeRepository: IThemeRepository = createThemeRepositoryMock(MutableStateFlow(listOf(inputWallpaperTheme)))
        coEvery { mockThemeRepository.applyTheme(snapshot = inputWallpaperTheme.snapshot) } returns inputPreviousLook
        coEvery { mockThemeRepository.undoApply(previousLook = inputPreviousLook) } just Runs
        val mockWallpaperStore: IThemeWallpaperStore = createThemeWallpaperStoreMock(file = { inputWallpaperFile })
        val viewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = mockThemeRepository,
            wallpaperStore = mockWallpaperStore,
            wallpaperSource = createWallpaperSourceRecording { _, _ -> }
        )
        setThemesScreenContent(viewModel = viewModel, wallpaperStore = mockWallpaperStore)
        val expectedDescription: String = getString(R.string.theme_current_description, TEST_THEME_NAME)
        composeRule.waitForContentDescription(description = expectedDescription)
        composeRule.onNodeWithContentDescription(expectedDescription).performClick()
        composeRule.onNodeWithText(getString(R.string.apply)).performClick()
        composeRule.onNodeWithText(getString(R.string.wallpaper_target_home_only)).performClick()
        val expectedMessage: String = getString(R.string.theme_applied_with_wallpaper, TEST_THEME_NAME)
        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) {
            composeRule.onAllNodesWithText(expectedMessage).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(expectedMessage).assertIsDisplayed()
        composeRule.onNodeWithText(getString(CoreUiR.string.undo)).performClick()
        composeRule.waitForIdle()

        coVerify(exactly = 1) { mockThemeRepository.undoApply(previousLook = inputPreviousLook) }
        composeRule.runOnIdle { assertNull(viewModel.themeAppliedState.value) }
    }

    @Test
    fun `shows a clear message when the wallpaper fails after the theme settings applied`() {
        val inputWallpaperFile: File = createWallpaperFile()
        val inputWallpaperTheme: Theme = createTheme(wallpaper = ThemeWallpaper.Stored(fileName = TEST_WALLPAPER_STORED_NAME))
        val inputPreviousLook: ThemeSnapshot = ThemeSnapshot(themeMode = ThemeMode.LIGHT)
        val mockThemeRepository: IThemeRepository = createThemeRepositoryMock(MutableStateFlow(listOf(inputWallpaperTheme)))
        coEvery { mockThemeRepository.applyTheme(snapshot = inputWallpaperTheme.snapshot) } returns inputPreviousLook
        coEvery { mockThemeRepository.undoApply(previousLook = inputPreviousLook) } just Runs
        val mockWallpaperStore: IThemeWallpaperStore = createThemeWallpaperStoreMock(file = { inputWallpaperFile })
        val viewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = mockThemeRepository,
            wallpaperStore = mockWallpaperStore,
            wallpaperSource = createWallpaperSourceRecording(result = false) { _, _ -> }
        )
        setThemesScreenContent(viewModel = viewModel, wallpaperStore = mockWallpaperStore)
        val expectedDescription: String = getString(R.string.theme_current_description, TEST_THEME_NAME)
        composeRule.waitForContentDescription(description = expectedDescription)
        composeRule.onNodeWithContentDescription(expectedDescription).performClick()
        composeRule.onNodeWithText(getString(R.string.apply)).performClick()
        composeRule.onNodeWithText(getString(R.string.both)).performClick()
        val expectedMessage: String = getString(R.string.theme_applied_wallpaper_failed, TEST_THEME_NAME)
        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) {
            composeRule.onAllNodesWithText(expectedMessage).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(expectedMessage).assertIsDisplayed()
        composeRule.onNodeWithText(getString(R.string.theme_applied_wallpaper_unavailable, TEST_THEME_NAME)).assertDoesNotExist()
        composeRule.onNodeWithText(getString(CoreUiR.string.undo)).performClick()
        composeRule.waitForIdle()

        coVerify(exactly = 1) { mockThemeRepository.undoApply(previousLook = inputPreviousLook) }
    }

    @Test
    fun `keeps the Undo Snackbar for an applied theme after the composition is recreated`() {
        val inputPreviousLook: ThemeSnapshot = ThemeSnapshot(themeMode = ThemeMode.LIGHT)
        val mockThemeRepository: IThemeRepository = createThemeRepositoryMock()
        coEvery { mockThemeRepository.applyTheme(snapshot = inputTheme.snapshot) } returns inputPreviousLook
        coEvery { mockThemeRepository.undoApply(previousLook = inputPreviousLook) } just Runs
        val viewModel: ThemesViewModel = createThemesViewModel(themeRepository = mockThemeRepository)
        composeRule.runOnIdle {
            viewModel.applyTheme(
                name = TEST_THEME_NAME,
                snapshot = inputTheme.snapshot,
                wallpaperApplication = ThemeWallpaperApplication.None
            )
        }
        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) {
            viewModel.themeAppliedState.value != null
        }
        val expectedMessage: String = getString(R.string.theme_applied, TEST_THEME_NAME)

        setThemesScreenContent(viewModel = viewModel)

        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) {
            composeRule.onAllNodesWithText(expectedMessage).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(expectedMessage).assertIsDisplayed()
        composeRule.onNodeWithText(getString(CoreUiR.string.undo)).performClick()
        composeRule.waitForIdle()
        coVerify(exactly = 1) { mockThemeRepository.undoApply(previousLook = inputPreviousLook) }
    }

    @Test
    fun `asks Home only or Both for an imported theme's Add and apply`() {
        val inputWallpaperFile: File = createWallpaperFile()
        val inputPreview: ThemeImportPreview = TEST_THEME_IMPORT_PREVIEW.copy(previewWallpaperFile = inputWallpaperFile)
        val mockThemeImportRepository: IThemeImportRepository = createThemeImportRepositoryMock(
            previewResult = ThemeImportPreviewResult.Ready(preview = inputPreview),
            commitResult = ThemeImportCommitResult.Imported(
                themeName = TEST_THEME_NAME,
                previousLook = ThemeSnapshot(),
                wallpaper = ThemeWallpaper.Stored(fileName = TEST_WALLPAPER_STORED_NAME)
            )
        )
        val inputTargets: MutableList<WallpaperTarget> = mutableListOf()
        val mockWallpaperStore: IThemeWallpaperStore = createThemeWallpaperStoreMock(file = { inputWallpaperFile })
        val viewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = createThemeRepositoryMock(),
            themeImportRepository = mockThemeImportRepository,
            wallpaperStore = mockWallpaperStore,
            wallpaperSource = createWallpaperSourceRecording { _: File, target: WallpaperTarget -> inputTargets += target }
        )
        val mockActivityResultRegistry: RecordingActivityResultRegistry = RecordingActivityResultRegistry()
        setThemesScreenContent(
            viewModel = viewModel,
            mockActivityResultRegistry = mockActivityResultRegistry,
            wallpaperStore = mockWallpaperStore
        )
        openImportPreview(mockRegistry = mockActivityResultRegistry, themeName = TEST_THEME_NAME)
        composeRule.onNodeWithText(getString(R.string.theme_import_add_and_apply)).performClick()
        composeRule.onNodeWithText(getString(R.string.wallpaper_target_title)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(R.string.both)).performClick()
        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) {
            inputTargets.isNotEmpty()
        }
        assertEquals(listOf(WallpaperTarget.BOTH), inputTargets)
        coVerify(exactly = 1) { mockThemeImportRepository.importPreviewedTheme(apply = true) }
    }

    @Test
    fun `applies a theme with a missing wallpaper without asking for a target and reports it`() =
        assertUnavailableWallpaperApply(inputWallpaperFile = null)

    @Test
    fun `applies a theme with a damaged wallpaper without asking for a target and reports it`() = assertUnavailableWallpaperApply(
        inputWallpaperFile = createTruncatedJpeg(
            directory = RuntimeEnvironment.getApplication().cacheDir,
            fileName = "damaged-wallpaper.jpg"
        )
    )

    @Test
    fun `disables Apply while a Theme is applying`() {
        setContent(themes = listOf(inputTheme), isApplyingTheme = true)

        clickThemeCard(inputTheme)

        composeRule.onNodeWithText(getString(R.string.apply)).assertIsNotEnabled()
    }

    @Test
    fun `disables Add and apply while a Theme is applying`() {
        setContent(
            themes = emptyList(),
            themeImportState = ThemeImportState.Previewing(preview = TEST_THEME_IMPORT_PREVIEW),
            isApplyingTheme = true
        )

        composeRule.onNodeWithText(getString(R.string.theme_import_add_and_apply)).assertIsNotEnabled()
    }

    @Test
    fun `shows the import notice when a theme file's wallpaper was omitted`() {
        val mockThemeImportRepository: IThemeImportRepository = createThemeImportRepositoryMock(
            previewResult = ThemeImportPreviewResult.Ready(
                preview = TEST_THEME_IMPORT_PREVIEW.copy(hasOmittedWallpaper = true)
            )
        )
        val viewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = createThemeRepositoryMock(),
            themeImportRepository = mockThemeImportRepository
        )
        val mockActivityResultRegistry: RecordingActivityResultRegistry = RecordingActivityResultRegistry()
        setThemesScreenContent(viewModel = viewModel, mockActivityResultRegistry = mockActivityResultRegistry)
        openImportPreview(mockRegistry = mockActivityResultRegistry, themeName = TEST_THEME_NAME)
        composeRule.onNodeWithText(getString(R.string.theme_import_omitted_wallpaper)).assertIsDisplayed().assertPoliteLiveRegion()
    }

    @Test
    fun `tells the user when the wallpaper was left out of a theme file`() {
        setContent(
            themes = emptyList(),
            exportState = ThemeExportState.Written(
                displayName = TEST_THEME_FILE_NAME,
                leftOutFontNames = listOf("Test Font"),
                isWallpaperLeftOut = true
            )
        )
        composeRule.onNodeWithText(
            getString(
                R.string.theme_export_saved_with_left_out,
                TEST_THEME_FILE_NAME,
                "fonts: Test Font; ${getString(R.string.theme_export_left_out_wallpaper)}"
            )
        ).assertIsDisplayed().assertPoliteLiveRegion()
    }

    @Test
    fun `shows the wallpaper-only left-out message when no fonts were left out`() {
        setContent(
            themes = emptyList(),
            exportState = ThemeExportState.Written(
                displayName = TEST_THEME_FILE_NAME,
                leftOutFontNames = emptyList(),
                isWallpaperLeftOut = true
            )
        )
        composeRule.onNodeWithText(
            getString(
                R.string.theme_export_saved_with_left_out,
                TEST_THEME_FILE_NAME,
                getString(R.string.theme_export_left_out_wallpaper)
            )
        ).assertIsDisplayed().assertPoliteLiveRegion()
    }

    @Test
    fun `shows the wallpaper left-out message when sharing fails`() {
        setContent(
            themes = emptyList(),
            exportState = ThemeExportState.ShareFailed(
                leftOutFontNames = emptyList(),
                isWallpaperLeftOut = true
            )
        )
        composeRule.onNodeWithText(
            getString(R.string.theme_export_share_failed_with_left_out, getString(R.string.theme_export_left_out_wallpaper))
        ).assertIsDisplayed().assertPoliteLiveRegion()
    }

    @Test
    fun `clears the Undo message when leaving Themes so it does not return`() {
        val viewModel: ThemesViewModel = createApplyingThemesViewModel()
        val inputShowScreen: MutableState<Boolean> = mutableStateOf(true)
        setToggleableThemesScreen(viewModel = viewModel, inputShowScreen = inputShowScreen)
        val expectedMessage: String = applyThemeAndWaitForMessage(viewModel = viewModel)
        composeRule.runOnIdle { inputShowScreen.value = false }
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            inputShowScreen.value = true
        }
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertNull(viewModel.themeAppliedState.value)
        }
        composeRule.onNodeWithText(expectedMessage).assertDoesNotExist()
    }

    @Test
    fun `keeps the Undo message when the screen leaves for a configuration change`() {
        val viewModel: ThemesViewModel = createApplyingThemesViewModel()
        val mockActivity: Activity = mockk()
        every { mockActivity.isChangingConfigurations } returns true
        val inputShowScreen: MutableState<Boolean> = mutableStateOf(true)
        setToggleableThemesScreen(viewModel = viewModel, inputShowScreen = inputShowScreen, mockActivity = mockActivity)
        val expectedMessage: String = applyThemeAndWaitForMessage(viewModel = viewModel)
        composeRule.runOnIdle { inputShowScreen.value = false }
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertNotNull(viewModel.themeAppliedState.value)
        }
        composeRule.runOnIdle { inputShowScreen.value = true }
        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) {
            composeRule.onAllNodesWithText(expectedMessage).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(expectedMessage).assertIsDisplayed()
        composeRule.runOnIdle {
            assertEquals(TEST_THEME_NAME, viewModel.themeAppliedState.value?.themeName)
        }
    }

    @Test
    fun `offers Resume and Discard for a kept new theme draft above the lists`() {
        val inputDraft: ThemeEditorDraft = createThemeEditorDraft()
        var actualCreateRequests: Int = 0
        val actualDiscarded: MutableList<ThemeEditorDraft> = mutableListOf()
        setContent(
            themes = listOf(inputTheme),
            keptDraft = inputDraft,
            onCreateTheme = { actualCreateRequests++ },
            onDiscardKeptDraft = { draft: ThemeEditorDraft -> actualDiscarded += draft }
        )

        val rowBottom: Dp = composeRule.onNodeWithText(getString(R.string.unsaved_theme)).assertIsDisplayed()
            .getUnclippedBoundsInRoot().bottom
        assertTrue(rowBottom <= composeRule.onNodeWithText(getString(R.string.my_themes)).getUnclippedBoundsInRoot().top)
        composeRule.onNodeWithText(getString(R.string.resume)).assertHasClickAction().performClick()
        composeRule.onNodeWithText(getString(R.string.discard)).assertHasClickAction().performClick()

        composeRule.runOnIdle {
            assertEquals(1, actualCreateRequests)
            assertEquals(listOf(inputDraft), actualDiscarded)
        }
    }

    @Test
    fun `resumes a kept draft on the theme it edits under its current name`() {
        var actualEditedThemeId: Long? = null
        setContent(
            themes = listOf(inputTheme),
            keptDraft = createThemeEditorDraft(mode = ThemeEditorMode.Edit(themeId = inputTheme.id, name = "Old name")),
            onEditTheme = { themeId -> actualEditedThemeId = themeId }
        )

        composeRule.onNodeWithText(getString(R.string.unsaved_theme_changes, TEST_THEME_NAME)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(R.string.resume)).performClick()

        composeRule.runOnIdle { assertEquals(inputTheme.id, actualEditedThemeId) }
    }

    @Test
    fun `offers no kept draft when there is none or its theme is gone`() {
        setContent(
            themes = listOf(inputTheme),
            keptDraft = createThemeEditorDraft(mode = ThemeEditorMode.Edit(themeId = inputOtherTheme.id, name = TEST_OTHER_THEME_NAME))
        )

        composeRule.onNodeWithText(getString(R.string.resume)).assertDoesNotExist()
    }

    @Test
    fun `discarding the kept draft removes its row`() {
        val keptDraftStore: IKeptThemeDraftStore = createKeptThemeDraftStore()
        keptDraftStore.keepDraft(draft = createThemeEditorDraft())
        setThemesScreenContent(
            viewModel = createThemesViewModel(themeRepository = createThemeRepositoryMock(), keptDraftStore = keptDraftStore)
        )

        composeRule.onNodeWithText(getString(R.string.discard)).performClick()

        composeRule.onNodeWithText(getString(R.string.unsaved_theme)).assertDoesNotExist()
        composeRule.runOnIdle { assertNull(keptDraftStore.keptDraft.value) }
    }

    @Test
    fun `shows and announces a failed theme action while scrolled to the last theme`() {
        setContent(themes = createThemesForScrolling(), hasThemeActionFailed = true)

        scrollToLastTheme()

        composeRule.onNodeWithText(getString(R.string.theme_action_failed)).assertIsDisplayed().assertPoliteLiveRegion()
    }

    @Test
    fun `keeps a typed rename when the Activity is recreated and renames the same theme`() {
        var actualRenamed: Pair<Theme, String>? = null
        setContent(themes = listOf(inputTheme, inputOtherTheme), onRenameTheme = { theme, name -> actualRenamed = theme to name })
        clickThemeAction(themeName = TEST_OTHER_THEME_NAME, actionLabel = getString(R.string.rename_theme))
        composeRule.onNode(hasSetTextAction()).performTextReplacement(TEST_NEW_THEME_NAME)

        restorationTester.emulateSavedInstanceStateRestore()

        composeRule.onNode(hasSetTextAction()).assertTextContains(TEST_NEW_THEME_NAME)
        composeRule.onNodeWithText(getString(CoreUiR.string.done)).performClick()
        composeRule.runOnIdle { assertEquals(inputOtherTheme to TEST_NEW_THEME_NAME, actualRenamed) }
    }

    @Test
    fun `keeps a ready-made theme's preview open when the Activity is recreated`() {
        setContent(themes = emptyList(), readyMadeThemes = mapOf(createReadyMadeTheme() to TEST_READY_MADE_THEME_NAME))
        composeRule.onNodeWithContentDescription(getString(R.string.theme_not_current_description, TEST_READY_MADE_THEME_NAME))
            .performClick()

        restorationTester.emulateSavedInstanceStateRestore()

        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.preview_of, TEST_READY_MADE_THEME_NAME)).assertIsDisplayed()
    }

    @Test
    fun `keeps the import's wallpaper target dialog open when the Activity is recreated`() {
        val inputWallpaperFile: File = createWallpaperFile()
        setContent(
            themes = emptyList(),
            themeImportState = ThemeImportState.Previewing(
                preview = TEST_THEME_IMPORT_PREVIEW.copy(previewWallpaperFile = inputWallpaperFile)
            )
        )
        composeRule.onNodeWithText(getString(R.string.theme_import_add_and_apply)).performClick()

        restorationTester.emulateSavedInstanceStateRestore()

        composeRule.onNodeWithText(getString(R.string.wallpaper_target_title)).assertIsDisplayed()
    }

    @Test
    fun `closes a theme's dialog for good when the theme is gone`() {
        val inputThemesState: MutableState<List<Theme>> = mutableStateOf(listOf(inputTheme, inputOtherTheme))
        setContent(themes = emptyList(), inputThemesState = inputThemesState)
        clickThemeAction(themeName = TEST_OTHER_THEME_NAME, actionLabel = getString(R.string.delete_theme))
        val deleteTitle: String = getString(CoreUiR.string.delete_title, TEST_OTHER_THEME_NAME)
        composeRule.onNodeWithText(deleteTitle).assertIsDisplayed()

        composeRule.runOnIdle { inputThemesState.value = listOf(inputTheme) }
        composeRule.onNodeWithText(deleteTitle).assertDoesNotExist()
        composeRule.runOnIdle { inputThemesState.value = listOf(inputTheme, inputOtherTheme) }

        composeRule.onNodeWithText(deleteTitle).assertDoesNotExist()
    }

    @Test
    @Config(sdk = [TEST_SDK], qualifiers = "w320dp-h480dp")
    fun `keeps the import actions on screen when many long names are missing`() {
        val inputPreview: ThemeImportPreview = TEST_THEME_IMPORT_PREVIEW.copy(
            missingIconPackPackage = "a".repeat(MAX_ICON_PACK_LENGTH),
            missingFontNames = (1..MAX_FONT_COUNT).map { index: Int -> "Font $index ${"x".repeat(LONG_FONT_NAME_LENGTH)}" },
            hasOmittedWallpaper = true
        )
        setContent(themes = emptyList(), themeImportState = ThemeImportState.Previewing(preview = inputPreview))

        composeRule.onNodeWithText(getString(R.string.theme_import_add_to_my_themes)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(R.string.theme_import_add_and_apply)).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.preview_of, TEST_THEME_NAME)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(R.string.theme_import_omitted_wallpaper), useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `ignores Create, Edit and Resume once another screen is opening`() {
        var actualNavigations: Int = 0
        val mockLifecycle: LifecycleFixture = createLifecycleFixture(state = Lifecycle.State.RESUMED)
        val openEditor: () -> Unit = {
            actualNavigations++
            mockLifecycle.registry.currentState = Lifecycle.State.STARTED
        }
        setContent(
            themes = listOf(inputTheme),
            keptDraft = createThemeEditorDraft(),
            onCreateTheme = openEditor,
            onEditTheme = { openEditor() },
            mockLifecycleOwner = mockLifecycle.owner
        )

        composeRule.onNodeWithText(getString(R.string.create_theme)).performClick().performClick()
        composeRule.onNodeWithText(getString(R.string.resume)).performClick()
        clickThemeAction(themeName = TEST_THEME_NAME, actionLabel = getString(R.string.edit_theme))

        composeRule.runOnIdle { assertEquals(1, actualNavigations) }
    }

    @Test
    fun `offers Undo of an import only after the next file's preview is dismissed`() {
        val inputPreviousLook: ThemeSnapshot = ThemeSnapshot(themeMode = ThemeMode.LIGHT)
        val inputCommitGate: CompletableDeferred<ThemeImportCommitResult> = CompletableDeferred()
        val mockThemeRepository: IThemeRepository = createThemeRepositoryMock()
        coEvery { mockThemeRepository.undoApply(any()) } just Runs
        val mockThemeImportRepository: IThemeImportRepository = createThemeImportRepositoryMock()
        coEvery { mockThemeImportRepository.importPreviewedTheme(apply = true) } coAnswers { inputCommitGate.await() }
        val viewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = mockThemeRepository,
            themeImportRepository = mockThemeImportRepository
        )
        setThemesScreenContent(viewModel = viewModel)
        composeRule.runOnIdle {
            viewModel.previewThemeImport(uri = TEST_THEME_URI)
            viewModel.addThemeImport(apply = true, wallpaperTarget = null)
            viewModel.previewThemeImport(uri = TEST_THEME_URI)
            inputCommitGate.complete(
                ThemeImportCommitResult.Imported(themeName = TEST_THEME_NAME, previousLook = inputPreviousLook, wallpaper = null)
            )
        }
        composeRule.waitForContentDescription(description = getString(CoreUiR.string.preview_of, TEST_THEME_NAME))

        composeRule.mainClock.advanceTimeBy(LONGER_THAN_SNACKBAR_MILLIS)
        composeRule.onNodeWithText(getString(CoreUiR.string.undo)).assertDoesNotExist()
        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.back)).performClick()

        clickUndo()
        coVerify(exactly = 1) { mockThemeRepository.undoApply(previousLook = inputPreviousLook) }
        composeRule.runOnIdle { assertNull(viewModel.themeAppliedState.value) }
    }

    @Test
    fun `keeps a showing Undo while a Theme file is read and rejected`() {
        val inputPreviewGate: CompletableDeferred<ThemeImportPreviewResult> = CompletableDeferred()
        val viewModel: ThemesViewModel = createApplyingThemesViewModel(
            mockThemeImportRepository = createGatedThemeImportRepositoryMock(previewGate = inputPreviewGate)
        )
        setThemesScreenContent(viewModel = viewModel)
        val expectedMessage: String = applyThemeAndWaitForMessage(viewModel = viewModel)

        composeRule.runOnIdle { viewModel.previewThemeImport(uri = TEST_THEME_URI) }

        composeRule.onNodeWithText(getString(R.string.theme_import_checking)).assertIsDisplayed()
        composeRule.onNodeWithText(expectedMessage).assertIsDisplayed()
        composeRule.runOnIdle {
            inputPreviewGate.complete(ThemeImportPreviewResult.Rejected(rejection = ThemeImportRejection.NOT_A_THEME_FILE))
        }
        composeRule.onNodeWithText(expectedMessage).assertIsDisplayed()
        composeRule.mainClock.advanceTimeBy(LONGER_THAN_SNACKBAR_MILLIS)
        composeRule.runOnIdle { assertNull(viewModel.themeAppliedState.value) }
    }

    @Test
    fun `offers a showing Undo again after the import preview that covered it is dismissed`() {
        val inputPreviewGate: CompletableDeferred<ThemeImportPreviewResult> = CompletableDeferred()
        val viewModel: ThemesViewModel = createApplyingThemesViewModel(
            mockThemeImportRepository = createGatedThemeImportRepositoryMock(previewGate = inputPreviewGate)
        )
        setThemesScreenContent(viewModel = viewModel)
        val expectedMessage: String = applyThemeAndWaitForMessage(viewModel = viewModel)
        composeRule.runOnIdle {
            viewModel.previewThemeImport(uri = TEST_THEME_URI)
            inputPreviewGate.complete(ThemeImportPreviewResult.Ready(preview = TEST_THEME_IMPORT_PREVIEW))
        }

        composeRule.waitForContentDescription(description = getString(CoreUiR.string.preview_of, TEST_THEME_NAME))
        composeRule.mainClock.advanceTimeBy(LONGER_THAN_SNACKBAR_MILLIS)
        composeRule.onNodeWithText(expectedMessage).assertDoesNotExist()
        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.back)).performClick()

        composeRule.onNodeWithText(expectedMessage).assertIsDisplayed()
    }

    @Test
    fun `keeps Undo waiting behind an import preview when another screen covers Themes`() {
        val viewModel: ThemesViewModel = createApplyingThemesViewModel()
        val inputShowScreen: MutableState<Boolean> = mutableStateOf(true)
        setToggleableThemesScreen(viewModel = viewModel, inputShowScreen = inputShowScreen)
        val expectedMessage: String = applyThemeAndWaitForMessage(viewModel = viewModel)
        composeRule.runOnIdle { viewModel.previewThemeImport(uri = TEST_THEME_URI) }
        composeRule.waitForContentDescription(description = getString(CoreUiR.string.preview_of, TEST_THEME_NAME))

        composeRule.runOnIdle { inputShowScreen.value = false }
        composeRule.waitForIdle()
        composeRule.runOnIdle { inputShowScreen.value = true }
        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.back)).performClick()

        composeRule.onNodeWithText(expectedMessage).assertIsDisplayed()
    }

    private fun createGatedThemeImportRepositoryMock(previewGate: CompletableDeferred<ThemeImportPreviewResult>): IThemeImportRepository {
        val mockThemeImportRepository: IThemeImportRepository = createThemeImportRepositoryMock()
        coEvery { mockThemeImportRepository.previewTheme(any()) } coAnswers { previewGate.await() }
        return mockThemeImportRepository
    }

    private fun createApplyingThemesViewModel(
        mockThemeImportRepository: IThemeImportRepository = createThemeImportRepositoryMock()
    ): ThemesViewModel {
        val mockThemeRepository: IThemeRepository = createThemeRepositoryMock()
        coEvery { mockThemeRepository.applyTheme(snapshot = any()) } returns ThemeSnapshot()
        return createThemesViewModel(themeRepository = mockThemeRepository, themeImportRepository = mockThemeImportRepository)
    }

    private fun applyThemeAndWaitForMessage(viewModel: ThemesViewModel): String {
        val expectedMessage: String = getString(R.string.theme_applied, TEST_THEME_NAME)
        composeRule.runOnIdle {
            viewModel.applyTheme(
                name = TEST_THEME_NAME,
                snapshot = ThemeSnapshot(),
                wallpaperApplication = ThemeWallpaperApplication.None
            )
        }
        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) {
            composeRule.onAllNodesWithText(expectedMessage).fetchSemanticsNodes().isNotEmpty()
        }
        return expectedMessage
    }

    private fun setToggleableThemesScreen(
        viewModel: ThemesViewModel,
        inputShowScreen: MutableState<Boolean>,
        mockActivity: Activity? = null
    ) {
        composeRule.setContent {
            val screenContent: @Composable () -> Unit = {
                if (inputShowScreen.value) {
                    ThemesScreen(
                        onCreateTheme = {},
                        onEditTheme = {},
                        savedStateHandle = SavedStateHandle(),
                        viewModel = viewModel
                    )
                }
            }
            if (mockActivity == null) {
                screenContent()
            } else {
                CompositionLocalProvider(LocalActivity provides mockActivity) {
                    screenContent()
                }
            }
        }
    }

    private fun assertUnavailableWallpaperApply(inputWallpaperFile: File?) {
        val inputWallpaperTheme: Theme = createTheme(wallpaper = ThemeWallpaper.Stored(fileName = TEST_WALLPAPER_STORED_NAME))
        val mockThemeRepository: IThemeRepository = createThemeRepositoryMock(MutableStateFlow(listOf(inputWallpaperTheme)))
        coEvery { mockThemeRepository.applyTheme(snapshot = inputWallpaperTheme.snapshot) } returns ThemeSnapshot()
        val mockWallpaperSource: IWallpaperSource = mockk(relaxed = true)
        val mockWallpaperStore: IThemeWallpaperStore = createThemeWallpaperStoreMock(file = { inputWallpaperFile })
        val viewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = mockThemeRepository,
            wallpaperStore = mockWallpaperStore,
            wallpaperSource = mockWallpaperSource
        )

        applyUnavailableWallpaper(viewModel = viewModel, inputTheme = inputWallpaperTheme, wallpaperStore = mockWallpaperStore)

        coVerify(exactly = 1) { mockThemeRepository.applyTheme(snapshot = inputWallpaperTheme.snapshot) }
        coVerify(exactly = 0) { mockWallpaperSource.setWallpaper(any(), any()) }
    }

    private fun applyUnavailableWallpaper(viewModel: ThemesViewModel, inputTheme: Theme, wallpaperStore: IThemeWallpaperStore) {
        setThemesScreenContent(viewModel = viewModel, wallpaperStore = wallpaperStore)
        val expectedDescription: String = getString(R.string.theme_current_description, inputTheme.name)
        composeRule.waitForContentDescription(description = expectedDescription)
        composeRule.onNodeWithContentDescription(expectedDescription).performClick()
        composeRule.onNodeWithText(getString(R.string.theme_wallpaper_unavailable)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(R.string.apply)).performClick()
        composeRule.onNodeWithText(getString(R.string.wallpaper_target_title)).assertDoesNotExist()
        val expectedMessage: String = getString(R.string.theme_applied_wallpaper_unavailable, inputTheme.name)
        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) {
            composeRule.onAllNodesWithText(expectedMessage).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(expectedMessage).assertIsDisplayed()
    }

    private fun createWallpaperFile(): File = createWallpaperImageFile(
        directory = RuntimeEnvironment.getApplication().cacheDir,
        fileName = "screen-wallpaper.jpg"
    )

    private fun openImportPreview(mockRegistry: RecordingActivityResultRegistry, themeName: String) {
        composeRule.onNodeWithText(getString(R.string.import_theme)).performClick()
        composeRule.runOnIdle { mockRegistry.deliverResult(TEST_THEME_URI) }
        composeRule.waitForContentDescription(description = getString(CoreUiR.string.preview_of, themeName))
    }

    private fun createThemesForScrolling(): List<Theme> = (1..20).map { index ->
        createTheme(id = index.toLong(), name = "Theme $index", isCurrent = index == 1)
    }

    private fun scrollToLastTheme() {
        val lastThemeDescription: String = getString(R.string.theme_not_current_description, "Theme 20")
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasContentDescription(lastThemeDescription))
        composeRule.onNodeWithContentDescription(lastThemeDescription).assertIsDisplayed()
    }

    private fun clickThemeCard(theme: Theme) {
        val description: String = getString(
            if (theme.isCurrent) R.string.theme_current_description else R.string.theme_not_current_description,
            theme.name
        )
        composeRule.onNodeWithContentDescription(description).performClick()
    }

    private fun clickThemeAction(themeName: String, actionLabel: String) {
        composeRule.onNodeWithContentDescription(getString(R.string.theme_actions, themeName)).performClick()
        composeRule.onNodeWithText(actionLabel).performClick()
    }

    private fun createReadyMadeThemesScreenSetup(
        additionalReadyMadeThemes: List<ReadyMadeTheme> = emptyList()
    ): ReadyMadeThemesScreenSetup {
        val inputContext: Context = RuntimeEnvironment.getApplication()
        val inputShippedId: String = shippedReadyMadeThemeId(context = inputContext)
        val inputShippedName: String = requireNotNull(readyMadeThemeName(context = inputContext, id = inputShippedId))
        val inputShippedTheme: ReadyMadeTheme = createReadyMadeTheme(id = inputShippedId)
        val mockThemeRepository: IThemeRepository = createThemeRepositoryMock()
        val viewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = mockThemeRepository,
            readyMadeThemeRepository = createReadyMadeThemeRepositoryMock(
                MutableStateFlow(listOf(inputShippedTheme) + additionalReadyMadeThemes)
            )
        )
        return ReadyMadeThemesScreenSetup(
            context = inputContext,
            shippedId = inputShippedId,
            shippedName = inputShippedName,
            shippedTheme = inputShippedTheme,
            mockThemeRepository = mockThemeRepository,
            viewModel = viewModel
        )
    }

    private fun applyThemeAndUndo(expectedDescription: String, expectedThemeName: String) {
        applyThemeAndWaitForSnackbar(expectedDescription = expectedDescription, expectedThemeName = expectedThemeName)
        clickUndo()
    }

    private fun applyThemeAndWaitForSnackbar(expectedDescription: String, expectedThemeName: String) {
        composeRule.waitForContentDescription(description = expectedDescription)
        composeRule.onNodeWithContentDescription(expectedDescription).performClick()
        composeRule.onNodeWithText(getString(R.string.apply)).performClick()
        val appliedMessage: String = getString(R.string.theme_applied, expectedThemeName)
        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) {
            composeRule.onAllNodesWithText(appliedMessage).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun clickUndo() {
        composeRule.onNodeWithText(getString(CoreUiR.string.undo)).assertIsDisplayed().performClick()
        composeRule.waitForIdle()
    }

    private fun setThemesScreenContent(
        viewModel: ThemesViewModel,
        onEditTheme: (Long) -> Unit = { _ -> },
        mockActivityResultRegistry: RecordingActivityResultRegistry? = null,
        inputSavedStateHandle: SavedStateHandle = SavedStateHandle(),
        wallpaperStore: IThemeWallpaperStore? = null
    ) {
        composeRule.setContent {
            TestThemesScreen(
                viewModel = viewModel,
                onEditTheme = onEditTheme,
                mockActivityResultRegistry = mockActivityResultRegistry,
                inputSavedStateHandle = inputSavedStateHandle,
                wallpaperStore = wallpaperStore
            )
        }
    }

    @Composable
    private fun TestThemesScreen(
        viewModel: ThemesViewModel,
        inputSavedStateHandle: SavedStateHandle,
        onEditTheme: (Long) -> Unit = {},
        mockActivityResultRegistry: RecordingActivityResultRegistry? = null,
        wallpaperStore: IThemeWallpaperStore? = null
    ) {
        ActivityResultRegistryContent(registry = mockActivityResultRegistry) {
            if (wallpaperStore == null) {
                ThemesScreen(
                    onCreateTheme = {},
                    onEditTheme = onEditTheme,
                    savedStateHandle = inputSavedStateHandle,
                    viewModel = viewModel
                )
            } else {
                ThemesScreen(
                    onCreateTheme = {},
                    onEditTheme = onEditTheme,
                    savedStateHandle = inputSavedStateHandle,
                    viewModel = viewModel,
                    wallpaperStore = wallpaperStore
                )
            }
        }
    }

    private fun setContent(
        themes: List<Theme>,
        readyMadeThemes: Map<ReadyMadeTheme, String> = emptyMap(),
        onSaveTheme: (String) -> Unit = {},
        onApplyTheme: (String, ThemeSnapshot, ThemeWallpaperApplication) -> Unit = { _, _, _ -> },
        onEditReadyMadeTheme: (ReadyMadeTheme, String, ThemeDuplicateNameFormatter) -> Unit = { _, _, _ -> },
        onRenameTheme: (Theme, String) -> Unit = { _, _ -> },
        onDuplicateTheme: (Theme, ThemeDuplicateNameFormatter) -> Unit = { _, _ -> },
        onDeleteTheme: (Theme) -> Unit = {},
        onSaveThemeToFile: (Theme) -> Unit = {},
        onShareTheme: (Theme) -> Unit = {},
        exportState: ThemeExportState = ThemeExportState.Idle,
        themeImportState: ThemeImportState = ThemeImportState.Idle,
        hasThemeActionFailed: Boolean = false,
        keptDraft: ThemeEditorDraft? = null,
        onDiscardKeptDraft: (ThemeEditorDraft) -> Unit = {},
        onCreateTheme: () -> Unit = {},
        onEditTheme: (Long) -> Unit = {},
        wallpaperStore: IThemeWallpaperStore = createThemeWallpaperStoreMock(),
        isApplyingTheme: Boolean = false,
        mockLifecycleOwner: LifecycleOwner? = null,
        inputThemesState: State<List<Theme>> = mutableStateOf(themes)
    ) {
        restorationTester.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides (mockLifecycleOwner ?: LocalLifecycleOwner.current)) {
                ThemesContent(
                    themes = inputThemesState.value,
                    readyMadeThemes = readyMadeThemes,
                    onSaveTheme = onSaveTheme,
                    onApplyTheme = onApplyTheme,
                    onEditReadyMadeTheme = onEditReadyMadeTheme,
                    onRenameTheme = onRenameTheme,
                    onDuplicateTheme = onDuplicateTheme,
                    onDeleteTheme = onDeleteTheme,
                    onSaveThemeToFile = onSaveThemeToFile,
                    onShareTheme = onShareTheme,
                    exportState = exportState,
                    themeImportState = themeImportState,
                    hasThemeActionFailed = hasThemeActionFailed,
                    keptDraft = keptDraft,
                    onDiscardKeptDraft = onDiscardKeptDraft,
                    onImportTheme = {},
                    onDismissThemeImport = {},
                    onAddThemeImport = {},
                    onAddAndApplyThemeImport = { _ -> },
                    onCreateTheme = onCreateTheme,
                    onEditTheme = onEditTheme,
                    wallpaperStore = wallpaperStore,
                    isApplyingTheme = isApplyingTheme
                )
            }
        }
    }
}
