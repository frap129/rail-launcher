package feature.launcher

import androidx.compose.ui.unit.IntRect
import androidx.lifecycle.SavedStateHandle
import core.data.apps.model.App
import core.data.icons.IIconImageImporter
import core.data.launchables.model.Launchable
import core.data.notifications.INotificationActionHandler
import core.data.notifications.INotificationActionHandlerImpl
import core.data.notifications.INotificationListenerRelayImpl
import core.data.notifications.INotificationSource
import core.data.notifications.NotificationRecord
import core.data.profiles.ProfileInfo
import core.data.profiles.ProfileKind
import core.data.testing.AppWidgetHostFixture
import core.data.testing.TEST_NOTIFICATION_OTHER_KEY
import core.data.testing.createApp
import core.data.testing.createAppWidgetHostFixture
import core.data.testing.createClockReading
import core.data.testing.createClockSourceMock
import core.data.testing.createIconImageImporterMock
import core.data.testing.createNotificationRecord
import core.data.testing.createOtherNotificationProfile
import core.data.testing.createRemoveAppWidgetMock
import core.data.testing.createTestNotificationSource
import core.data.testing.createWidgetAreaRepositoryMock
import core.data.testing.createWidgetLifecycleReconcilerMock
import core.data.testing.createWidgetSettingsRepositoryMock
import core.data.time.IClockSource
import core.data.widgets.IAppWidgetHostSource
import core.data.widgets.IRemoveAppWidget
import core.data.widgets.IWidgetAreaRepository
import core.data.widgets.IWidgetSettingsRepository
import core.ui.layout.HomeEditState
import core.ui.popups.IIconPicker
import core.ui.popups.IPopupCollaborators
import core.ui.popups.IPopupEditor
import core.ui.popups.IPopupFolderActions
import core.ui.popups.IPopupPicker
import core.ui.popups.IPopupSession
import core.ui.popups.IPopupSessionImpl
import core.ui.popups.PopupButtonAnchor
import core.ui.popups.PopupPlacementAnchor
import core.ui.popups.PopupTestBase
import core.ui.popups.TEST_INPUT_ANCHOR
import core.ui.popups.TEST_INPUT_BUTTON_ANCHOR
import core.ui.widgets.IWidgetReconfigure
import core.ui.widgets.IWidgetResizeControllerImpl
import core.ui.widgets.createAddController
import core.ui.widgets.createWidgetReconfigureMock
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import org.robolectric.RuntimeEnvironment

internal const val TEST_WORK_PROFILE_SERIAL: Long = 42L
internal val TEST_NOW: Instant = Instant.ofEpochMilli(10_000_000L)

/** The card, editor, pickers and Folder actions connected by one Pop-up session. */
class PopupTestSession(
    val session: IPopupSession,
    val card: PopupCardViewModel,
    val editor: IPopupEditor,
    val picker: IPopupPicker,
    val iconPicker: IIconPicker,
    val folder: IPopupFolderActions
)

/** The fixtures the launcher Pop-up tests build their card and session from. */
@OptIn(ExperimentalCoroutinesApi::class)
abstract class PopupSessionTestBase : PopupTestBase() {
    protected val inputFolderAnchors: List<PopupPlacementAnchor> = listOf(TEST_INPUT_ANCHOR, TEST_INPUT_BUTTON_ANCHOR)
    protected val popupOpenCases: List<Pair<Launchable, PopupPlacementAnchor>> = listOf(
        inputApp to TEST_INPUT_ANCHOR,
        inputFolder to TEST_INPUT_BUTTON_ANCHOR
    )
    protected val inputUpdatedButtonAnchor: PopupButtonAnchor = TEST_INPUT_BUTTON_ANCHOR.copy(
        bounds = IntRect(left = 1008, top = 1700, right = 1064, bottom = 1756)
    )
    protected val inputOtherNotification: NotificationRecord = createNotificationRecord(
        key = TEST_NOTIFICATION_OTHER_KEY,
        packageName = inputOtherApp.packageName
    )
    protected val inputWorkProfile: ProfileInfo = ProfileInfo(
        user = createOtherNotificationProfile(),
        serial = TEST_WORK_PROFILE_SERIAL,
        kind = ProfileKind.Work,
        isQuiet = false
    )
    protected val inputWorkApp: App = createApp(
        name = "Work",
        packageName = "com.example.work",
        profileInfo = inputWorkProfile,
        badgedLabel = "Work Work"
    )
    protected val inputSavedStateHandle: SavedStateHandle = SavedStateHandle()
    protected val mockWidgetAreaRepository: IWidgetAreaRepository = createWidgetAreaRepositoryMock()
    protected val mockAppWidgetHostFixture: AppWidgetHostFixture = createAppWidgetHostFixture()
    protected val mockAppWidgetHost: IAppWidgetHostSource = mockAppWidgetHostFixture.mockAppWidgetHost
    protected val mockRemoveAppWidget: IRemoveAppWidget = createRemoveAppWidgetMock()
    protected val mockWidgetSettingsRepository: IWidgetSettingsRepository = createWidgetSettingsRepositoryMock()
    protected val notificationRelay: INotificationListenerRelayImpl = INotificationListenerRelayImpl()
    protected val mockClockSource: IClockSource = createClockSourceMock(reading = createClockReading(instant = TEST_NOW))

