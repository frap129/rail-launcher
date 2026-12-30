package core.data.prefs

import android.os.UserHandle
import core.data.apps.model.AppProfile
import core.data.popups.PopupItemRecord
import core.data.room.dao.FloatingButtonSettingsDao
import core.data.room.dao.ShortcutPlaceholderMarkDao
import core.data.shortcuts.IFloatingButtonShortcutPinSourceImpl
import core.data.shortcuts.IPopupShortcutPinSourceImpl
import core.data.shortcuts.IShortcutPinSource
import core.data.shortcuts.IShortcutSource
import core.data.shortcuts.IStandaloneShortcutPinSourceImpl
import core.data.shortcuts.ShortcutKey
import core.data.shortcuts.ShortcutPlaceholderMark
import core.data.shortcuts.StandaloneShortcutRecord
import core.data.testing.InMemoryDatabaseTest
import core.data.testing.PERSONAL_USER_ID
import core.data.testing.PRIVATE_USER_ID
import core.data.testing.PinCall
import core.data.testing.TEST_FLOATING_BUTTON_ACTION_SLOT_PAIRS
import core.data.testing.TEST_FLOATING_BUTTON_FIXED_CHOICES
import core.data.testing.awaitPin
import core.data.testing.createApp
import core.data.testing.createEnabledFloatingButtonSettings
import core.data.testing.createFloatingButtonSettingsRepository
import core.data.testing.createLaunchableRepositoryMock
import core.data.testing.createPinCall
import core.data.testing.createShortcutPlaceholderMarkDaoMock
import core.data.testing.createShortcutSourceMock
import core.data.testing.createUserHandle
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val APP_PACKAGE_NAME: String = "com.example.messages"
private val inputProfile: UserHandle = createUserHandle(userId = PERSONAL_USER_ID)
private val inputAppProfile: AppProfile = AppProfile(packageName = APP_PACKAGE_NAME, profile = inputProfile)

@OptIn(ExperimentalCoroutinesApi::class)
class IFloatingButtonSettingsRepositoryImplTest : InMemoryDatabaseTest() {
    private val inputShortcutKey: ShortcutKey = ShortcutKey(
        packageName = APP_PACKAGE_NAME,
        id = "new-message",
        profile = inputProfile
    )
    private val inputShortcutAction: TapAction = TapAction.Launchable(key = inputShortcutKey.format())

    @Test
    fun `returns defaults when the settings row is absent`() = databaseTest {
        val repository: IFloatingButtonSettingsRepository = createRepository()

        assertEquals(FloatingButtonSettings(), repository.settings.first())
    }

    @Test
    fun `persists the setting and Tap action through the stored row`() = databaseTest {
        val repository: IFloatingButtonSettingsRepository = createRepository()
        val inputAction: TapAction = TapAction.Launchable(key = "com.example.maps/.MainActivity_UserHandle{0}")

        repository.setEnabled(true)
        repository.setAction(FloatingButtonActionSlot.Tap, inputAction)

        val actualSettings: FloatingButtonSettings = repository.settings.first()
        assertEquals(
            FloatingButtonSettings(enabled = true, tapAction = inputAction, swipeUpAction = TapAction.SystemDefault),
            actualSettings
        )
        assertEquals(actualSettings, database.getFloatingButtonSettingsDao().getRow())
    }

    @Test
    fun `persists every Floating button fixed choice through the stored row`() = databaseTest {
        val repository: IFloatingButtonSettingsRepository = createRepository()
        val inputActions: List<TapAction> = TEST_FLOATING_BUTTON_FIXED_CHOICES

        inputActions.forEach { inputAction ->
            repository.setAction(FloatingButtonActionSlot.Tap, inputAction)

            val actualSettings: FloatingButtonSettings = repository.settings.first()
            assertEquals(
                FloatingButtonSettings(tapAction = inputAction, swipeUpAction = TapAction.SystemDefault),
                actualSettings
            )
            assertEquals(actualSettings, database.getFloatingButtonSettingsDao().getRow())
        }
    }

