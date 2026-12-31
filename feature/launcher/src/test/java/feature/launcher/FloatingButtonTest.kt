package feature.launcher

import android.app.Application
import android.content.Context
import android.content.pm.LauncherApps
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.AccessibilityAction
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.TouchInjectionScope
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
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import coil3.SingletonImageLoader
import core.data.apps.model.App
import core.data.folders.Folder
import core.data.launchables.model.Launchable
import core.data.notifications.NotificationIdentity
import core.data.popups.PopupContent
import core.data.popups.PopupEmptyReason
import core.data.popups.PopupHeader
import core.data.prefs.FloatingButtonCorner
import core.data.prefs.RailSide
import core.data.prefs.ScrubEdges
import core.data.shortcuts.ShortcutLaunchable
import core.data.testing.TEST_FLOATING_BUTTON_FIXED_CHOICES
import core.data.testing.TEST_SDK
import core.data.testing.createApp
import core.data.testing.createMediaSessionSnapshot
import core.data.testing.createPausedWorkApp
import core.data.testing.createRailLaunchable
import core.data.testing.createShortcut
import core.data.widgets.ResizeBounds
import core.ui.GroupMark
import core.ui.composables.LauncherItemActions
import core.ui.composables.getString
import core.ui.composables.scrollrail.RailBounds
import core.ui.composables.scrollrail.SCROLL_RAIL_TEST_TAG
import core.ui.gestures.EmptyAreaActions
import core.ui.layout.FloatingButtonContentHeight
import core.ui.layout.HomeEditMode
import core.ui.layout.HomeHeightState
import core.ui.openFloatingButtonSettings
import core.ui.popups.POPUP_CARD_TEST_TAG
import core.ui.popups.PopupButtonAnchor
import core.ui.popups.PopupPlacementAnchor
import core.ui.popups.TEST_INPUT_ANCHOR
import core.ui.testing.PAST_SLOP_MULTIPLE
import core.ui.testing.createColorIconImageLoader
import core.ui.testing.createFavorite
import core.ui.testing.createLauncherItemActions
import core.ui.testing.isCloseTo
import core.ui.widgets.FloatingButtonFixedChoice
import core.ui.widgets.MediaPlayerUiState
import core.ui.widgets.ResizeState
import core.ui.widgets.WidgetAreaLayout
import core.ui.widgets.WidgetAreaState
import core.ui.widgets.WidgetPlaceModel
import core.ui.widgets.createHeaderModel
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
private const val LONG_RAIL_MARK_COUNT: Int = 28
private const val OUTER_EDGE_TOUCH_INSET_DP: Float = 4f
private const val HOME_SWIPE_UP_DRAG_DP: Float = 250f
private const val SUGGESTION_NAME: String = "Suggestion"
private const val LONG_PRESS_ADVANCE_MILLIS: Long = 1000L
private const val CHROMA_TOLERANCE: Float = 0.1f
private const val BOUNDS_TOLERANCE_PX: Float = 1f
private const val SHADOW_SAMPLE_OUTSET_PX: Int = 1
private const val MEDIA_FAVORITE_COUNT: Int = 5
private const val LATE_RESIZE_FAVORITE_COUNT: Int = 4
private const val LATE_MOVE_FAVORITE_COUNT: Int = 4
private const val ICON_CONTRAST_TOLERANCE: Float = 0.02f
private const val GREY_TOLERANCE: Float = 0.05f
private const val SUSPENDED_GREY_LIMIT: Float = 0.8f
private const val WIDGET_PLACE_ID: Long = 1L
private const val WIDGET_FIRST_HEADER_ID: Long = 1L
private const val WIDGET_SECOND_HEADER_ID: Long = 2L
private const val WIDGET_START_HEIGHT_DP: Int = 48
private const val WIDGET_RESIZED_HEIGHT_DP: Int = 176
private const val WIDGET_MOVED_TOP_OFFSET_DP: Int = 96
private const val WIDGET_FIRST_HEADER_TIME: String = "12:34"
private const val WIDGET_SECOND_HEADER_TIME: String = "13:34"
private val TARGET_ICON_COLOR: Color = Color.Magenta
private val CAPPED_LAYOUT: WidgetAreaLayout = WidgetAreaLayout.Capped(fraction = 0.5f)
private val TEST_LAYOUTS: List<WidgetAreaLayout> = listOf(WidgetAreaLayout.Uncapped, CAPPED_LAYOUT)
private val LONG_RAIL_ITEMS: List<GroupMark> = List(LONG_RAIL_MARK_COUNT) { index -> GroupMark.Label(text = "Mark $index") }
private val HOME_EDGE_BOTTOM_PADDING: Dp = 32.dp
private val FLOATING_BUTTON_BOTTOM_PADDING: Dp = 104.dp
private val TEST_FAVORITES: List<Launchable> = List(FAVORITE_COUNT, ::createFavorite)
private val TEST_MEDIA_PLAYER: MediaPlayerUiState = MediaPlayerUiState.Visible(
    session = createMediaSessionSnapshot(artist = null, actions = emptySet()),
    showArtwork = false
)

private enum class CoveringSurface(val displayName: String, val enterState: () -> LauncherUiState) {
    APP_LIST("App List", { createAppListBrowsingState() }),
    SEARCH("Search", { createSearchState() })
}

private enum class FloatingButtonDragCase(val label: String) {
    SIDEWAYS_INSIDE("sideways inside the button"),
    DOWNWARD_OUTSIDE("downward outside the button");

    fun dragDp(slopDp: Float): Offset = when (this) {
        SIDEWAYS_INSIDE -> Offset(x = slopDp * PAST_SLOP_MULTIPLE, y = 0f)
        DOWNWARD_OUTSIDE -> Offset(x = 0f, y = FLOATING_BUTTON_SWIPE_DRAG_DP)
    }
}

private enum class EditingSurface(val displayName: String) {
    EDIT_FAVORITES("Edit Favorites"),
    WIDGET_EDITING("widget editing"),
    RESIZE("Resize"),
    MOVE_WIDGET_AREA("Move Widget Area")
}

private data class FloatingButtonSemanticsCase(
    val button: FloatingButtonUi,
    val swipeUp: FloatingButtonUi?,
    val expectedCustomActionLabels: List<String>,
    val expectedTaps: List<Launchable>,
    val expectedTapOpensSettings: Int,
    val expectedSwipeUpSearchOpens: Int,
    val expectedSwipeUpSettingsOpens: Int
)

private fun createTestWidgetAreaState(layout: WidgetAreaLayout): WidgetAreaState = WidgetAreaState(
    places = listOf(
        WidgetPlaceModel(
            id = WIDGET_PLACE_ID,
            heightDp = WIDGET_START_HEIGHT_DP,
            widgets = listOf(
                createHeaderModel(id = WIDGET_FIRST_HEADER_ID, timeText = WIDGET_FIRST_HEADER_TIME),
                createHeaderModel(id = WIDGET_SECOND_HEADER_ID, timeText = WIDGET_SECOND_HEADER_TIME)
            )
        )
    ),
    isLoaded = true,
    layout = layout,
    listState = LazyListState()
)

private fun createTestResizeState(): ResizeState = ResizeState(
    placeId = WIDGET_PLACE_ID,
    bounds = ResizeBounds(minDp = WIDGET_START_HEIGHT_DP, maxDp = WIDGET_RESIZED_HEIGHT_DP),
    defaultHeightDp = WIDGET_START_HEIGHT_DP,
    draftHeightDp = WIDGET_RESIZED_HEIGHT_DP
)

private class MutableHomeFixture {
    var inputListState: LazyListState = LazyListState()
        private set
    val inputHome: MutableState<LauncherUiState.Home> = mutableStateOf(
        createTestHome(inputListState = inputListState, favoriteCount = MEDIA_FAVORITE_COUNT)
    )
    val inputIsResizing: MutableState<Boolean> = mutableStateOf(false)
    val inputIsEditingWidgets: MutableState<Boolean> = mutableStateOf(false)
    val inputHomeEditMode: MutableState<HomeEditMode> = mutableStateOf(HomeEditMode.None)
    val inputWidgetAreaState: MutableState<WidgetAreaState> = mutableStateOf(
        createTestWidgetAreaState(layout = WidgetAreaLayout.Uncapped)
    )
    val inputMediaPlayer: MutableState<MediaPlayerUiState> = mutableStateOf(TEST_MEDIA_PLAYER)
    val inputResizeState: MutableState<ResizeState?> = mutableStateOf(null)
    private var activeSurface: EditingSurface? = null
    private var pendingWidgetHeightDp: Int? = null
    private var pendingTopOffsetDp: Int? = null

    fun reset(layout: WidgetAreaLayout, favoriteCount: Int = MEDIA_FAVORITE_COUNT) {
        inputListState = LazyListState()
        inputHome.value = createTestHome(inputListState = inputListState, favoriteCount = favoriteCount)
        inputIsResizing.value = false
        inputIsEditingWidgets.value = false
        inputHomeEditMode.value = HomeEditMode.None
        pendingWidgetHeightDp = null
        pendingTopOffsetDp = null
        inputWidgetAreaState.value = createTestWidgetAreaState(layout = layout)
        inputMediaPlayer.value = TEST_MEDIA_PLAYER
        inputResizeState.value = null
        activeSurface = null
    }

    fun enter(surface: EditingSurface) {
        activeSurface = surface
        inputMediaPlayer.value = MediaPlayerUiState.Hidden
        when (surface) {
            EditingSurface.EDIT_FAVORITES -> {
                inputHome.value = inputHome.value.copy(isEditingFavorites = true)
                inputHomeEditMode.value = HomeEditMode.Favorites
            }

            EditingSurface.WIDGET_EDITING -> {
                inputIsEditingWidgets.value = true
                inputHomeEditMode.value = HomeEditMode.Widgets
            }

            EditingSurface.RESIZE -> {
                inputIsResizing.value = true
                inputHomeEditMode.value = HomeEditMode.Resizing(placeId = WIDGET_PLACE_ID)
                inputResizeState.value = createTestResizeState()
                pendingWidgetHeightDp = WIDGET_RESIZED_HEIGHT_DP
            }

            EditingSurface.MOVE_WIDGET_AREA -> {
                inputHomeEditMode.value = HomeEditMode.MovingWidgetArea
                inputWidgetAreaState.value = inputWidgetAreaState.value.copy(
                    topOffsetDp = WIDGET_MOVED_TOP_OFFSET_DP
                )
                pendingTopOffsetDp = WIDGET_MOVED_TOP_OFFSET_DP
            }
        }
    }

    fun leave(restoreMedia: Boolean = true, commit: Boolean = true) {
        val surface: EditingSurface? = activeSurface
        inputHome.value = inputHome.value.copy(isEditingFavorites = false)
        inputIsResizing.value = false
        inputIsEditingWidgets.value = false
        inputHomeEditMode.value = HomeEditMode.None
        inputResizeState.value = null
        when (surface) {
            EditingSurface.RESIZE -> if (commit) {
                commitPendingWidgetHeight()
            }

            EditingSurface.MOVE_WIDGET_AREA -> if (commit) {
                commitPendingTopOffset()
            } else {
                inputWidgetAreaState.value = inputWidgetAreaState.value.copy(topOffsetDp = 0)
            }

            EditingSurface.EDIT_FAVORITES, EditingSurface.WIDGET_EDITING, null -> Unit
        }
        if (restoreMedia) {
            restoreMedia()
        }
        activeSurface = null
    }

