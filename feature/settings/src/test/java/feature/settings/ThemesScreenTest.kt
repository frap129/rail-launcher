package feature.settings

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import core.data.appearance.IconSize
import core.data.appearance.TextSize
import core.data.appearance.ThemeMode
import core.data.prefs.ClockStyle
import core.data.prefs.HeaderSize
import core.data.prefs.TimeFormat
import core.data.testing.MainDispatcherRule
import core.data.testing.TEST_OTHER_THEME_NAME
import core.data.testing.TEST_SDK
import core.data.testing.TEST_THEME_NAME
import core.data.testing.createTheme
import core.data.themes.FIRST_THEME_COPY_NUMBER
import core.data.themes.IThemeRepository
import core.data.themes.Theme
import core.data.themes.ThemeDuplicateNameFormatter
import core.data.themes.ThemeSnapshot
import core.ui.R as CoreUiR
import core.ui.composables.LifecycleFixture
import core.ui.composables.createLifecycleFixture
import core.ui.composables.getString
import core.ui.testing.BOUNDS_TOLERANCE_DP
import core.ui.testing.KoinRule
import core.ui.testing.UI_WAIT_TIMEOUT_MILLIS
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.just
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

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
        var actualApplied: Theme? = null
        setContent(themes = listOf(inputTheme), onApplyTheme = { theme -> actualApplied = theme })

        clickThemeCard(inputTheme)

        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.preview_of, TEST_THEME_NAME)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(R.string.apply)).assertIsDisplayed().assertHasClickAction()
        composeRule.runOnIdle { assertNull(actualApplied) }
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
        var actualApplied: Theme? = null
        setContent(themes = listOf(inputTheme, inputOtherTheme), onApplyTheme = { theme -> actualApplied = theme })

        clickThemeCard(inputOtherTheme)
        composeRule.onNodeWithText(getString(R.string.apply)).performClick()

        composeRule.runOnIdle { assertEquals(inputOtherTheme, actualApplied) }
        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.preview_of, TEST_OTHER_THEME_NAME)).assertDoesNotExist()
    }

    @Test
    fun `leaving the preview without applying changes nothing`() {
        var actualApplied: Theme? = null
        setContent(themes = listOf(inputTheme), onApplyTheme = { theme -> actualApplied = theme })

        clickThemeCard(inputTheme)
        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.back)).performClick()

        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.preview_of, TEST_THEME_NAME)).assertDoesNotExist()
        composeRule.runOnIdle { assertNull(actualApplied) }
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

        coVerify(exactly = 0) { mockThemeRepository.applyTheme(any()) }
        coVerify(exactly = 0) { mockThemeRepository.saveTheme(any()) }
        coVerify(exactly = 0) { mockThemeRepository.renameTheme(any(), any()) }
        coVerify(exactly = 0) { mockThemeRepository.duplicateTheme(any(), any()) }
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
        coEvery { mockThemeRepository.applyTheme(theme = inputTheme) } returns inputPreviousLook
        coEvery { mockThemeRepository.undoApply(previousLook = inputPreviousLook) } just Runs
        val viewModel: ThemesViewModel = createThemesViewModel(themeRepository = mockThemeRepository)
        setThemesScreenContent(viewModel = viewModel)
        val expectedDescription: String = getString(R.string.theme_current_description, TEST_THEME_NAME)
        composeRule.waitForContentDescription(description = expectedDescription)

        composeRule.onNodeWithContentDescription(expectedDescription).performClick()
        composeRule.onNodeWithText(getString(R.string.apply)).performClick()
        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) {
            composeRule.onAllNodesWithText(getString(R.string.theme_applied, TEST_THEME_NAME))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(getString(CoreUiR.string.undo)).assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        coVerify(exactly = 1) { mockThemeRepository.undoApply(previousLook = inputPreviousLook) }
    }

    @Test
    fun `replaces the showing Undo Snackbar with the newest Theme and undoes its apply`() {
        val inputFirstPreviousLook: ThemeSnapshot = ThemeSnapshot(themeMode = ThemeMode.DARK)
        val inputSecondPreviousLook: ThemeSnapshot = ThemeSnapshot(themeMode = ThemeMode.LIGHT)
        val mockThemeRepository: IThemeRepository = createThemeRepositoryMock(MutableStateFlow(listOf(inputTheme, inputOtherTheme)))
        coEvery { mockThemeRepository.applyTheme(theme = inputTheme) } returns inputFirstPreviousLook
        coEvery { mockThemeRepository.applyTheme(theme = inputOtherTheme) } returns inputSecondPreviousLook
        coEvery { mockThemeRepository.undoApply(any()) } just Runs
        val viewModel: ThemesViewModel = createThemesViewModel(themeRepository = mockThemeRepository)
        setThemesScreenContent(viewModel = viewModel)
        val currentDescription: String = getString(R.string.theme_current_description, TEST_THEME_NAME)
        val otherDescription: String = getString(R.string.theme_not_current_description, TEST_OTHER_THEME_NAME)
        composeRule.waitForContentDescription(description = currentDescription)

        composeRule.onNodeWithContentDescription(currentDescription).performClick()
        composeRule.onNodeWithText(getString(R.string.apply)).performClick()
        val firstMessage: String = getString(R.string.theme_applied, TEST_THEME_NAME)
        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) {
            composeRule.onAllNodesWithText(firstMessage).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription(otherDescription).performClick()
        composeRule.onNodeWithText(getString(R.string.apply)).performClick()
        val secondMessage: String = getString(R.string.theme_applied, TEST_OTHER_THEME_NAME)
        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) {
            composeRule.onAllNodesWithText(secondMessage).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodesWithText(firstMessage).assertCountEquals(0)
        composeRule.onNodeWithText(getString(CoreUiR.string.undo)).assertIsDisplayed().performClick()
        composeRule.waitForIdle()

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
        val keptDraftStore: IKeptThemeDraftStore = IKeptThemeDraftStoreImpl()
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

    private fun setThemesScreenContent(viewModel: ThemesViewModel, onEditTheme: (Long) -> Unit = { _ -> }) {
        composeRule.setContent {
            ThemesScreen(onCreateTheme = {}, onEditTheme = onEditTheme, viewModel = viewModel)
        }
    }

    private fun setContent(
        themes: List<Theme>,
        onSaveTheme: (String) -> Unit = {},
        onApplyTheme: (Theme) -> Unit = {},
        onRenameTheme: (Theme, String) -> Unit = { _, _ -> },
        onDuplicateTheme: (Theme, ThemeDuplicateNameFormatter) -> Unit = { _, _ -> },
        onDeleteTheme: (Theme) -> Unit = {},
        hasThemeActionFailed: Boolean = false,
        keptDraft: ThemeEditorDraft? = null,
        onDiscardKeptDraft: (ThemeEditorDraft) -> Unit = {},
        onCreateTheme: () -> Unit = {},
        onEditTheme: (Long) -> Unit = {},
        mockLifecycleOwner: LifecycleOwner? = null,
        inputThemesState: State<List<Theme>> = mutableStateOf(themes)
    ) {
        restorationTester.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides (mockLifecycleOwner ?: LocalLifecycleOwner.current)) {
                ThemesContent(
                    themes = inputThemesState.value,
                    onSaveTheme = onSaveTheme,
                    onApplyTheme = onApplyTheme,
                    onRenameTheme = onRenameTheme,
                    onDuplicateTheme = onDuplicateTheme,
                    onDeleteTheme = onDeleteTheme,
                    hasThemeActionFailed = hasThemeActionFailed,
                    keptDraft = keptDraft,
                    onDiscardKeptDraft = onDiscardKeptDraft,
                    onCreateTheme = onCreateTheme,
                    onEditTheme = onEditTheme
                )
            }
        }
    }
}
