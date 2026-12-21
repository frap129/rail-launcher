package feature.settings

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import core.data.appearance.ThemeMode
import core.data.testing.MainDispatcherRule
import core.data.testing.TEST_OTHER_THEME_NAME
import core.data.testing.TEST_SDK
import core.data.testing.TEST_THEME_NAME
import core.data.testing.createTheme
import core.data.themes.IThemeRepository
import core.data.themes.Theme
import core.data.themes.ThemeSnapshot
import core.ui.R as CoreUiR
import core.ui.composables.getString
import core.ui.testing.UI_WAIT_TIMEOUT_MILLIS
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.just
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
class ThemesScreenTest {
    @get:Rule
    val mainDispatcherRule: MainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    private val inputTheme: Theme = createTheme()
    private val inputOtherTheme: Theme = createTheme(
        id = 2L,
        name = TEST_OTHER_THEME_NAME,
        snapshot = ThemeSnapshot(themeMode = ThemeMode.LIGHT),
        isCurrent = false
    )

    @Test
    fun `announces each theme card with its name and whether it is current`() {
        setContent(themes = listOf(inputTheme, inputOtherTheme))

        val expectedCurrentDescription: String = getString(R.string.theme_current_description, TEST_THEME_NAME)
        val actualCurrentCard = composeRule.onNodeWithContentDescription(expectedCurrentDescription)
        actualCurrentCard.assertIsDisplayed()
        assertEquals(
            listOf(expectedCurrentDescription),
            actualCurrentCard.fetchSemanticsNode().config[SemanticsProperties.ContentDescription]
        )
        composeRule.onNodeWithContentDescription(getString(R.string.theme_not_current_description, TEST_OTHER_THEME_NAME))
            .assertIsDisplayed()
    }

    @Test
    fun `applies a theme when its card is tapped`() {
        var actualApplied: Theme? = null
        setContent(themes = listOf(inputTheme), onApplyTheme = { theme -> actualApplied = theme })

        composeRule.onNodeWithContentDescription(getString(R.string.theme_current_description, TEST_THEME_NAME)).performClick()

        composeRule.runOnIdle { assertEquals(inputTheme, actualApplied) }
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
        composeRule.onNodeWithText(getString(R.string.save_theme_title)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(R.string.save)).assertIsNotEnabled()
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
        val firstMessage: String = getString(R.string.theme_applied, TEST_THEME_NAME)
        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) {
            composeRule.onAllNodesWithText(firstMessage).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription(otherDescription).performClick()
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
    fun `shows and announces a failed theme action while scrolled to the last theme`() {
        setContent(themes = createThemesForScrolling(), hasThemeActionFailed = true)

        scrollToLastTheme()

        composeRule.onNodeWithText(getString(R.string.theme_action_failed)).assertIsDisplayed().assertPoliteLiveRegion()
    }

    private fun createThemesForScrolling(): List<Theme> = (1..20).map { index ->
        createTheme(id = index.toLong(), name = "Theme $index", isCurrent = index == 1)
    }

    private fun scrollToLastTheme() {
        val lastThemeDescription: String = getString(R.string.theme_not_current_description, "Theme 20")
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasContentDescription(lastThemeDescription))
        composeRule.onNodeWithContentDescription(lastThemeDescription).assertIsDisplayed()
    }

    private fun setThemesScreenContent(viewModel: ThemesViewModel) {
        composeRule.setContent { ThemesScreen(viewModel = viewModel) }
    }

    private fun setContent(
        themes: List<Theme>,
        onSaveTheme: (String) -> Unit = {},
        onApplyTheme: (Theme) -> Unit = {},
        hasThemeActionFailed: Boolean = false
    ) {
        composeRule.setContent {
            ThemesContent(
                themes = themes,
                onSaveTheme = onSaveTheme,
                onApplyTheme = onApplyTheme,
                hasThemeActionFailed = hasThemeActionFailed
            )
        }
    }
}