    fun commitPendingChanges() {
        commitPendingWidgetHeight()
        commitPendingTopOffset()
    }

    private fun commitPendingWidgetHeight() {
        val widgetHeightDp: Int = pendingWidgetHeightDp ?: return
        pendingWidgetHeightDp = null
        inputWidgetAreaState.value = inputWidgetAreaState.value.copy(
            places = inputWidgetAreaState.value.places.map { place ->
                if (place.id == WIDGET_PLACE_ID) place.copy(heightDp = widgetHeightDp) else place
            }
        )
    }

    private fun commitPendingTopOffset() {
        val topOffsetDp: Int = pendingTopOffsetDp ?: return
        pendingTopOffsetDp = null
        inputWidgetAreaState.value = inputWidgetAreaState.value.copy(topOffsetDp = topOffsetDp)
    }

    fun restoreMedia() {
        inputMediaPlayer.value = TEST_MEDIA_PLAYER
    }
}

private fun createTestHome(inputListState: LazyListState, favoriteCount: Int = FAVORITE_COUNT): LauncherUiState.Home = createHomeState(
    favorites = List(favoriteCount, ::createFavorite),
    lazyListState = inputListState,
    floatingButton = FloatingButtonUi.Placeholder
)

private data class ExpectedPopupBounds(
    val inputLayoutDirection: LayoutDirection,
    val expectedLeftDp: Float,
    val expectedRightDp: Float,
    val inputCorner: FloatingButtonCorner? = null
)

