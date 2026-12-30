package core.data.shortcuts

import android.os.UserHandle
import core.data.apps.model.App
import core.data.cleanup.HeaderTapTargetCleanupRow
import core.data.cleanup.favoriteCleanupRow
import core.data.cleanup.standaloneShortcutCleanupRow
import core.data.favorites.FavoriteRecord
import core.data.folders.Folder
import core.data.icons.model.CustomIcon
import core.data.icons.model.SYSTEM_ICON_PACK_KEY
import core.data.launchables.ILaunchableRepository
import core.data.launchables.LaunchableState
import core.data.popups.IPopupRepository
import core.data.popups.PopupItemRecord
import core.data.prefs.FloatingButtonSettings
import core.data.prefs.HeaderSettings
import core.data.prefs.IPreferencesRepository
import core.data.prefs.TapAction
import core.data.profiles.IProfileSource
import core.data.profiles.ProfileKind
import core.data.profiles.toProfileToken
import core.data.room.dao.StandaloneShortcutDao
import core.data.shortcuts.ShortcutPlaceholderMark
import core.data.testing.FIRST_SHORTCUT_ID
import core.data.testing.InMemoryDatabaseTest
import core.data.testing.MISSING_WORK_USER_ID
import core.data.testing.PERSONAL_USER_ID
import core.data.testing.PRIVATE_PACKAGE_NAME
import core.data.testing.PRIVATE_USER_ID
import core.data.testing.PinCall
import core.data.testing.SECOND_SHORTCUT_ID
import core.data.testing.TEST_CUSTOM_ICON_DRAWABLE_NAME
import core.data.testing.TEST_ICON_PACK_PACKAGE
import core.data.testing.awaitPin
import core.data.testing.createApp
import core.data.testing.createAppWidgetHostMock
import core.data.testing.createEnabledFloatingButtonSettings
import core.data.testing.createLaunchableRepositoryMock
import core.data.testing.createLoadedLaunchableState
import core.data.testing.createPinCall
import core.data.testing.createPopupRepository
import core.data.testing.createPrivateSpaceStatusMock
import core.data.testing.createProfileInfo
import core.data.testing.createProfileSourceMock
import core.data.testing.createShortcut
import core.data.testing.createShortcutPinCoordinator
import core.data.testing.createShortcutSourceMock
import core.data.testing.createStaleKeyCleanup
import core.data.testing.createStandaloneShortcutRepository
import core.data.testing.createUserHandle
import core.data.testing.createWidgetAreaRepositoryMock
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val APP_PACKAGE_NAME: String = "com.example.app"
private val inputOwner: App = createApp()
private val inputProfile: UserHandle = createUserHandle(userId = PERSONAL_USER_ID)

@OptIn(ExperimentalCoroutinesApi::class)
class IStandaloneShortcutRepositoryImplTest : InMemoryDatabaseTest() {
    private val inputKey: ShortcutKey = ShortcutKey(
        packageName = APP_PACKAGE_NAME,
        id = FIRST_SHORTCUT_ID,
        profile = inputProfile
    )

    @Test
    fun `resolves stored Standalone shortcuts through the Shortcut source`() = databaseTest {
        val inputResolution: MutableStateFlow<ShortcutResolution> = MutableStateFlow(ShortcutResolution())
        val mockShortcutSource: IShortcutSource = createShortcutSourceMock(resolution = inputResolution)
        val repositories: StandaloneShortcutRepositories = createRepositories(mockShortcutSource = mockShortcutSource)
        val inputShortcut: ShortcutLaunchable = createShortcut(
            packageName = APP_PACKAGE_NAME,
            profile = inputProfile,
            longLabel = "Example site"
        )
        database.getStandaloneShortcutDao().insert(StandaloneShortcutRecord(key = inputKey.format(), addedAt = 1L))
        finishPendingWork()

        assertEquals(emptyList<ShortcutLaunchable>(), repositories.standaloneShortcuts.shortcuts.first())

        inputResolution.value = ShortcutResolution(shortcuts = mapOf(inputKey to inputShortcut))

        assertEquals(listOf(inputShortcut), repositories.standaloneShortcuts.shortcuts.first())
    }

