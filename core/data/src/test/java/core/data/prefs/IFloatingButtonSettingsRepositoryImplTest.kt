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
        repository.setTapAction(inputAction)

        val actualSettings: FloatingButtonSettings = repository.settings.first()
        assertEquals(FloatingButtonSettings(enabled = true, tapAction = inputAction), actualSettings)
        assertEquals(actualSettings, database.getFloatingButtonSettingsDao().getRow())
    }

    @Test
    fun `persists every Floating button fixed choice through the stored row`() = databaseTest {
        val repository: IFloatingButtonSettingsRepository = createRepository()
        val inputActions: List<TapAction> = TEST_FLOATING_BUTTON_FIXED_CHOICES

        inputActions.forEach { inputAction ->
            repository.setTapAction(inputAction)

            val actualSettings: FloatingButtonSettings = repository.settings.first()
            assertEquals(FloatingButtonSettings(tapAction = inputAction), actualSettings)
            assertEquals(actualSettings, database.getFloatingButtonSettingsDao().getRow())
        }
    }

    @Test
    fun `turning the button off keeps its Tap action`() = databaseTest {
        val repository: IFloatingButtonSettingsRepository = createRepository()
        val inputAction: TapAction = TapAction.Launchable(key = "com.example.maps/.MainActivity_UserHandle{0}")
        repository.setTapAction(inputAction)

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

        repository.setTapAction(inputShortcutAction)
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
        repository.setTapAction(inputShortcutAction)
        finishPendingWork()
        pinCalls.awaitPin(inputShortcutKey.createPinCall(ids = setOf(inputShortcutKey.id)))
        pinCalls.value = emptyList()

        repository.setTapAction(TapAction.Launchable(key = inputOtherKey.format()))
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
        repository.setTapAction(inputShortcutAction)
        finishPendingWork()
        pinCalls.awaitPin(inputShortcutKey.createPinCall(ids = setOf(inputShortcutKey.id)))
        pinCalls.value = emptyList()

        repository.setTapAction(TapAction.OpenSearch)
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
        repository.setTapAction(inputShortcutAction)
        finishPendingWork()
        pinCalls.awaitPin(inputShortcutKey.createPinCall(ids = setOf(inputShortcutKey.id)))
        pinCalls.value = emptyList()

        repository.setTapAction(TapAction.OpenSearch)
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
        repository.setTapAction(inputShortcutAction)
        finishPendingWork()
        pinCalls.value = emptyList()

        repository.setTapAction(TapAction.OpenSearch)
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
        repository.setTapAction(inputShortcutAction)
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
        repository.setTapAction(inputShortcutAction)

        repository.setTapAction(TapAction.OpenSearch)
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
        repository.setTapAction(inputShortcutAction)

        repository.setTapAction(TapAction.OpenSearch)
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

        val actualFailure: Result<Unit> = runCatching { repository.setTapAction(TapAction.OpenSearch) }

        assertTrue(actualFailure.isFailure)
        assertEquals(inputSettings, database.getFloatingButtonSettingsDao().getRow())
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

        val update: Job = backgroundScope.launch { repository.setTapAction(inputShortcutAction) }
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
            repository.setTapAction(TapAction.Launchable(key = inputFirstKey.format()))
        }
        fakeDao.awaitReadStarted()
        val secondUpdate: Job = backgroundScope.launch {
            repository.setTapAction(TapAction.Launchable(key = inputSecondKey.format()))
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
