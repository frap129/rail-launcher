package feature.settings

import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.navigation.NavHostController
import core.data.testing.MainDispatcherRule
import core.data.testing.TEST_OPAQUE_CONTENT_URI
import core.data.testing.TEST_SDK
import core.data.testing.TEST_THEME_NAME
import core.data.testing.TEST_THEME_URI
import core.data.testing.createThemeImportRepositoryMock
import core.data.themes.IThemeImportRepository
import core.data.themes.ThemeImportPreviewResult
import core.data.themes.ThemeImportRejection
import core.ui.R as CoreUiR
import core.ui.composables.getString
import core.ui.model.data.THEMES_SETTINGS_ROUTE
import core.ui.model.data.THEME_IMPORT_OPEN_REQUEST_KEY
import core.ui.testing.KoinRule
import core.ui.testing.UI_WAIT_TIMEOUT_MILLIS
import core.util.IRailProcess
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.loadKoinModules
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
class SettingsThemesImportTest {
    @get:Rule
    val mainDispatcherRule: MainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    @get:Rule
    val koinRule: KoinRule = KoinRule(listOf(createThemePreviewKoinModule()))

    private val mockRailProcess: IRailProcess = mockk(relaxed = true)

    private lateinit var actualNavController: NavHostController

    @Test
    fun `given Settings on Themes, when a Theme file request arrives, then the import preview opens`() {
        val mockThemeImportRepository: IThemeImportRepository = createThemeImportRepositoryMock()
        val inputThemesViewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = createThemeRepositoryMock(),
            themeImportRepository = mockThemeImportRepository
        )
        setThemesSettingsContent(themesViewModel = inputThemesViewModel)

        setThemesRequest(uri = TEST_THEME_URI)

        composeRule.waitForContentDescription(description = getString(CoreUiR.string.preview_of, TEST_THEME_NAME))
        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.preview_of, TEST_THEME_NAME)).assertIsDisplayed()
        composeRule.runOnIdle {
            assertNull(actualNavController.currentBackStackEntry?.savedStateHandle?.get<Uri>(THEME_IMPORT_OPEN_REQUEST_KEY))
            coVerify(exactly = 1) { mockThemeImportRepository.previewTheme(uri = TEST_THEME_URI) }
        }
    }

    @Test
    fun `given Settings on Themes, when a shared non-Theme file request arrives, then its rejection is shown`() {
        val mockThemeImportRepository: IThemeImportRepository = createThemeImportRepositoryMock(
            previewResult = ThemeImportPreviewResult.Rejected(rejection = ThemeImportRejection.NOT_A_THEME_FILE)
        )
        val inputThemesViewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = createThemeRepositoryMock(),
            themeImportRepository = mockThemeImportRepository
        )
        setThemesSettingsContent(themesViewModel = inputThemesViewModel)

        setThemesRequest(uri = TEST_OPAQUE_CONTENT_URI)

        val expectedMessage: String = getString(R.string.theme_import_rejected_not_a_theme)
        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) {
            composeRule.onAllNodesWithText(expectedMessage).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(expectedMessage).assertIsDisplayed().assertPoliteLiveRegion()
        composeRule.runOnIdle {
            assertNull(actualNavController.currentBackStackEntry?.savedStateHandle?.get<Uri>(THEME_IMPORT_OPEN_REQUEST_KEY))
            coVerify(exactly = 1) { mockThemeImportRepository.previewTheme(uri = TEST_OPAQUE_CONTENT_URI) }
        }
    }

    private fun setThemesSettingsContent(themesViewModel: ThemesViewModel) {
        loadKoinModules(module { viewModel { themesViewModel } })
        composeRule.setSettingsScreenContent(
            startDestination = THEMES_SETTINGS_ROUTE,
            viewModel = createSettingsViewModel(),
            railProcess = mockRailProcess,
            onNavControllerCreated = { navController: NavHostController -> actualNavController = navController }
        )
        composeRule.waitForIdle()
    }

    private fun setThemesRequest(uri: Uri) {
        composeRule.runOnIdle {
            actualNavController.currentBackStackEntry?.savedStateHandle?.set(THEME_IMPORT_OPEN_REQUEST_KEY, uri)
        }
        composeRule.waitForIdle()
    }
}