    @Test
    fun `clears the Shortcut placeholder mark once the platform resolves the Shortcut`() = databaseTest {
        val inputResolution: MutableStateFlow<ShortcutResolution> = MutableStateFlow(ShortcutResolution())
        val mockShortcutSource: IShortcutSource = createShortcutSourceMock(resolution = inputResolution)
        seedShortcutPlaceholderMark()
        val repositories: StandaloneShortcutRepositories = createRepositories(mockShortcutSource = mockShortcutSource)
        finishPendingWork()
        assertEquals(listOf(inputKey.format()), database.getShortcutPlaceholderMarkDao().observeKeys().first())

        inputResolution.value = ShortcutResolution(
            shortcuts = mapOf(
                inputKey to createShortcut(packageName = APP_PACKAGE_NAME, profile = inputProfile, longLabel = "Example site")
            )
        )
        finishPendingWork()

        assertTrue(database.getShortcutPlaceholderMarkDao().observeKeys().first().isEmpty())
        assertEquals(listOf("Example site"), repositories.standaloneShortcuts.shortcuts.first().map { shortcut -> shortcut.name })
    }

    @Test
    fun `keeps the Shortcut placeholder mark while the Shortcut is unresolved or its Profile is Paused`() = databaseTest {
        val inputResolution: MutableStateFlow<ShortcutResolution> = MutableStateFlow(ShortcutResolution())
        val mockShortcutSource: IShortcutSource = createShortcutSourceMock(resolution = inputResolution)
        seedShortcutPlaceholderMark()
        createRepositories(
            mockShortcutSource = mockShortcutSource,
            profileSource = createProfileSourceMock(
                profile = createProfileInfo(userId = PERSONAL_USER_ID, isQuiet = true)
            )
        )
        finishPendingWork()

        assertEquals(listOf(inputKey.format()), database.getShortcutPlaceholderMarkDao().observeKeys().first())
    }

    @Test
    fun `drops the Shortcut placeholder mark once its Profile is gone`() = databaseTest {
        seedShortcutPlaceholderMark()
        createRepositories(
            mockShortcutSource = createShortcutSourceMock(),
            profileSource = createProfileSourceMock()
        )
        finishPendingWork()

        assertTrue(database.getShortcutPlaceholderMarkDao().observeKeys().first().isEmpty())
    }

    @Test
    fun `removing a placeholder clears its Shortcut placeholder mark`() = databaseTest {
        seedShortcutPlaceholderMark()
        val repositories: StandaloneShortcutRepositories = createRepositories(mockShortcutSource = createShortcutSourceMock())
        finishPendingWork()
        assertEquals(listOf(inputKey.format()), database.getShortcutPlaceholderMarkDao().observeKeys().first())

        repositories.standaloneShortcuts.remove(keys = listOf(inputKey.format()))
        finishPendingWork()

        assertTrue(database.getShortcutPlaceholderMarkDao().observeKeys().first().isEmpty())
    }

    @Test
    fun `removing one of two places keeps the Shortcut placeholder mark until the last is removed`() = databaseTest {
        val inputLaunchableState: MutableStateFlow<LaunchableState> = MutableStateFlow(
            createLoadedLaunchableState(launchables = listOf(inputOwner), profileUsers = setOf(inputProfile))
        )
        val repositories: StandaloneShortcutRepositories = createRepositories(
            mockShortcutSource = createShortcutSourceMock(),
            launchableState = inputLaunchableState
        )
        database.getStandaloneShortcutDao().insert(StandaloneShortcutRecord(key = inputKey.format(), addedAt = 1L))
        database.getPopupDao().insertItems(
            listOf(PopupItemRecord(ownerKey = inputOwner.key, itemKey = inputKey.format(), position = 0))
        )
        database.getShortcutPlaceholderMarkDao().insertAll(listOf(ShortcutPlaceholderMark(key = inputKey.format())))
        finishPendingWork()

        repositories.standaloneShortcuts.remove(keys = listOf(inputKey.format()))
        finishPendingWork()
        assertEquals(listOf(inputKey.format()), database.getShortcutPlaceholderMarkDao().observeKeys().first())

        repositories.popups.removeItem(ownerKey = inputOwner.key, itemKey = inputKey.format())
        finishPendingWork()

        assertTrue(database.getShortcutPlaceholderMarkDao().observeKeys().first().isEmpty())
    }