    @Test
    fun `persists the Floating button corner and vertical offset and keeps its settings`() = databaseTest {
        val repository: IFloatingButtonSettingsRepository = createRepository()
        val inputActions: List<TapAction> = TEST_FLOATING_BUTTON_FIXED_CHOICES

        repository.setEnabled(true)
        repository.setAction(FloatingButtonActionSlot.Tap, inputActions[0])
        repository.setAction(FloatingButtonActionSlot.SwipeUp, inputActions[1])
        repository.setCorner(FloatingButtonCorner.BOTTOM_RIGHT)
        repository.setVerticalOffset(offsetDp = 48)

        val actualSettings: FloatingButtonSettings = repository.settings.first()
        assertEquals(
            FloatingButtonSettings(
                enabled = true,
                tapAction = inputActions[0],
                swipeUpAction = inputActions[1],
                corner = FloatingButtonCorner.BOTTOM_RIGHT,
                verticalOffsetDp = 48
            ),
            actualSettings
        )
        assertEquals(actualSettings, database.getFloatingButtonSettingsDao().getRow())
    }

    @Test
    fun `turning the button off keeps its Tap action`() = databaseTest {
        val repository: IFloatingButtonSettingsRepository = createRepository()
        val inputAction: TapAction = TapAction.Launchable(key = "com.example.maps/.MainActivity_UserHandle{0}")
        repository.setAction(FloatingButtonActionSlot.Tap, inputAction)

        repository.setEnabled(true)
        repository.setEnabled(false)

        val actualSettings: FloatingButtonSettings = repository.settings.first()
        assertEquals(inputAction, actualSettings.tapAction)
        assertEquals(false, actualSettings.enabled)
    }

    @Test
    fun `pins a chosen Shortcut`() = databaseTest {
        val pinCalls: MutableStateFlow<List<PinCall>> = MutableStateFlow(emptyList())
        val repository: IFloatingButtonSettingsRepository = createRepository(
            mockShortcutSource = createShortcutSourceMock(pinCalls = pinCalls)
        )
        finishPendingWork()

        repository.setAction(FloatingButtonActionSlot.Tap, inputShortcutAction)
        finishPendingWork()

        pinCalls.awaitPin(inputShortcutKey.createPinCall(ids = setOf(inputShortcutKey.id)))
        assertEquals(listOf(inputShortcutKey.createPinCall(ids = setOf(inputShortcutKey.id))), pinCalls.value)
    }

    @Test
    fun `replaces the pinned Shortcut when the action changes to another Shortcut`() = databaseTest {
        val inputOtherKey: ShortcutKey = ShortcutKey(
            packageName = APP_PACKAGE_NAME,
            id = "other-shortcut",
            profile = inputProfile
        )
        val pinCalls: MutableStateFlow<List<PinCall>> = MutableStateFlow(emptyList())
        val repository: IFloatingButtonSettingsRepository = createRepository(
            mockShortcutSource = createShortcutSourceMock(pinCalls = pinCalls)
        )
        finishPendingWork()
        repository.setAction(FloatingButtonActionSlot.Tap, inputShortcutAction)
        finishPendingWork()
        pinCalls.awaitPin(inputShortcutKey.createPinCall(ids = setOf(inputShortcutKey.id)))
        pinCalls.value = emptyList()

        repository.setAction(FloatingButtonActionSlot.Tap, TapAction.Launchable(key = inputOtherKey.format()))
        finishPendingWork()

        pinCalls.awaitPin(inputOtherKey.createPinCall(ids = setOf(inputOtherKey.id)))
        assertEquals(listOf(inputOtherKey.createPinCall(ids = setOf(inputOtherKey.id))), pinCalls.value)
    }

    @Test
    fun `releases the previous Shortcut when the action changes to a fixed choice`() = databaseTest {
        val pinCalls: MutableStateFlow<List<PinCall>> = MutableStateFlow(emptyList())
        val repository: IFloatingButtonSettingsRepository = createRepository(
            mockShortcutSource = createShortcutSourceMock(pinCalls = pinCalls)
        )
        repository.setAction(FloatingButtonActionSlot.Tap, inputShortcutAction)
        finishPendingWork()
        pinCalls.awaitPin(inputShortcutKey.createPinCall(ids = setOf(inputShortcutKey.id)))
        pinCalls.value = emptyList()

        repository.setAction(FloatingButtonActionSlot.Tap, TapAction.OpenSearch)
        finishPendingWork()

        pinCalls.awaitPin(inputShortcutKey.createPinCall(ids = emptySet()))
        assertEquals(listOf(inputShortcutKey.createPinCall(ids = emptySet())), pinCalls.value)
    }

