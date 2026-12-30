package core.data.cleanup

import core.data.apps.model.App
import core.data.folders.Folder
import core.data.launchables.ILaunchableRepository
import core.data.launchables.LaunchableReadiness
import core.data.launchables.LaunchableState
import core.data.launchables.model.Launchable
import core.data.prefs.FloatingButtonSettings
import core.data.prefs.IFloatingButtonSettingsRepository
import core.data.prefs.TapAction
import core.data.prefs.withAction
import core.data.profiles.ProfileInfo
import core.data.profiles.ProfileKind
import core.data.profiles.toProfileToken
import core.data.search.IStoppedSuggestionRepository
import core.data.search.IStoppedSuggestionRepositoryImpl
import core.data.shortcuts.IShortcutSource
import core.data.shortcuts.ShortcutKey
import core.data.shortcuts.ShortcutLaunchable
import core.data.shortcuts.ShortcutResolution
import core.data.testing.FIRST_SHORTCUT_ID
import core.data.testing.InMemoryDatabaseTest
import core.data.testing.PERSONAL_USER_ID
import core.data.testing.PRIVATE_USER_ID
import core.data.testing.PinCall
import core.data.testing.StaleKeyCleanupOutcome
import core.data.testing.TEST_FLOATING_BUTTON_ACTION_SLOT_PAIRS
import core.data.testing.TEST_FLOATING_BUTTON_FIXED_CHOICES
import core.data.testing.afterActivityAliasSwap
import core.data.testing.awaitPin
import core.data.testing.createApp
import core.data.testing.createEnabledFloatingButtonSettings
import core.data.testing.createFloatingButtonSettingsRepository
import core.data.testing.createLaunchableRepositoryMock
import core.data.testing.createLoadedLaunchableState
import core.data.testing.createPrivateApp
import core.data.testing.createProfileInfo
import core.data.testing.createRailLaunchable
import core.data.testing.createShortcut
import core.data.testing.createShortcutPlaceholderMarkDaoMock
import core.data.testing.createShortcutSourceMock
import core.data.testing.createStaleKeyCleanup
import core.data.testing.createUserHandle
import core.data.testing.finishPendingWork
import core.data.testing.staleKeyCleanupOutcome
import io.mockk.clearMocks
import io.mockk.verify
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class IStaleKeyCleanupImplTest : InMemoryDatabaseTest() {
    @Test
    fun `does not delete anything before the Launchables load`() = runTest {
        val mockClassifier: FakeClassifier = FakeClassifier()
        val mockRow: RecordingRow = RecordingRow(keys = MutableStateFlow(setOf("key")))
        IStaleKeyCleanupImpl(classifier = mockClassifier, scope = backgroundScope).register(mockRow)
        finishPendingWork()

        assertTrue(mockRow.deletedKeys.isEmpty())

        mockClassifier.states.value = mapOf("key" to StoredKeyState.Stale)
        finishPendingWork()

        assertEquals(listOf(setOf("key")), mockRow.deletedKeys)
    }

    @Test
    fun `keeps present, kept and unresolved keys`() = runTest {
        val mockClassifier: FakeClassifier = FakeClassifier(
            states = MutableStateFlow(
                mapOf(
                    "present" to StoredKeyState.Present(launchable = createRailLaunchable(name = "Present")),
                    "kept" to StoredKeyState.Kept,
                    "unresolved" to StoredKeyState.Unresolved
                )
            )
        )
        val mockRow: RecordingRow = RecordingRow(keys = MutableStateFlow(setOf("present", "kept", "unresolved")))
        IStaleKeyCleanupImpl(classifier = mockClassifier, scope = backgroundScope).register(mockRow)
        finishPendingWork()

        assertTrue(mockRow.deletedKeys.isEmpty())
    }

    @Test
    fun `deletes only the stale keys`() = runTest {
        val mockClassifier: FakeClassifier = FakeClassifier(
            states = MutableStateFlow(
                mapOf(
                    "present" to StoredKeyState.Present(launchable = createRailLaunchable(name = "Present")),
                    "kept" to StoredKeyState.Kept,
                    "unresolved" to StoredKeyState.Unresolved,
                    "stale" to StoredKeyState.Stale
                )
            )
        )
        val mockRow: RecordingRow = RecordingRow(keys = MutableStateFlow(setOf("present", "kept", "unresolved", "stale")))
        IStaleKeyCleanupImpl(classifier = mockClassifier, scope = backgroundScope).register(mockRow)
        finishPendingWork()

        assertEquals(listOf(setOf("stale")), mockRow.deletedKeys)
    }

    @Test
    fun `keeps deleting the other rows after one delete fails`() = runTest {
        val mockClassifier: FakeClassifier = FakeClassifier(states = MutableStateFlow(mapOf("stale" to StoredKeyState.Stale)))
        val mockFailingRow: RecordingRow = RecordingRow(
            keys = MutableStateFlow(setOf("stale")),
            onDelete = { throw IllegalStateException("Could not delete") }
        )
        val mockRemainingRow: RecordingRow = RecordingRow(keys = MutableStateFlow(setOf("stale")))
        val cleanup: IStaleKeyCleanup = IStaleKeyCleanupImpl(classifier = mockClassifier, scope = backgroundScope)
        cleanup.register(mockFailingRow)
        cleanup.register(mockRemainingRow)
        finishPendingWork()

        assertEquals(listOf(setOf("stale")), mockRemainingRow.deletedKeys)
    }

    @Test
    fun `cancellation stops the cleanup job`() = runTest {
        val mockClassifier: FakeClassifier = FakeClassifier(states = MutableStateFlow(mapOf("key" to StoredKeyState.Stale)))
        val mockRow: RecordingRow = RecordingRow(
            keys = MutableStateFlow(setOf("key")),
            onDelete = { throw CancellationException("Cancelled") }
        )
        IStaleKeyCleanupImpl(classifier = mockClassifier, scope = backgroundScope).register(mockRow)
        finishPendingWork()

        mockClassifier.states.value = null
        finishPendingWork()
        mockClassifier.states.value = mapOf("key" to StoredKeyState.Stale)
        finishPendingWork()

        assertEquals(1, mockRow.deletedKeys.size)
    }

    @Test
    fun `maps and clears the Floating button Tap action through Room`() = databaseTest {
        database.getFloatingButtonSettingsDao().upsert(
            createEnabledFloatingButtonSettings(key = "gone")
        )
        val row = FloatingButtonActionCleanupRow(floatingButtonSettingsRepository = createFloatingButtonRepository())

        assertEquals(setOf("gone"), row.keys.first())
        row.delete(setOf("gone"))

        assertEquals(
            FloatingButtonSettings(enabled = true, tapAction = TapAction.SystemDefault, swipeUpAction = TapAction.SystemDefault),
            database.getFloatingButtonSettingsDao().getRow()
        )
    }

    @Test
    fun `clears only the stale Floating button action and keeps the other`() = databaseTest {
        val inputPresentApp: App = createApp(packageName = "com.example.present")
        val inputStaleAction: TapAction = TapAction.Launchable(key = "com.example.gone/.MainActivity_UserHandle{0}")
        val inputKeptAction: TapAction = TapAction.Launchable(key = inputPresentApp.key)
        for ((inputStaleSlot, inputKeptSlot) in TEST_FLOATING_BUTTON_ACTION_SLOT_PAIRS) {
            val inputSettings: FloatingButtonSettings = FloatingButtonSettings(enabled = true)
                .withAction(slot = inputStaleSlot, action = inputStaleAction)
                .withAction(slot = inputKeptSlot, action = inputKeptAction)
            database.getFloatingButtonSettingsDao().upsert(inputSettings)
            createStaleKeyCleanup(
                launchableRepository = createLaunchableRepositoryMock(
                    state = MutableStateFlow(createLoadedLaunchableState(launchables = listOf(inputPresentApp)))
                ),
                shortcutSource = createShortcutSourceMock(),
                rows = listOf(FloatingButtonActionCleanupRow(floatingButtonSettingsRepository = createFloatingButtonRepository())),
                scope = backgroundScope
            )
            finishPendingWork()

            assertEquals(
                FloatingButtonSettings(enabled = true)
                    .withAction(slot = inputStaleSlot, action = TapAction.SystemDefault)
                    .withAction(slot = inputKeptSlot, action = inputKeptAction),
                database.getFloatingButtonSettingsDao().getRow()
            )
        }
    }

    @Test
    fun `clears both Floating button actions when both name the stale key`() = databaseTest {
        val inputStaleAction: TapAction = TapAction.Launchable(key = "com.example.gone/.MainActivity_UserHandle{0}")
        database.getFloatingButtonSettingsDao().upsert(
            FloatingButtonSettings(enabled = true, tapAction = inputStaleAction, swipeUpAction = inputStaleAction)
        )
        createStaleKeyCleanup(
            launchableRepository = createLaunchableRepositoryMock(
                state = MutableStateFlow(createLoadedLaunchableState(launchables = listOf(createApp(packageName = "com.example.present"))))
            ),
            shortcutSource = createShortcutSourceMock(),
            rows = listOf(FloatingButtonActionCleanupRow(floatingButtonSettingsRepository = createFloatingButtonRepository())),
            scope = backgroundScope
        )
        finishPendingWork()

        assertEquals(
            FloatingButtonSettings(enabled = true, tapAction = TapAction.SystemDefault, swipeUpAction = TapAction.SystemDefault),
            database.getFloatingButtonSettingsDao().getRow()
        )
    }

    @Test
    fun `treats a Floating button Tap action to a Rail Launchable as stale`() = databaseTest {
        val row = FloatingButtonActionCleanupRow(floatingButtonSettingsRepository = createFloatingButtonRepository())

        assertFalse(row.isStale(StoredKeyState.Present(launchable = Folder(folderId = 1L))))
        assertTrue(row.isStale(StoredKeyState.Present(launchable = createRailLaunchable(name = "Settings"))))
        assertFalse(row.isStale(StoredKeyState.Present(launchable = createApp())))
        assertFalse(row.isStale(StoredKeyState.Present(launchable = createShortcut(packageName = "com.example.messages"))))
        assertTrue(row.isStale(StoredKeyState.Stale))
    }

    @Test
    fun `keeps a Floating button Folder action while the Folder loads or exists and clears it once deleted`() = databaseTest {
        val inputFolder: Folder = Folder(folderId = 1L, name = "Work")
        val inputSettings: FloatingButtonSettings = createEnabledFloatingButtonSettings(key = inputFolder.key)
            .copy(swipeUpAction = TapAction.SystemDefault)
        database.getFloatingButtonSettingsDao().upsert(inputSettings)
        val inputLaunchableState: MutableStateFlow<LaunchableState> = MutableStateFlow(
            createLoadedLaunchableState(launchables = emptyList(), readiness = LaunchableReadiness.Loading)
        )
        val mockLaunchableRepository: ILaunchableRepository = createLaunchableRepositoryMock(inputLaunchableState)
        createStaleKeyCleanup(
            launchableRepository = mockLaunchableRepository,
            shortcutSource = createShortcutSourceMock(),
            rows = listOf(FloatingButtonActionCleanupRow(floatingButtonSettingsRepository = createFloatingButtonRepository())),
            scope = backgroundScope
        )

        finishPendingWork()
        assertEquals(inputSettings, database.getFloatingButtonSettingsDao().getRow())

        inputLaunchableState.value = createLoadedLaunchableState(launchables = emptyList(), folders = listOf(inputFolder))
        finishPendingWork()
        assertEquals(inputSettings, database.getFloatingButtonSettingsDao().getRow())

        inputLaunchableState.value = createLoadedLaunchableState(launchables = emptyList())
        finishPendingWork()
        assertEquals(
            FloatingButtonSettings(enabled = true, tapAction = TapAction.SystemDefault, swipeUpAction = TapAction.SystemDefault),
            database.getFloatingButtonSettingsDao().getRow()
        )
    }

    @Test
    fun `leaves Floating button fixed choices alone`() = databaseTest {
        val inputActions: List<TapAction> = TEST_FLOATING_BUTTON_FIXED_CHOICES

        for (inputAction in inputActions) {
            val inputSettings: FloatingButtonSettings = FloatingButtonSettings(
                enabled = true,
                tapAction = inputAction,
                swipeUpAction = inputAction
            )
            database.getFloatingButtonSettingsDao().upsert(inputSettings)
            val row: FloatingButtonActionCleanupRow =
                FloatingButtonActionCleanupRow(floatingButtonSettingsRepository = createFloatingButtonRepository())
            assertEquals(emptySet<String>(), row.keys.first())

            row.delete(setOf("anything"))

            assertEquals(inputSettings, database.getFloatingButtonSettingsDao().getRow())
        }
    }

    @Test
    fun `removes a stale Floating button Tap action and leaves the button on`() = databaseTest {
        val inputStaleAction: TapAction = TapAction.Launchable(key = "com.example.gone/.MainActivity_UserHandle{0}")
        database.getFloatingButtonSettingsDao().upsert(
            FloatingButtonSettings(enabled = true, tapAction = inputStaleAction)
        )
        val mockLaunchableRepository: ILaunchableRepository = createLaunchableRepositoryMock(
            state = MutableStateFlow(
                createLoadedLaunchableState(launchables = listOf(createApp(packageName = "com.example.present")))
            )
        )
        createStaleKeyCleanup(
            launchableRepository = mockLaunchableRepository,
            shortcutSource = createShortcutSourceMock(),
            rows = listOf(FloatingButtonActionCleanupRow(floatingButtonSettingsRepository = createFloatingButtonRepository())),
            scope = backgroundScope
        )
        finishPendingWork()

        val actualSettings: FloatingButtonSettings? = database.getFloatingButtonSettingsDao().getRow()
        assertEquals(
            FloatingButtonSettings(enabled = true, tapAction = TapAction.SystemDefault, swipeUpAction = TapAction.SystemDefault),
            actualSettings
        )
    }

    @Test
    fun `keeps a Floating button Tap action to a Kept key`() = databaseTest {
        val inputPrivateApp: App = createPrivateApp()
        val inputKeptAction: TapAction = TapAction.Launchable(key = inputPrivateApp.key)
        database.getFloatingButtonSettingsDao().upsert(
            FloatingButtonSettings(enabled = true, tapAction = inputKeptAction)
        )
        val mockLaunchableRepository: ILaunchableRepository = createLaunchableRepositoryMock(
            state = MutableStateFlow(
                createLoadedLaunchableState(
                    launchables = emptyList(),
                    keptKeys = setOf(inputPrivateApp.profile.toProfileToken())
                )
            )
        )
        createStaleKeyCleanup(
            launchableRepository = mockLaunchableRepository,
            shortcutSource = createShortcutSourceMock(),
            rows = listOf(FloatingButtonActionCleanupRow(floatingButtonSettingsRepository = createFloatingButtonRepository())),
            scope = backgroundScope
        )
        finishPendingWork()

        val actualSettings: FloatingButtonSettings? = database.getFloatingButtonSettingsDao().getRow()
        assertEquals(
            FloatingButtonSettings(enabled = true, tapAction = inputKeptAction, swipeUpAction = TapAction.SystemDefault),
            actualSettings
        )
    }

    @Test
    fun `removes a stale Floating button Shortcut action and leaves the button as a placeholder`() = databaseTest {
        val inputShortcutKey: ShortcutKey = ShortcutKey(
            packageName = "com.example.messages",
            id = FIRST_SHORTCUT_ID,
            profile = createUserHandle(userId = PERSONAL_USER_ID)
        )
        database.getFloatingButtonSettingsDao().upsert(
            createEnabledFloatingButtonSettings(key = inputShortcutKey.format())
        )
        val inputLaunchableState: MutableStateFlow<LaunchableState> = MutableStateFlow(
            createLoadedLaunchableState(launchables = listOf(createApp(packageName = "com.example.messages")))
        )
        val pinCalls: MutableStateFlow<List<PinCall>> = MutableStateFlow(emptyList())
        val mockShortcutSource: IShortcutSource = createShortcutSourceMock(
            resolution = MutableStateFlow(ShortcutResolution(goneKeys = setOf(inputShortcutKey))),
            pinCalls = pinCalls
        )
        val mockLaunchableRepository: ILaunchableRepository = createLaunchableRepositoryMock(inputLaunchableState)
        val repository: IFloatingButtonSettingsRepository = createFloatingButtonSettingsRepository(
            floatingButtonSettingsDao = database.getFloatingButtonSettingsDao(),
            shortcutPlaceholderMarkDao = database.getShortcutPlaceholderMarkDao(),
            launchableRepository = mockLaunchableRepository,
            shortcutSource = mockShortcutSource,
            scope = backgroundScope
        )
        createStaleKeyCleanup(
            launchableRepository = mockLaunchableRepository,
            shortcutSource = mockShortcutSource,
            rows = listOf(FloatingButtonActionCleanupRow(floatingButtonSettingsRepository = repository)),
            scope = backgroundScope
        )
        finishPendingWork()

        val actualSettings: FloatingButtonSettings? = database.getFloatingButtonSettingsDao().getRow()
        assertEquals(
            FloatingButtonSettings(enabled = true, tapAction = TapAction.SystemDefault, swipeUpAction = TapAction.SystemDefault),
            actualSettings
        )
        pinCalls.awaitPin(
            PinCall(
                packageName = inputShortcutKey.packageName,
                profile = inputShortcutKey.profile,
                ids = emptySet()
            )
        )
    }

    @Test
    fun `keeps a Floating button Shortcut action that is disabled`() = databaseTest {
        val inputShortcutKey: ShortcutKey = ShortcutKey(
            packageName = "com.example.messages",
            id = FIRST_SHORTCUT_ID,
            profile = createUserHandle(userId = PERSONAL_USER_ID)
        )
        val inputDisabledShortcut: ShortcutLaunchable = createShortcut(
            packageName = inputShortcutKey.packageName,
            profile = inputShortcutKey.profile,
            longLabel = "New message",
            isEnabled = false
        )
        val inputAction: TapAction = TapAction.Launchable(key = inputShortcutKey.format())
        val inputSettings: FloatingButtonSettings = FloatingButtonSettings(
            enabled = true,
            tapAction = inputAction,
            swipeUpAction = TapAction.SystemDefault
        )
        database.getFloatingButtonSettingsDao().upsert(inputSettings)
        val mockShortcutSource: IShortcutSource = createShortcutSourceMock(
            resolution = MutableStateFlow(ShortcutResolution(shortcuts = mapOf(inputShortcutKey to inputDisabledShortcut)))
        )
        createStaleKeyCleanup(
            launchableRepository = createLaunchableRepositoryMock(),
            shortcutSource = mockShortcutSource,
            rows = listOf(FloatingButtonActionCleanupRow(floatingButtonSettingsRepository = createFloatingButtonRepository())),
            scope = backgroundScope
        )
        finishPendingWork()

        assertEquals(inputSettings, database.getFloatingButtonSettingsDao().getRow())
    }

    @Test
    fun `keeps a Floating button Shortcut action that is Kept or unresolved`() = databaseTest {
        val inputPrivateProfile = createPrivateProfile()
        val inputKeptShortcutKey: ShortcutKey = ShortcutKey(
            packageName = "com.example.private",
            id = FIRST_SHORTCUT_ID,
            profile = inputPrivateProfile.user
        )
        val inputUnresolvedShortcutKey: ShortcutKey = ShortcutKey(
            packageName = "com.example.messages",
            id = FIRST_SHORTCUT_ID,
            profile = createUserHandle(userId = PERSONAL_USER_ID)
        )
        val inputLaunchableState: MutableStateFlow<LaunchableState> = MutableStateFlow(
            createLoadedLaunchableState(
                launchables = listOf(createApp(packageName = "com.example.messages")),
                keptKeys = setOf(inputPrivateProfile.user.toProfileToken())
            )
        )
        val mockLaunchableRepository: ILaunchableRepository = createLaunchableRepositoryMock(inputLaunchableState)
        for (inputKey in listOf(inputKeptShortcutKey, inputUnresolvedShortcutKey)) {
            val inputAction: TapAction = TapAction.Launchable(key = inputKey.format())
            val inputSettings: FloatingButtonSettings = FloatingButtonSettings(
                enabled = true,
                tapAction = inputAction,
                swipeUpAction = TapAction.SystemDefault
            )
            database.getFloatingButtonSettingsDao().upsert(inputSettings)
            createStaleKeyCleanup(
                launchableRepository = mockLaunchableRepository,
                shortcutSource = createShortcutSourceMock(),
                rows = listOf(
                    FloatingButtonActionCleanupRow(floatingButtonSettingsRepository = createFloatingButtonRepository())
                ),
                scope = backgroundScope
            )
            finishPendingWork()

            assertEquals(inputSettings, database.getFloatingButtonSettingsDao().getRow())
        }
    }

    @Test
    fun `does not resubscribe Shortcut resolution when a non-Shortcut key is added`() = runTest {
        val inputPresent: Launchable = createRailLaunchable(name = "Present")
        val inputStale: Launchable = createRailLaunchable(name = "Stale")
        val inputKeys: MutableStateFlow<Set<String>> = MutableStateFlow(setOf(inputPresent.key))
        val mockShortcutSource: IShortcutSource = createShortcutSourceMock()
        val classifier: IStoredKeyClassifier = IStoredKeyClassifierImpl(
            launchableRepository = createLaunchableRepositoryMock(
                MutableStateFlow(createLoadedLaunchableState(launchables = listOf(inputPresent)))
            ),
            shortcutSource = mockShortcutSource,
            shortcutPlaceholderMarkDao = createShortcutPlaceholderMarkDaoMock()
        )
        val mockRow: RecordingRow = RecordingRow(keys = inputKeys)
        IStaleKeyCleanupImpl(classifier = classifier, scope = backgroundScope).register(mockRow)
        finishPendingWork()
        clearMocks(mockShortcutSource, answers = false)

        inputKeys.value = setOf(inputPresent.key, inputStale.key)
        finishPendingWork()

        verify(exactly = 0) { mockShortcutSource.resolve(any()) }
        assertEquals(listOf(setOf(inputStale.key)), mockRow.deletedKeys)
    }

    @Test
    fun `removes stopped suggestions for gone Launchables and keeps present and Kept keys`() = databaseTest {
        val repository: IStoppedSuggestionRepository = IStoppedSuggestionRepositoryImpl(
            stoppedSuggestionDao = database.getStoppedSuggestionDao(),
            dispatcher = databaseDispatcher
        )

        val actualOutcome: StaleKeyCleanupOutcome = staleKeyCleanupOutcome(
            record = { key -> repository.stop(key = key) },
            storedKeys = { repository.keys.first() },
            cleanupRow = stoppedSuggestionCleanupRow(stoppedSuggestionDao = database.getStoppedSuggestionDao())
        )

        assertEquals(setOf(actualOutcome.presentKey, actualOutcome.keptKey), actualOutcome.survivingKeys)
    }

    @Test
    fun `keeps a row stored under a key that resolves by activity swap`() = runTest {
        val inputOriginalApp: App = createApp(packageName = "com.example.app")
        val inputRemainingApp: App = inputOriginalApp.afterActivityAliasSwap()
        val mockClassifier: IStoredKeyClassifier = IStoredKeyClassifierImpl(
            launchableRepository = createLaunchableRepositoryMock(
                MutableStateFlow(createLoadedLaunchableState(launchables = listOf(inputRemainingApp)))
            ),
            shortcutSource = createShortcutSourceMock(),
            shortcutPlaceholderMarkDao = createShortcutPlaceholderMarkDaoMock()
        )
        val mockRow: RecordingRow = RecordingRow(keys = MutableStateFlow(setOf(inputOriginalApp.key)))
        IStaleKeyCleanupImpl(classifier = mockClassifier, scope = backgroundScope).register(mockRow)
        finishPendingWork()

        assertTrue(mockRow.deletedKeys.isEmpty())
    }

    @Test
    fun `runs the cleanup once with several collectors`() = runTest {
        val inputKey = ShortcutKey(
            packageName = "com.example.app",
            id = FIRST_SHORTCUT_ID,
            profile = createUserHandle(userId = PERSONAL_USER_ID)
        )
        val mockResolution: MutableStateFlow<ShortcutResolution> = MutableStateFlow(ShortcutResolution())
        val classifier: IStoredKeyClassifier = IStoredKeyClassifierImpl(
            launchableRepository = createLaunchableRepositoryMock(
                MutableStateFlow(createLoadedLaunchableState(launchables = listOf(createApp(packageName = "com.example.app"))))
            ),
            shortcutSource = createShortcutSourceMock(resolution = mockResolution),
            shortcutPlaceholderMarkDao = createShortcutPlaceholderMarkDaoMock()
        )
        val mockRow: RecordingRow = RecordingRow(keys = MutableStateFlow(setOf(inputKey.format())))
        backgroundScope.launch { classifier.observe(mockRow.keys).collect() }
        backgroundScope.launch { classifier.observe(mockRow.keys).collect() }
        IStaleKeyCleanupImpl(classifier = classifier, scope = backgroundScope).register(mockRow)
        mockResolution.value = ShortcutResolution(goneKeys = setOf(inputKey))
        finishPendingWork()

        assertEquals(listOf(setOf(inputKey.format())), mockRow.deletedKeys)
    }

    private fun TestScope.createFloatingButtonRepository(): IFloatingButtonSettingsRepository = createFloatingButtonSettingsRepository(
        floatingButtonSettingsDao = database.getFloatingButtonSettingsDao(),
        shortcutPlaceholderMarkDao = database.getShortcutPlaceholderMarkDao(),
        launchableRepository = createLaunchableRepositoryMock(),
        shortcutSource = createShortcutSourceMock(),
        scope = backgroundScope
    )

    private fun createPrivateProfile(): ProfileInfo = createProfileInfo(userId = PRIVATE_USER_ID, kind = ProfileKind.Private)
}

private class FakeClassifier(val states: MutableStateFlow<Map<String, StoredKeyState>?> = MutableStateFlow(null)) : IStoredKeyClassifier {
    override fun observe(keys: Flow<Set<String>>): Flow<Map<String, StoredKeyState>?> = states
}

private class RecordingRow(override val keys: Flow<Set<String>>, private val onDelete: suspend (Set<String>) -> Unit = {}) : IStaleKeyRow {
    val deletedKeys: MutableList<Set<String>> = mutableListOf()

    override suspend fun delete(keys: Set<String>) {
        deletedKeys += keys
        onDelete(keys)
    }
}
