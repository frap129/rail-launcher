package feature.settings

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.NavController
import core.data.appearance.IAppearanceSettingsRepository
import core.data.appearance.TextSize
import core.data.files.IOpenedFileKindResolver
import core.data.icons.IHomeIconCache
import core.data.prefs.IPreferencesRepository
import core.data.prefs.Settings
import core.data.testing.MainDispatcherRule
import core.data.testing.TEST_SDK
import core.data.testing.createAppearanceSettingsRepositoryMock
import core.data.testing.createPreferencesRepositoryMock
import core.ui.App
import core.ui.R as CoreUiR
import core.ui.composables.getString
import core.ui.model.data.Destination
import core.ui.model.data.LAUNCHER_ROUTE
import core.ui.model.data.LauncherInputState
import core.ui.model.data.LauncherSignal
import core.ui.model.data.ONBOARDING_ROUTE
import core.ui.model.data.THEMES_SETTINGS_ROUTE
import core.ui.model.data.THEME_EDITOR_ROUTE
import core.ui.model.data.THEME_EDITOR_ROUTE_PATTERN
import core.ui.testing.KoinRule
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
class ThemeEditorNavigationTest {
    @get:Rule
    val mainDispatcherRule: MainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    private val keptDraftStore: IKeptThemeDraftStore = createKeptThemeDraftStore()
    private val inputSignals: MutableSharedFlow<LauncherSignal> = MutableSharedFlow(extraBufferCapacity = 1)
    private lateinit var actualNavController: NavController
    private lateinit var actualViewModel: ThemeEditorViewModel

    @get:Rule
    val koinRule: KoinRule = KoinRule(
        listOf(
            createThemePreviewKoinModule(),
            module {
                single<IPreferencesRepository> { createPreferencesRepositoryMock(settings = Settings(onboardingCompleted = true)) }
                single<IAppearanceSettingsRepository> { createAppearanceSettingsRepositoryMock() }
                single<IHomeIconCache> { mockk(relaxed = true) }
                single<IOpenedFileKindResolver> { mockk() }
                single { LauncherInputState() }
                viewModel {
                    createThemeEditorViewModel(keptDraftStore = keptDraftStore, savedStateHandle = get())
                        .also { viewModel: ThemeEditorViewModel -> actualViewModel = viewModel }
                }
            }
        )
    )

    @Test
    fun `given a dirty Theme editor, when Home is pressed, then Home shows at once and the draft resumes in the editor`() {
        setAppContent()
        openEditor()
        composeRule.runOnIdle { actualViewModel.setTextSize(TextSize(120)) }

        assertTrue(inputSignals.tryEmit(LauncherSignal.Home(shouldShowHome = true, wasFocused = true)))

        composeRule.runOnIdle {
            assertEquals(LAUNCHER_ROUTE, actualNavController.currentBackStackEntry?.destination?.route)
            assertEquals(TEST_EDITOR_CURRENT_LOOK.copy(textSize = TextSize(120)), keptDraftStore.keptDraft.value?.draft)
        }
        openEditor()
        composeRule.runOnIdle { assertNull(keptDraftStore.keptDraft.value) }
        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.back)).performClick()
        composeRule.onNodeWithText(getString(R.string.discard_theme_changes_title)).assertIsDisplayed()
    }

    @Test
    fun `given a clean Theme editor, when header Back is tapped twice, then Themes stays open`() {
        openEditorOverThemes()

        assertDoubleTapReturnsToThemes(node = composeRule.onNodeWithContentDescription(getString(CoreUiR.string.back)))
    }

    @Test
    fun `given a dirty Theme editor, when Discard is tapped twice, then Themes stays open`() {
        openEditorOverThemes()
        composeRule.runOnIdle { actualViewModel.setTextSize(TextSize(120)) }
        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.back)).performClick()

        assertDoubleTapReturnsToThemes(node = composeRule.onNodeWithText(getString(R.string.discard)))
    }

    private fun openEditorOverThemes() {
        setAppContent()
        composeRule.runOnIdle { actualNavController.navigate(THEMES_SETTINGS_ROUTE) }
        openEditor()
    }

    private fun assertDoubleTapReturnsToThemes(node: SemanticsNodeInteraction) {
        val tap: () -> Boolean = requireNotNull(node.fetchSemanticsNode().config[SemanticsActions.OnClick].action)
        composeRule.runOnIdle {
            tap()
            tap()
        }
        composeRule.runOnIdle {
            assertEquals(THEMES_SETTINGS_ROUTE, actualNavController.currentBackStackEntry?.destination?.route)
        }
    }

    private fun openEditor() {
        composeRule.runOnIdle { actualNavController.navigate(THEME_EDITOR_ROUTE) }
        composeRule.waitForContentDescription(
            description = getString(CoreUiR.string.preview_of, getString(R.string.create_theme))
        )
        composeRule.runOnIdle {
            assertEquals(THEME_EDITOR_ROUTE_PATTERN, actualNavController.currentBackStackEntry?.destination?.route)
        }
    }

    private fun setAppContent() {
        composeRule.setContent {
            App(
                destinations = listOf(
                    Destination(
                        route = LAUNCHER_ROUTE,
                        content = { navController, _ -> LaunchedEffect(navController) { actualNavController = navController } }
                    ),
                    Destination(route = THEMES_SETTINGS_ROUTE, content = { _, _ -> }),
                    themeEditorDestination
                ),
                homeRoute = LAUNCHER_ROUTE,
                onboardingRoute = ONBOARDING_ROUTE,
                launcherSignals = inputSignals,
                openedFileRequests = emptyFlow(),
                onOpenedFileHandled = {},
                wallpaperColorHints = null,
                onDestinationChanged = { _, _, _, _ -> }
            )
        }
        composeRule.waitForIdle()
    }
}