    @Test
    fun `keeps a Shortcut pinned while a Pop-up still needs it`() = databaseTest {
        val pinCalls: MutableStateFlow<List<PinCall>> = MutableStateFlow(emptyList())
        val repository: IFloatingButtonSettingsRepository = createRepository(
            mockShortcutSource = createShortcutSourceMock(pinCalls = pinCalls),
            extraPinSources = listOf(IPopupShortcutPinSourceImpl(popupDao = database.getPopupDao()))
        )
        database.getPopupDao().insertItems(
            listOf(
                PopupItemRecord(
                    ownerKey = createApp().key,
                    itemKey = inputShortcutKey.format(),
                    position = 0
                )
            )
        )
        repository.setAction(FloatingButtonActionSlot.Tap, inputShortcutAction)
        finishPendingWork()
        pinCalls.awaitPin(inputShortcutKey.createPinCall(ids = setOf(inputShortcutKey.id)))
        pinCalls.value = emptyList()

        repository.setAction(FloatingButtonActionSlot.Tap, TapAction.OpenSearch)
        finishPendingWork()

        pinCalls.awaitPin(inputShortcutKey.createPinCall(ids = setOf(inputShortcutKey.id)))
        assertEquals(listOf(inputShortcutKey.createPinCall(ids = setOf(inputShortcutKey.id))), pinCalls.value)
    }

    @Test
    fun `keeps a Shortcut pinned while a Standalone shortcut still needs it`() = databaseTest {
        val pinCalls: MutableStateFlow<List<PinCall>> = MutableStateFlow(emptyList())
        database.getStandaloneShortcutDao().insert(StandaloneShortcutRecord(key = inputShortcutKey.format(), addedAt = 1L))
        val repository: IFloatingButtonSettingsRepository = createRepository(
            mockShortcutSource = createShortcutSourceMock(pinCalls = pinCalls),
            extraPinSources = listOf(IStandaloneShortcutPinSourceImpl(standaloneShortcutDao = database.getStandaloneShortcutDao()))
        )
        finishPendingWork()
        pinCalls.awaitPin(inputShortcutKey.createPinCall(ids = setOf(inputShortcutKey.id)))
        pinCalls.value = emptyList()
        repository.setAction(FloatingButtonActionSlot.Tap, inputShortcutAction)
        finishPendingWork()
        pinCalls.value = emptyList()

        repository.setAction(FloatingButtonActionSlot.Tap, TapAction.OpenSearch)
        finishPendingWork()

        pinCalls.awaitPin(inputShortcutKey.createPinCall(ids = setOf(inputShortcutKey.id)))
        assertEquals(listOf(inputShortcutKey.createPinCall(ids = setOf(inputShortcutKey.id))), pinCalls.value)
    }

    @Test
    fun `keeps the Shortcut pinned while the button is off with its action kept`() = databaseTest {
        val pinCalls: MutableStateFlow<List<PinCall>> = MutableStateFlow(emptyList())
        val repository: IFloatingButtonSettingsRepository = createRepository(
            mockShortcutSource = createShortcutSourceMock(pinCalls = pinCalls)
        )
        repository.setAction(FloatingButtonActionSlot.Tap, inputShortcutAction)
        finishPendingWork()
        pinCalls.awaitPin(inputShortcutKey.createPinCall(ids = setOf(inputShortcutKey.id)))
        pinCalls.value = emptyList()

        repository.setEnabled(false)
        finishPendingWork()

        assertEquals(emptyList<PinCall>(), pinCalls.value)
        assertEquals(
            mapOf(inputAppProfile to setOf(inputShortcutKey.id)),
            IFloatingButtonShortcutPinSourceImpl(floatingButtonSettingsDao = database.getFloatingButtonSettingsDao()).pinSets()
        )
    }

    @Test
    fun `clears a Restored Shortcut placeholder mark when the action changes away`() = databaseTest {
        database.getShortcutPlaceholderMarkDao().insertAll(
            listOf(ShortcutPlaceholderMark(key = inputShortcutKey.format()))
        )
        val repository: IFloatingButtonSettingsRepository = createRepository()
        repository.setAction(FloatingButtonActionSlot.Tap, inputShortcutAction)

        repository.setAction(FloatingButtonActionSlot.Tap, TapAction.OpenSearch)
        finishPendingWork()

        assertEquals(emptyList<String>(), database.getShortcutPlaceholderMarkDao().observeKeys().first())
    }

