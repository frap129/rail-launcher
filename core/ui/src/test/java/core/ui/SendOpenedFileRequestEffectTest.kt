package core.ui

import android.net.Uri
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import core.data.files.IOpenedFileKindResolver
import core.data.files.OpenedFileKind
import core.data.testing.TEST_BACKUP_URI
import core.data.testing.TEST_OPAQUE_CONTENT_URI
import core.data.testing.TEST_SDK
import core.data.testing.TEST_THEME_URI
import core.ui.model.data.BACKUP_OPEN_REQUEST_KEY
import core.ui.model.data.LAUNCHER_ROUTE
import core.ui.model.data.NO_THEME_ID
import core.ui.model.data.ONBOARDING_ROUTE
import core.ui.model.data.OpenedFileRequest
import core.ui.model.data.SETTINGS_MAIN_KEY
import core.ui.model.data.SETTINGS_MAIN_ROUTE
import core.ui.model.data.SETTINGS_ROUTE_PATTERN
import core.ui.model.data.SETTINGS_SCREEN_ARGUMENT
import core.ui.model.data.SETTINGS_SECTION_ARGUMENT
import core.ui.model.data.THEMES_SETTINGS_KEY
import core.ui.model.data.THEMES_SETTINGS_ROUTE
import core.ui.model.data.THEME_EDITOR_ROUTE_PATTERN
import core.ui.model.data.THEME_EDITOR_THEME_ID_ARGUMENT
import core.ui.model.data.THEME_IMPORT_OPEN_REQUEST_KEY
import core.ui.model.data.themeEditorRoute
import core.util.ConflatedEventChannel
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val REQUEST_BUFFER_CAPACITY: Int = 1
private const val INPUT_EDITOR_THEME_ID: Long = 7L

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class SendOpenedFileRequestEffectTest {
    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    private lateinit var actualNavController: NavHostController

    private val actualHandledFiles: MutableList<OpenedFileRequest> = mutableListOf()

    @Test
    fun `given Home, when an opened Backup file arrives, then Settings shows its preview request`() {
        val inputRequests: MutableSharedFlow<OpenedFileRequest> = createOpenedFileRequests()
        setEffectContent(inputRequests = inputRequests, inputStartDestination = LAUNCHER_ROUTE)

        assertTrue(inputRequests.tryEmit(OpenedFileRequest(uri = TEST_BACKUP_URI, isShared = false)))
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertEquals(SETTINGS_MAIN_ROUTE, actualNavController.currentBackStackEntry?.destination?.route)
            assertEquals(
                TEST_BACKUP_URI,
                actualNavController.currentBackStackEntry?.savedStateHandle?.get<Uri>(BACKUP_OPEN_REQUEST_KEY)
            )
            assertEquals(listOf(OpenedFileRequest(uri = TEST_BACKUP_URI, isShared = false)), actualHandledFiles)
        }
    }

    @Test
    fun `given onboarding, when an opened Backup file arrives, then Settings shows its preview request`() {
        val inputRequests: MutableSharedFlow<OpenedFileRequest> = createOpenedFileRequests()
        setEffectContent(inputRequests = inputRequests, inputStartDestination = ONBOARDING_ROUTE)

        assertTrue(inputRequests.tryEmit(OpenedFileRequest(uri = TEST_BACKUP_URI, isShared = false)))
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertEquals(SETTINGS_MAIN_ROUTE, actualNavController.currentBackStackEntry?.destination?.route)
            assertEquals(
                TEST_BACKUP_URI,
                actualNavController.currentBackStackEntry?.savedStateHandle?.get<Uri>(BACKUP_OPEN_REQUEST_KEY)
            )
        }
    }

    @Test
    fun `given Settings main, when an opened Backup file arrives, then Settings stays the only Screen added`() {
        val inputRequests: MutableSharedFlow<OpenedFileRequest> = createOpenedFileRequests()
        setEffectContent(inputRequests = inputRequests, inputStartDestination = LAUNCHER_ROUTE)
        assertTrue(inputRequests.tryEmit(OpenedFileRequest(uri = TEST_BACKUP_URI, isShared = false)))
        composeRule.waitForIdle()

        assertTrue(inputRequests.tryEmit(OpenedFileRequest(uri = TEST_BACKUP_URI, isShared = false)))
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertEquals(SETTINGS_MAIN_ROUTE, actualNavController.currentBackStackEntry?.destination?.route)
            assertEquals(LAUNCHER_ROUTE, actualNavController.previousBackStackEntry?.destination?.route)
        }
    }

    @Test
    fun `given a request already waiting at start, when the app shows, then Settings shows its preview request`() {
        setEffectContent(
            inputRequests = flowOf(OpenedFileRequest(uri = TEST_BACKUP_URI, isShared = false)),
            inputStartDestination = LAUNCHER_ROUTE
        )

        composeRule.runOnIdle {
            assertEquals(SETTINGS_MAIN_ROUTE, actualNavController.currentBackStackEntry?.destination?.route)
            assertEquals(
                TEST_BACKUP_URI,
                actualNavController.currentBackStackEntry?.savedStateHandle?.get<Uri>(BACKUP_OPEN_REQUEST_KEY)
            )
        }
    }

    @Test
    fun `given a request queued before the app composes, when the app shows, then Settings shows its preview request`() {
        val inputRequests: ConflatedEventChannel<OpenedFileRequest> = ConflatedEventChannel()
        inputRequests.send(event = OpenedFileRequest(uri = TEST_BACKUP_URI, isShared = false))
        setEffectContent(inputRequests = inputRequests.flow, inputStartDestination = LAUNCHER_ROUTE)

        composeRule.runOnIdle {
            assertEquals(SETTINGS_MAIN_ROUTE, actualNavController.currentBackStackEntry?.destination?.route)
            assertEquals(
                TEST_BACKUP_URI,
                actualNavController.currentBackStackEntry?.savedStateHandle?.get<Uri>(BACKUP_OPEN_REQUEST_KEY)
            )
            assertEquals(listOf(OpenedFileRequest(uri = TEST_BACKUP_URI, isShared = false)), actualHandledFiles)
        }
    }

    @Test
    fun `given a file whose kind is still resolving, when it resolves, then its preview is written before it is reported handled`() {
        val inputRequests: MutableSharedFlow<OpenedFileRequest> = createOpenedFileRequests()
        val inputKind: CompletableDeferred<OpenedFileKind?> = CompletableDeferred()
        val mockResolver: IOpenedFileKindResolver = mockk()
        coEvery { mockResolver.resolveKind(TEST_BACKUP_URI) } coAnswers { inputKind.await() }
        val inputRequest: OpenedFileRequest = OpenedFileRequest(uri = TEST_BACKUP_URI, isShared = false)
        var actualRequestWrittenAtHandled: Uri? = null
        setEffectContent(
            inputRequests = inputRequests,
            inputStartDestination = LAUNCHER_ROUTE,
            mockResolver = mockResolver,
            onFileOpenHandled = { request: OpenedFileRequest ->
                actualHandledFiles += request
                actualRequestWrittenAtHandled =
                    actualNavController.currentBackStackEntry?.savedStateHandle?.get<Uri>(BACKUP_OPEN_REQUEST_KEY)
            }
        )
        assertTrue(inputRequests.tryEmit(inputRequest))
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            assertTrue(actualHandledFiles.isEmpty())
            assertNull(actualNavController.currentBackStackEntry?.savedStateHandle?.get<Uri>(BACKUP_OPEN_REQUEST_KEY))
        }

        inputKind.complete(OpenedFileKind.BACKUP)
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertEquals(listOf(inputRequest), actualHandledFiles)
            assertEquals(TEST_BACKUP_URI, actualRequestWrittenAtHandled)
        }
    }

    @Test
    fun `given a destination that is not Themes, when a Theme file arrives, then it is not reported handled`() {
        val inputRequests: MutableSharedFlow<OpenedFileRequest> = createOpenedFileRequests()
        setEffectContent(
            inputRequests = inputRequests,
            inputStartDestination = LAUNCHER_ROUTE,
            mockResolver = createOpenedFileKindResolver(kind = OpenedFileKind.THEME),
            registerRoutes = {
                registerBaseRoutes()
                composable(route = THEMES_SETTINGS_ROUTE) {}
            }
        )

        assertTrue(inputRequests.tryEmit(OpenedFileRequest(uri = TEST_THEME_URI, isShared = false)))
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertTrue(actualHandledFiles.isEmpty())
            assertEquals(THEMES_SETTINGS_ROUTE, actualNavController.currentBackStackEntry?.destination?.route)
        }
    }

    @Test
    fun `given a first file whose provider hangs, when a second file arrives, then the second opens`() {
        val inputRequests: MutableSharedFlow<OpenedFileRequest> = createOpenedFileRequests()
        val inputFirstUri: Uri = Uri.parse("content://rail.test/document/first")
        val inputSecondRequest: OpenedFileRequest = OpenedFileRequest(uri = TEST_THEME_URI, isShared = false)
        val inputHangingKind: CompletableDeferred<OpenedFileKind?> = CompletableDeferred()
        val mockResolver: IOpenedFileKindResolver = mockk()
        coEvery { mockResolver.resolveKind(inputFirstUri) } coAnswers { inputHangingKind.await() }
        coEvery { mockResolver.resolveKind(TEST_THEME_URI) } returns OpenedFileKind.THEME
        setEffectContent(
            inputRequests = inputRequests,
            inputStartDestination = LAUNCHER_ROUTE,
            mockResolver = mockResolver,
            registerRoutes = { registerThemeRoutes() }
        )
        assertTrue(inputRequests.tryEmit(OpenedFileRequest(uri = inputFirstUri, isShared = false)))
        composeRule.waitForIdle()
        composeRule.runOnIdle { assertTrue(actualHandledFiles.isEmpty()) }

        assertTrue(inputRequests.tryEmit(inputSecondRequest))
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertThemesImportRequest(expectedUri = TEST_THEME_URI)
            assertEquals(listOf(inputSecondRequest), actualHandledFiles)
        }
    }

    @Test
    fun `given Home, when an opened Theme file arrives, then Themes shows its import preview request`() {
        val inputRequests: MutableSharedFlow<OpenedFileRequest> = createOpenedFileRequests()
        setEffectContent(
            inputRequests = inputRequests,
            inputStartDestination = LAUNCHER_ROUTE,
            mockResolver = createOpenedFileKindResolver(kind = OpenedFileKind.THEME),
            registerRoutes = { registerThemeRoutes() }
        )

        assertTrue(inputRequests.tryEmit(OpenedFileRequest(uri = TEST_THEME_URI, isShared = false)))
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertThemesImportRequest(expectedUri = TEST_THEME_URI)
            assertEquals(LAUNCHER_ROUTE, actualNavController.previousBackStackEntry?.destination?.route)
        }
    }

    @Test
    fun `given onboarding, when an opened Theme file arrives, then Themes shows its import preview request`() {
        val inputRequests: MutableSharedFlow<OpenedFileRequest> = createOpenedFileRequests()
        setEffectContent(
            inputRequests = inputRequests,
            inputStartDestination = ONBOARDING_ROUTE,
            mockResolver = createOpenedFileKindResolver(kind = OpenedFileKind.THEME),
            registerRoutes = { registerThemeRoutes() }
        )

        assertTrue(inputRequests.tryEmit(OpenedFileRequest(uri = TEST_THEME_URI, isShared = false)))
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertThemesImportRequest(expectedUri = TEST_THEME_URI)
            assertEquals(ONBOARDING_ROUTE, actualNavController.previousBackStackEntry?.destination?.route)
        }
    }

    @Test
    fun `given Home, when an opened Theme file arrives, then Back from Themes returns Home`() {
        val inputRequests: MutableSharedFlow<OpenedFileRequest> = createOpenedFileRequests()
        setEffectContent(
            inputRequests = inputRequests,
            inputStartDestination = LAUNCHER_ROUTE,
            mockResolver = createOpenedFileKindResolver(kind = OpenedFileKind.THEME),
            registerRoutes = { registerThemeRoutes() }
        )
        assertTrue(inputRequests.tryEmit(OpenedFileRequest(uri = TEST_THEME_URI, isShared = false)))
        composeRule.waitForIdle()

        composeRule.runOnIdle { assertTrue(actualNavController.popBackStack()) }

        composeRule.runOnIdle { assertEquals(LAUNCHER_ROUTE, actualNavController.currentBackStackEntry?.destination?.route) }
    }

    @Test
    fun `given a shared opaque file that is not a known Rail file, then Themes shows its import preview request`() {
        val inputRequests: MutableSharedFlow<OpenedFileRequest> = createOpenedFileRequests()
        setEffectContent(
            inputRequests = inputRequests,
            inputStartDestination = LAUNCHER_ROUTE,
            mockResolver = createOpenedFileKindResolver(kind = null),
            registerRoutes = { registerThemeRoutes() }
        )

        assertTrue(inputRequests.tryEmit(OpenedFileRequest(uri = TEST_OPAQUE_CONTENT_URI, isShared = true)))
        composeRule.waitForIdle()

        composeRule.runOnIdle { assertThemesImportRequest(expectedUri = TEST_OPAQUE_CONTENT_URI) }
    }

    @Test
    fun `given a viewed opaque file that is not a known Rail file, then Settings shows its Backup preview request`() {
        val inputRequests: MutableSharedFlow<OpenedFileRequest> = createOpenedFileRequests()
        setEffectContent(
            inputRequests = inputRequests,
            inputStartDestination = LAUNCHER_ROUTE,
            mockResolver = createOpenedFileKindResolver(kind = null)
        )

        assertTrue(inputRequests.tryEmit(OpenedFileRequest(uri = TEST_OPAQUE_CONTENT_URI, isShared = false)))
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertEquals(SETTINGS_MAIN_ROUTE, actualNavController.currentBackStackEntry?.destination?.route)
            assertEquals(
                TEST_OPAQUE_CONTENT_URI,
                actualNavController.currentBackStackEntry?.savedStateHandle?.get<Uri>(BACKUP_OPEN_REQUEST_KEY)
            )
        }
    }

    @Test
    fun `given a shared Backup file, when it arrives, then Settings shows its Backup preview request`() {
        val inputRequests: MutableSharedFlow<OpenedFileRequest> = createOpenedFileRequests()
        setEffectContent(
            inputRequests = inputRequests,
            inputStartDestination = LAUNCHER_ROUTE,
            mockResolver = createOpenedFileKindResolver(kind = OpenedFileKind.BACKUP)
        )

        assertTrue(inputRequests.tryEmit(OpenedFileRequest(uri = TEST_BACKUP_URI, isShared = true)))
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertEquals(SETTINGS_MAIN_ROUTE, actualNavController.currentBackStackEntry?.destination?.route)
            assertEquals(
                TEST_BACKUP_URI,
                actualNavController.currentBackStackEntry?.savedStateHandle?.get<Uri>(BACKUP_OPEN_REQUEST_KEY)
            )
        }
    }

    @Test
    fun `given the Theme editor, when an opened Theme file arrives, then Themes opens over the kept editor entry`() {
        val inputRequests: MutableSharedFlow<OpenedFileRequest> = createOpenedFileRequests()
        setEffectContent(
            inputRequests = inputRequests,
            inputStartDestination = themeEditorRoute(themeId = INPUT_EDITOR_THEME_ID),
            mockResolver = createOpenedFileKindResolver(kind = OpenedFileKind.THEME),
            registerRoutes = { registerThemeRoutes() }
        )

        assertTrue(inputRequests.tryEmit(OpenedFileRequest(uri = TEST_THEME_URI, isShared = false)))
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertThemesImportRequest(expectedUri = TEST_THEME_URI)
            assertEquals(THEME_EDITOR_ROUTE_PATTERN, actualNavController.previousBackStackEntry?.destination?.route)
            assertEquals(
                INPUT_EDITOR_THEME_ID,
                actualNavController.previousBackStackEntry?.arguments?.getLong(THEME_EDITOR_THEME_ID_ARGUMENT)
            )
        }
    }

    @Test
    fun `given the Theme editor, when an opened Backup file arrives, then Settings opens over the kept editor entry`() {
        val inputRequests: MutableSharedFlow<OpenedFileRequest> = createOpenedFileRequests()
        setBackupContentAtHome(inputRequests = inputRequests)
        composeRule.runOnIdle {
            actualNavController.navigate(SETTINGS_MAIN_ROUTE)
            actualNavController.navigate(THEMES_SETTINGS_ROUTE)
            actualNavController.navigate(themeEditorRoute(themeId = INPUT_EDITOR_THEME_ID))
        }

        emitBackupFile(inputRequests = inputRequests)

        composeRule.runOnIdle {
            assertBackupRequestOnSettingsMain()
            assertTrue(actualNavController.popBackStack())
            assertEquals(THEME_EDITOR_ROUTE_PATTERN, actualNavController.currentBackStackEntry?.destination?.route)
        }
    }

    @Test
    fun `given Themes over the Theme editor, when Backup files arrive, then one Settings opens above both`() {
        val inputRequests: MutableSharedFlow<OpenedFileRequest> = createOpenedFileRequests()
        setBackupContentAtHome(inputRequests = inputRequests)
        composeRule.runOnIdle {
            actualNavController.navigate(SETTINGS_MAIN_ROUTE)
            actualNavController.navigate(themeEditorRoute(themeId = INPUT_EDITOR_THEME_ID))
            actualNavController.navigate(THEMES_SETTINGS_ROUTE)
        }

        emitBackupFile(inputRequests = inputRequests)
        emitBackupFile(inputRequests = inputRequests)

        composeRule.runOnIdle {
            assertBackupRequestOnSettingsMain()
            assertEquals(
                THEMES_SETTINGS_KEY,
                actualNavController.previousBackStackEntry?.arguments?.getString(SETTINGS_SCREEN_ARGUMENT)
            )
            assertTrue(actualNavController.popBackStack(THEME_EDITOR_ROUTE_PATTERN, inclusive = false))
        }
    }

    @Test
    fun `given Themes without a Theme editor, when an opened Backup file arrives, then Settings main is returned to`() {
        val inputRequests: MutableSharedFlow<OpenedFileRequest> = createOpenedFileRequests()
        setBackupContentAtHome(inputRequests = inputRequests)
        composeRule.runOnIdle {
            actualNavController.navigate(SETTINGS_MAIN_ROUTE)
            actualNavController.navigate(THEMES_SETTINGS_ROUTE)
        }

        emitBackupFile(inputRequests = inputRequests)

        composeRule.runOnIdle {
            assertBackupRequestOnSettingsMain()
            assertEquals(LAUNCHER_ROUTE, actualNavController.previousBackStackEntry?.destination?.route)
        }
    }

    private fun setBackupContentAtHome(inputRequests: Flow<OpenedFileRequest>) = setEffectContent(
        inputRequests = inputRequests,
        inputStartDestination = LAUNCHER_ROUTE,
        registerRoutes = { registerThemeRoutes() }
    )

    private fun emitBackupFile(inputRequests: MutableSharedFlow<OpenedFileRequest>) {
        composeRule.waitForIdle()
        assertTrue(inputRequests.tryEmit(OpenedFileRequest(uri = TEST_BACKUP_URI, isShared = false)))
        composeRule.waitForIdle()
    }

    private fun assertBackupRequestOnSettingsMain() {
        val actualEntry: NavBackStackEntry? = actualNavController.currentBackStackEntry
        assertEquals(SETTINGS_ROUTE_PATTERN, actualEntry?.destination?.route)
        assertEquals(SETTINGS_MAIN_KEY, actualEntry?.arguments?.getString(SETTINGS_SCREEN_ARGUMENT))
        assertEquals(TEST_BACKUP_URI, actualEntry?.savedStateHandle?.get<Uri>(BACKUP_OPEN_REQUEST_KEY))
    }

    @Test
    fun `given Themes is already open, when an opened Theme file arrives, then the same Themes entry takes it`() {
        val inputRequests: MutableSharedFlow<OpenedFileRequest> = createOpenedFileRequests()
        setEffectContent(
            inputRequests = inputRequests,
            inputStartDestination = THEMES_SETTINGS_ROUTE,
            mockResolver = createOpenedFileKindResolver(kind = OpenedFileKind.THEME),
            registerRoutes = { registerThemeRoutes() }
        )

        assertTrue(inputRequests.tryEmit(OpenedFileRequest(uri = TEST_THEME_URI, isShared = false)))
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertThemesImportRequest(expectedUri = TEST_THEME_URI)
            assertNull(actualNavController.previousBackStackEntry)
        }
    }

    @Test
    fun `given an open Theme import preview, when a second Theme file arrives, then the request carries the second file`() {
        val inputRequests: MutableSharedFlow<OpenedFileRequest> = createOpenedFileRequests()
        val inputSecondThemeUri: Uri = Uri.parse("content://rail.test/document/second.rlt")
        setEffectContent(
            inputRequests = inputRequests,
            inputStartDestination = THEMES_SETTINGS_ROUTE,
            mockResolver = createOpenedFileKindResolver(kind = OpenedFileKind.THEME),
            registerRoutes = { registerThemeRoutes() }
        )

        assertTrue(inputRequests.tryEmit(OpenedFileRequest(uri = TEST_THEME_URI, isShared = false)))
        composeRule.waitForIdle()
        assertTrue(inputRequests.tryEmit(OpenedFileRequest(uri = inputSecondThemeUri, isShared = false)))
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertThemesImportRequest(expectedUri = inputSecondThemeUri)
            assertNull(actualNavController.previousBackStackEntry)
        }
    }

    private fun assertThemesImportRequest(expectedUri: Uri) {
        assertEquals(SETTINGS_ROUTE_PATTERN, actualNavController.currentBackStackEntry?.destination?.route)
        assertEquals(
            THEMES_SETTINGS_KEY,
            actualNavController.currentBackStackEntry?.arguments?.getString(SETTINGS_SCREEN_ARGUMENT)
        )
        assertEquals(
            expectedUri,
            actualNavController.currentBackStackEntry?.savedStateHandle?.get<Uri>(THEME_IMPORT_OPEN_REQUEST_KEY)
        )
    }

    private fun createOpenedFileRequests(): MutableSharedFlow<OpenedFileRequest> = MutableSharedFlow(
        extraBufferCapacity = REQUEST_BUFFER_CAPACITY,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    private fun createOpenedFileKindResolver(kind: OpenedFileKind?): IOpenedFileKindResolver {
        val mockResolver: IOpenedFileKindResolver = mockk()
        coEvery { mockResolver.resolveKind(any()) } returns kind
        return mockResolver
    }

    private fun NavGraphBuilder.registerBaseRoutes() {
        composable(LAUNCHER_ROUTE) {}
        composable(ONBOARDING_ROUTE) {}
    }

    private fun NavGraphBuilder.registerThemeRoutes() {
        registerBaseRoutes()
        composable(
            route = SETTINGS_ROUTE_PATTERN,
            arguments = listOf(
                navArgument(SETTINGS_SCREEN_ARGUMENT) { defaultValue = SETTINGS_MAIN_KEY },
                navArgument(SETTINGS_SECTION_ARGUMENT) {
                    nullable = true
                    defaultValue = null
                }
            )
        ) {}
        composable(
            route = THEME_EDITOR_ROUTE_PATTERN,
            arguments = listOf(
                navArgument(THEME_EDITOR_THEME_ID_ARGUMENT) {
                    type = NavType.LongType
                    defaultValue = NO_THEME_ID
                }
            )
        ) {}
    }

    private fun setEffectContent(
        inputRequests: Flow<OpenedFileRequest>,
        inputStartDestination: String,
        mockResolver: IOpenedFileKindResolver = createOpenedFileKindResolver(kind = OpenedFileKind.BACKUP),
        onFileOpenHandled: (OpenedFileRequest) -> Unit = { request: OpenedFileRequest -> actualHandledFiles += request },
        registerRoutes: NavGraphBuilder.() -> Unit = {
            composable(LAUNCHER_ROUTE) {}
            composable(ONBOARDING_ROUTE) {}
            composable(route = SETTINGS_MAIN_ROUTE) {}
        }
    ) {
        composeRule.setContent {
            val navController: NavHostController = rememberNavController()
            SideEffect { actualNavController = navController }
            NavHost(navController = navController, startDestination = inputStartDestination) {
                registerRoutes()
            }
            SendOpenedFileRequestEffect(
                navController = navController,
                openedFileRequests = inputRequests,
                openedFileKindResolver = mockResolver,
                onFileOpenHandled = onFileOpenHandled
            )
        }
        composeRule.waitForIdle()
    }
}