    @Test
    fun `removing a placeholder keeps its mark while the Floating button holds it`() = databaseTest {
        seedShortcutPlaceholderMark()
        database.getFloatingButtonSettingsDao().upsert(
            createEnabledFloatingButtonSettings(key = inputKey.format())
        )
        val repositories: StandaloneShortcutRepositories = createRepositories(mockShortcutSource = createShortcutSourceMock())
        finishPendingWork()

        repositories.standaloneShortcuts.remove(keys = listOf(inputKey.format()))
        finishPendingWork()

        assertEquals(listOf(inputKey.format()), database.getShortcutPlaceholderMarkDao().observeKeys().first())
    }

    private suspend fun seedShortcutPlaceholderMark() {
        database.getStandaloneShortcutDao().insert(StandaloneShortcutRecord(key = inputKey.format(), addedAt = 1L))
        database.getShortcutPlaceholderMarkDao().insertAll(listOf(ShortcutPlaceholderMark(key = inputKey.format())))
    }

    @Test
    fun `accept success stores and favorites the Shortcut, then pins it`() = databaseTest {
        val inputPinCalls: MutableStateFlow<List<PinCall>> = MutableStateFlow(emptyList())
        val repositories: StandaloneShortcutRepositories = createRepositories(
            mockShortcutSource = createShortcutSourceMock(pinCalls = inputPinCalls)
        )
        finishPendingWork()
        inputPinCalls.value = emptyList()

        val actualAdded: Boolean = repositories.standaloneShortcuts.add(inputKey) { true }
        finishPendingWork()

        assertTrue(actualAdded)
        assertEquals(listOf(inputKey.format()), database.getStandaloneShortcutDao().getAll().map { record -> record.key })
        assertEquals(listOf(FavoriteRecord(key = inputKey.format(), position = 0)), favoriteRecords())
        inputPinCalls.awaitPin(PinCall(packageName = APP_PACKAGE_NAME, profile = inputProfile, ids = setOf(FIRST_SHORTCUT_ID)))
    }

    @Test
    fun `accept failure stores nothing and pins no Shortcut`() = databaseTest {
        val inputPinCalls: MutableStateFlow<List<PinCall>> = MutableStateFlow(emptyList())
        val repositories: StandaloneShortcutRepositories = createRepositories(
            mockShortcutSource = createShortcutSourceMock(pinCalls = inputPinCalls)
        )
        finishPendingWork()
        inputPinCalls.value = emptyList()

        val actualAdded: Boolean = repositories.standaloneShortcuts.add(inputKey) { false }
        finishPendingWork()

        assertFalse(actualAdded)
        assertTrue(database.getStandaloneShortcutDao().getAll().isEmpty())
        assertTrue(favoriteRecords().isEmpty())
        assertTrue(inputPinCalls.value.none { call -> call.ids.isNotEmpty() })
    }

    @Test
    fun `a thrown accept stores nothing and pins no Shortcut`() = databaseTest {
        val inputPinCalls: MutableStateFlow<List<PinCall>> = MutableStateFlow(emptyList())
        val repositories: StandaloneShortcutRepositories = createRepositories(
            mockShortcutSource = createShortcutSourceMock(pinCalls = inputPinCalls)
        )
        finishPendingWork()
        inputPinCalls.value = emptyList()

        val actualFailure: Result<Boolean> = runCatching {
            repositories.standaloneShortcuts.add(inputKey) { error("Rejected") }
        }
        finishPendingWork()

        assertTrue(actualFailure.isFailure)
        assertTrue(database.getStandaloneShortcutDao().getAll().isEmpty())
        assertTrue(favoriteRecords().isEmpty())
        assertTrue(inputPinCalls.value.none { call -> call.ids.isNotEmpty() })
    }