    @Test
    fun `keeps a Restored Shortcut placeholder mark while another place still holds it`() = databaseTest {
        database.getShortcutPlaceholderMarkDao().insertAll(
            listOf(ShortcutPlaceholderMark(key = inputShortcutKey.format()))
        )
        database.getPopupDao().insertItems(
            listOf(
                PopupItemRecord(
                    ownerKey = createApp().key,
                    itemKey = inputShortcutKey.format(),
                    position = 0
                )
            )
        )
        val repository: IFloatingButtonSettingsRepository = createRepository()
        repository.setAction(FloatingButtonActionSlot.Tap, inputShortcutAction)

        repository.setAction(FloatingButtonActionSlot.Tap, TapAction.OpenSearch)
        finishPendingWork()

        assertEquals(listOf(inputShortcutKey.format()), database.getShortcutPlaceholderMarkDao().observeKeys().first())
    }

    @Test
    fun `rolls back the Tap action when clearing its placeholder mark fails`() = databaseTest {
        val inputSettings: FloatingButtonSettings = createEnabledFloatingButtonSettings(key = inputShortcutKey.format())
        database.getFloatingButtonSettingsDao().upsert(inputSettings)
        database.getShortcutPlaceholderMarkDao().insertAll(listOf(ShortcutPlaceholderMark(key = inputShortcutKey.format())))
        val mockMarkDao: ShortcutPlaceholderMarkDao = object : ShortcutPlaceholderMarkDao by database.getShortcutPlaceholderMarkDao() {
            override suspend fun clearMarksWithoutStoredShortcuts(keys: List<String>) {
                error("Mark clear failed")
            }
        }
        val repository: IFloatingButtonSettingsRepository = createFloatingButtonSettingsRepository(
            floatingButtonSettingsDao = database.getFloatingButtonSettingsDao(),
            shortcutPlaceholderMarkDao = mockMarkDao,
            launchableRepository = createLaunchableRepositoryMock(launchables = listOf(createApp())),
            shortcutSource = createShortcutSourceMock(),
            scope = backgroundScope
        )

        val actualFailure: Result<Unit> = runCatching { repository.setAction(FloatingButtonActionSlot.Tap, TapAction.OpenSearch) }

        assertTrue(actualFailure.isFailure)
        assertEquals(
            inputSettings.copy(swipeUpAction = TapAction.SystemDefault),
            database.getFloatingButtonSettingsDao().getRow()
        )
    }

    @Test
    fun `reapplies pins when the caller is cancelled during the Tap action transaction`() = databaseTest {
        val inputSettings: FloatingButtonSettings = FloatingButtonSettings(enabled = true, tapAction = TapAction.OpenSearch)
        val inputPinCalls: MutableStateFlow<List<PinCall>> = MutableStateFlow(emptyList())
        val fakeDao: InMemoryFloatingButtonSettingsDao = InMemoryFloatingButtonSettingsDao(initial = inputSettings)
        val repository: IFloatingButtonSettingsRepository = createFloatingButtonSettingsRepository(
            floatingButtonSettingsDao = fakeDao,
            shortcutPlaceholderMarkDao = createShortcutPlaceholderMarkDaoMock(),
            launchableRepository = createLaunchableRepositoryMock(launchables = listOf(createApp())),
            shortcutSource = createShortcutSourceMock(pinCalls = inputPinCalls),
            scope = backgroundScope
        )
        finishPendingWork()
        inputPinCalls.value = emptyList()
        fakeDao.arm()

        val update: Job = backgroundScope.launch { repository.setAction(FloatingButtonActionSlot.Tap, inputShortcutAction) }
        fakeDao.awaitReadStarted()
        update.cancel()
        fakeDao.allowReadToContinue()
        update.join()
        finishPendingWork()

        assertEquals(createEnabledFloatingButtonSettings(key = inputShortcutKey.format()), fakeDao.getRow())
        val expectedPin: PinCall = inputShortcutKey.createPinCall(ids = setOf(inputShortcutKey.id))
        assertEquals(listOf(expectedPin), inputPinCalls.value)
    }