private class FolderPopupFixture(
    val inputContent: PopupContent,
    val inputPopupState: MutableStateFlow<PopupUiState>,
    val mockPopupCard: PopupCardViewModel,
    val actualButtonAnchor: () -> PopupButtonAnchor?
) {
    fun open(owner: Launchable, anchor: PopupPlacementAnchor? = null) {
        inputPopupState.value = PopupUiState.Open(
            owner = owner,
            anchor = anchor ?: checkNotNull(actualButtonAnchor()),
            content = inputContent,
            nowMillis = 0L
        )
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FloatingButtonTest : LauncherLaunchPathTestBase() {
    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    private val mockNavController: NavController = mockk(relaxed = true)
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
    fun `announces the Floating button with its Tap action`() {
        val inputApp = createRailLaunchable(name = "Maps")
        setHomeContent(floatingButton = FloatingButtonUi.Target(launchable = inputApp))

        val actualButton = composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG)
        actualButton.assertIsDisplayed()
        actualButton.assertContentDescriptionEquals("Floating button, open Maps")
    }

    @Test
    fun `places a Folder Pop-up above the button and closes it on a button tap or long press`() {
        var actualSettingsOpened: Int = 0
        var actualTaps: Int = 0
        val inputFixture: FolderPopupFixture = setFolderPopupContent(
            home = { folderHomeState() },
            onOpenFloatingButtonSettings = { actualSettingsOpened++ },
            onTap = { _, _ -> actualTaps++ }
        )
        composeRule.runOnIdle { inputFixture.open(owner = inputFolder) }
        composeRule.waitForIdle()
        val actualCardBounds: DpRect = composeRule.onNodeWithTag(POPUP_CARD_TEST_TAG).getUnclippedBoundsInRoot()
        val actualButtonBounds: DpRect = composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).getUnclippedBoundsInRoot()
        assertTrue(actualCardBounds.bottom <= actualButtonBounds.top)

        composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).performClick()
        composeRule.waitForIdle()
        verify(exactly = 1) { inputFixture.mockPopupCard.close() }

        composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).performTouchInput { longClick() }
        composeRule.waitForIdle()
        verify(exactly = 2) { inputFixture.mockPopupCard.close() }
        composeRule.runOnIdle {
            assertEquals(0, actualTaps)
            assertEquals(0, actualSettingsOpened)
        }
    }

    @Test
    @Config(sdk = [TEST_SDK], qualifiers = "w800dp-h1280dp")
    fun `aligns a Folder Pop-up horizontally over the button in both corners and layouts at 800 by 1280`() {
        val inputDirection: MutableState<LayoutDirection> = mutableStateOf(LayoutDirection.Ltr)
        val inputCorner: MutableState<FloatingButtonCorner> = mutableStateOf(FloatingButtonCorner.BOTTOM_LEFT)
        val inputFixture: FolderPopupFixture = setFolderPopupContent(
            home = { folderHomeState(floatingButtonCorner = inputCorner.value) },
            layoutDirection = { inputDirection.value }
        )
        val expectedCases: List<ExpectedPopupBounds> = listOf(
            ExpectedPopupBounds(
                inputLayoutDirection = LayoutDirection.Ltr,
                expectedLeftDp = 16f,
                expectedRightDp = 416f,
                inputCorner = FloatingButtonCorner.BOTTOM_LEFT
            ),
            ExpectedPopupBounds(
                inputLayoutDirection = LayoutDirection.Ltr,
                expectedLeftDp = 320f,
                expectedRightDp = 720f,
                inputCorner = FloatingButtonCorner.BOTTOM_RIGHT
            ),
            ExpectedPopupBounds(
                inputLayoutDirection = LayoutDirection.Rtl,
                expectedLeftDp = 80f,
                expectedRightDp = 480f,
                inputCorner = FloatingButtonCorner.BOTTOM_LEFT
            ),
            ExpectedPopupBounds(
                inputLayoutDirection = LayoutDirection.Rtl,
                expectedLeftDp = 384f,
                expectedRightDp = 784f,
                inputCorner = FloatingButtonCorner.BOTTOM_RIGHT
            )
        )
        expectedCases.forEach { expectedCase ->
            val actualCardBounds: DpRect = reopenPopupAndAssertBounds(
                inputDirection = inputDirection,
                inputFixture = inputFixture,
                expectedCase = expectedCase,
                inputCorner = inputCorner
            )
            val actualButtonBounds: DpRect = composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).getUnclippedBoundsInRoot()
            assertTrue(actualCardBounds.bottom <= actualButtonBounds.top)
        }
    }

    @Test
    @Config(sdk = [TEST_SDK], qualifiers = "w800dp-h1280dp")
    fun `draws a row-anchored Pop-up at its placement in left-to-right and right-to-left`() {
        val inputDirection: MutableState<LayoutDirection> = mutableStateOf(LayoutDirection.Ltr)
        val inputFixture: FolderPopupFixture = setFolderPopupContent(
            home = { folderHomeState() },
            layoutDirection = { inputDirection.value }
        )
        val expectedCases: List<ExpectedPopupBounds> = listOf(
            ExpectedPopupBounds(inputLayoutDirection = LayoutDirection.Ltr, expectedLeftDp = 16f, expectedRightDp = 416f),
            ExpectedPopupBounds(inputLayoutDirection = LayoutDirection.Rtl, expectedLeftDp = 384f, expectedRightDp = 784f)
        )
        expectedCases.forEach { expectedCase ->
            reopenPopupAndAssertBounds(
                inputDirection = inputDirection,
                inputFixture = inputFixture,
                expectedCase = expectedCase,
                inputAnchor = TEST_INPUT_ANCHOR
            )
        }
    }

    @Test
    fun `announces the Floating button placeholder with its generic description`() {
        setHomeContent(floatingButton = FloatingButtonUi.Placeholder)

        composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).assertContentDescriptionEquals("Floating button, no Tap action")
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
    fun `draws its shadow beside the Floating button`() {
        setHomeContent(
            floatingButton = FloatingButtonUi.Placeholder,
            backgroundColor = Color.White
        )
        composeRule.waitForIdle()
        val actualButtonBounds: Rect = composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).fetchSemanticsNode().boundsInRoot
        val actualCenterY: Int = ((actualButtonBounds.top + actualButtonBounds.bottom) / 2f).toInt()
        val isOnLeft: Boolean = composeRule.buttonCenterX() < composeRule.screenCenterX()
        val actualShadowX: Int = if (isOnLeft) {
            actualButtonBounds.left.toInt() - SHADOW_SAMPLE_OUTSET_PX
        } else {
            actualButtonBounds.right.toInt() + SHADOW_SAMPLE_OUTSET_PX
        }
        val actualShadowPixel: Color = composeRule.onRoot().captureToImage().toPixelMap()[actualShadowX, actualCenterY]

        assertFalse(
            "Expected the Floating button's shadow beside the button but drew $actualShadowPixel",
            actualShadowPixel.isCloseTo(other = Color.White)
        )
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
        val actualTaps: MutableList<Launchable> = mutableListOf()
        setHomeContent(
            floatingButton = FloatingButtonUi.Placeholder,
            itemActions = createLauncherItemActions().copy(onItemTap = { launchable, _ -> actualTaps += launchable }),
            onOpenFloatingButtonSettings = mockNavController::openFloatingButtonSettings
        )

        composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).performClick()

        verifyOpenedFloatingButtonSettings()
        composeRule.runOnIdle { assertTrue(actualTaps.isEmpty()) }
    }

    @Test
    fun `long-pressing the Floating button opens its settings`() {
        val inputApp = createRailLaunchable(name = "Maps")
        val actualTaps: MutableList<Launchable> = mutableListOf()
        setHomeContent(
            floatingButton = FloatingButtonUi.Target(launchable = inputApp),
            itemActions = createLauncherItemActions().copy(onItemTap = { launchable, _ -> actualTaps += launchable }),
            onOpenFloatingButtonSettings = mockNavController::openFloatingButtonSettings
        )

        composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).performTouchInput { longClick() }
        composeRule.waitForIdle()

        verifyOpenedFloatingButtonSettings()
        composeRule.runOnIdle { assertTrue(actualTaps.isEmpty()) }
    }

    @Test
    fun `touches on the Floating button never reach the empty area in the uncapped layout`() {
        assertButtonTouchesStayOnButton(layout = WidgetAreaLayout.Uncapped)
    }

    @Test
    fun `touches on the Floating button never reach the empty area in the capped layout`() {
        assertButtonTouchesStayOnButton(layout = CAPPED_LAYOUT)
    }

    @Test
    fun `places the Floating button on the left in both layouts when the Rail is at the layout end`() {
        assertFloatingButtonOnSide(railSide = RailSide.END, layoutDirection = LayoutDirection.Ltr, isOnLeft = true)
    }

    @Test
    fun `places the Floating button on the right in both layouts when the Rail is at the layout start`() {
        assertFloatingButtonOnSide(railSide = RailSide.START, layoutDirection = LayoutDirection.Ltr, isOnLeft = false)
    }

    @Test
    fun `places the Floating button on the right in both layouts in a right-to-left layout when the Rail is at the layout end`() {
        assertFloatingButtonOnSide(railSide = RailSide.END, layoutDirection = LayoutDirection.Rtl, isOnLeft = false)
    }

    @Test
    fun `places the Floating button on the left in both layouts in a right-to-left layout when the Rail is at the layout start`() {
        assertFloatingButtonOnSide(railSide = RailSide.START, layoutDirection = LayoutDirection.Rtl, isOnLeft = true)
    }

    @Test
    fun `keeps a chosen Floating button corner when the Rail side and layout direction change`() {
        val inputRailSide: MutableState<RailSide> = mutableStateOf(RailSide.END)
        val inputLayoutDirection: MutableState<LayoutDirection> = mutableStateOf(LayoutDirection.Ltr)
        val inputCorner: MutableState<FloatingButtonCorner> = mutableStateOf(FloatingButtonCorner.BOTTOM_RIGHT)
        composeRule.setContent {
            LauncherHomeTestContent(
                home = createHomeState(
                    favorites = emptyList(),
                    floatingButton = FloatingButtonUi.Placeholder,
                    floatingButtonCorner = inputCorner.value
                ),
                itemActions = createLauncherItemActions(),
                isPopupSwipeEnabled = false,
                railSide = inputRailSide.value,
                layoutDirection = inputLayoutDirection.value
            )
        }
        composeRule.waitForIdle()
        val actualInitialCenterX: Float = composeRule.buttonCenterX()
        val actualScreenCenterX: Float = composeRule.screenCenterX()
        assertTrue(actualInitialCenterX > actualScreenCenterX)

        composeRule.runOnIdle { inputRailSide.value = RailSide.START }
        composeRule.waitForIdle()
        assertTrue(composeRule.buttonCenterX() > actualScreenCenterX)

        composeRule.runOnIdle { inputCorner.value = FloatingButtonCorner.BOTTOM_LEFT }
        composeRule.waitForIdle()
        assertTrue(composeRule.buttonCenterX() < actualScreenCenterX)

        composeRule.runOnIdle { inputLayoutDirection.value = LayoutDirection.Rtl }
        composeRule.waitForIdle()
        assertTrue(composeRule.buttonCenterX() < actualScreenCenterX)
    }

    @Test
    fun `follows the Rail with the default Floating button corner when its side changes live in both layouts`() {
        val inputRailSide: MutableState<RailSide> = mutableStateOf(RailSide.END)
        val inputLayout: MutableState<WidgetAreaLayout> = mutableStateOf(WidgetAreaLayout.Uncapped)
        composeRule.setContent {
            LauncherHomeTestContent(
                home = createHomeState(favorites = emptyList(), floatingButton = FloatingButtonUi.Placeholder),
                itemActions = createLauncherItemActions(),
                isPopupSwipeEnabled = false,
                layout = inputLayout.value,
                railSide = inputRailSide.value
            )
        }
        for (layout in TEST_LAYOUTS) {
            composeRule.runOnIdle {
                inputLayout.value = layout
                inputRailSide.value = RailSide.END
            }
            composeRule.waitForIdle()
            assertTrue(composeRule.buttonCenterX() < composeRule.screenCenterX())

            composeRule.runOnIdle { inputRailSide.value = RailSide.START }
            composeRule.waitForIdle()
            assertTrue(composeRule.buttonCenterX() > composeRule.screenCenterX())
        }
    }

    @Test
    fun `keeps the Floating button clear of the Rail's touch column when it sits on the Rail's side`() {
        setHomeContent(
            floatingButton = FloatingButtonUi.Placeholder,
            floatingButtonCorner = FloatingButtonCorner.BOTTOM_RIGHT,
            railSide = RailSide.END,
            showRail = true
        )
        composeRule.waitForIdle()

        val actualBounds: DpRect = composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).getUnclippedBoundsInRoot()
        val actualScreenBounds: DpRect = composeRule.screenBounds()

        assertEquals(80f, (actualScreenBounds.right - actualBounds.right).value, BOUNDS_TOLERANCE_PX)
    }

    @Test
    fun `keeps the Floating button clear of a hidden Rail's scrub strip on the Rail's side`() {
        setHomeContent(
            floatingButton = FloatingButtonUi.Placeholder,
            floatingButtonCorner = FloatingButtonCorner.BOTTOM_RIGHT,
            railSide = RailSide.END,
            showRail = false
        )
        composeRule.waitForIdle()

        val actualBounds: DpRect = composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).getUnclippedBoundsInRoot()
        val actualScreenBounds: DpRect = composeRule.screenBounds()

        assertEquals(32f, (actualScreenBounds.right - actualBounds.right).value, BOUNDS_TOLERANCE_PX)
    }

    @Test
    fun `keeps the Floating button's inset on its physical edge in a right-to-left layout in both layouts`() {
        val inputCorner: MutableState<FloatingButtonCorner> = mutableStateOf(FloatingButtonCorner.BOTTOM_RIGHT)
        val inputLayout: MutableState<WidgetAreaLayout> = mutableStateOf(WidgetAreaLayout.Uncapped)
        composeRule.setContent {
            LauncherHomeTestContent(
                home = createHomeState(
                    favorites = emptyList(),
                    floatingButton = FloatingButtonUi.Placeholder,
                    floatingButtonCorner = inputCorner.value
                ),
                itemActions = createLauncherItemActions(),
                isPopupSwipeEnabled = false,
                layout = inputLayout.value,
                railSide = RailSide.START,
                scrubEdges = ScrubEdges.START,
                showRail = true,
                layoutDirection = LayoutDirection.Rtl
            )
        }
        for (layout in TEST_LAYOUTS) {
            composeRule.runOnIdle {
                inputLayout.value = layout
                inputCorner.value = FloatingButtonCorner.BOTTOM_RIGHT
            }
            composeRule.waitForIdle()
            val actualScreenBounds: DpRect = composeRule.screenBounds()
            val actualRightBounds: DpRect = composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).getUnclippedBoundsInRoot()
            assertEquals(80f, (actualScreenBounds.right - actualRightBounds.right).value, BOUNDS_TOLERANCE_PX)

            composeRule.runOnIdle { inputCorner.value = FloatingButtonCorner.BOTTOM_LEFT }
            composeRule.waitForIdle()
            val actualLeftBounds: DpRect = composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).getUnclippedBoundsInRoot()
            assertEquals(16f, (actualLeftBounds.left - actualScreenBounds.left).value, BOUNDS_TOLERANCE_PX)
        }
    }

    @Test
    @Config(sdk = [TEST_SDK], qualifiers = "w320dp-h640dp-mdpi")
    fun `reports Home's content height and clamps the Floating button in the uncapped layout`() {
        assertReportsContentHeightAndClamps(
            layout = WidgetAreaLayout.Uncapped,
            expectedContentHeightDp = 640,
            expectedBottomInsetDp = 232f
        )
    }

    @Test
    @Config(sdk = [TEST_SDK], qualifiers = "w320dp-h640dp-mdpi")
    fun `reports the Favorites content height and clamps the Floating button in the capped layout`() {
        assertReportsContentHeightAndClamps(
            layout = CAPPED_LAYOUT,
            expectedContentHeightDp = 512,
            expectedBottomInsetDp = 168f
        )
    }

    @Test
    @Config(sdk = [TEST_SDK], qualifiers = "w320dp-h640dp-mdpi")
    fun `draws a raised Floating button at its final vertical offset on the first Capped composition and reports one anchor`() {
        val actualAnchors: MutableList<PopupButtonAnchor> = mutableListOf()
        setHomeContent(
            floatingButton = FloatingButtonUi.Placeholder,
            layout = CAPPED_LAYOUT,
            floatingButtonVerticalOffsetDp = 20,
            onFloatingButtonAnchorChanged = { anchor -> actualAnchors += anchor }
        )
        composeRule.waitForIdle()

        val actualScreenBounds: DpRect = composeRule.screenBounds()
        val actualButtonBounds: DpRect = composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).getUnclippedBoundsInRoot()
        assertEquals(36f, (actualScreenBounds.bottom - actualButtonBounds.bottom).value, BOUNDS_TOLERANCE_PX)
        assertEquals(1, actualAnchors.size)
        assertButtonAnchor(actualAnchor = actualAnchors.single())
    }

    @Test
    @Config(sdk = [TEST_SDK], qualifiers = "w320dp-h200dp-mdpi")
    fun `leaves usable content room in a short Capped layout with the Floating button`() {
        assertListBottomPadding(
            floatingButton = FloatingButtonUi.Placeholder,
            layout = CAPPED_LAYOUT,
            floatingButtonVerticalOffsetDp = 0,
            expectedPaddingDp = 52.dp
        )
    }

    @Test
    @Config(sdk = [TEST_SDK], qualifiers = "w320dp-h150dp-mdpi")
    fun `keeps the Floating button full size and tappable above the Widget Area when the Favorites area is shorter`() {
        var actualSettingsOpened: Int = 0
        setHomeContent(
            floatingButton = FloatingButtonUi.Placeholder,
            layout = WidgetAreaLayout.Capped(fraction = 1f),
            onOpenFloatingButtonSettings = { actualSettingsOpened++ }
        )
        composeRule.waitForIdle()

        val actualScreenBounds: DpRect = composeRule.screenBounds()
        val actualBounds: DpRect = composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).getUnclippedBoundsInRoot()
        assertEquals(56f, (actualBounds.bottom - actualBounds.top).value, BOUNDS_TOLERANCE_PX)
        assertEquals(16f, (actualScreenBounds.bottom - actualBounds.bottom).value, BOUNDS_TOLERANCE_PX)
        assertTrue((actualBounds.top - actualScreenBounds.top).value < 128f)

        composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).performClick()
        composeRule.waitForIdle()
        assertEquals(1, actualSettingsOpened)
    }

    @Test
    fun `keeps touches on the Floating button and the Rail on their own target in both layouts`() {
        assertRailTouchesStayOnOwnTargets(
            railSide = RailSide.END,
            layoutDirection = LayoutDirection.Ltr,
            floatingButtonCorner = FloatingButtonCorner.BOTTOM_RIGHT
        )
    }

    @Test
    fun `keeps touches on the Floating button and a hidden Rail's scrub strip on their own target in both layouts`() {
        var actualSettingsOpened: Int = 0
        var actualRailDoubleTaps: Int = 0
        val inputLayout: MutableState<WidgetAreaLayout> = mutableStateOf(WidgetAreaLayout.Uncapped)
        setRailTouchTestContent(
            showRail = { false },
            layout = { inputLayout.value },
            onOpenSettings = { actualSettingsOpened++ },
            onRailDoubleTapped = { actualRailDoubleTaps++ }
        )
        for (layout in TEST_LAYOUTS) {
            composeRule.runOnIdle { inputLayout.value = layout }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag(railScrubStripTestTag(side = RailSide.END)).performTouchInput { doubleClick() }
            composeRule.waitForIdle()
        }
        assertEquals(2, actualSettingsOpened)
        assertEquals(2, actualRailDoubleTaps)
    }

    @Test
    fun `keeps touches on the Floating button and the Rail on their own target in a right-to-left layout in both layouts`() {
        assertRailTouchesStayOnOwnTargets(
            railSide = RailSide.START,
            layoutDirection = LayoutDirection.Rtl,
            floatingButtonCorner = FloatingButtonCorner.BOTTOM_RIGHT
        )
    }

    @Test
    fun `runs the Floating button's actions from a touch at its outer edge beside a long Rail in the uncapped layout`() {
        assertOuterEdgeTouchesReachFloatingButton(layout = WidgetAreaLayout.Uncapped)
    }

    @Test
    fun `runs the Floating button's actions from a touch at its outer edge beside a long Rail in the capped layout`() {
        assertOuterEdgeTouchesReachFloatingButton(layout = CAPPED_LAYOUT)
    }

    @Test
    fun `moves the Floating button live with the scrub edges setting and keeps its inset with no strip on its side`() {
        val inputScrubEdges: MutableState<ScrubEdges> = mutableStateOf(ScrubEdges.BOTH)
        val inputLayout: MutableState<WidgetAreaLayout> = mutableStateOf(WidgetAreaLayout.Uncapped)
        setRailTouchTestContent(
            showRail = { true },
            layout = { inputLayout.value },
            scrubEdges = { inputScrubEdges.value },
            floatingButtonCorner = { null },
            railItems = LONG_RAIL_ITEMS,
            onOpenSettings = {},
            onRailDoubleTapped = {}
        )
        for (layout in TEST_LAYOUTS) {
            composeRule.runOnIdle {
                inputLayout.value = layout
                inputScrubEdges.value = ScrubEdges.BOTH
            }
            composeRule.waitForIdle()
            assertFloatingButtonOuterEdgeInset(expectedInsetDp = 32f)
            composeRule.runOnIdle { inputScrubEdges.value = ScrubEdges.END }
            composeRule.waitForIdle()
            assertFloatingButtonOuterEdgeInset(expectedInsetDp = 16f)
            composeRule.runOnIdle { inputScrubEdges.value = ScrubEdges.BOTH }
            composeRule.waitForIdle()
            assertFloatingButtonOuterEdgeInset(expectedInsetDp = 32f)
        }
    }

    @Test
    fun `raises the Floating button by its vertical offset from its default bottom position`() {
        setHomeContent(
            floatingButton = FloatingButtonUi.Placeholder,
            floatingButtonVerticalOffsetDp = 40
        )
        composeRule.waitForIdle()

        val actualBounds: DpRect = composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).getUnclippedBoundsInRoot()
        val actualScreenBounds: DpRect = composeRule.screenBounds()

        assertEquals(56f, (actualScreenBounds.bottom - actualBounds.bottom).value, BOUNDS_TOLERANCE_PX)
    }

    @Test
    fun `moves the Floating button live when its corner and vertical offset change and reports its new anchor`() {
        val inputHome: MutableState<LauncherUiState.Home> = mutableStateOf(
            createHomeState(
                favorites = emptyList(),
                floatingButton = FloatingButtonUi.Placeholder,
                floatingButtonCorner = FloatingButtonCorner.BOTTOM_LEFT
            )
        )
        val actualAnchors: MutableList<PopupButtonAnchor> = mutableListOf()
        composeRule.setContent {
            LauncherHomeTestContent(
                home = inputHome.value,
                itemActions = createLauncherItemActions(),
                isPopupSwipeEnabled = false,
                onFloatingButtonAnchorChanged = { anchor -> actualAnchors += anchor }
            )
        }
        composeRule.waitForIdle()
        val actualInitialBounds: DpRect = composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).getUnclippedBoundsInRoot()
        val actualInitialAnchor: PopupButtonAnchor = actualAnchors.last()

        composeRule.runOnIdle {
            inputHome.value = createHomeState(
                favorites = emptyList(),
                floatingButton = FloatingButtonUi.Placeholder,
                floatingButtonCorner = FloatingButtonCorner.BOTTOM_RIGHT,
                floatingButtonVerticalOffsetDp = 40
            )
        }
        composeRule.waitForIdle()

        val actualUpdatedBounds: DpRect = composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).getUnclippedBoundsInRoot()
        assertEquals((actualInitialBounds.bottom - 40.dp).value, actualUpdatedBounds.bottom.value, BOUNDS_TOLERANCE_PX)
        assertTrue(actualAnchors.last().bounds.left > actualInitialAnchor.bounds.left)
        assertButtonAnchor(actualAnchor = actualAnchors.last())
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
    fun `keeps Home's scroll and last Favorite clear after App List and Search in both layouts`() {
        val inputUiState: MutableStateFlow<LauncherUiState> = MutableStateFlow(
            createTestHome(inputListState = LazyListState())
        )
        val inputLayout: MutableState<WidgetAreaLayout> = mutableStateOf(WidgetAreaLayout.Uncapped)
        composeRule.setLauncherContent(
            viewModel = createLauncherViewModelMock(inputUiState = inputUiState),
            widgetAreaLayout = { inputLayout.value }
        )
        for (layout in TEST_LAYOUTS) {
            for (surface in CoveringSurface.entries) {
                val inputListState: LazyListState = LazyListState()
                val inputHome: LauncherUiState.Home = createTestHome(inputListState = inputListState)
                composeRule.runOnIdle {
                    inputUiState.value = inputHome
                    inputLayout.value = layout
                }
                composeRule.waitForIdle()
                assertHomeSurvivesSurface(
                    inputListState = inputListState,
                    caseName = "${surface.displayName} in $layout",
                    expectsSamePosition = true,
                    enterSurface = { inputUiState.value = surface.enterState() },
                    leaveSurface = { inputUiState.value = inputHome }
                )
            }
        }
    }

    @Test
    fun `keeps Home's scroll and last Favorite clear across editing surfaces in both layouts`() {
        forEachEditingLayout { inputFixture, layout ->
            for (surface in EditingSurface.entries) {
                composeRule.runOnIdle { inputFixture.reset(layout = layout) }
                composeRule.waitForIdle()
                assertHomeSurvivesSurface(
                    inputListState = inputFixture.inputListState,
                    caseName = "${surface.displayName} in $layout",
                    favoriteCount = MEDIA_FAVORITE_COUNT,
                    enterSurface = { inputFixture.enter(surface = surface) },
                    leaveSurface = { inputFixture.leave() }
                )
            }
        }
    }

    @Test
    fun `holds Home at its end when Edit Favorites is finished from the App List in both layouts`() {
        val inputUiState: MutableStateFlow<LauncherUiState> = MutableStateFlow(
            createTestHome(inputListState = LazyListState(), favoriteCount = MEDIA_FAVORITE_COUNT)
        )
        val inputLayout: MutableState<WidgetAreaLayout> = mutableStateOf(WidgetAreaLayout.Uncapped)
        val inputMediaPlayer: MutableState<MediaPlayerUiState> = mutableStateOf(TEST_MEDIA_PLAYER)
        val inputHomeEditMode: MutableState<HomeEditMode> = mutableStateOf(HomeEditMode.None)
        composeRule.setLauncherContent(
            viewModel = createLauncherViewModelMock(inputUiState = inputUiState),
            widgetAreaLayout = { inputLayout.value },
            mediaPlayer = { inputMediaPlayer.value },
            homeEditMode = { inputHomeEditMode.value }
        )
        for (layout in TEST_LAYOUTS) {
            val caseName: String = "Edit Favorites finished from the App List in $layout"
            val inputListState: LazyListState = LazyListState()
            val inputHome: LauncherUiState.Home = createTestHome(
                inputListState = inputListState,
                favoriteCount = MEDIA_FAVORITE_COUNT
            )
            composeRule.runOnIdle {
                inputUiState.value = inputHome
                inputLayout.value = layout
                inputMediaPlayer.value = TEST_MEDIA_PLAYER
                inputHomeEditMode.value = HomeEditMode.None
            }
            composeRule.waitForIdle()
            scrollHomeToEnd(inputListState = inputListState)
            composeRule.runOnIdle {
                inputUiState.value = inputHome.copy(isEditingFavorites = true)
                inputHomeEditMode.value = HomeEditMode.Favorites
                inputMediaPlayer.value = MediaPlayerUiState.Hidden
            }
            composeRule.waitForIdle()
            composeRule.runOnIdle { inputUiState.value = createAppListBrowsingState(isEditingFavorites = true) }
            composeRule.waitForIdle()
            composeRule.runOnIdle {
                inputHomeEditMode.value = HomeEditMode.None
                inputUiState.value = createAppListBrowsingState(isEditingFavorites = false)
            }
            composeRule.waitForIdle()
            composeRule.runOnIdle { inputUiState.value = inputHome.copy(isEditingFavorites = false) }
            composeRule.waitForIdle()
            composeRule.runOnIdle { inputMediaPlayer.value = TEST_MEDIA_PLAYER }
            composeRule.waitForIdle()
            assertLastFavoriteClearsButton(caseName = caseName, favoriteCount = MEDIA_FAVORITE_COUNT)
        }
    }

    @Test
    fun `re-anchors Home when the Media Player never returns after Resize in both layouts`() {
        forEachEditingSurface(surface = EditingSurface.RESIZE) { inputFixture, layout ->
            val caseName: String = "Resize without Media Player in $layout"
            composeRule.runOnIdle { inputFixture.leave(restoreMedia = false) }
            composeRule.waitForIdle()
            assertLastFavoriteClearsButton(caseName = caseName)
        }
    }

    @Test
    fun `keeps holding Home when a Favorites reorder arrives after leaving in both layouts`() {
        forEachEditingSurface(surface = EditingSurface.EDIT_FAVORITES) { inputFixture, layout ->
            val caseName: String = "Favorites reorder after leaving in $layout"
            composeRule.runOnIdle { inputFixture.leave(restoreMedia = false) }
            composeRule.waitForIdle()
            composeRule.runOnIdle {
                val inputFavorites: List<Launchable> = inputFixture.inputHome.value.favorites
                inputFixture.inputHome.value = inputFixture.inputHome.value.copy(
                    favorites = listOf(inputFavorites[1], inputFavorites[0]) + inputFavorites.drop(2)
                )
            }
            composeRule.waitForIdle()
            composeRule.runOnIdle { inputFixture.restoreMedia() }
            composeRule.waitForIdle()
            assertLastFavoriteClearsButton(caseName = caseName)
        }
    }

    @Test
    fun `re-anchors Home when Resize's new height arrives after leaving in both layouts`() {
        forEachEditingSurface(surface = EditingSurface.RESIZE, favoriteCount = LATE_RESIZE_FAVORITE_COUNT) { inputFixture, layout ->
            val caseName: String = "late Resize height in $layout"
            composeRule.runOnIdle { inputFixture.leave(commit = false) }
            composeRule.waitForIdle()
            repeat(3) { composeRule.mainClock.advanceTimeByFrame() }
            composeRule.runOnIdle { inputFixture.commitPendingChanges() }
            composeRule.waitForIdle()
            assertLastFavoriteClearsButton(caseName = caseName, favoriteCount = LATE_RESIZE_FAVORITE_COUNT)
        }
    }

    @Test
    fun `re-anchors Home when Move's new top offset arrives after leaving in both layouts`() {
        forEachEditingSurface(surface = EditingSurface.MOVE_WIDGET_AREA, favoriteCount = LATE_MOVE_FAVORITE_COUNT) { inputFixture, layout ->
            val caseName: String = "late Move top offset in $layout"
            composeRule.runOnIdle { inputFixture.leave(commit = false) }
            composeRule.waitForIdle()
            repeat(3) { composeRule.mainClock.advanceTimeByFrame() }
            composeRule.runOnIdle { inputFixture.commitPendingChanges() }
            composeRule.waitForIdle()
            assertLastFavoriteClearsButton(caseName = caseName, favoriteCount = LATE_MOVE_FAVORITE_COUNT)
        }
    }

    @Test
    fun `leaves Home's scroll alone when the button is off in both layouts`() {
        forEachEditingLayout { inputFixture, layout ->
            val caseName: String = "Floating button off in $layout"
            val inputListState: LazyListState = inputFixture.inputListState
            composeRule.runOnIdle {
                inputFixture.inputHome.value = inputFixture.inputHome.value.copy(
                    floatingButton = null,
                    isFloatingButtonOn = false
                )
            }
            composeRule.waitForIdle()
            scrollHomeToEnd(inputListState = inputListState)
            composeRule.runOnIdle { inputFixture.enter(surface = EditingSurface.EDIT_FAVORITES) }
            composeRule.waitForIdle()
            composeRule.runOnIdle { inputFixture.leave() }
            composeRule.waitForIdle()
            assertTrue("$caseName: expected Home left away from its end", inputListState.canScrollForward)
        }
    }

    @Test
    fun `pads Home so the last suggestion scrolls clear of the Floating button in the uncapped layout`() {
        assertLastSuggestionClearsButton(
            layout = WidgetAreaLayout.Uncapped,
            lastIndex = FAVORITE_COUNT + 2,
            floatingButtonVerticalOffsetDp = 0
        )
    }

    @Test
    fun `pads Home so the last suggestion scrolls clear of the Floating button in the capped layout`() {
        assertLastSuggestionClearsButton(
            layout = CAPPED_LAYOUT,
            lastIndex = FAVORITE_COUNT,
            floatingButtonVerticalOffsetDp = 0
        )
    }

    @Test
    fun `pads Home clear of a raised Floating button in the uncapped layout`() {
        assertLastSuggestionClearsButton(
            layout = WidgetAreaLayout.Uncapped,
            lastIndex = FAVORITE_COUNT + 2,
            floatingButtonVerticalOffsetDp = 10_000
        )
    }

    @Test
    fun `pads Home clear of a raised Floating button in the capped layout`() {
        assertLastSuggestionClearsButton(
            layout = CAPPED_LAYOUT,
            lastIndex = FAVORITE_COUNT,
            floatingButtonVerticalOffsetDp = 10_000
        )
    }

    @Test
    fun `follows the Floating button's vertical offset in Home's bottom padding in the uncapped layout`() {
        assertListBottomPadding(
            floatingButton = FloatingButtonUi.Placeholder,
            layout = WidgetAreaLayout.Uncapped,
            floatingButtonVerticalOffsetDp = 8,
            expectedPaddingDp = 112.dp
        )
    }

    @Test
    fun `follows the Floating button's vertical offset in Home's bottom padding in the capped layout`() {
        assertListBottomPadding(
            floatingButton = FloatingButtonUi.Placeholder,
            layout = CAPPED_LAYOUT,
            floatingButtonVerticalOffsetDp = 8,
            expectedPaddingDp = 112.dp
        )
    }

    @Test
    fun `keeps Home's bottom padding at the edge inset while the Floating button is off in both layouts`() {
        val inputListState: LazyListState = LazyListState()
        val inputLayout: MutableState<WidgetAreaLayout> = mutableStateOf(WidgetAreaLayout.Uncapped)
        composeRule.setContent {
            LauncherHomeTestContent(
                home = createHomeState(
                    favorites = emptyList(),
                    lazyListState = inputListState,
                    floatingButton = null,
                    floatingButtonVerticalOffsetDp = 40
                ),
                itemActions = createLauncherItemActions(),
                isPopupSwipeEnabled = false,
                layout = inputLayout.value
            )
        }
        for (layout in TEST_LAYOUTS) {
            composeRule.runOnIdle { inputLayout.value = layout }
            composeRule.waitForIdle()
            assertHomeBottomPadding(
                inputListState = inputListState,
                expectedPaddingDp = HOME_EDGE_BOTTOM_PADDING,
                caseName = "Floating button off in $layout"
            )
        }
    }

    @Test
    fun `keeps the button padding without drawing a button while it is on in both layouts`() {
        val inputListState: LazyListState = LazyListState()
        val inputLayout: MutableState<WidgetAreaLayout> = mutableStateOf(WidgetAreaLayout.Uncapped)
        composeRule.setContent {
            LauncherHomeTestContent(
                home = createHomeState(
                    favorites = emptyList(),
                    lazyListState = inputListState,
                    floatingButton = null,
                    isFloatingButtonOn = true
                ),
                itemActions = createLauncherItemActions(),
                isPopupSwipeEnabled = false,
                layout = inputLayout.value
            )
        }
        for (layout in TEST_LAYOUTS) {
            val caseName: String = "Floating button on without a resolved action in $layout"
            composeRule.runOnIdle { inputLayout.value = layout }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).assertDoesNotExist()
            assertHomeBottomPadding(
                inputListState = inputListState,
                expectedPaddingDp = FLOATING_BUTTON_BOTTOM_PADDING,
                caseName = caseName
            )
        }
    }

    @Test
    fun `changes Home's bottom padding live when the Floating button turns on and off in both layouts`() {
        val inputListState: LazyListState = LazyListState()
        val inputButton: MutableState<FloatingButtonUi?> = mutableStateOf(null)
        val inputLayout: MutableState<WidgetAreaLayout> = mutableStateOf(WidgetAreaLayout.Uncapped)
        composeRule.setContent {
            LauncherHomeTestContent(
                home = createHomeState(
                    favorites = emptyList(),
                    lazyListState = inputListState,
                    floatingButton = inputButton.value
                ),
                itemActions = createLauncherItemActions(),
                isPopupSwipeEnabled = false,
                layout = inputLayout.value
            )
        }
        for (layout in TEST_LAYOUTS) {
            val caseName: String = "Floating button live toggle in $layout"
            composeRule.runOnIdle {
                inputLayout.value = layout
                inputButton.value = null
            }
            composeRule.waitForIdle()
            assertHomeBottomPadding(
                inputListState = inputListState,
                expectedPaddingDp = HOME_EDGE_BOTTOM_PADDING,
                caseName = caseName
            )

            composeRule.runOnIdle { inputButton.value = FloatingButtonUi.Placeholder }
            composeRule.waitForIdle()
            assertHomeBottomPadding(
                inputListState = inputListState,
                expectedPaddingDp = FLOATING_BUTTON_BOTTOM_PADDING,
                caseName = caseName
            )

            composeRule.runOnIdle { inputButton.value = null }
            composeRule.waitForIdle()
            assertHomeBottomPadding(
                inputListState = inputListState,
                expectedPaddingDp = HOME_EDGE_BOTTOM_PADDING,
                caseName = caseName
            )
        }
    }

    @Test
    @Config(sdk = [TEST_SDK], qualifiers = "w320dp-h640dp-mdpi")
    fun `clamps a high stored Floating button vertical offset in Home's bottom padding and keeps the button on screen`() {
        val inputListState: LazyListState = LazyListState()
        setHomeContent(
            floatingButton = FloatingButtonUi.Placeholder,
            layout = WidgetAreaLayout.Uncapped,
            lazyListState = inputListState,
            floatingButtonVerticalOffsetDp = 10_000
        )
        composeRule.waitForIdle()

        val actualScreenBounds: DpRect = composeRule.screenBounds()
        val expectedBottomPaddingPx: Int = with(composeRule.density) { 320.dp.roundToPx() }
        val actualButtonBounds: DpRect = composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).getUnclippedBoundsInRoot()

        assertEquals(expectedBottomPaddingPx, inputListState.layoutInfo.afterContentPadding)
        assertTrue(actualButtonBounds.top >= actualScreenBounds.top + 16.dp)
        assertTrue(actualButtonBounds.bottom > (actualScreenBounds.top + actualScreenBounds.bottom) / 2)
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
        var actualSearchOpens: Int = 0
        val actualTaps: MutableList<Launchable> = mutableListOf()
        setHomeContent(
            floatingButton = FloatingButtonUi.FixedChoice(choice = FloatingButtonFixedChoice.OpenSearch),
            floatingButtonSwipeUp = FloatingButtonUi.Placeholder,
            itemActions = createLauncherItemActions().copy(onItemTap = { launchable, _ -> actualTaps += launchable }),
            onFloatingButtonSearch = { actualSearchOpens++ },
            onOpenFloatingButtonSettings = mockNavController::openFloatingButtonSettings
        )

        composeRule.swipeUpFloatingButton()

        verifyOpenedFloatingButtonSettings()
        composeRule.runOnIdle {
            assertEquals(0, actualSearchOpens)
            assertTrue(actualTaps.isEmpty())
        }
    }

    @Test
    fun `offers the button's settings once on the live semantics node across button states`() {
        val inputApp = createRailLaunchable(name = "Maps")
        val inputSwipeUpOpenSearchLabel: String = getString(R.string.floating_button_swipe_up_action_description, "Open Search")
        val inputSwipeUpSettingsLabel: String = getString(
            R.string.floating_button_swipe_up_action_description,
            getString(R.string.floating_button_settings)
        )
        val inputCases: List<FloatingButtonSemanticsCase> = listOf(
            FloatingButtonSemanticsCase(
                button = FloatingButtonUi.Target(launchable = inputApp),
                swipeUp = FloatingButtonUi.FixedChoice(choice = FloatingButtonFixedChoice.OpenSearch),
                expectedCustomActionLabels = listOf(inputSwipeUpOpenSearchLabel),
                expectedTaps = listOf(inputApp),
                expectedTapOpensSettings = 0,
                expectedSwipeUpSearchOpens = 1,
                expectedSwipeUpSettingsOpens = 0
            ),
            FloatingButtonSemanticsCase(
                button = FloatingButtonUi.Target(launchable = inputApp),
                swipeUp = null,
                expectedCustomActionLabels = emptyList(),
                expectedTaps = listOf(inputApp),
                expectedTapOpensSettings = 0,
                expectedSwipeUpSearchOpens = 0,
                expectedSwipeUpSettingsOpens = 0
            ),
            FloatingButtonSemanticsCase(
                button = FloatingButtonUi.Target(launchable = inputApp),
                swipeUp = FloatingButtonUi.Placeholder,
                expectedCustomActionLabels = listOf(inputSwipeUpSettingsLabel),
                expectedTaps = listOf(inputApp),
                expectedTapOpensSettings = 0,
                expectedSwipeUpSearchOpens = 0,
                expectedSwipeUpSettingsOpens = 1
            ),
            FloatingButtonSemanticsCase(
                button = FloatingButtonUi.Placeholder,
                swipeUp = FloatingButtonUi.Placeholder,
                expectedCustomActionLabels = listOf(inputSwipeUpSettingsLabel),
                expectedTaps = emptyList(),
                expectedTapOpensSettings = 1,
                expectedSwipeUpSearchOpens = 0,
                expectedSwipeUpSettingsOpens = 1
            ),
            FloatingButtonSemanticsCase(
                button = FloatingButtonUi.Placeholder,
                swipeUp = null,
                expectedCustomActionLabels = emptyList(),
                expectedTaps = emptyList(),
                expectedTapOpensSettings = 1,
                expectedSwipeUpSearchOpens = 0,
                expectedSwipeUpSettingsOpens = 0
            )
        )
        val inputCase: MutableState<FloatingButtonSemanticsCase> = mutableStateOf(inputCases.first())
        val actualTaps: MutableList<Launchable> = mutableListOf()
        var actualSearchOpens: Int = 0
        var actualSettingsOpens: Int = 0
        setHomeContent(
            home = {
                createHomeState(
                    favorites = emptyList(),
                    floatingButton = inputCase.value.button,
                    floatingButtonSwipeUp = inputCase.value.swipeUp
                )
            },
            itemActions = createLauncherItemActions().copy(onItemTap = { launchable, _ -> actualTaps += launchable }),
            onFloatingButtonSearch = { actualSearchOpens++ },
            onOpenFloatingButtonSettings = {
                actualSettingsOpens++
                mockNavController.openFloatingButtonSettings()
            }
        )
        val expectedSettingsLabel: String = getString(R.string.floating_button_settings)
        for (input in inputCases) {
            composeRule.runOnIdle {
                inputCase.value = input
                actualTaps.clear()
                actualSearchOpens = 0
                actualSettingsOpens = 0
            }
            composeRule.waitForIdle()
            val actualNode: SemanticsNode = composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).fetchSemanticsNode()
            val actualClick: AccessibilityAction<() -> Boolean> = actualNode.config[SemanticsActions.OnClick]
            val actualLongClick: AccessibilityAction<() -> Boolean> = actualNode.config[SemanticsActions.OnLongClick]
            val actualCustomActions: List<CustomAccessibilityAction> =
                actualNode.config[SemanticsActions.CustomActions]

            assertEquals(expectedSettingsLabel, actualLongClick.label)
            assertEquals(input.expectedCustomActionLabels, actualCustomActions.map { action -> action.label })

            assertTrue(requireNotNull(actualClick.action).invoke())
            composeRule.runOnIdle {
                assertEquals(input.expectedTaps, actualTaps)
                assertEquals(input.expectedTapOpensSettings, actualSettingsOpens)
                assertEquals(0, actualSearchOpens)
            }

            composeRule.runOnIdle { actualSettingsOpens = 0 }
            clearMocks(mockNavController)
            assertTrue(requireNotNull(actualLongClick.action).invoke())
            verifyOpenedFloatingButtonSettings()
            composeRule.runOnIdle { assertEquals(1, actualSettingsOpens) }

            composeRule.runOnIdle {
                actualSearchOpens = 0
                actualSettingsOpens = 0
            }
            input.swipeUp?.let { assertTrue(actualCustomActions.single().action()) }
            composeRule.runOnIdle {
                assertEquals(input.expectedSwipeUpSearchOpens, actualSearchOpens)
                assertEquals(input.expectedSwipeUpSettingsOpens, actualSettingsOpens)
            }
        }
    }

    @Test
    fun `long-pressing the Floating button plays one haptic on a resolved action and on the placeholder`() {
        val mockHapticFeedback: HapticFeedback = mockk(relaxed = true)
        val inputButtons: List<FloatingButtonUi> = listOf(
            FloatingButtonUi.Target(launchable = createRailLaunchable(name = "Maps")),
            FloatingButtonUi.Placeholder
        )
        val inputButton: MutableState<FloatingButtonUi> = mutableStateOf(inputButtons.first())
        setHomeContent(
            home = { createHomeState(favorites = emptyList(), floatingButton = inputButton.value) },
            hapticFeedback = mockHapticFeedback
        )
        for (input in inputButtons) {
            composeRule.runOnIdle { inputButton.value = input }
            composeRule.waitForIdle()
            clearMocks(mockHapticFeedback, answers = false)

            composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).performTouchInput { longClick() }
            composeRule.waitForIdle()

            verify(exactly = 1) { mockHapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress) }
            verify(exactly = 1) { mockHapticFeedback.performHapticFeedback(any()) }
        }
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

        composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).performTouchInput {
            dragFloatingButton(
                drag = Offset(x = 0f, y = -FLOATING_BUTTON_SWIPE_BELOW_THRESHOLD_DP),
                returnToStart = true
            )
        }
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertEquals(0, actualSearchOpens)
            assertEquals(0, actualSwipeTaps)
        }
    }

    @Test
    fun `a sideways drag inside the Floating button or a downward drag outside it runs no Tap or Swipe-up action`() {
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

        for (inputCase in FloatingButtonDragCase.entries) {
            composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).performTouchInput {
                val inputSlopDp: Float = viewConfiguration.touchSlop / density
                dragFloatingButton(drag = inputCase.dragDp(slopDp = inputSlopDp))
            }
            composeRule.waitForIdle()
            composeRule.runOnIdle {
                assertEquals(inputCase.label, 0, actualSearchOpens)
                assertEquals(inputCase.label, 0, actualSwipeTaps)
                assertEquals(inputCase.label, 0, actualSettingsOpened)
            }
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

        composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).performTouchInput {
            dragFloatingButton(
                drag = Offset(x = 0f, y = -FLOATING_BUTTON_SWIPE_DRAG_DP),
                holdMillis = LONG_PRESS_ADVANCE_MILLIS
            )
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
        assertButtonSwipeDoesNotTriggerHomeSwipe(layout = CAPPED_LAYOUT, hasSwipeUpAction = true)
    }

    @Test
    fun `swiping up on the Floating button without a Swipe-up action never triggers Home's swipe up in the capped layout`() {
        assertButtonSwipeDoesNotTriggerHomeSwipe(layout = CAPPED_LAYOUT, hasSwipeUpAction = false)
    }

    @Test
    fun `swiping up elsewhere on Home still triggers Home's swipe up in the uncapped layout`() {
        assertHomeSwipeUpStillWorks(layout = WidgetAreaLayout.Uncapped)
    }

    @Test
    fun `swiping up elsewhere on Home still triggers Home's swipe up in the capped layout`() {
        assertHomeSwipeUpStillWorks(layout = CAPPED_LAYOUT)
    }

    private fun assertButtonSwipeDoesNotTriggerHomeSwipe(layout: WidgetAreaLayout, hasSwipeUpAction: Boolean) {
        val inputApp = createRailLaunchable(name = "Maps")
        val inputFavorites: List<Launchable> = TEST_FAVORITES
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
        composeRule.onNodeWithTag(LAUNCHER_HOME_TEST_TAG).performTouchInput {
            dragFloatingButton(
                start = Offset(x = center.x, y = height * 0.8f),
                drag = Offset(x = 0f, y = -HOME_SWIPE_UP_DRAG_DP),
                steps = 5
            )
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

    private fun verifyOpenedFloatingButtonSettings() {
        verify(exactly = 1) {
            mockNavController.navigate("settings/popups?section=floating_button", null, null)
        }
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
        val inputLayout: MutableState<WidgetAreaLayout> = mutableStateOf(WidgetAreaLayout.Uncapped)
        composeRule.setContent {
            LauncherHomeTestContent(
                home = createHomeState(favorites = emptyList(), floatingButton = FloatingButtonUi.Placeholder),
                itemActions = createLauncherItemActions(),
                isPopupSwipeEnabled = false,
                layout = inputLayout.value,
                railSide = railSide,
                layoutDirection = layoutDirection
            )
        }
        for (layout in TEST_LAYOUTS) {
            composeRule.runOnIdle { inputLayout.value = layout }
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
    }

    private fun assertLastSuggestionClearsButton(layout: WidgetAreaLayout, lastIndex: Int, floatingButtonVerticalOffsetDp: Int) {
        val inputFavorites: List<Launchable> = TEST_FAVORITES
        val inputSuggestion: Launchable = createRailLaunchable(name = SUGGESTION_NAME, deeplink = "rail://suggestion")
        val inputListState: LazyListState = LazyListState()
        setHomeContent(
            favorites = inputFavorites,
            suggestions = listOf(inputSuggestion),
            floatingButton = FloatingButtonUi.Placeholder,
            layout = layout,
            lazyListState = inputListState,
            floatingButtonVerticalOffsetDp = floatingButtonVerticalOffsetDp
        )
        composeRule.waitForIdle()
        composeRule.runOnIdle { inputListState.requestScrollToItem(index = lastIndex) }
        composeRule.waitForIdle()

        val actualSuggestionBounds: DpRect =
            composeRule.onAllNodesWithText(SUGGESTION_NAME).onFirst().getUnclippedBoundsInRoot()
        assertRowClearsFloatingButton(actualRowBounds = actualSuggestionBounds, label = "Last row")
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
            homeEditMode = { homeEditMode }
        )
        composeRule.waitForIdle()
    }

    private fun assertRailTouchesStayOnOwnTargets(
        railSide: RailSide,
        layoutDirection: LayoutDirection,
        floatingButtonCorner: FloatingButtonCorner
    ) {
        var actualSettingsOpened: Int = 0
        var actualRailDoubleTaps: Int = 0
        val inputLayout: MutableState<WidgetAreaLayout> = mutableStateOf(WidgetAreaLayout.Uncapped)
        setRailTouchTestContent(
            showRail = { true },
            layout = { inputLayout.value },
            railSide = { railSide },
            layoutDirection = { layoutDirection },
            floatingButtonCorner = { floatingButtonCorner },
            onOpenSettings = { actualSettingsOpened++ },
            onRailDoubleTapped = { actualRailDoubleTaps++ }
        )
        for (layout in TEST_LAYOUTS) {
            composeRule.runOnIdle { inputLayout.value = layout }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag(SCROLL_RAIL_TEST_TAG).performTouchInput { doubleClick() }
            composeRule.waitForIdle()
        }
        assertEquals(2, actualSettingsOpened)
        assertEquals(2, actualRailDoubleTaps)
    }

    private fun assertOuterEdgeTouchesReachFloatingButton(layout: WidgetAreaLayout) {
        var actualSearchOpens: Int = 0
        var actualAgendaOpens: Int = 0
        var actualSettingsOpened: Int = 0
        var actualRailReleases: Int = 0
        val inputRailSide: MutableState<RailSide> = mutableStateOf(RailSide.END)
        val inputLayoutDirection: MutableState<LayoutDirection> = mutableStateOf(LayoutDirection.Ltr)
        setRailTouchTestContent(
            showRail = { true },
            layout = { layout },
            scrubEdges = { ScrubEdges.BOTH },
            railSide = { inputRailSide.value },
            layoutDirection = { inputLayoutDirection.value },
            floatingButtonCorner = { null },
            railItems = LONG_RAIL_ITEMS,
            floatingButton = FloatingButtonUi.FixedChoice(choice = FloatingButtonFixedChoice.OpenSearch),
            floatingButtonSwipeUp = FloatingButtonUi.FixedChoice(choice = FloatingButtonFixedChoice.OpenAgenda),
            onOpenSettings = { actualSettingsOpened++ },
            onRailDoubleTapped = {},
            onFloatingButtonSearch = { actualSearchOpens++ },
            onFloatingButtonAgenda = { actualAgendaOpens++ },
            onRailReleased = { actualRailReleases++ }
        )
        for (railSide in RailSide.entries) {
            for (layoutDirection in listOf(LayoutDirection.Ltr, LayoutDirection.Rtl)) {
                composeRule.runOnIdle {
                    inputRailSide.value = railSide
                    inputLayoutDirection.value = layoutDirection
                }
                composeRule.waitForIdle()

                composeRule.touchFloatingButtonOuterEdge { inputPoint -> click(position = inputPoint) }
                composeRule.runOnIdle {
                    assertEquals(0, actualRailReleases)
                    assertEquals(1, actualSearchOpens)
                    assertEquals(0, actualAgendaOpens)
                    assertEquals(0, actualSettingsOpened)
                    actualSearchOpens = 0
                }

                composeRule.touchFloatingButtonOuterEdge { inputPoint -> longClick(position = inputPoint) }
                composeRule.runOnIdle {
                    assertEquals(0, actualRailReleases)
                    assertEquals(0, actualSearchOpens)
                    assertEquals(0, actualAgendaOpens)
                    assertEquals(1, actualSettingsOpened)
                    actualSettingsOpened = 0
                }

                composeRule.touchFloatingButtonOuterEdge { inputPoint ->
                    dragFloatingButton(start = inputPoint, steps = 2)
                }
                composeRule.runOnIdle {
                    assertEquals(0, actualRailReleases)
                    assertEquals(0, actualSearchOpens)
                    assertEquals(0, actualSettingsOpened)
                    assertEquals(1, actualAgendaOpens)
                    actualAgendaOpens = 0
                }

                assertFloatingButtonOuterEdgeInset(expectedInsetDp = 32f)
            }
        }
    }

    private fun ComposeContentTestRule.touchFloatingButtonOuterEdge(action: TouchInjectionScope.(Offset) -> Unit) {
        val inputPoint: Offset = floatingButtonOuterEdgePoint()
        onNodeWithTag(FLOATING_BUTTON_TEST_TAG).performTouchInput { action(inputPoint) }
        waitForIdle()
    }

    private fun ComposeContentTestRule.floatingButtonOuterEdgePoint(): Offset {
        val actualButtonBounds: Rect = onNodeWithTag(FLOATING_BUTTON_TEST_TAG).fetchSemanticsNode().boundsInRoot
        val isOnLeft: Boolean = buttonCenterX() < screenCenterX()
        val inputInsetPx: Float = with(density) { OUTER_EDGE_TOUCH_INSET_DP.dp.toPx() }
        return Offset(
            x = if (isOnLeft) inputInsetPx else actualButtonBounds.width - inputInsetPx,
            y = actualButtonBounds.height / 2f
        )
    }

    private fun assertFloatingButtonOuterEdgeInset(expectedInsetDp: Float) {
        val actualButtonBounds: DpRect = composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).getUnclippedBoundsInRoot()
        val actualScreenBounds: DpRect = composeRule.screenBounds()
        val actualLeftInset: Float = (actualButtonBounds.left - actualScreenBounds.left).value
        val actualRightInset: Float = (actualScreenBounds.right - actualButtonBounds.right).value
        assertEquals(expectedInsetDp, minOf(actualLeftInset, actualRightInset), BOUNDS_TOLERANCE_PX)
    }

    private fun setRailTouchTestContent(
        showRail: () -> Boolean,
        layout: () -> WidgetAreaLayout,
        onOpenSettings: () -> Unit,
        onRailDoubleTapped: () -> Unit,
        railSide: () -> RailSide = { RailSide.END },
        layoutDirection: () -> LayoutDirection = { LayoutDirection.Ltr },
        floatingButtonCorner: () -> FloatingButtonCorner? = { FloatingButtonCorner.BOTTOM_RIGHT },
        railItems: List<GroupMark> = listOf(GroupMark.Label(text = "A")),
        scrubEdges: () -> ScrubEdges = { ScrubEdges.BOTH },
        floatingButton: FloatingButtonUi = FloatingButtonUi.Placeholder,
        floatingButtonSwipeUp: FloatingButtonUi? = null,
        onFloatingButtonSearch: () -> Unit = {},
        onFloatingButtonAgenda: () -> Unit = {},
        onRailReleased: (Int) -> Unit = {}
    ) {
        composeRule.setContent {
            ProvideLauncherTestAppearance {
                CompositionLocalProvider(LocalLayoutDirection provides layoutDirection()) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        LauncherHomeTestContent(
                            home = createHomeState(
                                favorites = emptyList(),
                                floatingButton = floatingButton,
                                floatingButtonSwipeUp = floatingButtonSwipeUp,
                                floatingButtonCorner = floatingButtonCorner()
                            ),
                            itemActions = createLauncherItemActions(),
                            isPopupSwipeEnabled = false,
                            layout = layout(),
                            railSide = railSide(),
                            scrubEdges = scrubEdges(),
                            showRail = showRail(),
                            layoutDirection = layoutDirection(),
                            onOpenFloatingButtonSettings = onOpenSettings,
                            onFloatingButtonSearch = onFloatingButtonSearch,
                            onFloatingButtonAgenda = onFloatingButtonAgenda
                        )
                        val railBounds: RailBounds = remember { RailBounds() }
                        LauncherRail(
                            railItems = railItems,
                            uiState = { createHomeState(favorites = emptyList()) },
                            railBounds = railBounds,
                            railSide = railSide(),
                            scrubEdges = scrubEdges(),
                            showRail = showRail(),
                            isCardOpen = { false },
                            railHaptics = false,
                            onRailTouched = {},
                            onRailPreview = {},
                            onRailReleased = onRailReleased,
                            onRailScrubChanged = {},
                            onRailDoubleTapped = onRailDoubleTapped,
                            isArmed = true
                        )
                    }
                }
            }
        }
    }

    private fun assertReportsContentHeightAndClamps(layout: WidgetAreaLayout, expectedContentHeightDp: Int, expectedBottomInsetDp: Float) {
        val inputHomeHeightState: HomeHeightState = HomeHeightState()
        setHomeContent(
            floatingButton = FloatingButtonUi.Placeholder,
            layout = layout,
            floatingButtonVerticalOffsetDp = 10_000,
            homeHeightState = inputHomeHeightState
        )
        composeRule.waitForIdle()

        val actualScreenBounds: DpRect = composeRule.screenBounds()
        val actualButtonBounds: DpRect = composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).getUnclippedBoundsInRoot()
        val actualContentHeight: FloatingButtonContentHeight? = inputHomeHeightState.floatingButtonContentHeight.value
        assertEquals(expectedContentHeightDp, actualContentHeight?.contentHeightDp)
        assertEquals(640, actualContentHeight?.homeHeightDp)
        assertEquals(expectedBottomInsetDp, (actualScreenBounds.bottom - actualButtonBounds.bottom).value, BOUNDS_TOLERANCE_PX)
    }

    private fun assertListBottomPadding(
        floatingButton: FloatingButtonUi?,
        layout: WidgetAreaLayout,
        floatingButtonVerticalOffsetDp: Int,
        expectedPaddingDp: Dp
    ) {
        val inputListState: LazyListState = LazyListState()
        setHomeContent(
            floatingButton = floatingButton,
            layout = layout,
            lazyListState = inputListState,
            floatingButtonVerticalOffsetDp = floatingButtonVerticalOffsetDp
        )
        composeRule.waitForIdle()

        assertHomeBottomPadding(inputListState = inputListState, expectedPaddingDp = expectedPaddingDp)
    }

    private fun assertHomeSurvivesSurface(
        inputListState: LazyListState,
        caseName: String,
        favoriteCount: Int = FAVORITE_COUNT,
        expectsSamePosition: Boolean = false,
        enterSurface: () -> Unit,
        leaveSurface: () -> Unit
    ) {
        scrollHomeToEnd(inputListState = inputListState)
        assertTrue("$caseName: expected Home to scroll to its last Favorite", inputListState.firstVisibleItemIndex > 0)
        assertHomeBottomPadding(
            inputListState = inputListState,
            expectedPaddingDp = FLOATING_BUTTON_BOTTOM_PADDING,
            caseName = caseName
        )
        val inputPosition: IntOffset = homePosition(inputListState = inputListState)
        val initialBounds: DpRect = lastFavoriteBounds(favoriteCount = favoriteCount)
        assertRowClearsFloatingButton(actualRowBounds = initialBounds, label = "$caseName last Favorite")

        composeRule.runOnIdle { enterSurface() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).assertDoesNotExist()
        assertHomeBottomPadding(
            inputListState = inputListState,
            expectedPaddingDp = FLOATING_BUTTON_BOTTOM_PADDING,
            caseName = caseName
        )

        composeRule.runOnIdle { leaveSurface() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).assertIsDisplayed()
        assertHomeBottomPadding(
            inputListState = inputListState,
            expectedPaddingDp = FLOATING_BUTTON_BOTTOM_PADDING,
            caseName = caseName
        )
        val returnedBounds: DpRect = lastFavoriteBounds(favoriteCount = favoriteCount)
        assertRowClearsFloatingButton(actualRowBounds = returnedBounds, label = "$caseName last Favorite")
        if (expectsSamePosition) {
            assertHomePosition(inputListState = inputListState, expectedPosition = inputPosition, caseName = caseName)
            assertEquals(
                "$caseName: last Favorite bottom",
                initialBounds.bottom.value.toDouble(),
                returnedBounds.bottom.value.toDouble(),
                BOUNDS_TOLERANCE_PX.toDouble()
            )
        }
    }

    private fun scrollHomeToEnd(inputListState: LazyListState) {
        composeRule.waitForIdle()
        composeRule.runOnIdle { inputListState.requestScrollToItem(index = inputListState.layoutInfo.totalItemsCount - 1) }
        composeRule.waitForIdle()
    }

    private fun forEachEditingLayout(favoriteCount: Int = MEDIA_FAVORITE_COUNT, case: (MutableHomeFixture, WidgetAreaLayout) -> Unit) {
        val inputFixture: MutableHomeFixture = MutableHomeFixture()
        val inputLayout: MutableState<WidgetAreaLayout> = mutableStateOf(WidgetAreaLayout.Uncapped)
        composeRule.setContent {
            LauncherHomeTestContent(
                home = inputFixture.inputHome.value,
                itemActions = createLauncherItemActions(),
                isPopupSwipeEnabled = false,
                layout = inputLayout.value,
                widgetAreaState = inputFixture.inputWidgetAreaState.value,
                mediaPlayer = inputFixture.inputMediaPlayer.value,
                resize = inputFixture.inputResizeState.value,
                isResizing = inputFixture.inputIsResizing.value,
                isEditingWidgets = inputFixture.inputIsEditingWidgets.value,
                homeEditMode = inputFixture.inputHomeEditMode.value
            )
        }
        for (layout in TEST_LAYOUTS) {
            composeRule.runOnIdle {
                inputFixture.reset(layout = layout, favoriteCount = favoriteCount)
                inputLayout.value = layout
            }
            composeRule.waitForIdle()
            case(inputFixture, layout)
        }
    }

    private fun forEachEditingSurface(
        surface: EditingSurface,
        favoriteCount: Int = MEDIA_FAVORITE_COUNT,
        scrollToEnd: Boolean = true,
        case: (MutableHomeFixture, WidgetAreaLayout) -> Unit
    ) {
        forEachEditingLayout(favoriteCount = favoriteCount) { inputFixture, layout ->
            if (scrollToEnd) {
                scrollHomeToEnd(inputListState = inputFixture.inputListState)
            }
            composeRule.runOnIdle { inputFixture.enter(surface = surface) }
            composeRule.waitForIdle()
            case(inputFixture, layout)
        }
    }

    private fun assertLastFavoriteClearsButton(caseName: String, favoriteCount: Int = MEDIA_FAVORITE_COUNT) {
        assertRowClearsFloatingButton(
            actualRowBounds = lastFavoriteBounds(favoriteCount = favoriteCount),
            label = "$caseName last Favorite"
        )
    }

    private fun homePosition(inputListState: LazyListState): IntOffset = IntOffset(
        x = inputListState.firstVisibleItemIndex,
        y = inputListState.firstVisibleItemScrollOffset
    )

    private fun assertHomePosition(inputListState: LazyListState, expectedPosition: IntOffset, caseName: String) {
        assertEquals("$caseName: position", expectedPosition, homePosition(inputListState = inputListState))
    }

    private fun assertHomeBottomPadding(inputListState: LazyListState, expectedPaddingDp: Dp, caseName: String = "Home bottom padding") {
        val expectedPaddingPx: Int = with(composeRule.density) { expectedPaddingDp.roundToPx() }
        assertEquals("$caseName: afterContentPadding", expectedPaddingPx.toLong(), inputListState.layoutInfo.afterContentPadding.toLong())
    }

    private fun lastFavoriteBounds(favoriteCount: Int = FAVORITE_COUNT): DpRect =
        composeRule.onAllNodesWithText(createFavorite(index = favoriteCount - 1).name).onFirst().getUnclippedBoundsInRoot()

    private fun assertRowClearsFloatingButton(actualRowBounds: DpRect, label: String) {
        val actualButtonBounds: DpRect = composeRule.onNodeWithTag(FLOATING_BUTTON_TEST_TAG).getUnclippedBoundsInRoot()
        assertTrue(
            "$label bottom ${actualRowBounds.bottom} overlaps the Floating button top ${actualButtonBounds.top}",
            actualRowBounds.bottom <= actualButtonBounds.top
        )
    }

    private fun ComposeContentTestRule.buttonCenterX(): Float {
        val actualBounds: DpRect = onNodeWithTag(FLOATING_BUTTON_TEST_TAG).getUnclippedBoundsInRoot()
        return (actualBounds.left.value + actualBounds.right.value) / 2f
    }

    private fun ComposeContentTestRule.screenCenterX(): Float {
        val actualScreenBounds: DpRect = screenBounds()
        return (actualScreenBounds.left.value + actualScreenBounds.right.value) / 2f
    }

    private fun folderHomeState(floatingButtonCorner: FloatingButtonCorner? = null): LauncherUiState.Home = createHomeState(
        favorites = listOf(inputFolder),
        floatingButton = FloatingButtonUi.Target(launchable = inputFolder),
        floatingButtonCorner = floatingButtonCorner
    )

    private fun reopenPopupAndAssertBounds(
        inputDirection: MutableState<LayoutDirection>,
        inputFixture: FolderPopupFixture,
        expectedCase: ExpectedPopupBounds,
        inputCorner: MutableState<FloatingButtonCorner>? = null,
        inputAnchor: PopupPlacementAnchor? = null
    ): DpRect {
        composeRule.runOnIdle {
            inputDirection.value = expectedCase.inputLayoutDirection
            if (inputCorner != null) {
                inputCorner.value = checkNotNull(expectedCase.inputCorner)
            }
            inputFixture.inputPopupState.value = PopupUiState.Closed
        }
        composeRule.waitForIdle()
        composeRule.runOnIdle { inputFixture.open(owner = inputFolder, anchor = inputAnchor) }
        composeRule.waitForIdle()
        return composeRule.assertPopupHorizontalBounds(
            expectedLeftDp = expectedCase.expectedLeftDp,
            expectedRightDp = expectedCase.expectedRightDp,
            expectedLabel = expectedCase.toString()
        )
    }

    private fun ComposeContentTestRule.assertPopupHorizontalBounds(
        expectedLeftDp: Float,
        expectedRightDp: Float,
        expectedLabel: String
    ): DpRect {
        val actualCardBounds: DpRect = onNodeWithTag(POPUP_CARD_TEST_TAG).getUnclippedBoundsInRoot()
        val actualScreenBounds: DpRect = screenBounds()
        assertEquals(
            "Expected left bound for $expectedLabel",
            expectedLeftDp,
            (actualCardBounds.left - actualScreenBounds.left).value,
            BOUNDS_TOLERANCE_PX
        )
        assertEquals(
            "Expected right bound for $expectedLabel",
            expectedRightDp,
            (actualCardBounds.right - actualScreenBounds.left).value,
            BOUNDS_TOLERANCE_PX
        )
        return actualCardBounds
    }

    private fun setFolderPopupContent(
        home: () -> LauncherUiState.Home,
        layoutDirection: () -> LayoutDirection = { LayoutDirection.Ltr },
        onOpenFloatingButtonSettings: () -> Unit = {},
        onTap: (Launchable, PopupPlacementAnchor?) -> Unit = { _, _ -> }
    ): FolderPopupFixture {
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
                CompositionLocalProvider(LocalLayoutDirection provides layoutDirection()) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        LauncherHomeTestContent(
                            home = home(),
                            itemActions = createLauncherItemActions().copy(onItemTap = onTap),
                            isPopupSwipeEnabled = false,
                            emptyAreaActions = defaultEmptyAreaActions,
                            layoutDirection = layoutDirection(),
                            onOpenFloatingButtonSettings = onOpenFloatingButtonSettings,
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
        }
        composeRule.waitForIdle()
        return FolderPopupFixture(
            inputContent = inputContent,
            inputPopupState = inputPopupState,
            mockPopupCard = mockPopupCard,
            actualButtonAnchor = { actualButtonAnchor }
        )
    }

    private fun setHomeContent(
        home: () -> LauncherUiState.Home,
        itemActions: LauncherItemActions = createLauncherItemActions(),
        emptyAreaActions: EmptyAreaActions = defaultEmptyAreaActions,
        layout: WidgetAreaLayout = WidgetAreaLayout.Uncapped,
        railSide: RailSide = RailSide.DEFAULT,
        showRail: Boolean = true,
        layoutDirection: LayoutDirection = LayoutDirection.Ltr,
        homeHeightState: HomeHeightState = HomeHeightState(),
        onOpenFloatingButtonSettings: () -> Unit = {},
        onFloatingButtonAnchorChanged: (PopupButtonAnchor) -> Unit = {},
        onSwipeUp: () -> Unit = {},
        isSwipeUpEnabled: Boolean = false,
        onFloatingButtonSearch: () -> Unit = {},
        hapticFeedback: HapticFeedback? = null,
        backgroundColor: Color? = null
    ) {
        composeRule.setContent {
            val content: @Composable () -> Unit = {
                LauncherHomeTestContent(
                    home = home(),
                    itemActions = itemActions,
                    isPopupSwipeEnabled = false,
                    emptyAreaActions = emptyAreaActions,
                    layout = layout,
                    railSide = railSide,
                    showRail = showRail,
                    homeHeightState = homeHeightState,
                    layoutDirection = layoutDirection,
                    onOpenFloatingButtonSettings = onOpenFloatingButtonSettings,
                    onFloatingButtonAnchorChanged = onFloatingButtonAnchorChanged,
                    onSwipeUp = onSwipeUp,
                    isSwipeUpEnabled = isSwipeUpEnabled,
                    onFloatingButtonSearch = onFloatingButtonSearch,
                    hapticFeedback = hapticFeedback
                )
            }
            if (backgroundColor == null) {
                content()
            } else {
                Box(modifier = Modifier.fillMaxSize().background(backgroundColor)) {
                    content()
                }
            }
        }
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
        showRail: Boolean = true,
        layoutDirection: LayoutDirection = LayoutDirection.Ltr,
        lazyListState: LazyListState = LazyListState(),
        floatingButtonCorner: FloatingButtonCorner? = null,
        floatingButtonVerticalOffsetDp: Int = 0,
        homeHeightState: HomeHeightState = HomeHeightState(),
        onOpenFloatingButtonSettings: () -> Unit = {},
        onFloatingButtonAnchorChanged: (PopupButtonAnchor) -> Unit = {},
        onSwipeUp: () -> Unit = {},
        isSwipeUpEnabled: Boolean = false,
        onFloatingButtonSearch: () -> Unit = {},
        hapticFeedback: HapticFeedback? = null,
        backgroundColor: Color? = null
    ) {
        val inputHome: LauncherUiState.Home = createHomeState(
            favorites = favorites,
            suggestions = suggestions,
            lazyListState = lazyListState,
            floatingButton = floatingButton,
            floatingButtonSwipeUp = floatingButtonSwipeUp,
            floatingButtonCorner = floatingButtonCorner,
            floatingButtonVerticalOffsetDp = floatingButtonVerticalOffsetDp
        )
        setHomeContent(
            home = { inputHome },
            itemActions = itemActions,
            emptyAreaActions = emptyAreaActions,
            layout = layout,
            railSide = railSide,
            showRail = showRail,
            layoutDirection = layoutDirection,
            homeHeightState = homeHeightState,
            onOpenFloatingButtonSettings = onOpenFloatingButtonSettings,
            onFloatingButtonAnchorChanged = onFloatingButtonAnchorChanged,
            onSwipeUp = onSwipeUp,
            isSwipeUpEnabled = isSwipeUpEnabled,
            onFloatingButtonSearch = onFloatingButtonSearch,
            hapticFeedback = hapticFeedback,
            backgroundColor = backgroundColor
        )
    }
}
