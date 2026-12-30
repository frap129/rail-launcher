package feature.launcher

import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.SavedStateHandle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import core.data.accessibility.DoubleTapToSleepState
import core.data.calendar.ICalendarPermissionGate
import core.data.homerole.IHomeRoleSource
import core.data.prefs.RailSide
import core.data.prefs.ScrubEdges
import core.data.profiles.IProfileSource
import core.data.testing.TEST_CLOCK_READING_INSTANT
import core.data.testing.TEST_SDK
import core.data.testing.createClockReading
import core.data.testing.createClockSourceMock
import core.data.time.IClockSource
import core.data.widgets.IAppWidgetHostSource
import core.ui.GroupMark
import core.ui.IHomeIconsDrawn
import core.ui.layout.HomeEditMode
import core.ui.layout.HomeHeightState
import core.ui.model.data.LauncherInputState
import core.ui.model.data.LauncherSystemBars
import core.ui.popups.IPopupSession
import core.ui.popups.IPopupSessionImpl
import core.ui.testing.KoinRule
import core.ui.widgets.AddWidgetFlowState
import core.ui.widgets.AppWidgetResults
import core.ui.widgets.IAppWidgetViewCache
import core.ui.widgets.MoveWidgetAreaState
import core.ui.widgets.WidgetEvent
import core.ui.widgets.WidgetMenuState
import feature.launcher.agenda.AgendaUiState
import feature.launcher.agenda.AgendaViewModel
import feature.launcher.widgets.WidgetAreaViewModel
import feature.launcher.widgets.createWidgetAreaViewModelMock
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.TestScope
import org.junit.After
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
class LauncherScreenNavigationTest : PopupSessionTestBase() {
    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    @get:Rule
    val koinRule: KoinRule = KoinRule(listOf(module {}))

    private val testScope: TestScope = TestScope(mainDispatcherRule.dispatcher)

    @After
    fun tearDown() {
        testScope.cancel()
    }

    @Test
    fun `long-pressing the Floating button navigates to its settings section route`() {
        val mockNavController: NavController = mockk(relaxed = true)
        val mockBackStackEntry: NavBackStackEntry = mockk(relaxed = true)
        every { mockBackStackEntry.savedStateHandle } returns SavedStateHandle()
        val mockLauncherViewModel: LauncherViewModel = createLauncherViewModelForNavigation()
        val mockWidgetViewModel: WidgetAreaViewModel = createWidgetAreaViewModelForNavigation()
        val mockAgendaViewModel: AgendaViewModel = createAgendaViewModelForNavigation()
        val inputSession: IPopupSession = IPopupSessionImpl()
        val inputCollaborators = testScope.createCollaborators(session = inputSession)
        val popupCard = testScope.createCard(session = inputSession, collaborators = inputCollaborators)
        loadKoinModules(
            module {
                single<IPopupSession> { inputSession }
                viewModel { (_: IPopupSession) -> popupCard }
                viewModel { mockLauncherViewModel }
                single { LauncherSystemBars() }
                single { AppWidgetResults() }
                single<IAppWidgetHostSource> { mockk(relaxed = true) }
                single<IAppWidgetViewCache> { mockk(relaxed = true) }
                single<ICalendarPermissionGate> { mockk(relaxed = true) }
                single<IHomeRoleSource> { mockk(relaxed = true) }
                single<IProfileSource> { mockk(relaxed = true) }
                single { LauncherInputState() }
                single<IHomeIconsDrawn> { mockk(relaxed = true) }
                single<IClockSource> { createClockSourceMock(createClockReading(TEST_CLOCK_READING_INSTANT)) }
                single { HomeHeightState() }
            }
        )
        composeRule.setContent {
            ProvideLauncherTestAppearance {
                LauncherScreen(
                    navController = mockNavController,
                    backStackEntry = mockBackStackEntry,
                    widgetViewModel = mockWidgetViewModel,
                    agendaViewModel = mockAgendaViewModel
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).performTouchInput { longClick() }
        composeRule.waitForIdle()

        verify(exactly = 1) {
            mockNavController.navigate("settings/popups?section=floating_button", null, null)
        }
    }

    private fun createLauncherViewModelForNavigation(): LauncherViewModel = createLauncherViewModelMock(
        inputUiState = MutableStateFlow(createHomeState(favorites = emptyList(), floatingButton = FloatingButtonUi.Placeholder))
    ).also { mockViewModel ->
        every { mockViewModel.pausedPrompt } returns MutableStateFlow(null)
        every { mockViewModel.railItems } returns MutableStateFlow<List<GroupMark>>(listOf(GroupMark.Label("A")))
        every { mockViewModel.railSide } returns MutableStateFlow(RailSide.DEFAULT)
        every { mockViewModel.scrubEdges } returns MutableStateFlow(ScrubEdges.DEFAULT)
        every { mockViewModel.railHaptics } returns MutableStateFlow(false)
        every { mockViewModel.showRail } returns MutableStateFlow(false)
        every { mockViewModel.homeEditMode } returns MutableStateFlow(HomeEditMode.None)
        every { mockViewModel.doubleTapToSleepState } returns MutableStateFlow(DoubleTapToSleepState.INITIAL)
        every { mockViewModel.isEditingFavorites } returns MutableStateFlow(false)
        every { mockViewModel.menuState } returns MutableStateFlow(LauncherMenuState.Closed)
        every { mockViewModel.events } returns emptyFlow()
        every { mockViewModel.notificationEvents } returns emptyFlow<WidgetEvent>()
        every { mockViewModel.canAcceptTypedCharacter(any()) } returns false
        every { mockViewModel.canToggleAppList(any()) } returns false
    }

    private fun createWidgetAreaViewModelForNavigation(): WidgetAreaViewModel = createWidgetAreaViewModelMock().also { mockViewModel ->
        every { mockViewModel.menuState } returns MutableStateFlow(WidgetMenuState.Closed)
        every { mockViewModel.events } returns emptyFlow()
        every { mockViewModel.addFlowState } returns MutableStateFlow(AddWidgetFlowState.Idle)
        every { mockViewModel.moveState } returns MutableStateFlow<MoveWidgetAreaState?>(null)
    }

    private fun createAgendaViewModelForNavigation(): AgendaViewModel {
        val mockViewModel: AgendaViewModel = mockk(relaxed = true)
        every { mockViewModel.uiState } returns MutableStateFlow(AgendaUiState())
        every { mockViewModel.events } returns emptyFlow()
        return mockViewModel
    }
}