    @Test
    fun `keeps the stored action, marks and pins consistent when two updates interleave`() = databaseTest {
        val inputFirstKey: ShortcutKey = ShortcutKey(
            packageName = APP_PACKAGE_NAME,
            id = "first-shortcut",
            profile = inputProfile
        )
        val inputSecondProfile: UserHandle = createUserHandle(userId = PRIVATE_USER_ID)
        val inputSecondKey: ShortcutKey = ShortcutKey(
            packageName = "com.example.second",
            id = "second-shortcut",
            profile = inputSecondProfile
        )
        val inputSecondAppProfile: AppProfile = AppProfile(packageName = "com.example.second", profile = inputSecondProfile)
        val inputSettings: FloatingButtonSettings = createEnabledFloatingButtonSettings(key = inputShortcutKey.format())
        val inputMarks: MutableStateFlow<Set<String>> = MutableStateFlow(
            setOf(inputShortcutKey.format(), inputFirstKey.format())
        )
        val inputPinCalls: MutableStateFlow<List<PinCall>> = MutableStateFlow(emptyList())
        val fakeDao: InMemoryFloatingButtonSettingsDao = InMemoryFloatingButtonSettingsDao(initial = inputSettings)
        val repository: IFloatingButtonSettingsRepository = createFloatingButtonSettingsRepository(
            floatingButtonSettingsDao = fakeDao,
            shortcutPlaceholderMarkDao = createShortcutPlaceholderMarkDaoMock(keys = inputMarks),
            launchableRepository = createLaunchableRepositoryMock(launchables = listOf(createApp())),
            shortcutSource = createShortcutSourceMock(pinCalls = inputPinCalls),
            scope = backgroundScope
        )
        finishPendingWork()
        inputPinCalls.value = emptyList()
        fakeDao.arm()

        val firstUpdate: Job = backgroundScope.launch {
            repository.setAction(FloatingButtonActionSlot.Tap, TapAction.Launchable(key = inputFirstKey.format()))
        }
        fakeDao.awaitReadStarted()
        val secondUpdate: Job = backgroundScope.launch {
            repository.setAction(FloatingButtonActionSlot.Tap, TapAction.Launchable(key = inputSecondKey.format()))
        }
        runCurrent()
        fakeDao.allowReadToContinue()
        firstUpdate.join()
        secondUpdate.join()
        finishPendingWork()

        assertEquals(createEnabledFloatingButtonSettings(key = inputSecondKey.format()), fakeDao.getRow())
        assertEquals(emptySet<String>(), inputMarks.value)
        val actualPinnedIds: Map<AppProfile, Set<String>> = inputPinCalls.value
            .associate { call -> AppProfile(packageName = call.packageName, profile = call.profile) to call.ids }
            .filterValues { ids -> ids.isNotEmpty() }
        assertEquals(mapOf(inputSecondAppProfile to setOf(inputSecondKey.id)), actualPinnedIds)
    }

    @Test
    fun `persists the Swipe-up action and keeps the Tap action`() = databaseTest {
        val repository: IFloatingButtonSettingsRepository = createRepository()
        val inputTapAction: TapAction = TapAction.OpenSearch
        val inputSwipeUpAction: TapAction = TapAction.Launchable(key = "com.example.maps/.MainActivity_UserHandle{0}")

        repository.setEnabled(true)
        repository.setAction(FloatingButtonActionSlot.Tap, inputTapAction)
        repository.setAction(FloatingButtonActionSlot.SwipeUp, inputSwipeUpAction)

        val actualSettings: FloatingButtonSettings = repository.settings.first()
        assertEquals(
            FloatingButtonSettings(enabled = true, tapAction = inputTapAction, swipeUpAction = inputSwipeUpAction),
            actualSettings
        )
        assertEquals(actualSettings, database.getFloatingButtonSettingsDao().getRow())
    }