    @Test
    fun `a duplicate add keeps one row and the Favorites order`() = databaseTest {
        seedFavorite(key = inputOwner.key, position = 0)
        val inputPinCalls: MutableStateFlow<List<PinCall>> = MutableStateFlow(emptyList())
        val repositories: StandaloneShortcutRepositories = createRepositories(
            mockShortcutSource = createShortcutSourceMock(pinCalls = inputPinCalls)
        )
        finishPendingWork()
        var actualAcceptCalls: Int = 0

        assertTrue(
            repositories.standaloneShortcuts.add(inputKey) {
                actualAcceptCalls += 1
                true
            }
        )
        assertTrue(
            repositories.standaloneShortcuts.add(inputKey) {
                actualAcceptCalls += 1
                true
            }
        )
        finishPendingWork()

        assertEquals(2, actualAcceptCalls)
        assertEquals(listOf(inputKey.format()), database.getStandaloneShortcutDao().getAll().map { record -> record.key })
        assertEquals(
            listOf(inputOwner.key, inputKey.format()),
            favoriteRecords().sortedBy { record -> record.position }.map { record -> record.key }
        )
    }

    @Test
    fun `adding an existing Standalone shortcut accepts again and re-favorites it without reordering`() = databaseTest {
        seedFavorite(key = inputOwner.key, position = 0)
        database.getStandaloneShortcutDao().insert(StandaloneShortcutRecord(key = inputKey.format(), addedAt = 1L))
        val repositories: StandaloneShortcutRepositories = createRepositories(
            mockShortcutSource = createShortcutSourceMock()
        )
        finishPendingWork()
        var actualAcceptCalls: Int = 0

        val actualAdded: Boolean = repositories.standaloneShortcuts.add(inputKey) {
            actualAcceptCalls += 1
            true
        }
        finishPendingWork()

        assertTrue(actualAdded)
        assertEquals(1, actualAcceptCalls)
        assertEquals(listOf(inputKey.format()), database.getStandaloneShortcutDao().getAll().map { record -> record.key })
        assertEquals(
            listOf(
                FavoriteRecord(key = inputOwner.key, position = 0),
                FavoriteRecord(key = inputKey.format(), position = 1)
            ),
            favoriteRecords().sortedBy { record -> record.position }
        )
    }

    @Test
    fun `an add cancelled after accept still stores and favorites the Shortcut`() = databaseTest {
        val repositories: StandaloneShortcutRepositories = createRepositories(
            mockShortcutSource = createShortcutSourceMock()
        )
        finishPendingWork()

        val mockAddJob: Job = launch {
            repositories.standaloneShortcuts.add(inputKey) {
                coroutineContext[Job]?.cancel()
                true
            }
        }
        mockAddJob.join()
        finishPendingWork()

        assertTrue(mockAddJob.isCancelled)
        assertEquals(listOf(inputKey.format()), database.getStandaloneShortcutDao().getAll().map { record -> record.key })
        assertEquals(listOf(FavoriteRecord(key = inputKey.format(), position = 0)), favoriteRecords())
    }

    @Test
    fun `a failing store after accept releases the pin and stores nothing`() = databaseTest {
        val inputPinCalls: MutableStateFlow<List<PinCall>> = MutableStateFlow(emptyList())
        val mockStandaloneShortcutDao: StandaloneShortcutDao = object : StandaloneShortcutDao by database.getStandaloneShortcutDao() {
            override suspend fun insert(record: StandaloneShortcutRecord) {
                error("Store failed")
            }
        }
        val repositories: StandaloneShortcutRepositories = createRepositories(
            mockShortcutSource = createShortcutSourceMock(pinCalls = inputPinCalls),
            standaloneShortcutDao = mockStandaloneShortcutDao
        )
        finishPendingWork()
        inputPinCalls.value = emptyList()

        val actualFailure: Result<Boolean> = runCatching {
            repositories.standaloneShortcuts.add(inputKey) { true }
        }
        finishPendingWork()

        assertTrue(actualFailure.isFailure)
        assertTrue(database.getStandaloneShortcutDao().getAll().isEmpty())
        assertTrue(favoriteRecords().isEmpty())
        inputPinCalls.awaitPin(PinCall(packageName = APP_PACKAGE_NAME, profile = inputProfile, ids = emptySet()))
    }