    protected fun TestScope.createCard(
        session: IPopupSession = IPopupSessionImpl(),
        homeEditState: HomeEditState = inputHomeEditState,
        savedStateHandle: SavedStateHandle = inputSavedStateHandle,
        mockWidgetRepository: IWidgetAreaRepository = mockWidgetAreaRepository,
        mockAppWidgetHost: IAppWidgetHostSource = this@PopupSessionTestBase.mockAppWidgetHost,
        removeAppWidget: IRemoveAppWidget = mockRemoveAppWidget,
        mockWidgetSettingsRepository: IWidgetSettingsRepository = this@PopupSessionTestBase.mockWidgetSettingsRepository,
        notificationSource: INotificationSource = createNotificationSource(),
        notificationActionHandler: INotificationActionHandler = INotificationActionHandlerImpl(notificationSource = notificationSource),
        mockClockSource: IClockSource = this@PopupSessionTestBase.mockClockSource,
        mockWidgetReconfigure: IWidgetReconfigure = createWidgetReconfigureMock(),
        collaborators: IPopupCollaborators = createCollaborators(session = session, homeEditState = homeEditState)
    ): PopupCardViewModel = PopupCardViewModel(
        launchableRepository = mockLaunchableRepository,
        shortcutSource = mockShortcutSource,
        popupRepository = mockPopupRepository,
        notificationSource = notificationSource,
        notificationActionHandler = notificationActionHandler,
        clockSource = mockClockSource,
        homeEditState = homeEditState,
        widgetRepository = mockWidgetRepository,
        addFlowController = createAddController(
            mockRepository = mockWidgetRepository,
            mockAppWidgetHost = mockAppWidgetHost,
            homeEditState = homeEditState,
            savedStateHandle = savedStateHandle
        ),
        widgetReconfigure = mockWidgetReconfigure,
        resizeController = IWidgetResizeControllerImpl(
            repository = mockWidgetRepository,
            appWidgetHost = mockAppWidgetHost,
            settingsRepository = mockWidgetSettingsRepository,
            homeEditState = homeEditState
        ),
        appWidgetHost = mockAppWidgetHost,
        removeAppWidget = removeAppWidget,
        widgetLifecycleReconciler = createWidgetLifecycleReconcilerMock(),
        widgetSettingsRepository = mockWidgetSettingsRepository,
        savedStateHandle = savedStateHandle,
        session = session,
        collaborators = collaborators
    )

    protected fun TestScope.createSession(mockImageImporter: IIconImageImporter = createIconImageImporterMock()): PopupTestSession {
        val session: IPopupSession = IPopupSessionImpl()
        val collaborators: IPopupCollaborators = createCollaborators(
            session = session,
            homeEditState = inputHomeEditState,
            mockImageImporter = mockImageImporter
        )
        val card: PopupCardViewModel = createCard(
            session = session,
            homeEditState = inputHomeEditState,
            notificationSource = createNotificationSource(),
            mockClockSource = mockClockSource,
            collaborators = collaborators
        )
        return PopupTestSession(
            session = session,
            card = card,
            editor = collaborators.editor,
            picker = collaborators.picker,
            iconPicker = collaborators.iconPicker,
            folder = collaborators.folder
        )
    }

    /** Starts collecting [flows] and opens [owner]'s Pop-up on [card]. */
    protected fun TestScope.openPopup(card: PopupCardViewModel, owner: Launchable, flows: List<Flow<*>>): PopupCardViewModel {
        flows.forEach { flow -> backgroundScope.launch { flow.collect() } }
        card.open(owner, TEST_INPUT_ANCHOR)
        runCurrent()
        return card
    }

    /**
     * Opens [owner]'s Pop-up and starts editing [editor], adding [inputOtherApp] to the owner and
     * [editorItem], when given, to the editor.
     */
    protected fun TestScope.openPopupWithEditor(
        owner: Launchable = inputApp,
        editor: Launchable = inputFolder,
        editorItem: Launchable? = inputRailLaunchable
    ): PopupTestSession {
        setPopupLaunchables(ownerKey = owner.key, launchables = listOf(inputOtherApp))
        editorItem?.let { item -> setPopupLaunchables(ownerKey = editor.key, launchables = listOf(item)) }
        val session: PopupTestSession = createSession()
        openPopup(
            card = session.card,
            owner = owner,
            flows = listOf(session.card.popupState, session.editor.editState, session.card.menuState)
        )
        session.editor.startEdit(editor)
        runCurrent()
        return session
    }

    protected fun TestScope.createNotificationSource(accessCheck: () -> Boolean = { true }): INotificationSource =
        createTestNotificationSource(
            context = RuntimeEnvironment.getApplication(),
            scope = backgroundScope,
            mockPopupRepository = mockPopupRepository,
            mockPreferencesRepository = mockPreferencesRepository,
            relay = notificationRelay,
            isAccessGranted = accessCheck
        )
}