    @Test
    fun `stores None as Nothing for the Swipe-up action while keeping the Tap action`() = databaseTest {
        val repository: IFloatingButtonSettingsRepository = createRepository()
        repository.setEnabled(true)
        repository.setAction(FloatingButtonActionSlot.Tap, TapAction.OpenSearch)
        repository.setAction(FloatingButtonActionSlot.SwipeUp, TapAction.OpenAgenda)

        repository.setAction(FloatingButtonActionSlot.SwipeUp, TapAction.Nothing)

        assertEquals(
            FloatingButtonSettings(enabled = true, tapAction = TapAction.OpenSearch, swipeUpAction = TapAction.Nothing),
            repository.settings.first()
        )
    }

    @Test
    fun `clears only the Floating button action whose key is gone`() = databaseTest {
        for ((inputClearedSlot, inputKeptSlot) in TEST_FLOATING_BUTTON_ACTION_SLOT_PAIRS) {
            val repository: IFloatingButtonSettingsRepository = createRepository()
            repository.setEnabled(true)
            repository.setAction(inputClearedSlot, TapAction.Launchable(key = "gone"))
            repository.setAction(inputKeptSlot, TapAction.Launchable(key = "kept"))

            repository.clearActionTargets(keys = setOf("gone"))

            val actualSettings: FloatingButtonSettings = repository.settings.first()
            assertEquals(TapAction.SystemDefault, actualSettings.actionFor(slot = inputClearedSlot))
            assertEquals(TapAction.Launchable(key = "kept"), actualSettings.actionFor(slot = inputKeptSlot))
            assertTrue(actualSettings.enabled)
        }
    }

    @Test
    fun `clears both Floating button actions when both name the gone key`() = databaseTest {
        val repository: IFloatingButtonSettingsRepository = createRepository()
        val inputGoneAction: TapAction = TapAction.Launchable(key = "gone")
        repository.setEnabled(true)
        repository.setAction(FloatingButtonActionSlot.Tap, inputGoneAction)
        repository.setAction(FloatingButtonActionSlot.SwipeUp, inputGoneAction)

        repository.clearActionTargets(keys = setOf("gone"))

        assertEquals(
            FloatingButtonSettings(enabled = true, tapAction = TapAction.SystemDefault, swipeUpAction = TapAction.SystemDefault),
            repository.settings.first()
        )
    }

    @Test
    fun `pins a Shortcut chosen as the Swipe-up action`() = databaseTest {
        val pinCalls: MutableStateFlow<List<PinCall>> = MutableStateFlow(emptyList())
        val repository: IFloatingButtonSettingsRepository = createRepository(
            mockShortcutSource = createShortcutSourceMock(pinCalls = pinCalls)
        )
        finishPendingWork()

        repository.setAction(FloatingButtonActionSlot.SwipeUp, inputShortcutAction)
        finishPendingWork()

        pinCalls.awaitPin(inputShortcutKey.createPinCall(ids = setOf(inputShortcutKey.id)))
        assertEquals(listOf(inputShortcutKey.createPinCall(ids = setOf(inputShortcutKey.id))), pinCalls.value)
    }

    @Test
    fun `keeps a Shortcut pinned while the other Floating button action still names it`() = databaseTest {
        val pinCalls: MutableStateFlow<List<PinCall>> = MutableStateFlow(emptyList())
        val repository: IFloatingButtonSettingsRepository = createRepository(
            mockShortcutSource = createShortcutSourceMock(pinCalls = pinCalls)
        )
        repository.setAction(FloatingButtonActionSlot.Tap, inputShortcutAction)
        repository.setAction(FloatingButtonActionSlot.SwipeUp, inputShortcutAction)
        finishPendingWork()
        pinCalls.awaitPin(inputShortcutKey.createPinCall(ids = setOf(inputShortcutKey.id)))
        pinCalls.value = emptyList()

        repository.setAction(FloatingButtonActionSlot.Tap, TapAction.OpenSearch)
        finishPendingWork()

        pinCalls.awaitPin(inputShortcutKey.createPinCall(ids = setOf(inputShortcutKey.id)))
        assertEquals(listOf(inputShortcutKey.createPinCall(ids = setOf(inputShortcutKey.id))), pinCalls.value)
        assertEquals(
            mapOf(inputAppProfile to setOf(inputShortcutKey.id)),
            IFloatingButtonShortcutPinSourceImpl(floatingButtonSettingsDao = database.getFloatingButtonSettingsDao()).pinSets()
        )
    }