    @Test
    fun `removes the row, Favorite and Header tap actions of a Standalone shortcut but keeps the Floating button action`() = databaseTest {
        val inputOtherKey: String = "com.example.other"
        val inputTarget: TapAction = TapAction.Launchable(key = inputKey.format())
        val inputOtherTarget: TapAction = TapAction.Launchable(key = inputOtherKey)
        seedFavorite(key = inputKey.format(), position = 0)
        seedFavorite(key = inputOtherKey, position = 1)
        database.getHeaderSettingsDao().upsert(HeaderSettings(timeTapTarget = inputTarget, dateTapTarget = inputOtherTarget))
        val inputFloatingButtonSettings: FloatingButtonSettings = FloatingButtonSettings(
            enabled = true,
            tapAction = inputTarget,
            swipeUpAction = TapAction.SystemDefault
        )
        database.getFloatingButtonSettingsDao().upsert(inputFloatingButtonSettings)
        val repositories: StandaloneShortcutRepositories = createRepositories(
            mockShortcutSource = createShortcutSourceMock()
        )
        finishPendingWork()

        repositories.standaloneShortcuts.remove(keys = listOf(inputKey.format()))
        finishPendingWork()

        assertTrue(database.getStandaloneShortcutDao().getAll().isEmpty())
        assertEquals(listOf(FavoriteRecord(key = inputOtherKey, position = 1)), favoriteRecords())
        assertEquals(TapAction.SystemDefault, database.getHeaderSettingsDao().getRow()?.timeTapTarget)
        assertEquals(inputOtherTarget, database.getHeaderSettingsDao().getRow()?.dateTapTarget)
        assertEquals(inputFloatingButtonSettings, database.getFloatingButtonSettingsDao().getRow())
    }

    @Test
    fun `removing a Standalone shortcut keeps the Floating button's Shortcut pinned`() = databaseTest {
        assertRemovingShortcutKeepsFloatingButtonPin(
            addShortcut = { repositories ->
                assertTrue(repositories.standaloneShortcuts.add(inputKey) { true })
            },
            removeShortcut = { repositories -> repositories.standaloneShortcuts.remove(keys = listOf(inputKey.format())) }
        )
    }

    @Test
    fun `removing a Folder's Shortcut item keeps the Floating button's Shortcut pinned`() = databaseTest {
        val inputFolder = Folder(folderId = 1L)
        assertRemovingShortcutKeepsFloatingButtonPin(
            addShortcut = { repositories ->
                repositories.popups.setItems(ownerKey = inputFolder.key, add = listOf(inputKey.format()), remove = emptySet())
            },
            removeShortcut = { repositories ->
                repositories.popups.removeItem(ownerKey = inputFolder.key, itemKey = inputKey.format())
            }
        )
    }

    @Test
    fun `removing a Pop-up Shortcut item keeps the Floating button's Shortcut pinned`() = databaseTest {
        assertRemovingShortcutKeepsFloatingButtonPin(
            addShortcut = { repositories ->
                repositories.popups.setItems(ownerKey = inputOwner.key, add = listOf(inputKey.format()), remove = emptySet())
            },
            removeShortcut = { repositories ->
                repositories.popups.removeItem(ownerKey = inputOwner.key, itemKey = inputKey.format())
            }
        )
    }

    @Test
    fun `removing a customized Standalone shortcut deletes its customizations`() = databaseTest {
        database.getStandaloneShortcutDao().insert(StandaloneShortcutRecord(key = inputKey.format(), addedAt = 1L))
        database.getLaunchableCustomizationDao().setName(key = inputKey.format(), name = "Renamed shortcut")
        seedPackCustomIcon(
            key = inputKey.format(),
            iconPack = SYSTEM_ICON_PACK_KEY,
            icon = CustomIcon.PackDrawable(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = TEST_CUSTOM_ICON_DRAWABLE_NAME)
        )
        val repositories: StandaloneShortcutRepositories = createRepositories(
            mockShortcutSource = createShortcutSourceMock()
        )
        finishPendingWork()

        repositories.standaloneShortcuts.remove(keys = listOf(inputKey.format()))
        finishPendingWork()

        assertTrue(customizations().isEmpty())
        assertTrue(database.getLaunchablePackCustomIconDao().getAll().isEmpty())
        assertTrue(repositories.standaloneShortcuts.add(inputKey) { true })
        finishPendingWork()
        assertTrue(customizations().isEmpty())
    }

