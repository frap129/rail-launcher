package feature.launcher

import android.app.Application
import android.content.Context
import android.content.pm.LauncherApps
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil3.SingletonImageLoader
import core.data.apps.model.App
import core.data.folders.Folder
import core.data.launchables.model.Launchable
import core.data.notifications.NotificationIdentity
import core.data.popups.PopupContent
import core.data.popups.PopupEmptyReason
import core.data.popups.PopupHeader
import core.data.prefs.RailSide
import core.data.shortcuts.ShortcutLaunchable
import core.data.testing.TEST_FLOATING_BUTTON_FIXED_CHOICES
import core.data.testing.TEST_SDK
import core.data.testing.createApp
import core.data.testing.createPausedWorkApp
import core.data.testing.createRailLaunchable
import core.data.testing.createShortcut
import core.ui.composables.LauncherItemActions
import core.ui.composables.getString
import core.ui.gestures.EmptyAreaActions
import core.ui.layout.HomeEditMode
import core.ui.popups.POPUP_CARD_TEST_TAG
import core.ui.popups.PopupButtonAnchor
import core.ui.popups.PopupPlacementAnchor
import core.ui.testing.createColorIconImageLoader
import core.ui.testing.createLauncherItemActions
import core.ui.testing.isCloseTo
import core.ui.widgets.FloatingButtonFixedChoice
import core.ui.widgets.ResizeState
import core.ui.widgets.WidgetAreaLayout
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlin.math.abs
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val FAVORITE_COUNT: Int = 12
private const val HOME_SWIPE_UP_DRAG_DP: Float = 250f
private const val SUGGESTION_NAME: String = "Suggestion"
private const val LONG_PRESS_ADVANCE_MILLIS: Long = 1000L
private const val CHROMA_TOLERANCE: Float = 0.1f
private const val BOUNDS_TOLERANCE_PX: Float = 1f
private const val ICON_CONTRAST_TOLERANCE: Float = 0.02f
private const val GREY_TOLERANCE: Float = 0.05f
private const val SUSPENDED_GREY_LIMIT: Float = 0.8f
private val TARGET_ICON_COLOR: Color = Color.Magenta

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FloatingButtonTest : LauncherLaunchPathTestBase() {
    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    private val inputFolder: Folder = Folder(folderId = 1L, name = "Hobbies")
    private val inputFixedChoices: List<FloatingButtonUi.FixedChoice> =
        TEST_FLOATING_BUTTON_FIXED_CHOICES.map { inputAction ->
            FloatingButtonUi.FixedChoice(choice = checkNotNull(FloatingButtonFixedChoice.from(action = inputAction)))
        }

    private val inputFixedChoiceDescriptions: List<String> = listOf(
        "Floating button, Open Search",
        "Floating button, Open App List",
        "Floating button, Open Agenda"
    )

    @Before
    fun useColorIconLoader() {
        SingletonImageLoader.setUnsafe(
            createColorIconImageLoader(
                context = RuntimeEnvironment.getApplication(),
                colorFor = { TARGET_ICON_COLOR.toArgb() }
            )
        )
    }

    @After
    fun releaseImageLoader() {
        SingletonImageLoader.reset()
    }

    @Test
    fun `does not show the Floating button while it is off`() {
        setHomeContent(floatingButton = null)

        composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).assertDoesNotExist()
    }

    @Test
    fun `draws a paused Floating button target with the row's unavailable alpha`() {
        setHomeContent(floatingButton = FloatingButtonUi.Target(launchable = createPausedWorkApp()))

        val actualPixel: Color = captureButtonCenterPixel()

        assertDimmedTargetIcon(actualPixel = actualPixel)
    }

    @Test
    fun `draws a disabled Floating button target with the row's unavailable alpha`() {
        val inputDisabledShortcut: ShortcutLaunchable = createShortcut(packageName = "com.example.site", isEnabled = false)
        setHomeContent(floatingButton = FloatingButtonUi.Target(launchable = inputDisabledShortcut))

        val actualPixel: Color = captureButtonCenterPixel()

        assertDimmedTargetIcon(actualPixel = actualPixel)
    }

    @Test
    fun `draws a suspended Floating button target greyscaled like a Home row`() {
        val inputSuspendedApp: App = createApp(
            name = "Suspended",
            packageName = "com.example.suspended",
            isSuspended = true
        )
        setHomeContent(floatingButton = FloatingButtonUi.Target(launchable = inputSuspendedApp))

        val actualPixel: Color = captureButtonCenterPixel()

        assertTrue(
            "Expected a grey icon but drew $actualPixel",
            abs(actualPixel.red - actualPixel.green) <= GREY_TOLERANCE &&
                abs(actualPixel.green - actualPixel.blue) <= GREY_TOLERANCE
        )
        assertTrue(
            "Expected the greyscale icon to draw darker than the button but drew $actualPixel",
            actualPixel.red < SUSPENDED_GREY_LIMIT
        )
    }

    @Test
    fun `tapping a paused Floating button target requests the paused prompt`() {
        val inputPausedApp: App = createPausedWorkApp()
        every { mockViewModel.requestLaunch(inputPausedApp) } returns false
        setHomeContent(
            floatingButton = FloatingButtonUi.Target(launchable = inputPausedApp),
            itemActions = launchingItemActions()
        )

        composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).performClick()
        composeRule.waitForIdle()

        verify(exactly = 1) { mockViewModel.requestLaunch(inputPausedApp) }
        verify(exactly = 0) { mockViewModel.onLaunched(any()) }
    }

    @Test
    fun `announces a Shortcut Floating button target with its label`() {
        val inputShortcut: ShortcutLaunchable = createShortcut(
            packageName = "com.example.site",
            longLabel = "New message"
        )
        setHomeContent(floatingButton = FloatingButtonUi.Target(launchable = inputShortcut))

        composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).assertContentDescriptionEquals("Floating button, open New message")
    }

    @Test
    fun `tapping a Shortcut Floating button target launches it through the system`() {
        val inputContext: Application = RuntimeEnvironment.getApplication()
        val inputShortcut: ShortcutLaunchable = createShortcut(
            packageName = "com.example.site",
            longLabel = "Site",
            isEnabled = true
        )
        val mockLauncherApps: LauncherApps = installLauncherApps(context = inputContext)
        every { mockViewModel.requestLaunch(inputShortcut) } returns true
        setHomeContent(
            floatingButton = FloatingButtonUi.Target(launchable = inputShortcut),
            itemActions = launchingItemActions(context = inputContext)
        )

        composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).performClick()
        composeRule.waitForIdle()

        verify(exactly = 1) {
            mockLauncherApps.startShortcut(inputShortcut.packageName, inputShortcut.shortcutId, null, null, inputShortcut.profile)
        }
        verify(exactly = 1) { mockViewModel.onLaunched(inputShortcut) }
    }

    @Test
    fun `tapping a disabled Floating button target reports the disabled message`() {
        val inputDisabledShortcut: ShortcutLaunchable = createShortcut(packageName = "com.example.site", isEnabled = false)
        var actualDisabledMessages: Int = 0
        setHomeContent(
            floatingButton = FloatingButtonUi.Target(launchable = inputDisabledShortcut),
            itemActions = launchingItemActions(onDisabledLaunch = { actualDisabledMessages++ })
        )

        composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).performClick()
        composeRule.waitForIdle()

        composeRule.runOnIdle { assertEquals(1, actualDisabledMessages) }
        verify(exactly = 0) { mockViewModel.requestLaunch(any()) }
        verify(exactly = 0) { mockViewModel.onLaunched(any()) }
    }

    @Test
    fun `tapping a suspended Floating button target launches it through the system`() {
        val inputContext: Application = RuntimeEnvironment.getApplication()
        val inputSuspendedApp: App = createApp(
            name = "Suspended",
            packageName = "com.example.suspended",
            isSuspended = true
        )
        val mockLauncherApps: LauncherApps = installLauncherApps(context = inputContext)
        every { mockViewModel.requestLaunch(inputSuspendedApp) } returns true
        setHomeContent(
            floatingButton = FloatingButtonUi.Target(launchable = inputSuspendedApp),
            itemActions = launchingItemActions(context = inputContext)
        )

        composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).performClick()
        composeRule.waitForIdle()

        verify(exactly = 1) {
            mockLauncherApps.startMainActivity(inputSuspendedApp.componentName, inputSuspendedApp.profile, null, null)
        }
        verify(exactly = 1) { mockViewModel.onLaunched(inputSuspendedApp) }
    }

    @Test
    fun `announces the Floating button with its Tap action and offers its settings as an accessibility action`() {
        val inputApp = createRailLaunchable(name = "Maps")
        var actualSettingsOpened: Int = 0
        setHomeContent(
            floatingButton = FloatingButtonUi.Target(launchable = inputApp),
            onOpenFloatingButtonSettings = { actualSettingsOpened++ }
        )

        val actualButton = composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG)
        actualButton.assertIsDisplayed()
        actualButton.assertContentDescriptionEquals("Floating button, open Maps")

        assertInvokesSettingsAccessibilityAction()

        composeRule.runOnIdle { assertEquals(1, actualSettingsOpened) }
    }

    @Test
    fun `places a Folder Pop-up above the button and closes it on a button tap or long press`() {
        var actualSettingsOpened: Int = 0
        var actualTaps: Int = 0
        var actualButtonAnchor: PopupButtonAnchor? = null
        val inputContent: PopupContent = PopupContent(
            header = PopupHeader(name = "Hobbies", icon = inputFolder.icon, isSuspended = false),
            shortcuts = emptyList(),
            items = emptyList(),
            ownerNotifications = emptyList(),
            itemNotifications = emptyMap(),
            keepsOpenWithoutNotifications = false,
            emptyReason = PopupEmptyReason.FolderEmpty
        )
        val inputPopupState: MutableStateFlow<PopupUiState> = MutableStateFlow(PopupUiState.Closed)
        val mockPopupCard: PopupCardViewModel = mockk(relaxed = true)
        every { mockPopupCard.popupState } returns inputPopupState
        every { mockPopupCard.resizeState } returns MutableStateFlow<ResizeState?>(null)
        every { mockPopupCard.expandedNotificationIdentities } returns MutableStateFlow<Set<NotificationIdentity>>(emptySet())
        every { mockPopupCard.sentNotificationIdentities } returns MutableStateFlow<Set<NotificationIdentity>>(emptySet())
        composeRule.setContent {
            ProvideLauncherTestAppearance {
                Box(modifier = Modifier.fillMaxSize()) {
                    LauncherHomeTestContent(
                        home = createHomeState(
                            favorites = listOf(inputFolder),
                            floatingButton = FloatingButtonUi.Target(launchable = inputFolder)
                        ),
                        itemActions = createLauncherItemActions().copy(onItemTap = { _, _ -> actualTaps++ }),
                        isPopupSwipeEnabled = false,
                        emptyAreaActions = defaultEmptyAreaActions,
                        onOpenFloatingButtonSettings = { actualSettingsOpened++ },
                        onFloatingButtonAnchorChanged = { anchor -> actualButtonAnchor = anchor }
                    )
                    PopupHost(
                        viewModel = mockPopupCard,
                        railSide = RailSide.DEFAULT,
                        onLaunch = {},
                        onAddItems = {},
                        onRequestHomeRole = {},
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            inputPopupState.value = PopupUiState.Open(
                owner = inputFolder,
                anchor = checkNotNull(actualButtonAnchor),
                content = inputContent,
                nowMillis = 0L
            )
        }
        composeRule.waitForIdle()
        val actualCardBounds: DpRect = composeRule.onNodeWithTag(POPUP_CARD_TEST_TAG).getUnclippedBoundsInRoot()
        val actualButtonBounds: DpRect = composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).getUnclippedBoundsInRoot()
        assertTrue(actualCardBounds.bottom <= actualButtonBounds.top)

        composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).performClick()
        composeRule.waitForIdle()
        verify(exactly = 1) { mockPopupCard.close() }

        composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).performTouchInput { longClick() }
        composeRule.waitForIdle()
        verify(exactly = 2) { mockPopupCard.close() }
        composeRule.runOnIdle {
            assertEquals(0, actualTaps)
            assertEquals(0, actualSettingsOpened)
        }
    }

    @Test
    fun `announces the Floating button placeholder with its generic description and settings action`() {
        var actualSettingsOpened: Int = 0
        setHomeContent(
            floatingButton = FloatingButtonUi.Placeholder,
            onOpenFloatingButtonSettings = { actualSettingsOpened++ }
        )

        composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).assertContentDescriptionEquals("Floating button, no Tap action")

        assertInvokesSettingsAccessibilityAction()

        composeRule.runOnIdle { assertEquals(1, actualSettingsOpened) }
    }

    @Test
    fun `draws its own icon for each Floating button fixed choice and placeholder`() {
        val inputButtons: List<FloatingButtonUi> = inputFixedChoices + FloatingButtonUi.Placeholder
        val inputButton: MutableState<FloatingButtonUi> = mutableStateOf(inputFixedChoices.first())
        composeRule.setContent {
            LauncherHomeTestContent(
                home = createHomeState(favorites = emptyList(), floatingButton = inputButton.value),
                itemActions = createLauncherItemActions(),
                isPopupSwipeEnabled = false,
                emptyAreaActions = defaultEmptyAreaActions
            )
        }
        val actualImages: MutableList<ImageBitmap> = mutableListOf()

        for (inputCase in inputButtons) {
            composeRule.runOnIdle { inputButton.value = inputCase }
            composeRule.waitForIdle()
            val actualImage: ImageBitmap = composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).captureToImage()
            assertTrue("Expected $inputCase to draw an icon", actualImage.hasIconContent())
            actualImages += actualImage
        }

        for (firstIndex in actualImages.indices) {
            for (secondIndex in firstIndex + 1 until actualImages.size) {
                assertFalse(
                    "Expected ${inputButtons[firstIndex]} and ${inputButtons[secondIndex]} to draw different icons",
                    actualImages[firstIndex].asAndroidBitmap().sameAs(actualImages[secondIndex].asAndroidBitmap())
                )
            }
        }
    }

    @Test
    fun `announces each Floating button fixed choice with its label`() {
        val inputButton: MutableState<FloatingButtonUi> = mutableStateOf(inputFixedChoices.first())
        composeRule.setContent {
            LauncherHomeTestContent(
                home = createHomeState(favorites = emptyList(), floatingButton = inputButton.value),
                itemActions = createLauncherItemActions(),
                isPopupSwipeEnabled = false,
                emptyAreaActions = defaultEmptyAreaActions
            )
        }

        for ((inputChoice, expectedDescription) in inputFixedChoices.zip(inputFixedChoiceDescriptions)) {
            composeRule.runOnIdle { inputButton.value = inputChoice }
            composeRule.waitForIdle()

            composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).assertContentDescriptionEquals(expectedDescription)
        }
    }

    @Test
    fun `tapping or swiping up the Floating button dispatches each Launchable kind with the button's measured anchor`() {
        val inputLaunchables: List<Launchable> = listOf(
            createApp(name = "Maps", packageName = "com.example.maps"),
            createShortcut(packageName = "com.example.standalone", longLabel = "Standalone"),
            createShortcut(packageName = "com.example.messages", longLabel = "New message"),
            inputFolder
        )
        val actualTaps: MutableList<Pair<Launchable, PopupPlacementAnchor?>> = mutableListOf()
        val inputButton: MutableState<FloatingButtonUi> = mutableStateOf(
            FloatingButtonUi.Target(launchable = inputLaunchables.first())
        )
        composeRule.setContent {
            LauncherHomeTestContent(
                home = createHomeState(
                    favorites = emptyList(),
                    floatingButton = inputButton.value,
                    floatingButtonSwipeUp = inputButton.value
                ),
                itemActions = createLauncherItemActions().copy(onItemTap = { launchable, anchor ->
                    actualTaps += launchable to anchor
                }),
                isPopupSwipeEnabled = false
            )
        }

        for (inputLaunchable in inputLaunchables) {
            composeRule.runOnIdle { inputButton.value = FloatingButtonUi.Target(launchable = inputLaunchable) }
            composeRule.waitForIdle()

            composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).performClick()
            val actualTap: Pair<Launchable, PopupPlacementAnchor?> = actualTaps.single()
            assertEquals(inputLaunchable, actualTap.first)
            assertButtonAnchor(actualAnchor = actualTap.second)
            actualTaps.clear()

            composeRule.swipeUpFloatingButton()
            val actualSwipe: Pair<Launchable, PopupPlacementAnchor?> = actualTaps.single()
            assertEquals(inputLaunchable, actualSwipe.first)
            assertButtonAnchor(actualAnchor = actualSwipe.second)
            actualTaps.clear()
        }
    }

    @Test
    fun `reports the Floating button's measured anchor when it is laid out`() {
        val actualAnchors: MutableList<PopupButtonAnchor> = mutableListOf()
        setHomeContent(
            floatingButton = FloatingButtonUi.Placeholder,
            onFloatingButtonAnchorChanged = { anchor -> actualAnchors += anchor }
        )
        composeRule.waitForIdle()

        assertButtonAnchor(actualAnchor = actualAnchors.last())
    }

    @Test
    fun `announces a Folder Floating button target and draws its icon`() {
        setHomeContent(floatingButton = FloatingButtonUi.Target(launchable = inputFolder))

        val actualButton = composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG)
        actualButton.assertContentDescriptionEquals("Floating button, open Hobbies")
        assertTrue(actualButton.captureToImage().hasIconContent())
    }

    @Test
    fun `tapping or swiping up a Folder Floating button opens its Pop-up anchored to the button`() {
        val mockPopupCard: PopupCardViewModel = mockk(relaxed = true)
        every { mockPopupCard.open(any(), any()) } returns true
        val mockLauncherViewModel: LauncherViewModel = mockk(relaxed = true)
        val actualOpens: MutableList<Pair<Launchable, PopupPlacementAnchor?>> = mutableListOf()
        setHomeContent(
            floatingButton = FloatingButtonUi.Target(launchable = inputFolder),
            floatingButtonSwipeUp = FloatingButtonUi.Target(launchable = inputFolder),
            itemActions = createLauncherItemActions().copy(onItemTap = { launchable, anchor ->
                actualOpens += launchable to anchor
                openLauncherItemPopup(
                    launchable = launchable,
                    anchor = anchor,
                    popupCard = mockPopupCard,
                    viewModel = mockLauncherViewModel
                )
            })
        )
        val inputGestures: List<() -> Unit> = listOf(
            { composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).performClick() },
            { composeRule.swipeUpFloatingButton() }
        )

        for (inputGesture in inputGestures) {
            inputGesture()
            val actualOpen: Pair<Launchable, PopupPlacementAnchor?> = actualOpens.single()
            assertEquals(inputFolder, actualOpen.first)
            assertButtonAnchor(actualAnchor = actualOpen.second)
            verify(exactly = 1) { mockPopupCard.open(inputFolder, any()) }
            verify(exactly = 1) { mockLauncherViewModel.onFolderPopupOpened(inputFolder) }
            actualOpens.clear()
            clearMocks(mockPopupCard, mockLauncherViewModel)
            every { mockPopupCard.open(any(), any()) } returns true
        }
    }

    @Test
    fun `tapping the Floating button placeholder opens its settings`() {
        var actualSettingsOpened: Int = 0
        val actualTaps: MutableList<Launchable> = mutableListOf()
        setHomeContent(
            floatingButton = FloatingButtonUi.Placeholder,
            itemActions = createLauncherItemActions().copy(onItemTap = { launchable, _ -> actualTaps += launchable }),
            onOpenFloatingButtonSettings = { actualSettingsOpened++ }
        )

        composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).performClick()

        composeRule.runOnIdle {
            assertEquals(1, actualSettingsOpened)
            assertTrue(actualTaps.isEmpty())
        }
    }

    @Test
    fun `long-pressing the Floating button opens its settings`() {
        val inputApp = createRailLaunchable(name = "Maps")
        var actualSettingsOpened: Int = 0
        val actualTaps: MutableList<Launchable> = mutableListOf()
        setHomeContent(
            floatingButton = FloatingButtonUi.Target(launchable = inputApp),
            itemActions = createLauncherItemActions().copy(onItemTap = { launchable, _ -> actualTaps += launchable }),
            onOpenFloatingButtonSettings = { actualSettingsOpened++ }
        )

        composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).performTouchInput { longClick() }
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertEquals(1, actualSettingsOpened)
            assertTrue(actualTaps.isEmpty())
        }
    }

    @Test
    fun `touches on the Floating button never reach the empty area in the uncapped layout`() {
        assertButtonTouchesStayOnButton(layout = WidgetAreaLayout.Uncapped)
    }

    @Test
    fun `touches on the Floating button never reach the empty area in the capped layout`() {
        assertButtonTouchesStayOnButton(layout = WidgetAreaLayout.Capped(fraction = 0.5f))
    }

    @Test
    fun `places the Floating button on the left when the Rail is at the layout end`() {
        assertFloatingButtonOnSide(railSide = RailSide.END, layoutDirection = LayoutDirection.Ltr, isOnLeft = true)
    }

    @Test
    fun `places the Floating button on the right when the Rail is at the layout start`() {
        assertFloatingButtonOnSide(railSide = RailSide.START, layoutDirection = LayoutDirection.Ltr, isOnLeft = false)
    }

    @Test
    fun `places the Floating button on the right in a right-to-left layout when the Rail is at the layout end`() {
        assertFloatingButtonOnSide(railSide = RailSide.END, layoutDirection = LayoutDirection.Rtl, isOnLeft = false)
    }

    @Test
    fun `places the Floating button on the left in a right-to-left layout when the Rail is at the layout start`() {
        assertFloatingButtonOnSide(railSide = RailSide.START, layoutDirection = LayoutDirection.Rtl, isOnLeft = true)
    }

    @Test
    fun `hides the Floating button outside Home`() {
        val inputHome: LauncherUiState.Home = createHomeState(
            favorites = emptyList(),
            floatingButton = FloatingButtonUi.Placeholder
        )
        val inputUiState: MutableStateFlow<LauncherUiState> = MutableStateFlow(inputHome)
        composeRule.setLauncherContent(viewModel = createLauncherViewModelMock(inputUiState = inputUiState))
        composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).assertIsDisplayed()

        composeRule.runOnIdle { inputUiState.value = createAppListBrowsingState() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).assertDoesNotExist()

        composeRule.runOnIdle { inputUiState.value = inputHome }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).assertIsDisplayed()

        composeRule.runOnIdle { inputUiState.value = createSearchState() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).assertDoesNotExist()
    }

    @Test
    fun `hides the Floating button while editing Favorites`() {
        val inputHome: LauncherUiState.Home = createHomeState(
            favorites = emptyList(),
            isEditingFavorites = true,
            floatingButton = FloatingButtonUi.Placeholder
        )
        composeRule.setLauncherContent(viewModel = createLauncherViewModelMock(inputUiState = MutableStateFlow(inputHome)))

        composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).assertDoesNotExist()
    }

    @Test
    fun `hides the Floating button while editing widgets`() {
        setLauncherHomeContent(isEditingWidgets = true)

        composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).assertDoesNotExist()
    }

    @Test
    fun `hides the Floating button while resizing`() {
        setLauncherHomeContent(isResizing = true)

        composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).assertDoesNotExist()
    }

    @Test
    fun `hides the Floating button while moving the Widget Area`() {
        setLauncherHomeContent(homeEditMode = HomeEditMode.MovingWidgetArea)

        composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).assertDoesNotExist()
    }

    @Test
    fun `pads Home so the last suggestion scrolls clear of the Floating button in the uncapped layout`() {
        assertLastSuggestionClearsButton(layout = WidgetAreaLayout.Uncapped, lastIndex = FAVORITE_COUNT + 2)
    }

    @Test
    fun `pads Home so the last suggestion scrolls clear of the Floating button in the capped layout`() {
        assertLastSuggestionClearsButton(layout = WidgetAreaLayout.Capped(fraction = 0.5f), lastIndex = FAVORITE_COUNT)
    }

    @Test
    fun `swiping up the Floating button runs each fixed choice`() {
        val actualChoices: MutableList<String> = mutableListOf()
        val inputSwipeUp: MutableState<FloatingButtonUi> = mutableStateOf(inputFixedChoices.first())
        composeRule.setContent {
            LauncherHomeTestContent(
                home = createHomeState(
                    favorites = emptyList(),
                    floatingButton = inputFixedChoices.first(),
                    floatingButtonSwipeUp = inputSwipeUp.value
                ),
                itemActions = createLauncherItemActions(),
                isPopupSwipeEnabled = false,
                onFloatingButtonSearch = { actualChoices += "search" },
                onFloatingButtonAppList = { actualChoices += "app list" },
                onFloatingButtonAgenda = { actualChoices += "agenda" }
            )
        }

        for ((inputChoice, expectedChoice) in inputFixedChoices.zip(listOf("search", "app list", "agenda"))) {
            composeRule.runOnIdle { inputSwipeUp.value = inputChoice }
            composeRule.waitForIdle()

            composeRule.swipeUpFloatingButton()

            assertEquals(listOf(expectedChoice), actualChoices)
            actualChoices.clear()
        }
    }

    @Test
    fun `swiping up the Floating button placeholder opens its settings`() {
        var actualSettingsOpened: Int = 0
        var actualSearchOpens: Int = 0
        val actualTaps: MutableList<Launchable> = mutableListOf()
        setHomeContent(
            floatingButton = FloatingButtonUi.FixedChoice(choice = FloatingButtonFixedChoice.OpenSearch),
            floatingButtonSwipeUp = FloatingButtonUi.Placeholder,
            itemActions = createLauncherItemActions().copy(onItemTap = { launchable, _ -> actualTaps += launchable }),
            onFloatingButtonSearch = { actualSearchOpens++ },
            onOpenFloatingButtonSettings = { actualSettingsOpened++ }
        )

        composeRule.swipeUpFloatingButton()

        composeRule.runOnIdle {
            assertEquals(1, actualSettingsOpened)
            assertEquals(0, actualSearchOpens)
            assertTrue(actualTaps.isEmpty())
        }
    }

    @Test
    fun `offers the Swipe-up action by name beside the settings action and invokes it`() {
        val inputApp = createRailLaunchable(name = "Maps")
        var actualSearchOpens: Int = 0
        var actualSettingsOpened: Int = 0
        setHomeContent(
            floatingButton = FloatingButtonUi.Target(launchable = inputApp),
            floatingButtonSwipeUp = FloatingButtonUi.FixedChoice(choice = FloatingButtonFixedChoice.OpenSearch),
            onFloatingButtonSearch = { actualSearchOpens++ },
            onOpenFloatingButtonSettings = { actualSettingsOpened++ }
        )

        val actualActions: List<CustomAccessibilityAction> = customAccessibilityActions()
        assertEquals(listOf("Floating button settings", "Swipe up: Open Search"), actualActions.map { action -> action.label })
        val actualSwipeUpAction: CustomAccessibilityAction = actualActions.single { action -> action.label == "Swipe up: Open Search" }

        assertTrue(actualSwipeUpAction.action())
        composeRule.runOnIdle {
            assertEquals(1, actualSearchOpens)
            assertEquals(0, actualSettingsOpened)
        }
    }

    @Test
    fun `does not offer a Swipe-up accessibility action when none is set`() {
        setHomeContent(
            floatingButton = FloatingButtonUi.Target(launchable = createRailLaunchable(name = "Maps")),
            floatingButtonSwipeUp = null
        )

        val actualLabels: List<String> = customAccessibilityActions().map { action -> action.label }

        assertEquals(listOf("Floating button settings"), actualLabels)
    }

    @Test
    fun `labels a placeholder Swipe-up accessibility action as the button settings action`() {
        setHomeContent(
            floatingButton = FloatingButtonUi.Target(launchable = createRailLaunchable(name = "Maps")),
            floatingButtonSwipeUp = FloatingButtonUi.Placeholder
        )

        val actualLabels: List<String> = customAccessibilityActions().map { action -> action.label }

        assertEquals(listOf("Floating button settings", "Swipe up: Floating button settings"), actualLabels)
    }

    @Test
    fun `swiping up the Floating button plays one swipe tick haptic and never a long press`() {
        val inputApp = createRailLaunchable(name = "Maps")
        val mockHapticFeedback: HapticFeedback = mockk(relaxed = true)
        var actualSearchOpens: Int = 0
        var actualSettingsOpened: Int = 0
        setHomeContent(
            floatingButton = FloatingButtonUi.FixedChoice(choice = FloatingButtonFixedChoice.OpenSearch),
            floatingButtonSwipeUp = FloatingButtonUi.Target(launchable = inputApp),
            onFloatingButtonSearch = { actualSearchOpens++ },
            onOpenFloatingButtonSettings = { actualSettingsOpened++ },
            hapticFeedback = mockHapticFeedback
        )

        composeRule.swipeUpFloatingButton()

        composeRule.runOnIdle {
            assertEquals(0, actualSearchOpens)
            assertEquals(0, actualSettingsOpened)
        }
        verify(exactly = 1) { mockHapticFeedback.performHapticFeedback(HapticFeedbackType.SegmentTick) }
        verify(exactly = 0) { mockHapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress) }
    }

    @Test
    fun `a swipe that returns below the threshold runs neither the Swipe-up action nor a tap`() {
        val inputApp = createRailLaunchable(name = "Maps")
        var actualSearchOpens: Int = 0
        var actualSwipeTaps: Int = 0
        setHomeContent(
            floatingButton = FloatingButtonUi.FixedChoice(choice = FloatingButtonFixedChoice.OpenSearch),
            floatingButtonSwipeUp = FloatingButtonUi.Target(launchable = inputApp),
            itemActions = createLauncherItemActions().copy(onItemTap = { _, _ -> actualSwipeTaps++ }),
            onFloatingButtonSearch = { actualSearchOpens++ }
        )
        val inputDragPx: Float = with(composeRule.density) { FLOATING_BUTTON_SWIPE_BELOW_THRESHOLD_DP.dp.toPx() }

        composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).performTouchInput {
            down(center)
            moveBy(delta = Offset(0f, -inputDragPx), delayMillis = FLOATING_BUTTON_SWIPE_STEP_DELAY_MILLIS)
            moveBy(delta = Offset(0f, inputDragPx), delayMillis = FLOATING_BUTTON_SWIPE_STEP_DELAY_MILLIS)
            up()
        }
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertEquals(0, actualSearchOpens)
            assertEquals(0, actualSwipeTaps)
        }
    }

    @Test
    fun `a downward or sideways drag on the Floating button never runs the Swipe-up action or a tap`() {
        val inputApp = createRailLaunchable(name = "Maps")
        var actualSearchOpens: Int = 0
        var actualSwipeTaps: Int = 0
        var actualSettingsOpened: Int = 0
        setHomeContent(
            floatingButton = FloatingButtonUi.FixedChoice(choice = FloatingButtonFixedChoice.OpenSearch),
            floatingButtonSwipeUp = FloatingButtonUi.Target(launchable = inputApp),
            itemActions = createLauncherItemActions().copy(onItemTap = { _, _ -> actualSwipeTaps++ }),
            onFloatingButtonSearch = { actualSearchOpens++ },
            onOpenFloatingButtonSettings = { actualSettingsOpened++ }
        )
        val inputDragPx: Float = with(composeRule.density) { FLOATING_BUTTON_SWIPE_DRAG_DP.dp.toPx() }

        composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).performTouchInput {
            down(center)
            moveBy(delta = Offset(0f, inputDragPx), delayMillis = FLOATING_BUTTON_SWIPE_STEP_DELAY_MILLIS)
            up()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).performTouchInput {
            down(center)
            moveBy(delta = Offset(inputDragPx, 0f), delayMillis = FLOATING_BUTTON_SWIPE_STEP_DELAY_MILLIS)
            up()
        }
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertEquals(0, actualSearchOpens)
            assertEquals(0, actualSwipeTaps)
            assertEquals(0, actualSettingsOpened)
        }
    }

    @Test
    fun `a swipe that starts after a long press fires never runs the Swipe-up action`() {
        val inputApp = createRailLaunchable(name = "Maps")
        val mockHapticFeedback: HapticFeedback = mockk(relaxed = true)
        var actualSearchOpens: Int = 0
        var actualSwipeTaps: Int = 0
        var actualSettingsOpened: Int = 0
        setHomeContent(
            floatingButton = FloatingButtonUi.FixedChoice(choice = FloatingButtonFixedChoice.OpenSearch),
            floatingButtonSwipeUp = FloatingButtonUi.Target(launchable = inputApp),
            itemActions = createLauncherItemActions().copy(onItemTap = { _, _ -> actualSwipeTaps++ }),
            onFloatingButtonSearch = { actualSearchOpens++ },
            onOpenFloatingButtonSettings = { actualSettingsOpened++ },
            hapticFeedback = mockHapticFeedback
        )
        val inputDragPx: Float = with(composeRule.density) { FLOATING_BUTTON_SWIPE_DRAG_DP.dp.toPx() }

        composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).performTouchInput {
            down(center)
            advanceEventTime(LONG_PRESS_ADVANCE_MILLIS)
            moveBy(delta = Offset(0f, -inputDragPx), delayMillis = FLOATING_BUTTON_SWIPE_STEP_DELAY_MILLIS)
            up()
        }
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertEquals(1, actualSettingsOpened)
            assertEquals(0, actualSearchOpens)
            assertEquals(0, actualSwipeTaps)
        }
        verify(exactly = 0) { mockHapticFeedback.performHapticFeedback(HapticFeedbackType.SegmentTick) }
    }

    @Test
    fun `swiping up on the Floating button never triggers Home's swipe up in the uncapped layout`() {
        assertButtonSwipeDoesNotTriggerHomeSwipe(layout = WidgetAreaLayout.Uncapped, hasSwipeUpAction = true)
    }

    @Test
    fun `swiping up on the Floating button without a Swipe-up action never triggers Home's swipe up in the uncapped layout`() {
        assertButtonSwipeDoesNotTriggerHomeSwipe(layout = WidgetAreaLayout.Uncapped, hasSwipeUpAction = false)
    }

    @Test
    fun `swiping up on the Floating button never triggers Home's swipe up in the capped layout`() {
        assertButtonSwipeDoesNotTriggerHomeSwipe(layout = WidgetAreaLayout.Capped(fraction = 0.5f), hasSwipeUpAction = true)
    }

    @Test
    fun `swiping up on the Floating button without a Swipe-up action never triggers Home's swipe up in the capped layout`() {
        assertButtonSwipeDoesNotTriggerHomeSwipe(layout = WidgetAreaLayout.Capped(fraction = 0.5f), hasSwipeUpAction = false)
    }

    @Test
    fun `swiping up elsewhere on Home still triggers Home's swipe up in the uncapped layout`() {
        assertHomeSwipeUpStillWorks(layout = WidgetAreaLayout.Uncapped)
    }

    @Test
    fun `swiping up elsewhere on Home still triggers Home's swipe up in the capped layout`() {
        assertHomeSwipeUpStillWorks(layout = WidgetAreaLayout.Capped(fraction = 0.5f))
    }

    private fun assertButtonSwipeDoesNotTriggerHomeSwipe(layout: WidgetAreaLayout, hasSwipeUpAction: Boolean) {
        val inputApp = createRailLaunchable(name = "Maps")
        val inputFavorites: List<Launchable> = List(FAVORITE_COUNT) { index ->
            createRailLaunchable(name = "Favorite $index", deeplink = "rail://favorite$index")
        }
        val inputListState: LazyListState = LazyListState()
        val mockHapticFeedback: HapticFeedback = mockk(relaxed = true)
        var actualHomeSwipeUps: Int = 0
        var actualTaps: Int = 0
        var actualSearchOpens: Int = 0
        var actualSettingsOpened: Int = 0
        setHomeContent(
            floatingButton = FloatingButtonUi.FixedChoice(choice = FloatingButtonFixedChoice.OpenSearch),
            floatingButtonSwipeUp = if (hasSwipeUpAction) FloatingButtonUi.Target(launchable = inputApp) else null,
            favorites = inputFavorites,
            lazyListState = inputListState,
            itemActions = createLauncherItemActions().copy(onItemTap = { _, _ -> actualTaps++ }),
            layout = layout,
            onOpenFloatingButtonSettings = { actualSettingsOpened++ },
            onSwipeUp = { actualHomeSwipeUps++ },
            isSwipeUpEnabled = true,
            onFloatingButtonSearch = { actualSearchOpens++ },
            hapticFeedback = mockHapticFeedback
        )

        composeRule.swipeUpFloatingButton()

        composeRule.runOnIdle {
            assertEquals(0, actualHomeSwipeUps)
            assertEquals(0, inputListState.firstVisibleItemIndex)
            assertEquals(0, inputListState.firstVisibleItemScrollOffset)
            assertEquals(0, actualSearchOpens)
            assertEquals(0, actualSettingsOpened)
            assertEquals(if (hasSwipeUpAction) 1 else 0, actualTaps)
        }
        verify(exactly = if (hasSwipeUpAction) 1 else 0) {
            mockHapticFeedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
        }
    }

    private fun assertHomeSwipeUpStillWorks(layout: WidgetAreaLayout) {
        var actualHomeSwipeUps: Int = 0
        setHomeContent(
            floatingButton = FloatingButtonUi.FixedChoice(choice = FloatingButtonFixedChoice.OpenSearch),
            favorites = listOf(createRailLaunchable(name = "Solo")),
            layout = layout,
            onSwipeUp = { actualHomeSwipeUps++ },
            isSwipeUpEnabled = true
        )
        val inputDragPx: Float = with(composeRule.density) { HOME_SWIPE_UP_DRAG_DP.dp.toPx() }
        composeRule.onNodeWithTag(LAUNCHER_HOME_TEST_TAG).performTouchInput {
            val startY: Float = height * 0.8f
            down(position = Offset(x = center.x, y = startY))
            moveBy(delta = Offset(0f, -inputDragPx / 5f), delayMillis = FLOATING_BUTTON_SWIPE_STEP_DELAY_MILLIS)
            moveBy(delta = Offset(0f, -inputDragPx / 5f), delayMillis = FLOATING_BUTTON_SWIPE_STEP_DELAY_MILLIS)
            moveBy(delta = Offset(0f, -inputDragPx / 5f), delayMillis = FLOATING_BUTTON_SWIPE_STEP_DELAY_MILLIS)
            moveBy(delta = Offset(0f, -inputDragPx / 5f), delayMillis = FLOATING_BUTTON_SWIPE_STEP_DELAY_MILLIS)
            moveBy(delta = Offset(0f, -inputDragPx / 5f), delayMillis = FLOATING_BUTTON_SWIPE_STEP_DELAY_MILLIS)
            up()
        }
        composeRule.waitForIdle()

        composeRule.runOnIdle { assertEquals(1, actualHomeSwipeUps) }
    }

    private fun assertDimmedTargetIcon(actualPixel: Color) {
        assertTrue("Expected a dimmed icon but drew $actualPixel", !actualPixel.isCloseTo(TARGET_ICON_COLOR))
        assertTrue(
            "Expected a dimmed chromatic icon but drew $actualPixel",
            actualPixel.red > actualPixel.green + CHROMA_TOLERANCE && actualPixel.blue > actualPixel.green + CHROMA_TOLERANCE
        )
    }

    private fun customAccessibilityActions(): List<CustomAccessibilityAction> =
        composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).fetchSemanticsNode().config[SemanticsActions.CustomActions]

    private fun assertInvokesSettingsAccessibilityAction() {
        val actualSettingsAction: CustomAccessibilityAction = customAccessibilityActions().single { action ->
            action.label == getString(R.string.floating_button_settings)
        }

        assertTrue(actualSettingsAction.action())
    }

    private fun assertButtonAnchor(actualAnchor: PopupPlacementAnchor?) {
        val actualButtonAnchor: PopupButtonAnchor = actualAnchor as? PopupButtonAnchor
            ?: error("Expected a Floating button anchor")
        val expectedBounds: Rect = composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).fetchSemanticsNode().boundsInRoot
        assertEquals(expectedBounds.left, actualButtonAnchor.bounds.left.toFloat(), BOUNDS_TOLERANCE_PX)
        assertEquals(expectedBounds.top, actualButtonAnchor.bounds.top.toFloat(), BOUNDS_TOLERANCE_PX)
        assertEquals(expectedBounds.right, actualButtonAnchor.bounds.right.toFloat(), BOUNDS_TOLERANCE_PX)
        assertEquals(expectedBounds.bottom, actualButtonAnchor.bounds.bottom.toFloat(), BOUNDS_TOLERANCE_PX)
    }

    private fun captureButtonCenterPixel(): Color = composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG)
        .captureToImage()
        .toPixelMap()
        .let { pixels: PixelMap -> pixels[pixels.width / 2, pixels.height / 2] }

    private fun ImageBitmap.hasIconContent(): Boolean {
        val pixels: PixelMap = toPixelMap()
        val background: Color = pixels[pixels.width / 2, maxOf(1, pixels.height / 6)]
        val startX: Int = (pixels.width * 3) / 10
        val endX: Int = (pixels.width * 7) / 10
        val startY: Int = (pixels.height * 3) / 10
        val endY: Int = (pixels.height * 7) / 10
        return (startY until endY).any { y ->
            (startX until endX).any { x ->
                val pixel: Color = pixels[x, y]
                abs(pixel.red - background.red) > ICON_CONTRAST_TOLERANCE ||
                    abs(pixel.green - background.green) > ICON_CONTRAST_TOLERANCE ||
                    abs(pixel.blue - background.blue) > ICON_CONTRAST_TOLERANCE
            }
        }
    }

    private fun launchingItemActions(context: Context = mockContext, onDisabledLaunch: () -> Unit = {}): LauncherItemActions =
        createLauncherItemActions().copy(
            onItemTap = { launchable, _ ->
                launch(launchable = launchable, context = context, onDisabledLaunch = onDisabledLaunch)
            }
        )

    private fun assertButtonTouchesStayOnButton(layout: WidgetAreaLayout) {
        var actualEmptyAreaDoubleTaps: Int = 0
        var actualEmptyAreaLongPresses: Int = 0
        var actualSettingsOpened: Int = 0
        setHomeContent(
            floatingButton = FloatingButtonUi.Placeholder,
            emptyAreaActions = EmptyAreaActions(
                onDoubleTap = { actualEmptyAreaDoubleTaps++ },
                onLongPress = { actualEmptyAreaLongPresses++ }
            ),
            layout = layout,
            onOpenFloatingButtonSettings = { actualSettingsOpened++ }
        )
        val actualButton = composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG)

        actualButton.performTouchInput { click() }
        actualButton.performTouchInput { doubleClick() }
        actualButton.performTouchInput { longClick() }
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertEquals(0, actualEmptyAreaDoubleTaps)
            assertEquals(0, actualEmptyAreaLongPresses)
            assertTrue(actualSettingsOpened > 0)
        }
    }

    private fun assertFloatingButtonOnSide(railSide: RailSide, layoutDirection: LayoutDirection, isOnLeft: Boolean) {
        setHomeContent(
            floatingButton = FloatingButtonUi.Placeholder,
            railSide = railSide,
            layoutDirection = layoutDirection
        )
        composeRule.waitForIdle()
        val actualBounds: DpRect = composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).getUnclippedBoundsInRoot()
        val actualScreenBounds: DpRect = composeRule.screenBounds()
        val actualCenterX: Float = (actualBounds.left.value + actualBounds.right.value) / 2f
        val actualScreenCenterX: Float = (actualScreenBounds.left.value + actualScreenBounds.right.value) / 2f
        val actualCenterY: Float = (actualBounds.top.value + actualBounds.bottom.value) / 2f
        val actualScreenCenterY: Float = (actualScreenBounds.top.value + actualScreenBounds.bottom.value) / 2f

        assertEquals(isOnLeft, actualCenterX < actualScreenCenterX)
        assertTrue(actualCenterY > actualScreenCenterY)
        assertTrue(actualBounds.left >= actualScreenBounds.left)
        assertTrue(actualBounds.right <= actualScreenBounds.right)
        assertTrue(actualBounds.bottom <= actualScreenBounds.bottom)
    }

    private fun assertLastSuggestionClearsButton(layout: WidgetAreaLayout, lastIndex: Int) {
        val inputFavorites: List<Launchable> = List(FAVORITE_COUNT) { index ->
            createRailLaunchable(name = "Favorite $index", deeplink = "rail://favorite$index")
        }
        val inputSuggestion: Launchable = createRailLaunchable(name = SUGGESTION_NAME, deeplink = "rail://suggestion")
        val inputListState: LazyListState = LazyListState()
        setHomeContent(
            favorites = inputFavorites,
            suggestions = listOf(inputSuggestion),
            floatingButton = FloatingButtonUi.Placeholder,
            layout = layout,
            lazyListState = inputListState
        )
        composeRule.waitForIdle()
        composeRule.runOnIdle { inputListState.requestScrollToItem(index = lastIndex) }
        composeRule.waitForIdle()

        val actualButtonBounds: DpRect = composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).getUnclippedBoundsInRoot()
        val actualSuggestionBounds: DpRect =
            composeRule.onAllNodesWithText(SUGGESTION_NAME).onFirst().getUnclippedBoundsInRoot()

        assertTrue(
            "Last row bottom ${actualSuggestionBounds.bottom} overlaps the Floating button top ${actualButtonBounds.top}",
            actualSuggestionBounds.bottom <= actualButtonBounds.top
        )
    }

    private fun setLauncherHomeContent(
        isResizing: Boolean = false,
        isEditingWidgets: Boolean = false,
        homeEditMode: HomeEditMode = HomeEditMode.None
    ) {
        val inputUiState: MutableStateFlow<LauncherUiState> = MutableStateFlow(
            createHomeState(favorites = emptyList(), floatingButton = FloatingButtonUi.Placeholder)
        )
        composeRule.setLauncherContent(
            viewModel = createLauncherViewModelMock(inputUiState = inputUiState),
            isResizing = isResizing,
            isEditingWidgets = isEditingWidgets,
            homeEditMode = homeEditMode
        )
        composeRule.waitForIdle()
    }

    private fun setHomeContent(
        floatingButton: FloatingButtonUi? = null,
        floatingButtonSwipeUp: FloatingButtonUi? = null,
        favorites: List<Launchable> = emptyList(),
        suggestions: List<Launchable> = emptyList(),
        itemActions: LauncherItemActions = createLauncherItemActions(),
        emptyAreaActions: EmptyAreaActions = defaultEmptyAreaActions,
        layout: WidgetAreaLayout = WidgetAreaLayout.Uncapped,
        railSide: RailSide = RailSide.DEFAULT,
        layoutDirection: LayoutDirection = LayoutDirection.Ltr,
        lazyListState: LazyListState = LazyListState(),
        onOpenFloatingButtonSettings: () -> Unit = {},
        onFloatingButtonAnchorChanged: (PopupButtonAnchor) -> Unit = {},
        onSwipeUp: () -> Unit = {},
        isSwipeUpEnabled: Boolean = false,
        onFloatingButtonSearch: () -> Unit = {},
        hapticFeedback: HapticFeedback? = null
    ) {
        val inputHome: LauncherUiState.Home = createHomeState(
            favorites = favorites,
            suggestions = suggestions,
            lazyListState = lazyListState,
            floatingButton = floatingButton,
            floatingButtonSwipeUp = floatingButtonSwipeUp
        )
        composeRule.setContent {
            LauncherHomeTestContent(
                home = inputHome,
                itemActions = itemActions,
                isPopupSwipeEnabled = false,
                emptyAreaActions = emptyAreaActions,
                layout = layout,
                railSide = railSide,
                layoutDirection = layoutDirection,
                onOpenFloatingButtonSettings = onOpenFloatingButtonSettings,
                onFloatingButtonAnchorChanged = onFloatingButtonAnchorChanged,
                onSwipeUp = onSwipeUp,
                isSwipeUpEnabled = isSwipeUpEnabled,
                onFloatingButtonSearch = onFloatingButtonSearch,
                hapticFeedback = hapticFeedback
            )
        }
    }
}