    @Test
    fun `keeps a Restored Shortcut placeholder mark while the Swipe-up action still names it`() = databaseTest {
        database.getShortcutPlaceholderMarkDao().insertAll(
            listOf(ShortcutPlaceholderMark(key = inputShortcutKey.format()))
        )
        val repository: IFloatingButtonSettingsRepository = createRepository()
        repository.setAction(FloatingButtonActionSlot.Tap, inputShortcutAction)
        repository.setAction(FloatingButtonActionSlot.SwipeUp, inputShortcutAction)

        repository.setAction(FloatingButtonActionSlot.Tap, TapAction.OpenSearch)
        finishPendingWork()

        assertEquals(listOf(inputShortcutKey.format()), database.getShortcutPlaceholderMarkDao().observeKeys().first())

        repository.setAction(FloatingButtonActionSlot.SwipeUp, TapAction.OpenSearch)
        finishPendingWork()

        assertEquals(emptyList<String>(), database.getShortcutPlaceholderMarkDao().observeKeys().first())
    }

    @Test
    fun `clears the Swipe-up action's Restore placeholder mark when no other place holds it`() = databaseTest {
        database.getShortcutPlaceholderMarkDao().insertAll(
            listOf(ShortcutPlaceholderMark(key = inputShortcutKey.format()))
        )
        val repository: IFloatingButtonSettingsRepository = createRepository()
        repository.setAction(FloatingButtonActionSlot.SwipeUp, inputShortcutAction)

        repository.setAction(FloatingButtonActionSlot.SwipeUp, TapAction.Nothing)
        finishPendingWork()

        assertEquals(emptyList<String>(), database.getShortcutPlaceholderMarkDao().observeKeys().first())
    }

    @Test
    fun `keeps the Swipe-up Shortcut pinned while the button is off`() = databaseTest {
        val repository: IFloatingButtonSettingsRepository = createRepository()
        repository.setAction(FloatingButtonActionSlot.SwipeUp, inputShortcutAction)
        repository.setEnabled(false)
        finishPendingWork()

        assertEquals(
            mapOf(inputAppProfile to setOf(inputShortcutKey.id)),
            IFloatingButtonShortcutPinSourceImpl(floatingButtonSettingsDao = database.getFloatingButtonSettingsDao()).pinSets()
        )
    }

    private fun TestScope.createRepository(
        mockShortcutSource: IShortcutSource = createShortcutSourceMock(),
        extraPinSources: List<IShortcutPinSource> = emptyList()
    ): IFloatingButtonSettingsRepository = createFloatingButtonSettingsRepository(
        floatingButtonSettingsDao = database.getFloatingButtonSettingsDao(),
        shortcutPlaceholderMarkDao = database.getShortcutPlaceholderMarkDao(),
        launchableRepository = createLaunchableRepositoryMock(launchables = listOf(createApp())),
        shortcutSource = mockShortcutSource,
        scope = backgroundScope,
        extraPinSources = extraPinSources
    )
}

private class InMemoryFloatingButtonSettingsDao(initial: FloatingButtonSettings) : FloatingButtonSettingsDao() {
    private val transactionMutex: Mutex = Mutex()
    private var storedRow: FloatingButtonSettings = initial
    private val readStarted: CompletableDeferred<Unit> = CompletableDeferred()
    private val continueRead: CompletableDeferred<Unit> = CompletableDeferred()
    private var isArmed: Boolean = false
    private var hasPaused: Boolean = false

    fun arm() {
        isArmed = true
    }

    suspend fun awaitReadStarted() = readStarted.await()

    fun allowReadToContinue() {
        continueRead.complete(Unit)
    }

    override fun observeRow(): Flow<FloatingButtonSettings?> = MutableStateFlow(storedRow)

    override suspend fun getRow(): FloatingButtonSettings? {
        val row: FloatingButtonSettings = storedRow
        if (isArmed && !hasPaused) {
            hasPaused = true
            readStarted.complete(Unit)
            continueRead.await()
        }
        return row
    }

    override suspend fun upsert(row: FloatingButtonSettings) {
        storedRow = row
    }

    override suspend fun <T> inTransaction(block: suspend () -> T): T = transactionMutex.withLock {
        val result: T = withContext(NonCancellable) { block() }
        currentCoroutineContext().ensureActive()
        result
    }
}