    @Test
    fun `removing the last reference to a Standalone shortcut unpins it`() = databaseTest {
        val inputPinCalls: MutableStateFlow<List<PinCall>> = MutableStateFlow(emptyList())
        val repositories: StandaloneShortcutRepositories = createRepositories(
            mockShortcutSource = createShortcutSourceMock(pinCalls = inputPinCalls)
        )
        finishPendingWork()
        assertTrue(repositories.standaloneShortcuts.add(inputKey) { true })
        finishPendingWork()
        inputPinCalls.value = emptyList()

        repositories.standaloneShortcuts.remove(keys = listOf(inputKey.format()))

        val expectedPin: PinCall = PinCall(packageName = APP_PACKAGE_NAME, profile = inputProfile, ids = emptySet())
        inputPinCalls.awaitPin(expectedPin)
        assertEquals(listOf(expectedPin), inputPinCalls.value)
    }

    @Test
    fun `re-adding a removed Standalone shortcut works without a restart`() = databaseTest {
        val repositories: StandaloneShortcutRepositories = createRepositories(
            mockShortcutSource = createShortcutSourceMock()
        )
        finishPendingWork()
        assertTrue(repositories.standaloneShortcuts.add(inputKey) { true })
        finishPendingWork()

        repositories.standaloneShortcuts.remove(keys = listOf(inputKey.format()))
        finishPendingWork()

        assertTrue(repositories.standaloneShortcuts.add(inputKey) { true })
        finishPendingWork()

        assertEquals(listOf(inputKey.format()), database.getStandaloneShortcutDao().getAll().map { record -> record.key })
        assertEquals(listOf(FavoriteRecord(key = inputKey.format(), position = 0)), favoriteRecords())
    }

    @Test
    fun `removing a Standalone shortcut keeps its Pop-up Shortcut item pinned`() = databaseTest {
        val inputPinCalls: MutableStateFlow<List<PinCall>> = MutableStateFlow(emptyList())
        val repositories: StandaloneShortcutRepositories = createRepositories(
            mockShortcutSource = createShortcutSourceMock(pinCalls = inputPinCalls)
        )
        finishPendingWork()
        assertTrue(repositories.standaloneShortcuts.add(inputKey) { true })
        finishPendingWork()
        repositories.popups.setItems(
            ownerKey = inputOwner.key,
            add = listOf(inputKey.format()),
            remove = emptySet()
        )
        finishPendingWork()
        inputPinCalls.value = emptyList()

        repositories.standaloneShortcuts.remove(keys = listOf(inputKey.format()))

        val expectedPin: PinCall = PinCall(
            packageName = APP_PACKAGE_NAME,
            profile = inputProfile,
            ids = setOf(FIRST_SHORTCUT_ID)
        )
        inputPinCalls.awaitPin(expectedPin)
        assertEquals(listOf(expectedPin), inputPinCalls.value)
    }

    @Test
    fun `removes gone and removed-Profile Standalone shortcuts while keeping unresolved and Kept keys`() = databaseTest {
        val inputPrivateProfile = createProfileInfo(userId = PRIVATE_USER_ID, kind = ProfileKind.Private)
        val inputGoneKey = ShortcutKey(packageName = "com.example.gone", id = FIRST_SHORTCUT_ID, profile = inputProfile)
        val inputUnresolvedKey = ShortcutKey(packageName = APP_PACKAGE_NAME, id = SECOND_SHORTCUT_ID, profile = inputProfile)
        val inputKeptKey = ShortcutKey(packageName = PRIVATE_PACKAGE_NAME, id = FIRST_SHORTCUT_ID, profile = inputPrivateProfile.user)
        val inputRemovedProfileKey = ShortcutKey(
            packageName = APP_PACKAGE_NAME,
            id = SECOND_SHORTCUT_ID,
            profile = createUserHandle(userId = MISSING_WORK_USER_ID)
        )
        val inputKeys: List<ShortcutKey> = listOf(inputGoneKey, inputUnresolvedKey, inputKeptKey, inputRemovedProfileKey)
        inputKeys.forEachIndexed { index, key ->
            database.getStandaloneShortcutDao().insert(StandaloneShortcutRecord(key = key.format(), addedAt = index.toLong()))
            seedFavorite(key = key.format(), position = index)
        }
        database.getHeaderSettingsDao().upsert(HeaderSettings(timeTapTarget = TapAction.Launchable(key = inputGoneKey.format())))
        val inputResolution: MutableStateFlow<ShortcutResolution> = MutableStateFlow(ShortcutResolution(goneKeys = setOf(inputGoneKey)))
        val mockShortcutSource: IShortcutSource = createShortcutSourceMock(resolution = inputResolution)
        val inputLaunchableState: MutableStateFlow<LaunchableState> = MutableStateFlow(
            createLoadedLaunchableState(
                launchables = listOf(inputOwner),
                keptKeys = setOf(inputPrivateProfile.user.toProfileToken())
            )
        )
        val repositories: StandaloneShortcutRepositories = createRepositories(
            mockShortcutSource = mockShortcutSource,
            launchableState = inputLaunchableState
        )
        createStaleKeyCleanup(
            launchableRepository = repositories.launchables,
            shortcutSource = mockShortcutSource,
            rows = listOf(
                standaloneShortcutCleanupRow(
                    standaloneShortcutDao = database.getStandaloneShortcutDao(),
                    standaloneShortcutRepository = repositories.standaloneShortcuts
                ),
                favoriteCleanupRow(favoriteDao = database.getFavoriteDao()),
                HeaderTapTargetCleanupRow(headerSettingsDao = database.getHeaderSettingsDao())
            ),
            scope = backgroundScope
        )
        finishPendingWork()

        assertEquals(
            setOf(inputUnresolvedKey.format(), inputKeptKey.format()),
            database.getStandaloneShortcutDao().getAll().map { record -> record.key }.toSet()
        )
        assertEquals(
            setOf(inputUnresolvedKey.format(), inputKeptKey.format()),
            favoriteRecords().map { record -> record.key }.toSet()
        )
        assertEquals(TapAction.SystemDefault, database.getHeaderSettingsDao().getRow()?.timeTapTarget)
    }

    @Test
    fun `editing a Pop-up for the same package does not unpin a Standalone shortcut`() = databaseTest {
        val inputPinCalls: MutableStateFlow<List<PinCall>> = MutableStateFlow(emptyList())
        val repositories: StandaloneShortcutRepositories = createRepositories(
            mockShortcutSource = createShortcutSourceMock(pinCalls = inputPinCalls)
        )
        finishPendingWork()
        assertTrue(repositories.standaloneShortcuts.add(inputKey) { true })
        finishPendingWork()
        inputPinCalls.value = emptyList()
        val inputPopupKey: ShortcutKey = ShortcutKey(
            packageName = APP_PACKAGE_NAME,
            id = SECOND_SHORTCUT_ID,
            profile = inputProfile
        )

        repositories.popups.setItems(ownerKey = inputOwner.key, add = listOf(inputPopupKey.format()), remove = emptySet())
        inputPinCalls.awaitPin(
            PinCall(
                packageName = APP_PACKAGE_NAME,
                profile = inputProfile,
                ids = setOf(FIRST_SHORTCUT_ID, SECOND_SHORTCUT_ID)
            )
        )
        inputPinCalls.value = emptyList()

        repositories.popups.setItems(ownerKey = inputOwner.key, add = emptyList(), remove = setOf(inputPopupKey.format()))

        val expectedPin: PinCall = PinCall(
            packageName = APP_PACKAGE_NAME,
            profile = inputProfile,
            ids = setOf(FIRST_SHORTCUT_ID)
        )
        inputPinCalls.awaitPin(expectedPin)
        assertEquals(listOf(expectedPin), inputPinCalls.value)
    }

    private suspend fun TestScope.assertRemovingShortcutKeepsFloatingButtonPin(
        addShortcut: suspend (StandaloneShortcutRepositories) -> Unit,
        removeShortcut: suspend (StandaloneShortcutRepositories) -> Unit
    ) {
        val inputPinCalls: MutableStateFlow<List<PinCall>> = MutableStateFlow(emptyList())
        val repositories: StandaloneShortcutRepositories = createRepositories(
            mockShortcutSource = createShortcutSourceMock(pinCalls = inputPinCalls)
        )
        finishPendingWork()
        val inputFloatingButtonSettings: FloatingButtonSettings =
            createEnabledFloatingButtonSettings(key = inputKey.format()).copy(swipeUpAction = TapAction.SystemDefault)
        database.getFloatingButtonSettingsDao().upsert(inputFloatingButtonSettings)
        addShortcut(repositories)
        val expectedPin: PinCall = inputKey.createPinCall(ids = setOf(FIRST_SHORTCUT_ID))
        inputPinCalls.awaitPin(expectedPin)
        inputPinCalls.value = emptyList()

        removeShortcut(repositories)

        inputPinCalls.awaitPin(expectedPin)
        assertEquals(listOf(expectedPin), inputPinCalls.value)
        assertEquals(inputFloatingButtonSettings, database.getFloatingButtonSettingsDao().getRow())
    }

    private fun TestScope.createRepositories(
        mockShortcutSource: IShortcutSource,
        launchableState: MutableStateFlow<LaunchableState> =
            MutableStateFlow(createLoadedLaunchableState(launchables = listOf(inputOwner))),
        standaloneShortcutDao: StandaloneShortcutDao = database.getStandaloneShortcutDao(),
        preferencesRepository: IPreferencesRepository = createPreferencesRepository(),
        profileSource: IProfileSource = createProfileSourceMock(profile = createProfileInfo(userId = PERSONAL_USER_ID))
    ): StandaloneShortcutRepositories {
        val mockLaunchableRepository: ILaunchableRepository = createLaunchableRepositoryMock(state = launchableState)
        val coordinator: IShortcutPinCoordinator = createShortcutPinCoordinator(
            launchableRepository = mockLaunchableRepository,
            privateSpaceStatus = createPrivateSpaceStatusMock(),
            scope = backgroundScope,
            shortcutSource = mockShortcutSource,
            pinSources = listOf(
                IPopupShortcutPinSourceImpl(popupDao = database.getPopupDao()),
                IStandaloneShortcutPinSourceImpl(standaloneShortcutDao = standaloneShortcutDao),
                IFloatingButtonShortcutPinSourceImpl(floatingButtonSettingsDao = database.getFloatingButtonSettingsDao())
            )
        )
        return StandaloneShortcutRepositories(
            launchables = mockLaunchableRepository,
            standaloneShortcuts = createStandaloneShortcutRepository(
                standaloneShortcutDao = standaloneShortcutDao,
                favoriteDao = database.getFavoriteDao(),
                headerSettingsDao = database.getHeaderSettingsDao(),
                preferencesRepository = preferencesRepository,
                shortcutSource = mockShortcutSource,
                shortcutPinCoordinator = coordinator,
                scope = backgroundScope,
                shortcutPlaceholderMarkDao = database.getShortcutPlaceholderMarkDao(),
                profileSource = profileSource
            ),
            popups = createPopupRepository(
                popupDao = database.getPopupDao(),
                launchableRepository = mockLaunchableRepository,
                scope = backgroundScope,
                shortcutSource = mockShortcutSource,
                widgetAreaRepository = createWidgetAreaRepositoryMock(),
                appWidgetHost = createAppWidgetHostMock(),
                shortcutPinCoordinator = coordinator,
                shortcutPlaceholderMarkDao = database.getShortcutPlaceholderMarkDao()
            )
        )
    }
}

private data class StandaloneShortcutRepositories(
    val launchables: ILaunchableRepository,
    val standaloneShortcuts: IStandaloneShortcutRepository,
    val popups: IPopupRepository
)
