package core.data.launchables

import android.content.ComponentName
import android.os.UserHandle
import app.cash.turbine.test
import core.data.apps.HomeApps
import core.data.apps.IAppRepository
import core.data.apps.model.App
import core.data.cleanup.HeaderTapTargetCleanupRow
import core.data.cleanup.favoriteCleanupRow
import core.data.cleanup.launchableCustomizationCleanupRow
import core.data.cleanup.standaloneShortcutCleanupRow
import core.data.favorites.FavoriteRecord
import core.data.favorites.IFavoritesRepositoryImpl
import core.data.folders.Folder
import core.data.folders.FolderRecord
import core.data.icons.IIconPackSource
import core.data.icons.IIconRepository
import core.data.icons.model.CustomIcon
import core.data.icons.model.DotColor
import core.data.icons.model.Icon
import core.data.icons.model.IconAppearance
import core.data.icons.model.IconShape
import core.data.icons.model.IconStyle
import core.data.icons.model.SYSTEM_ICON_PACK_KEY
import core.data.icons.model.UNKNOWN_APP_UPDATE_TIME
import core.data.icons.model.shapedFor
import core.data.launchables.model.Launchable
import core.data.launchables.model.LaunchableGroup
import core.data.launchables.model.RecentlyInstalledSection
import core.data.launchables.model.appListKey
import core.data.launches.ILaunchCountRepository
import core.data.launches.LaunchCountRecord
import core.data.popups.IPopupRepository
import core.data.popups.PopupItem
import core.data.popups.PopupItemRecord
import core.data.prefs.AppListOrder
import core.data.prefs.HeaderSettings
import core.data.prefs.IPreferencesRepository
import core.data.prefs.LaunchableCustomization
import core.data.prefs.LaunchablePackCustomIconRecord
import core.data.prefs.Settings
import core.data.prefs.TapAction
import core.data.profiles.IPrivateSpaceLock
import core.data.profiles.IPrivateSpaceStatus
import core.data.profiles.IProfileSource
import core.data.profiles.ProfileChange
import core.data.profiles.ProfileInfo
import core.data.profiles.ProfileKind
import core.data.profiles.toProfileToken
import core.data.room.dao.FolderDao
import core.data.room.dao.LaunchableCustomizationDao
import core.data.room.dao.PackIconDao
import core.data.room.dao.PopupDao
import core.data.shortcuts.IShortcutSource
import core.data.shortcuts.IStandaloneShortcutPinSourceImpl
import core.data.shortcuts.IStandaloneShortcutRepository
import core.data.shortcuts.IStandaloneShortcutRepositoryImpl
import core.data.shortcuts.IStandaloneShortcutSource
import core.data.shortcuts.ShortcutKey
import core.data.shortcuts.ShortcutLaunchable
import core.data.shortcuts.ShortcutPlaceholderMark
import core.data.shortcuts.ShortcutResolution
import core.data.shortcuts.StandaloneShortcutRecord
import core.data.testing.FIRST_POSITION
import core.data.testing.FIRST_SHORTCUT_ID
import core.data.testing.FailingFlow
import core.data.testing.FailingFolderDaoMock
import core.data.testing.InMemoryDatabaseTest
import core.data.testing.MISSING_PRIVATE_USER_ID
import core.data.testing.MISSING_WORK_USER_ID
import core.data.testing.MutableClockSource
import core.data.testing.PERSONAL_USER_ID
import core.data.testing.PRIVATE_PACKAGE_NAME
import core.data.testing.PRIVATE_USER_ID
import core.data.testing.ProfileSourceState
import core.data.testing.SECOND_ICON_PACK_PACKAGE
import core.data.testing.SECOND_POSITION
import core.data.testing.SECOND_SHORTCUT_ID
import core.data.testing.SHORTCUT_PLACEHOLDER_RENAMED_NAME
import core.data.testing.TEST_ACCENT_COLOR
import core.data.testing.TEST_CUSTOM_ICON_DRAWABLE_NAME
import core.data.testing.TEST_FOURTEEN_DAYS_MS
import core.data.testing.TEST_GALLERY_ICON_FILE_NAME
import core.data.testing.TEST_ICON_PACK_PACKAGE
import core.data.testing.TEST_NOW_EPOCH_MS
import core.data.testing.WORK_USER_ID
import core.data.testing.addIconPackActivity
import core.data.testing.afterActivityAliasSwap
import core.data.testing.createApp
import core.data.testing.createAppRepositoryMock
import core.data.testing.createAppWidgetHostMock
import core.data.testing.createFavoritesRepository
import core.data.testing.createIconRepositoryMock
import core.data.testing.createLaunchCountRepository
import core.data.testing.createLaunchCountRepositoryMock
import core.data.testing.createLoadedLaunchableState
import core.data.testing.createMutableClockSourceMock
import core.data.testing.createPopupRepository
import core.data.testing.createPreferencesRepositoryMock
import core.data.testing.createPrivateSpaceLock
import core.data.testing.createPrivateSpaceStatus
import core.data.testing.createProfileInfo
import core.data.testing.createProfileSourceMock
import core.data.testing.createSettings
import core.data.testing.createShortcut
import core.data.testing.createShortcutPinCoordinator
import core.data.testing.createShortcutPlaceholderKey
import core.data.testing.createShortcutPlaceholderRepresentative
import core.data.testing.createShortcutSourceMock
import core.data.testing.createStaleKeyCleanup
import core.data.testing.createStandaloneShortcutRepository
import core.data.testing.createStandaloneShortcutSource
import core.data.testing.createSwedishClockSourceMock
import core.data.testing.createTestClockSourceMock
import core.data.testing.createUserHandle
import core.data.testing.createWidgetAreaRepositoryMock
import core.data.testing.packageLevelKey
import core.data.time.IClockSource
import core.data.widgets.IWidgetAreaRepository
import core.data.widgets.IWidgetSettingsRepository
import core.data.widgets.IWidgetSettingsRepositoryImpl
import core.util.MILLIS_PER_DAY
import core.util.MILLIS_PER_MINUTE
import core.util.MILLIS_PER_WEEK
import core.util.RECENT_INSTALL_WINDOW_MS
import io.mockk.clearMocks
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.spyk
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val APP_PACKAGE_NAME: String = "com.example.app"
private const val APP_ACTIVITY_NAME: String = "com.example.app.MainActivity"
private const val ICON_PACK_RES_ID: Int = 42
private const val ORIGINAL_NAME: String = "Original"
private const val RENAMED_NAME: String = "Renamed"
private const val CURRENT_NAME: String = "Current"
private const val INITIAL_RETRY_DELAY_MS: Long = 1_000L
private const val FOLDER_ID: Long = 1L
private const val PLAIN_APP_PACKAGE_NAME: String = "com.example.plain"
private const val OWN_SHORTCUT_NAME: String = "Own shortcut name"

/** A pack Custom icon as stored, [customIcon], and the icon it resolves to, [resolvedIcon]. */
private data class PackCustomIcon(val customIcon: CustomIcon, val resolvedIcon: Icon)

private val PACK_CUSTOM_ICON: PackCustomIcon = PackCustomIcon(
    customIcon = CustomIcon.PackDrawable(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = TEST_CUSTOM_ICON_DRAWABLE_NAME),
    resolvedIcon = Icon.PackDrawableIcon(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = TEST_CUSTOM_ICON_DRAWABLE_NAME)
)

@OptIn(ExperimentalCoroutinesApi::class)
class ILaunchableRepositoryImplTest : InMemoryDatabaseTest() {
    private val inputComponentName: ComponentName = ComponentName(APP_PACKAGE_NAME, APP_ACTIVITY_NAME)

    @Test
    fun `keeps a Locked Profile's name customization and removes it once the Profile is gone`() = databaseTest {
        val inputPrivateProfile: ProfileInfo = createProfileInfo(userId = PRIVATE_USER_ID, kind = ProfileKind.Private)
        val inputPrivateApp: App = createApp(
            name = "Secret",
            packageName = PRIVATE_PACKAGE_NAME,
            profileInfo = inputPrivateProfile
        )
        val inputPersonalApp: App = createApp(name = "Personal", packageName = "com.example.personal")
        val inputCustomizationDao: LaunchableCustomizationDao = database.getLaunchableCustomizationDao()
        inputCustomizationDao.setName(key = inputPrivateApp.key, name = "Secret name")
        inputCustomizationDao.setName(key = inputPersonalApp.key, name = "Personal name")
        val inputProfileState: ProfileSourceState = ProfileSourceState(
            profiles = listOf(inputPrivateProfile.copy(isQuiet = true))
        )
        val inputPreferencesRepository: IPreferencesRepository =
            createPreferencesRepository(launchableCustomizationDao = inputCustomizationDao)
        createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputPersonalApp)),
            preferencesRepository = inputPreferencesRepository,
            mockProfileSource = createProfileSourceMock(state = inputProfileState)
        )
        finishPendingWork()

        assertEquals(2, inputCustomizationDao.getAll().size)

        inputProfileState.profiles.value = emptyList()
        finishPendingWork()

        assertEquals(
            listOf(LaunchableCustomization(key = inputPersonalApp.key, name = "Personal name")),
            inputCustomizationDao.getAll()
        )
    }

    @Test
    fun `lists stored Standalone shortcuts in groups, launchables and picker groups under their renamed name`() = databaseTest {
        val inputProfile: UserHandle = createUserHandle(userId = PERSONAL_USER_ID)
        val inputKey: ShortcutKey = ShortcutKey(packageName = APP_PACKAGE_NAME, id = FIRST_SHORTCUT_ID, profile = inputProfile)
        val inputShortcut: ShortcutLaunchable = createShortcut(
            packageName = APP_PACKAGE_NAME,
            profile = inputProfile,
            longLabel = "Example site"
        )
        val launchableRepository: ILaunchableRepository = createStandaloneShortcutRepository(
            inputKey = inputKey,
            inputResolution = MutableStateFlow(ShortcutResolution(shortcuts = mapOf(inputKey to inputShortcut))),
            mockProfileSource = createProfileSourceMock(profile = createProfileInfo(userId = PERSONAL_USER_ID)),
            mockPreferencesRepository = createPreferencesRepositoryMock(
                customizations = listOf(LaunchableCustomization(key = inputKey.format(), name = RENAMED_NAME))
            )
        )
        val collection: Job = backgroundScope.launch { launchableRepository.launchableState.collect() }
        try {
            finishPendingWork()
            val actualState: LaunchableState = launchableRepository.launchableState.first()
            val actualShortcut: Launchable = actualState.launchableFor(inputKey.format()) ?: throw AssertionError("Missing shortcut")

            assertEquals(RENAMED_NAME, actualShortcut.name)
            assertEquals("Example site", actualShortcut.defaultName)
            assertTrue(actualState.listedGroups.flatMap { group -> group.items }.contains(actualShortcut))
            assertTrue(actualState.pickerGroups.flatMap { group -> group.items }.contains(actualShortcut))
        } finally {
            collection.cancel()
        }
    }

    @Test
    fun `re-adding a removed renamed Standalone shortcut shows its resolved name`() = databaseTest {
        val inputProfile: ProfileInfo = createProfileInfo(userId = PERSONAL_USER_ID)
        val inputKey: ShortcutKey = ShortcutKey(packageName = APP_PACKAGE_NAME, id = FIRST_SHORTCUT_ID, profile = inputProfile.user)
        val inputShortcut: ShortcutLaunchable = createShortcut(
            packageName = APP_PACKAGE_NAME,
            profile = inputProfile.user,
            longLabel = "Resolved site"
        )
        val inputResolution: MutableStateFlow<ShortcutResolution> =
            MutableStateFlow(ShortcutResolution(shortcuts = mapOf(inputKey to inputShortcut)))
        val mockShortcutSource = createShortcutSourceMock(resolution = inputResolution)
        val preferencesRepository: IPreferencesRepository = createPreferencesRepository()
        database.getLaunchableCustomizationDao().setName(key = inputKey.format(), name = RENAMED_NAME)
        database.getStandaloneShortcutDao().insert(StandaloneShortcutRecord(key = inputKey.format(), addedAt = 1L))
        val mockProfileSource: IProfileSource = createProfileSourceMock(profile = inputProfile)
        val standaloneShortcutSource: IStandaloneShortcutSource = createStandaloneShortcutSource(
            standaloneShortcutDao = database.getStandaloneShortcutDao(),
            shortcutSource = mockShortcutSource,
            profileSource = mockProfileSource
        )
        val launchableRepository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(),
            preferencesRepository = preferencesRepository,
            mockProfileSource = mockProfileSource,
            standaloneShortcutSource = standaloneShortcutSource,
            cleanupShortcutSource = mockShortcutSource
        )
        val privateSpaceStatus: IPrivateSpaceStatus = createPrivateSpaceStatus(
            profileSource = mockProfileSource,
            preferencesRepository = preferencesRepository
        )
        val standaloneRepository: IStandaloneShortcutRepository = IStandaloneShortcutRepositoryImpl(
            source = standaloneShortcutSource,
            standaloneShortcutDao = database.getStandaloneShortcutDao(),
            shortcutPlaceholderMarkDao = database.getShortcutPlaceholderMarkDao(),
            favoriteDao = database.getFavoriteDao(),
            headerSettingsDao = database.getHeaderSettingsDao(),
            preferencesRepository = preferencesRepository,
            shortcutSource = mockShortcutSource,
            profileSource = mockProfileSource,
            shortcutPinCoordinator = createShortcutPinCoordinator(
                launchableRepository = launchableRepository,
                privateSpaceStatus = privateSpaceStatus,
                scope = backgroundScope,
                shortcutSource = mockShortcutSource,
                pinSources = listOf(IStandaloneShortcutPinSourceImpl(standaloneShortcutDao = database.getStandaloneShortcutDao()))
            ),
            scope = backgroundScope
        )
        val collection: Job = backgroundScope.launch { launchableRepository.launchableState.collect() }
        try {
            finishPendingWork()
            assertEquals(RENAMED_NAME, launchableRepository.launchableState.first().launchableFor(inputKey.format())?.name)

            standaloneRepository.remove(keys = listOf(inputKey.format()))
            finishPendingWork()
            assertTrue(standaloneRepository.add(inputKey) { true })
            finishPendingWork()

            assertEquals("Resolved site", launchableRepository.launchableState.first().launchableFor(inputKey.format())?.name)
        } finally {
            collection.cancel()
        }
    }

    @Test
    fun `resolves a Shortcut's Custom icon`() = databaseTest {
        val inputProfile: ProfileInfo = createProfileInfo(userId = PERSONAL_USER_ID)
        val inputKey: ShortcutKey = ShortcutKey(packageName = APP_PACKAGE_NAME, id = FIRST_SHORTCUT_ID, profile = inputProfile.user)
        val inputShortcut: ShortcutLaunchable = createShortcut(
            packageName = APP_PACKAGE_NAME,
            profile = inputProfile.user,
            longLabel = "Example site"
        )
        val inputCustomIcon: CustomIcon = PACK_CUSTOM_ICON.customIcon
        val expectedCustomIcon: Icon = PACK_CUSTOM_ICON.resolvedIcon
        val mockIconRepository: IIconRepository = createIconRepositoryMock(
            inputIcon = inputShortcut.defaultIcon,
            availableCustomIcons = setOf(inputCustomIcon)
        )
        val launchableRepository: ILaunchableRepository = createStandaloneShortcutRepository(
            inputKey = inputKey,
            inputResolution = MutableStateFlow(ShortcutResolution(shortcuts = mapOf(inputKey to inputShortcut))),
            mockProfileSource = createProfileSourceMock(profile = inputProfile),
            mockPreferencesRepository = createPreferencesRepositoryMock(
                packCustomIcons = listOf(
                    LaunchablePackCustomIconRecord(
                        key = inputKey.format(),
                        iconPack = SYSTEM_ICON_PACK_KEY,
                        icon = inputCustomIcon
                    )
                )
            ),
            mockIconRepository = mockIconRepository
        )
        val collection: Job = backgroundScope.launch { launchableRepository.launchableState.collect() }
        try {
            finishPendingWork()
            val actualShortcut: Launchable = launchableRepository.launchableState.first()
                .launchableFor(inputKey.format()) ?: throw AssertionError("Missing shortcut")

            assertEquals(expectedCustomIcon, actualShortcut.icon)
            coVerify(exactly = 1) { mockIconRepository.getAvailableCustomIcons(setOf(inputCustomIcon)) }
        } finally {
            collection.cancel()
        }
    }

    @Test
    fun `icon packs never replace Shortcut icons`() = databaseTest {
        val inputProfile: ProfileInfo = createProfileInfo(userId = PERSONAL_USER_ID)
        val inputKey: ShortcutKey = ShortcutKey(packageName = APP_PACKAGE_NAME, id = FIRST_SHORTCUT_ID, profile = inputProfile.user)
        val inputShortcut: ShortcutLaunchable = createShortcut(
            packageName = APP_PACKAGE_NAME,
            profile = inputProfile.user,
            longLabel = "Example site"
        )
        val mockIconRepository: IIconRepository =
            createIconRepositoryMock(inputIcon = Icon.ActivityIcon(inputComponentName, UNKNOWN_APP_UPDATE_TIME))
        val launchableRepository: ILaunchableRepository = createStandaloneShortcutRepository(
            inputKey = inputKey,
            inputResolution = MutableStateFlow(ShortcutResolution(shortcuts = mapOf(inputKey to inputShortcut))),
            mockProfileSource = createProfileSourceMock(profile = inputProfile),
            mockPreferencesRepository = createPreferencesRepositoryMock(
                settings = createSettings(iconPack = TEST_ICON_PACK_PACKAGE)
            ),
            mockIconRepository = mockIconRepository
        )
        val collection: Job = backgroundScope.launch { launchableRepository.launchableState.collect() }
        try {
            finishPendingWork()
            val actualShortcut: Launchable = launchableRepository.launchableState.first()
                .launchableFor(inputKey.format()) ?: throw AssertionError("Missing shortcut")

            assertEquals(inputShortcut.defaultIcon, actualShortcut.icon)
        } finally {
            collection.cancel()
        }
    }

    @Test
    fun `shapes a Shortcut icon with the stored Icon shape`() = databaseTest {
        val inputProfile: ProfileInfo = createProfileInfo(userId = PERSONAL_USER_ID)
        val inputKey: ShortcutKey = ShortcutKey(packageName = APP_PACKAGE_NAME, id = FIRST_SHORTCUT_ID, profile = inputProfile.user)
        val inputShortcut: ShortcutLaunchable = createShortcut(
            packageName = APP_PACKAGE_NAME,
            profile = inputProfile.user,
            longLabel = "Example site"
        )
        val launchableRepository: ILaunchableRepository = createStandaloneShortcutRepository(
            inputKey = inputKey,
            inputResolution = MutableStateFlow(ShortcutResolution(shortcuts = mapOf(inputKey to inputShortcut))),
            mockProfileSource = createProfileSourceMock(profile = inputProfile),
            mockPreferencesRepository = createPreferencesRepositoryMock(
                settings = createSettings(iconShape = IconShape.CIRCLE)
            ),
            mockIconRepository = createIconRepositoryMock(inputIcon = inputShortcut.defaultIcon)
        )
        val collection: Job = backgroundScope.launch { launchableRepository.launchableState.collect() }
        try {
            finishPendingWork()
            val actualShortcut: Launchable = launchableRepository.launchableState.first()
                .launchableFor(inputKey.format()) ?: throw AssertionError("Missing shortcut")

            assertEquals(
                inputShortcut.defaultIcon.shapedFor(iconAppearance = IconAppearance(shape = IconShape.CIRCLE, reshapeOldIcons = false)),
                actualShortcut.icon
            )
        } finally {
            collection.cancel()
        }
    }

    @Test
    fun `shapes an App's own icon with the stored Icon shape`() = databaseTest {
        val inputApp: App = createApp(name = ORIGINAL_NAME, packageName = APP_PACKAGE_NAME)
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputApp)),
            preferencesRepository = createPreferencesRepositoryMock(
                settings = createSettings(iconShape = IconShape.SQUIRCLE)
            )
        )

        val actualApp: App = loadedState(repository).launchables.filterIsInstance<App>().single()

        assertEquals(
            inputApp.defaultIcon.shapedFor(iconAppearance = IconAppearance(shape = IconShape.SQUIRCLE, reshapeOldIcons = false)),
            actualApp.icon
        )
    }

    @Test
    fun `reshapes an App's own icon when Reshape old icons is on`() = databaseTest {
        // Arrange
        val inputApp: App = createApp(name = ORIGINAL_NAME, packageName = APP_PACKAGE_NAME)
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputApp)),
            preferencesRepository = createPreferencesRepositoryMock(
                settings = createSettings(iconShape = IconShape.SQUIRCLE, reshapeOldIcons = true)
            )
        )

        // Act
        val actualApp: App = loadedState(repository).launchables.filterIsInstance<App>().single()

        // Assert
        assertEquals(
            Icon.ReshapedIcon(icon = inputApp.defaultIcon, shape = IconShape.SQUIRCLE),
            actualApp.icon
        )
    }

    @Test
    fun `resolves an App icon as a dominant colour dot with the Dots style and keeps its accessibility name`() = databaseTest {
        // Arrange
        val inputApp: App = createApp(name = ORIGINAL_NAME, packageName = APP_PACKAGE_NAME)
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputApp)),
            preferencesRepository = createPreferencesRepositoryMock(
                settings = createSettings(iconStyle = IconStyle.DOTS, dotColor = DotColor.DOMINANT)
            )
        )

        // Act
        val actualApp: App = loadedState(repository).launchables.filterIsInstance<App>().single()

        // Assert
        assertEquals(
            Icon.DotIcon.DominantDotIcon(icon = inputApp.defaultIcon),
            actualApp.icon
        )
        assertEquals(inputApp.accessibilityName, actualApp.accessibilityName)
    }

    @Test
    fun `resolves an App icon as an Accent colour dot with the stored Accent colour`() = databaseTest {
        // Arrange
        val inputApp: App = createApp(name = ORIGINAL_NAME, packageName = APP_PACKAGE_NAME)
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputApp)),
            preferencesRepository = createPreferencesRepositoryMock(
                settings = createSettings(iconStyle = IconStyle.DOTS, dotColor = DotColor.ACCENT),
                accentColorArgbFlow = MutableStateFlow(value = TEST_ACCENT_COLOR.argb)
            )
        )

        // Act
        val actualApp: App = loadedState(repository).launchables.filterIsInstance<App>().single()

        // Assert
        assertEquals(
            Icon.DotIcon.AccentDotIcon(icon = inputApp.defaultIcon, accentColorArgb = TEST_ACCENT_COLOR.argb),
            actualApp.icon
        )
    }

    @Test
    fun `resolves an icon setting change in one state with the new appearance and settings`() = databaseTest {
        // Arrange
        val inputApp: App = createApp(name = ORIGINAL_NAME, packageName = APP_PACKAGE_NAME)
        val inputPackIcon: Icon = Icon.ActivityIcon(inputComponentName, UNKNOWN_APP_UPDATE_TIME)
        val mockSettingsFlow: MutableStateFlow<Settings> = MutableStateFlow(createSettings())
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputApp)),
            preferencesRepository = createPreferencesRepositoryMock(settingsFlow = mockSettingsFlow)
        )
        repository.launchableState.test {
            finishPendingWork()
            val actualInitialApp: App = expectMostRecentItem().launchables.filterIsInstance<App>().single()
            assertEquals(inputApp.defaultIcon, actualInitialApp.icon)
            // Act
            mockSettingsFlow.value = createSettings(iconPack = TEST_ICON_PACK_PACKAGE, iconShape = IconShape.SQUIRCLE)
            // Assert
            val actualChangedApp: App = awaitItem().launchables.filterIsInstance<App>().single()
            assertEquals(
                inputPackIcon.shapedFor(iconAppearance = IconAppearance(shape = IconShape.SQUIRCLE, reshapeOldIcons = false)),
                actualChangedApp.icon
            )
            expectNoEvents()
        }
    }

    @Test
    fun `resolves a Shortcut icon as a dot with the Dots style and keeps its accessibility name`() = databaseTest {
        // Arrange
        val inputProfile: ProfileInfo = createProfileInfo(userId = PERSONAL_USER_ID)
        val inputKey: ShortcutKey = ShortcutKey(packageName = APP_PACKAGE_NAME, id = FIRST_SHORTCUT_ID, profile = inputProfile.user)
        val inputShortcut: ShortcutLaunchable = createShortcut(
            packageName = APP_PACKAGE_NAME,
            profile = inputProfile.user,
            longLabel = "Example site"
        )
        val launchableRepository: ILaunchableRepository = createStandaloneShortcutRepository(
            inputKey = inputKey,
            inputResolution = MutableStateFlow(ShortcutResolution(shortcuts = mapOf(inputKey to inputShortcut))),
            mockProfileSource = createProfileSourceMock(profile = inputProfile),
            mockPreferencesRepository = createPreferencesRepositoryMock(
                settings = createSettings(iconStyle = IconStyle.DOTS, dotColor = DotColor.ACCENT),
                accentColorArgbFlow = MutableStateFlow(value = TEST_ACCENT_COLOR.argb)
            ),
            mockIconRepository = createIconRepositoryMock(inputIcon = inputShortcut.defaultIcon)
        )
        val collection: Job = backgroundScope.launch { launchableRepository.launchableState.collect() }
        try {
            // Act
            finishPendingWork()
            val actualShortcut: Launchable = launchableRepository.launchableState.first()
                .launchableFor(inputKey.format()) ?: throw AssertionError("Missing shortcut")

            // Assert
            assertEquals(
                Icon.DotIcon.AccentDotIcon(icon = inputShortcut.defaultIcon, accentColorArgb = TEST_ACCENT_COLOR.argb),
                actualShortcut.icon
            )
            assertEquals(inputShortcut.accessibilityName, actualShortcut.accessibilityName)
        } finally {
            collection.cancel()
        }
    }

    @Test
    fun `keeps an unresolved Standalone shortcut's Favorite and name customization`() = databaseTest {
        val inputProfile: UserHandle = createUserHandle(userId = PERSONAL_USER_ID)
        val inputKey: ShortcutKey = ShortcutKey(packageName = APP_PACKAGE_NAME, id = FIRST_SHORTCUT_ID, profile = inputProfile)
        seedFavorite(key = inputKey.format(), position = 0)
        database.getLaunchableCustomizationDao().setName(key = inputKey.format(), name = RENAMED_NAME)
        val launchableRepository: ILaunchableRepository = createStandaloneShortcutRepository(
            inputKey = inputKey,
            mockProfileSource = createProfileSourceMock(profile = createProfileInfo(userId = PERSONAL_USER_ID))
        )
        val favoritesRepository: IFavoritesRepositoryImpl = createFavoritesRepository(
            favoriteDao = database.getFavoriteDao(),
            launchableRepository = launchableRepository
        )
        val collection: Job = backgroundScope.launch { launchableRepository.launchableState.collect() }
        try {
            finishPendingWork()
            val actualState: LaunchableState = launchableRepository.launchableState.first()

            assertNull(actualState.launchableFor(inputKey.format()))
            assertTrue(favoritesRepository.favorites.first().isEmpty())
            assertEquals(listOf(inputKey.format()), favoriteRecords().map { record -> record.key })
            assertTrue(
                customizations().any { customization ->
                    customization.key == inputKey.format() && customization.name == RENAMED_NAME
                }
            )
        } finally {
            collection.cancel()
        }
    }

    @Test
    fun `hides a Standalone shortcut while its Private Space is Locked and shows it after Unlock`() = databaseTest {
        val inputPrivateProfile: ProfileInfo = createProfileInfo(userId = PRIVATE_USER_ID, kind = ProfileKind.Private, isQuiet = true)
        val inputProfileState: ProfileSourceState = ProfileSourceState(profiles = listOf(inputPrivateProfile))
        val inputKey: ShortcutKey = ShortcutKey(
            packageName = PRIVATE_PACKAGE_NAME,
            id = FIRST_SHORTCUT_ID,
            profile = inputPrivateProfile.user
        )
        val inputShortcut: ShortcutLaunchable = createShortcut(
            packageName = PRIVATE_PACKAGE_NAME,
            profile = inputPrivateProfile.user,
            longLabel = "Secret site"
        )
        val mockProfileSource: IProfileSource = createProfileSourceMock(state = inputProfileState)
        val launchableRepository: ILaunchableRepository = createStandaloneShortcutRepository(
            inputKey = inputKey,
            inputResolution = MutableStateFlow(ShortcutResolution(shortcuts = mapOf(inputKey to inputShortcut))),
            mockProfileSource = mockProfileSource
        )
        val collection: Job = backgroundScope.launch { launchableRepository.launchableState.collect() }
        try {
            finishPendingWork()
            val actualLockedState: LaunchableState = launchableRepository.launchableState.first()
            assertNull(actualLockedState.launchableFor(inputKey.format()))
            assertTrue(inputPrivateProfile.user.toProfileToken() in actualLockedState.keptKeys)
            assertTrue(actualLockedState.listedGroups.none { group -> group.items.any { item -> item.key == inputKey.format() } })
            assertTrue(actualLockedState.pickerGroups.none { group -> group.items.any { item -> item.key == inputKey.format() } })

            inputProfileState.profiles.value = listOf(inputPrivateProfile.copy(isQuiet = false))
            finishPendingWork()

            val actualUnlockedState: LaunchableState = launchableRepository.launchableState.first()
            val actualShortcut: Launchable =
                actualUnlockedState.launchableFor(inputKey.format()) ?: throw AssertionError("Missing shortcut")
            assertEquals(inputKey.format(), actualShortcut.key)
            assertEquals("Secret site", actualShortcut.name)
            assertEquals(
                listOf(actualShortcut),
                actualUnlockedState.groups.filterIsInstance<LaunchableGroup.PrivateSpace>().single().items
            )
            assertTrue(
                actualUnlockedState.listedGroups.filterIsInstance<LaunchableGroup.InitialGroup>()
                    .none { group -> group.items.any { item -> item.key == inputKey.format() } }
            )
            assertEquals(
                listOf(actualShortcut),
                actualUnlockedState.pickerGroups.filterIsInstance<LaunchableGroup.PrivateSpace>().single().items
            )
            assertTrue(
                actualUnlockedState.pickerGroups.filterIsInstance<LaunchableGroup.InitialGroup>()
                    .none { group -> group.items.any { item -> item.key == inputKey.format() } }
            )
        } finally {
            collection.cancel()
        }
    }

    @Test
    fun `keeps a work Standalone shortcut's Profile, badge and Paused state`() = databaseTest {
        val inputWorkProfile: ProfileInfo = createProfileInfo(userId = WORK_USER_ID, kind = ProfileKind.Work)
        val inputPausedWorkProfile: ProfileInfo = inputWorkProfile.copy(isQuiet = true)
        val inputProfileState: ProfileSourceState = ProfileSourceState(profiles = listOf(inputWorkProfile)).apply {
            badgedLabel = { label, _ -> "Work $label" }
        }
        val inputKey: ShortcutKey = ShortcutKey(
            packageName = APP_PACKAGE_NAME,
            id = FIRST_SHORTCUT_ID,
            profile = inputWorkProfile.user
        )
        val inputShortcut: ShortcutLaunchable = createShortcut(
            packageName = APP_PACKAGE_NAME,
            profile = inputWorkProfile.user,
            longLabel = "Site"
        )
        val inputResolution: MutableStateFlow<ShortcutResolution> =
            MutableStateFlow(ShortcutResolution(shortcuts = mapOf(inputKey to inputShortcut)))
        val mockProfileSource: IProfileSource = createProfileSourceMock(state = inputProfileState)
        val launchableRepository: ILaunchableRepository = createStandaloneShortcutRepository(
            inputKey = inputKey,
            inputResolution = inputResolution,
            mockProfileSource = mockProfileSource
        )
        val collection: Job = backgroundScope.launch { launchableRepository.launchableState.collect() }
        try {
            finishPendingWork()
            val actualShortcut: ShortcutLaunchable = launchableRepository.launchableState.first()
                .launchableFor(inputKey.format()) as? ShortcutLaunchable ?: throw AssertionError("Missing shortcut")

            assertEquals(inputWorkProfile, actualShortcut.profileInfo)
            assertFalse(actualShortcut.isPaused)
            assertEquals("Work Site", actualShortcut.accessibilityName)

            inputProfileState.profiles.value = listOf(inputPausedWorkProfile)
            inputResolution.value = ShortcutResolution()
            finishPendingWork()
            val actualPausedShortcut: ShortcutLaunchable = launchableRepository.launchableState.first()
                .launchableFor(inputKey.format()) as? ShortcutLaunchable ?: throw AssertionError("Missing paused shortcut")

            assertEquals(inputPausedWorkProfile, actualPausedShortcut.profileInfo)
            assertTrue(actualPausedShortcut.isPaused)
            assertEquals("Work Site", actualPausedShortcut.accessibilityName)
            assertEquals(
                Icon.ProfileIcon(
                    icon = Icon.ShortcutIcon(
                        packageName = APP_PACKAGE_NAME,
                        shortcutId = FIRST_SHORTCUT_ID,
                        profile = inputWorkProfile.user
                    ),
                    profile = inputWorkProfile.user
                ),
                actualPausedShortcut.icon
            )
        } finally {
            collection.cancel()
        }
    }

    @Test
    fun `shows a never-resolved paused work Standalone shortcut under its publisher App's label`() = databaseTest {
        val inputPausedShortcut: PausedStandaloneShortcutInputs = createPausedStandaloneShortcutInputs()
        val inputOtherActivity: App = createApp(name = "Other activity", profileInfo = inputPausedShortcut.profile)
            .copy(isPackageRepresentative = false)
        val inputPublisher: App = createApp(name = "Publisher", profileInfo = inputPausedShortcut.profile)
        val launchableRepository: ILaunchableRepository = createPausedStandaloneShortcutRepository(
            inputPausedShortcut = inputPausedShortcut,
            inputApps = listOf(inputOtherActivity, inputPublisher)
        )
        val collection: Job = backgroundScope.launch { launchableRepository.launchableState.collect() }
        try {
            finishPendingWork()
            val actualShortcut: ShortcutLaunchable = launchableRepository.launchableState.first()
                .launchableFor(inputPausedShortcut.key.format()) as? ShortcutLaunchable ?: throw AssertionError("Missing paused shortcut")

            assertEquals("Publisher", actualShortcut.name)
            assertEquals("Publisher", actualShortcut.defaultName)
            assertTrue(actualShortcut.isPlaceholder)
            assertTrue(actualShortcut.isPaused)
        } finally {
            collection.cancel()
        }
    }

    @Test
    fun `keeps a resolved paused Standalone shortcut's own blank-label fallback`() = databaseTest {
        val inputPausedShortcut: PausedStandaloneShortcutInputs = createPausedStandaloneShortcutInputs()
        val inputPublisher: App = createApp(name = "Publisher", profileInfo = inputPausedShortcut.profile)
        val inputShortcut: ShortcutLaunchable = createShortcut(
            packageName = APP_PACKAGE_NAME,
            profile = inputPausedShortcut.profile.user,
            shortLabel = APP_PACKAGE_NAME,
            longLabel = APP_PACKAGE_NAME
        )
        val launchableRepository: ILaunchableRepository = createPausedStandaloneShortcutRepository(
            inputPausedShortcut = inputPausedShortcut,
            inputApps = listOf(inputPublisher),
            inputResolution = MutableStateFlow(
                ShortcutResolution(shortcuts = mapOf(inputPausedShortcut.key to inputShortcut))
            )
        )
        val collection: Job = backgroundScope.launch { launchableRepository.launchableState.collect() }
        try {
            finishPendingWork()
            val actualShortcut: ShortcutLaunchable = launchableRepository.launchableState.first()
                .launchableFor(inputPausedShortcut.key.format()) as? ShortcutLaunchable ?: throw AssertionError("Missing shortcut")

            assertEquals(APP_PACKAGE_NAME, actualShortcut.name)
            assertEquals(APP_PACKAGE_NAME, actualShortcut.defaultName)
            assertFalse(actualShortcut.isPlaceholder)
            assertTrue(actualShortcut.isPaused)
        } finally {
            collection.cancel()
        }
    }

    @Test
    fun `resolves a Restored Standalone shortcut normally`() = databaseTest {
        val inputProfile: ProfileInfo = createProfileInfo(userId = PERSONAL_USER_ID)
        val inputKey: ShortcutKey = ShortcutKey(packageName = APP_PACKAGE_NAME, id = FIRST_SHORTCUT_ID, profile = inputProfile.user)
        val inputShortcut: ShortcutLaunchable = createShortcut(
            packageName = APP_PACKAGE_NAME,
            profile = inputProfile.user,
            longLabel = "Example site"
        )
        val launchableRepository: ILaunchableRepository = createStandaloneShortcutRepository(
            inputKey = inputKey,
            inputRestored = true,
            inputResolution = MutableStateFlow(ShortcutResolution(shortcuts = mapOf(inputKey to inputShortcut))),
            mockProfileSource = createProfileSourceMock(profile = inputProfile)
        )
        val collection: Job = backgroundScope.launch { launchableRepository.launchableState.collect() }
        try {
            finishPendingWork()
            val actualShortcut: ShortcutLaunchable = launchableRepository.launchableState.first()
                .launchableFor(inputKey.format()) as? ShortcutLaunchable ?: throw AssertionError("Missing shortcut")

            assertEquals("Example site", actualShortcut.name)
            assertFalse(actualShortcut.isPlaceholder)
        } finally {
            collection.cancel()
        }
    }

    @Test
    fun `shows an unresolvable Restored Standalone shortcut as a placeholder`() = databaseTest {
        val inputProfile: ProfileInfo = createProfileInfo(userId = PERSONAL_USER_ID)
        val inputKey: ShortcutKey = ShortcutKey(packageName = APP_PACKAGE_NAME, id = FIRST_SHORTCUT_ID, profile = inputProfile.user)
        val launchableRepository: ILaunchableRepository = createStandaloneShortcutRepository(
            inputKey = inputKey,
            inputRestored = true,
            mockProfileSource = createProfileSourceMock(profile = inputProfile)
        )
        val collection: Job = backgroundScope.launch { launchableRepository.launchableState.collect() }
        try {
            finishPendingWork()
            val actualShortcut: ShortcutLaunchable = launchableRepository.launchableState.first()
                .launchableFor(inputKey.format()) as? ShortcutLaunchable ?: throw AssertionError("Missing shortcut")

            assertEquals(APP_PACKAGE_NAME, actualShortcut.name)
            assertTrue(actualShortcut.isPlaceholder)
            assertFalse(actualShortcut.isPaused)
        } finally {
            collection.cancel()
        }
    }

    @Test
    fun `names a Standalone shortcut placeholder after its custom-named Package representative and keeps its own Custom name`() =
        databaseTest {
            val inputProfileInfo: ProfileInfo = createProfileInfo(userId = PERSONAL_USER_ID)
            val inputKey: ShortcutKey = createShortcutPlaceholderKey(profileInfo = inputProfileInfo)
            val inputRepresentative: App = createShortcutPlaceholderRepresentative(profileInfo = inputProfileInfo)
            val inputRepresentativeCustomization: LaunchableCustomization = LaunchableCustomization(
                key = inputRepresentative.key,
                name = SHORTCUT_PLACEHOLDER_RENAMED_NAME
            )
            val inputCases: List<Pair<List<LaunchableCustomization>, String>> = listOf(
                listOf(inputRepresentativeCustomization) to SHORTCUT_PLACEHOLDER_RENAMED_NAME,
                listOf(
                    inputRepresentativeCustomization,
                    LaunchableCustomization(key = inputKey.format(), name = OWN_SHORTCUT_NAME)
                ) to OWN_SHORTCUT_NAME
            )
            for ((inputCustomizations, expectedName) in inputCases) {
                val launchableRepository: ILaunchableRepository = createStandaloneShortcutRepository(
                    inputKey = inputKey,
                    inputRestored = true,
                    mockProfileSource = createProfileSourceMock(profile = inputProfileInfo),
                    mockPreferencesRepository = createPreferencesRepositoryMock(customizations = inputCustomizations),
                    mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputRepresentative))
                )
                val collection: Job = backgroundScope.launch { launchableRepository.launchableState.collect() }
                try {
                    finishPendingWork()
                    val actualShortcut: ShortcutLaunchable = launchableRepository.launchableState.first()
                        .launchableFor(inputKey.format()) as? ShortcutLaunchable ?: throw AssertionError("Missing shortcut")

                    assertEquals(expectedName, actualShortcut.name)
                    assertTrue(actualShortcut.isPlaceholder)
                } finally {
                    collection.cancel()
                }
            }
        }

    @Test
    fun `does not show a restored Standalone shortcut as a placeholder when its Profile is gone`() = databaseTest {
        val inputProfile: ProfileInfo = createProfileInfo(userId = PERSONAL_USER_ID)
        val inputKey: ShortcutKey = ShortcutKey(packageName = APP_PACKAGE_NAME, id = FIRST_SHORTCUT_ID, profile = inputProfile.user)
        val launchableRepository: ILaunchableRepository = createStandaloneShortcutRepository(
            inputKey = inputKey,
            inputRestored = true,
            mockProfileSource = createProfileSourceMock()
        )
        val collection: Job = backgroundScope.launch { launchableRepository.launchableState.collect() }
        try {
            finishPendingWork()

            assertNull(launchableRepository.launchableState.first().launchableFor(inputKey.format()))
        } finally {
            collection.cancel()
        }
    }

    @Test
    fun `keeps an unresolvable restored Standalone shortcut while removing an ordinary one`() = databaseTest {
        val inputProfile: ProfileInfo = createProfileInfo(userId = PERSONAL_USER_ID)
        val inputRestoredKey: ShortcutKey =
            ShortcutKey(packageName = APP_PACKAGE_NAME, id = FIRST_SHORTCUT_ID, profile = inputProfile.user)
        val inputOrdinaryKey: ShortcutKey =
            ShortcutKey(packageName = APP_PACKAGE_NAME, id = SECOND_SHORTCUT_ID, profile = inputProfile.user)
        val mockShortcutSource: IShortcutSource = createShortcutSourceMock(
            resolution = MutableStateFlow(ShortcutResolution(goneKeys = setOf(inputRestoredKey, inputOrdinaryKey)))
        )
        val mockProfileSource: IProfileSource = createProfileSourceMock(profile = inputProfile)
        database.getStandaloneShortcutDao().insert(
            StandaloneShortcutRecord(key = inputRestoredKey.format(), addedAt = 1L)
        )
        database.getShortcutPlaceholderMarkDao().insertAll(listOf(ShortcutPlaceholderMark(key = inputRestoredKey.format())))
        database.getStandaloneShortcutDao().insert(StandaloneShortcutRecord(key = inputOrdinaryKey.format(), addedAt = 2L))
        seedFavorite(key = inputRestoredKey.format(), position = FIRST_POSITION)
        seedFavorite(key = inputOrdinaryKey.format(), position = SECOND_POSITION)
        val launchableRepository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = emptyList()),
            mockProfileSource = mockProfileSource,
            standaloneShortcutSource = createStandaloneShortcutSource(
                standaloneShortcutDao = database.getStandaloneShortcutDao(),
                shortcutSource = mockShortcutSource,
                profileSource = mockProfileSource,
                shortcutPlaceholderMarkDao = database.getShortcutPlaceholderMarkDao()
            ),
            cleanupShortcutSource = mockShortcutSource
        )
        val collection: Job = backgroundScope.launch { launchableRepository.launchableState.collect() }
        try {
            val preferencesRepository: IPreferencesRepository = createPreferencesRepository()
            val privateSpaceStatus: IPrivateSpaceStatus = createPrivateSpaceStatus(
                profileSource = mockProfileSource,
                preferencesRepository = preferencesRepository
            )
            val standaloneRepository: IStandaloneShortcutRepository = createStandaloneShortcutRepository(
                standaloneShortcutDao = database.getStandaloneShortcutDao(),
                favoriteDao = database.getFavoriteDao(),
                headerSettingsDao = database.getHeaderSettingsDao(),
                preferencesRepository = preferencesRepository,
                shortcutSource = mockShortcutSource,
                shortcutPinCoordinator = createShortcutPinCoordinator(
                    launchableRepository = launchableRepository,
                    privateSpaceStatus = privateSpaceStatus,
                    scope = backgroundScope,
                    shortcutSource = mockShortcutSource,
                    pinSources = listOf(IStandaloneShortcutPinSourceImpl(standaloneShortcutDao = database.getStandaloneShortcutDao()))
                ),
                scope = backgroundScope,
                shortcutPlaceholderMarkDao = database.getShortcutPlaceholderMarkDao(),
                profileSource = createProfileSourceMock(profile = inputProfile)
            )
            createStaleKeyCleanup(
                launchableRepository = launchableRepository,
                shortcutSource = mockShortcutSource,
                rows = listOf(
                    favoriteCleanupRow(favoriteDao = database.getFavoriteDao()),
                    standaloneShortcutCleanupRow(
                        standaloneShortcutDao = database.getStandaloneShortcutDao(),
                        standaloneShortcutRepository = standaloneRepository
                    )
                ),
                scope = backgroundScope
            )
            finishPendingWork()

            assertEquals(listOf(inputRestoredKey.format()), favoriteRecords().map { record -> record.key })
            assertEquals(
                listOf(inputRestoredKey.format()),
                database.getStandaloneShortcutDao().getAll().map { record -> record.key }
            )
            val actualRestoredShortcut: ShortcutLaunchable = launchableRepository.launchableState.first()
                .launchableFor(inputRestoredKey.format()) as? ShortcutLaunchable ?: throw AssertionError("Missing shortcut")
            assertTrue(actualRestoredShortcut.isPlaceholder)
        } finally {
            collection.cancel()
        }
    }

    @Test
    fun `lists a disabled Standalone shortcut with its disabled state`() = databaseTest {
        val inputProfile: UserHandle = createUserHandle(userId = PERSONAL_USER_ID)
        val inputKey: ShortcutKey = ShortcutKey(packageName = APP_PACKAGE_NAME, id = FIRST_SHORTCUT_ID, profile = inputProfile)
        val inputShortcut: ShortcutLaunchable = createShortcut(
            packageName = APP_PACKAGE_NAME,
            profile = inputProfile,
            longLabel = "Disabled site",
            isEnabled = false
        )
        val launchableRepository: ILaunchableRepository = createStandaloneShortcutRepository(
            inputKey = inputKey,
            inputResolution = MutableStateFlow(ShortcutResolution(shortcuts = mapOf(inputKey to inputShortcut))),
            mockProfileSource = createProfileSourceMock(profile = createProfileInfo(userId = PERSONAL_USER_ID))
        )
        val collection: Job = backgroundScope.launch { launchableRepository.launchableState.collect() }
        try {
            finishPendingWork()
            val actualShortcut: ShortcutLaunchable = launchableRepository.launchableState.first()
                .launchableFor(inputKey.format()) as? ShortcutLaunchable ?: throw AssertionError("Missing shortcut")

            assertFalse(actualShortcut.isEnabled)
        } finally {
            collection.cancel()
        }
    }

    @Test
    fun `resolves a Restored shortcut with a missing Profile to nothing`() = databaseTest {
        val inputMissingProfile: ProfileInfo = createProfileInfo(userId = MISSING_WORK_USER_ID, kind = ProfileKind.Work)
        val inputKey: ShortcutKey = ShortcutKey(
            packageName = APP_PACKAGE_NAME,
            id = FIRST_SHORTCUT_ID,
            profile = inputMissingProfile.user
        )
        val launchableRepository: ILaunchableRepository = createStandaloneShortcutRepository(inputKey = inputKey)
        val collection: Job = backgroundScope.launch { launchableRepository.launchableState.collect() }
        try {
            finishPendingWork()
            val actualState: LaunchableState = launchableRepository.launchableState.first()

            assertNull(actualState.launchableFor(inputKey.format()))
            assertFalse(inputKey.format() in actualState.retainedKeys)
        } finally {
            collection.cancel()
        }
    }

    @Test
    fun `keeps a Standalone shortcut in the App List after it leaves the Favorites`() = databaseTest {
        val inputApp: App = createApp()
        val inputProfile: UserHandle = createUserHandle(userId = PERSONAL_USER_ID)
        val inputKey: ShortcutKey = ShortcutKey(packageName = APP_PACKAGE_NAME, id = FIRST_SHORTCUT_ID, profile = inputProfile)
        val inputShortcut: ShortcutLaunchable = createShortcut(
            packageName = APP_PACKAGE_NAME,
            profile = inputProfile,
            longLabel = "Example site"
        )
        seedFavorite(key = inputApp.key, position = 0)
        val launchableRepository: ILaunchableRepository = createStandaloneShortcutRepository(
            inputKey = inputKey,
            inputResolution = MutableStateFlow(ShortcutResolution(shortcuts = mapOf(inputKey to inputShortcut))),
            mockProfileSource = createProfileSourceMock(profile = createProfileInfo(userId = PERSONAL_USER_ID)),
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputApp))
        )
        val favoritesRepository: IFavoritesRepositoryImpl = createFavoritesRepository(
            favoriteDao = database.getFavoriteDao(),
            launchableRepository = launchableRepository
        )
        val collection: Job = backgroundScope.launch { launchableRepository.launchableState.collect() }
        try {
            finishPendingWork()
            val actualState: LaunchableState = launchableRepository.launchableState.first()
            val actualShortcut: Launchable = actualState.launchableFor(inputKey.format()) ?: throw AssertionError("Missing shortcut")
            val actualApp: Launchable = actualState.launchableFor(inputApp.key) ?: throw AssertionError("Missing App")

            favoritesRepository.add(actualShortcut)
            favoritesRepository.remove(actualShortcut)
            assertEquals(listOf(actualApp), favoritesRepository.favorites.first())
            val actualSurvivingState: LaunchableState = launchableRepository.launchableState.first()
            assertEquals(actualShortcut, actualSurvivingState.launchableFor(inputKey.format()))
            assertTrue(actualSurvivingState.listedGroups.flatMap { group -> group.items }.contains(actualShortcut))

            favoritesRepository.add(actualShortcut)
            assertEquals(listOf(actualApp, actualShortcut), favoritesRepository.favorites.first())
            favoritesRepository.reorder(listOf(actualShortcut, actualApp))
            assertEquals(
                listOf(inputKey.format(), inputApp.key),
                favoriteRecords().sortedBy { record -> record.position }.map { record -> record.key }
            )
        } finally {
            collection.cancel()
        }
    }

    @Test
    fun `shares one upstream collection between every subscriber`() = databaseTest {
        val inputApp: App = createApp(name = ORIGINAL_NAME, packageName = APP_PACKAGE_NAME)
        val inputAppState: MutableStateFlow<List<App>?> = MutableStateFlow(listOf(inputApp))
        val mockAppRepository: IAppRepository = createAppRepositoryMock(inputAppState = inputAppState)
        val mockIconRepository: IIconRepository =
            createIconRepositoryMock(inputIcon = Icon.ActivityIcon(inputComponentName, UNKNOWN_APP_UPDATE_TIME))
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = mockAppRepository,
            preferencesRepository = createPreferencesRepositoryMock(settings = Settings(iconPack = TEST_ICON_PACK_PACKAGE)),
            mockIconRepository = mockIconRepository
        )
        database.getFavoriteDao().add(inputApp.key)
        val favoritesRepository: IFavoritesRepositoryImpl = createFavoritesRepository(
            favoriteDao = database.getFavoriteDao(),
            launchableRepository = repository
        )
        backgroundScope.launch { repository.launchableState.collect() }
        backgroundScope.launch { repository.launchables.collect() }
        backgroundScope.launch { favoritesRepository.favorites.collect() }
        finishPendingWork()
        val actualState: LaunchableState = repository.launchableState.first()
        val actualMenuItems: List<Launchable> = repository.launchables.first()
        val actualFavorites: List<Launchable> = favoritesRepository.favorites.first()

        assertEquals(1, inputAppState.subscriptionCount.value)
        coVerify(exactly = 1) { mockIconRepository.getAppIcons(any(), any()) }
        assertTrue(actualState.isAppListReady)
        assertEquals(listOf("O", "⌂"), actualState.listedGroups.map { group -> group.label })
        assertTrue(actualMenuItems.isNotEmpty())
        assertTrue(actualFavorites.isNotEmpty())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `restarts a failed upstream with exponential backoff and recovers`() = databaseTest {
        val inputApp: App = createApp(name = ORIGINAL_NAME, packageName = APP_PACKAGE_NAME)
        val inputRenamedApp: App = createApp(name = RENAMED_NAME, packageName = APP_PACKAGE_NAME)
        val inputAppState: MutableStateFlow<List<App>?> = MutableStateFlow(listOf(inputApp))
        val mockFailingFolderDao: FailingFolderDaoMock = FailingFolderDaoMock(database.getFolderDao())
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputAppState = inputAppState),
            folderDao = mockFailingFolderDao.dao,
            scope = backgroundScope
        )
        backgroundScope.launch { repository.launchableState.collect() }
        loadedState(repository)
        assertEquals(1, mockFailingFolderDao.collections)
        mockFailingFolderDao.requestFailure()
        mockFailingFolderDao.requestFailure()
        mockFailingFolderDao.awaitFailure()
        runCurrent()
        inputAppState.value = listOf(inputRenamedApp)
        runCurrent()
        assertEquals(1, mockFailingFolderDao.collections)
        assertEquals(ORIGINAL_NAME, repository.launchableState.value.singleAppName())
        advanceTimeBy(INITIAL_RETRY_DELAY_MS - 1)
        runCurrent()
        assertEquals(1, mockFailingFolderDao.collections)
        assertEquals(ORIGINAL_NAME, repository.launchableState.value.singleAppName())
        advanceTimeBy(1)
        runCurrent()
        assertEquals(2, mockFailingFolderDao.collections)
        assertEquals(ORIGINAL_NAME, repository.launchableState.value.singleAppName())
        advanceTimeBy(2 * INITIAL_RETRY_DELAY_MS - 1)
        runCurrent()
        assertEquals(2, mockFailingFolderDao.collections)
        assertEquals(ORIGINAL_NAME, repository.launchableState.value.singleAppName())
        advanceTimeBy(1)
        runCurrent()
        val actualRecoveredName: String = repository.launchableState.value.singleAppName()
        assertEquals(RENAMED_NAME, actualRecoveredName)
        assertEquals(3, mockFailingFolderDao.collections)
    }

    @Test
    fun `keeps App List readiness when the Launch counts stay loaded across a retry`() = databaseTest {
        val inputApp: App = createApp(name = ORIGINAL_NAME, packageName = APP_PACKAGE_NAME)
        val inputCounts: MutableSharedFlow<List<LaunchCountRecord>> = MutableSharedFlow()
        val mockFailingFolderDao: FailingFolderDaoMock = FailingFolderDaoMock(database.getFolderDao())
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputApp)),
            folderDao = mockFailingFolderDao.dao,
            launchCountRepository = createLaunchCountRepositoryMock(counts = inputCounts),
            scope = backgroundScope
        )
        val actualCollection: Job = backgroundScope.launch { repository.launchableState.collect() }
        try {
            finishPendingWork()
            inputCounts.emit(emptyList())
            finishPendingWork()
            assertEquals(LaunchableReadiness.AppListReady, repository.launchableState.value.readiness)

            mockFailingFolderDao.requestFailure()
            mockFailingFolderDao.awaitFailure()
            runCurrent()
            advanceTimeBy(INITIAL_RETRY_DELAY_MS)
            runCurrent()
            finishPendingWork()

            assertEquals(LaunchableReadiness.AppListReady, repository.launchableState.value.readiness)
        } finally {
            actualCollection.cancel()
        }
    }

    @Test
    fun `retries a failed Launch count load without re-collecting the other sources`() = databaseTest {
        val inputLastKnownApp: App = createApp(name = ORIGINAL_NAME, packageName = APP_PACKAGE_NAME)
        val inputLiveApp: App = createApp(name = RENAMED_NAME, packageName = APP_PACKAGE_NAME)
        val inputHomeApps: MutableStateFlow<HomeApps?> = createLastKnownHomeApps(inputApps = listOf(inputLastKnownApp))
        var actualHomeCollections: Int = 0
        val inputCounts: MutableSharedFlow<List<LaunchCountRecord>> = MutableSharedFlow(replay = 1)
        val inputCountFlow: FailingFlow<List<LaunchCountRecord>> = FailingFlow(source = inputCounts)
        val mockFailingFolderDao: FailingFolderDaoMock = FailingFolderDaoMock(database.getFolderDao())
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(
                inputHomeApps = inputHomeApps.onStart { actualHomeCollections++ }
            ),
            folderDao = mockFailingFolderDao.dao,
            launchCountRepository = createLaunchCountRepositoryMock(counts = inputCountFlow.flow)
        )
        repository.launchableState.test {
            finishPendingWork()
            val actualLastKnownState: LaunchableState = expectMostRecentItem()
            assertEquals(LaunchableReadiness.LastKnownHomeReady, actualLastKnownState.readiness)
            assertFalse(actualLastKnownState.canShowAppList)
            assertEquals(1, actualHomeCollections)
            assertEquals(1, mockFailingFolderDao.collections)
            assertEquals(1, inputCountFlow.collections)

            inputCountFlow.requestFailure()
            inputCountFlow.awaitFailure()
            runCurrent()
            assertEquals(1, mockFailingFolderDao.collections)
            assertEquals(1, inputCountFlow.collections)
            expectNoEvents()

            advanceTimeBy(INITIAL_RETRY_DELAY_MS - 1)
            runCurrent()
            assertEquals(1, inputCountFlow.collections)
            advanceTimeBy(1)
            runCurrent()
            assertEquals(2, inputCountFlow.collections)
            assertEquals(1, actualHomeCollections)
            assertEquals(1, mockFailingFolderDao.collections)
            expectNoEvents()

            inputCounts.emit(emptyList())
            finishPendingWork()
            val actualLoadedState: LaunchableState = expectMostRecentItem()
            assertEquals(LaunchableReadiness.LastKnownAppListReady, actualLoadedState.readiness)
            assertTrue(actualLoadedState.canShowAppList)

            inputCountFlow.requestFailure()
            inputCountFlow.awaitFailure()
            runCurrent()
            assertEquals(LaunchableReadiness.LastKnownAppListReady, repository.launchableState.value.readiness)
            assertTrue(repository.launchableState.value.canShowAppList)
            expectNoEvents()

            advanceTimeBy(2 * INITIAL_RETRY_DELAY_MS)
            runCurrent()
            assertEquals(3, inputCountFlow.collections)
            assertEquals(LaunchableReadiness.LastKnownAppListReady, repository.launchableState.value.readiness)
            assertTrue(repository.launchableState.value.canShowAppList)
            assertEquals(1, actualHomeCollections)
            assertEquals(1, mockFailingFolderDao.collections)
            expectNoEvents()

            inputHomeApps.value = HomeApps.Live(apps = listOf(inputLiveApp))
            finishPendingWork()
            val actualLiveState: LaunchableState = expectMostRecentItem()
            assertEquals(LaunchableReadiness.AppListReady, actualLiveState.readiness)
            assertEquals(RENAMED_NAME, actualLiveState.singleAppName())
            assertEquals(1, actualHomeCollections)
            assertEquals(1, mockFailingFolderDao.collections)
            assertEquals(3, inputCountFlow.collections)

            inputCountFlow.requestFailure()
            inputCountFlow.awaitFailure()
            runCurrent()
            assertEquals(LaunchableReadiness.AppListReady, repository.launchableState.value.readiness)
            assertTrue(repository.launchableState.value.canShowAppList)
            expectNoEvents()

            advanceTimeBy(4 * INITIAL_RETRY_DELAY_MS)
            runCurrent()
            assertEquals(4, inputCountFlow.collections)
            assertEquals(LaunchableReadiness.AppListReady, repository.launchableState.value.readiness)
            assertTrue(repository.launchableState.value.canShowAppList)
            assertEquals(1, actualHomeCollections)
            assertEquals(1, mockFailingFolderDao.collections)
            expectNoEvents()

            inputCounts.emit(emptyList())
            finishPendingWork()
            assertEquals(LaunchableReadiness.AppListReady, repository.launchableState.value.readiness)
            assertTrue(repository.launchableState.value.canShowAppList)
            expectNoEvents()
        }
    }

    @Test
    fun `resolves Launchable State only when the injected dispatcher runs`() = databaseTest {
        val inputDispatcher: TestDispatcher = StandardTestDispatcher(testScheduler)
        val inputAppState: MutableStateFlow<List<App>?> =
            MutableStateFlow(listOf(createApp(name = ORIGINAL_NAME, packageName = APP_PACKAGE_NAME)))
        val mockIconRepository: IIconRepository =
            createIconRepositoryMock(inputIcon = Icon.ActivityIcon(inputComponentName, UNKNOWN_APP_UPDATE_TIME))
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputAppState = inputAppState),
            preferencesRepository = createPreferencesRepositoryMock(settings = Settings(iconPack = TEST_ICON_PACK_PACKAGE)),
            mockIconRepository = mockIconRepository,
            scope = CoroutineScope(inputDispatcher)
        )
        val collection: Job = launch { repository.launchableState.collect { } }
        try {
            assertFalse(repository.launchableState.value.isAppListReady)
            coVerify(exactly = 0) { mockIconRepository.getAppIcons(any(), any()) }

            advanceUntilIdle()
            assertEquals(1, inputAppState.subscriptionCount.value)
            assertTrue(repository.launchableState.value.isAppListReady)
            coVerify(exactly = 1) { mockIconRepository.getAppIcons(any(), any()) }
        } finally {
            collection.cancel()
        }
    }

    @Test
    fun `reports Home ready before the App List while the Launch counts load`() = databaseTest {
        val inputApp: App = createApp(name = ORIGINAL_NAME, packageName = APP_PACKAGE_NAME)
        val inputCounts: MutableSharedFlow<List<LaunchCountRecord>> = MutableSharedFlow()
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputApp)),
            launchCountRepository = createLaunchCountRepositoryMock(counts = inputCounts)
        )
        repository.launchableState.test {
            finishPendingWork()
            val actualHomeState: LaunchableState = expectMostRecentItem()
            assertEquals(LaunchableReadiness.HomeReady, actualHomeState.readiness)
            assertFalse(actualHomeState.isAppListReady)
            assertEquals(ORIGINAL_NAME, actualHomeState.singleAppName())

            inputCounts.emit(emptyList())
            finishPendingWork()

            assertEquals(LaunchableReadiness.AppListReady, expectMostRecentItem().readiness)
        }
    }

    @Test
    fun `resolves the Recently installed section while its setting is on`() = databaseTest {
        val inputRecentApp: App = createApp(
            name = "Fresh",
            packageName = "com.example.fresh",
            firstInstallTime = TEST_NOW_EPOCH_MS - MILLIS_PER_MINUTE
        )
        val inputOldApp: App = createApp(
            name = "Old",
            packageName = "com.example.old",
            firstInstallTime = TEST_NOW_EPOCH_MS - MILLIS_PER_WEEK
        )
        database.getSettingsDao().upsert(Settings(showRecentlyInstalled = true))
        val preferencesRepository: IPreferencesRepository = createPreferencesRepository()
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputOldApp, inputRecentApp)),
            preferencesRepository = preferencesRepository
        )

        repository.launchableState.test {
            finishPendingWork()
            val actualState: LaunchableState = expectMostRecentItem()

            val actualSection: RecentlyInstalledSection = requireNotNull(actualState.recentlyInstalled)
            assertEquals(listOf(inputRecentApp.key), actualSection.apps.map { app -> app.key })
        }
    }

    @Test
    fun `leaves the Recently installed section off while its setting is off`() = databaseTest {
        val inputRecentApp: App = createApp(
            name = "Fresh",
            packageName = "com.example.fresh",
            firstInstallTime = TEST_NOW_EPOCH_MS - MILLIS_PER_MINUTE
        )
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputRecentApp))
        )

        repository.launchableState.test {
            finishPendingWork()
            assertNull(expectMostRecentItem().recentlyInstalled)
        }
    }

    @Test
    fun `drops an App from the section at the first reading past its window without any other change`() = runTest {
        val inputAgingApp: App = createInstalledApp(name = "Aging", installedAtEpochMs = TEST_NOW_EPOCH_MS - RECENT_INSTALL_WINDOW_MS)
        val inputFreshApp: App = createInstalledApp(name = "Fresh", installedAtEpochMs = TEST_NOW_EPOCH_MS)
        val mockClockSource: MutableClockSource = createMutableClockSourceMock()

        flowOf(createLoadedLaunchableState(launchables = listOf(inputFreshApp, inputAgingApp)))
            .withRecentlyInstalled(isShown = flowOf(true), clockSource = mockClockSource.source)
            .test {
                assertEquals(listOf(inputFreshApp.key, inputAgingApp.key), sectionAppKeys(awaitItem()))

                mockClockSource.moveTo(Instant.ofEpochMilli(TEST_NOW_EPOCH_MS + 1))

                assertEquals(listOf(inputFreshApp.key), sectionAppKeys(awaitItem()))
            }
    }

    @Test
    fun `leaves a state without a section without one across readings while the setting is off`() = runTest {
        val inputFreshApp: App = createInstalledApp(name = "Fresh", installedAtEpochMs = TEST_NOW_EPOCH_MS)
        val mockClockSource: MutableClockSource = createMutableClockSourceMock()

        flowOf(createLoadedLaunchableState(launchables = listOf(inputFreshApp)))
            .withRecentlyInstalled(isShown = flowOf(false), clockSource = mockClockSource.source)
            .test {
                assertNull(awaitItem().recentlyInstalled)

                mockClockSource.moveTo(Instant.ofEpochMilli(TEST_NOW_EPOCH_MS + 1))

                assertNull(awaitItem().recentlyInstalled)
            }
    }

    @Test
    fun `removes the section on the next reading after the wall clock jumps past the window in one step`() = databaseTest {
        val inputFreshApp: App = createInstalledApp(name = "Fresh", installedAtEpochMs = TEST_NOW_EPOCH_MS)
        database.getSettingsDao().upsert(Settings(showRecentlyInstalled = true))
        val mockClockSource: MutableClockSource = createMutableClockSourceMock()
        val preferencesRepository: IPreferencesRepository = createPreferencesRepository()
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputFreshApp)),
            preferencesRepository = preferencesRepository,
            clockSource = mockClockSource.source
        )

        repository.launchableState.test {
            finishPendingWork()
            assertEquals(listOf(inputFreshApp.key), sectionAppKeys(expectMostRecentItem()))

            mockClockSource.moveTo(Instant.ofEpochMilli(TEST_NOW_EPOCH_MS + 2 * RECENT_INSTALL_WINDOW_MS))
            finishPendingWork()

            assertNull(expectMostRecentItem().recentlyInstalled)
        }
    }

    private fun createInstalledApp(name: String, installedAtEpochMs: Long): App =
        createApp(name = name, packageName = "com.example.${name.lowercase()}", firstInstallTime = installedAtEpochMs)

    private fun sectionAppKeys(state: LaunchableState): List<String> = state.recentlyInstalled?.apps?.map { app -> app.key }.orEmpty()

    @Test
    fun `resolves a Home-ready state with customizations, Folders and the Locked Private Space applied`() = databaseTest {
        val inputPrivateProfile: ProfileInfo = createProfileInfo(userId = PRIVATE_USER_ID, kind = ProfileKind.Private, isQuiet = true)
        val inputPrivateApp: App = createApp(name = "Secret", packageName = PRIVATE_PACKAGE_NAME, profileInfo = inputPrivateProfile)
        val inputCustomApp: App = createApp(name = ORIGINAL_NAME, packageName = APP_PACKAGE_NAME)
        val inputFolderMember: App = createApp(name = "Member", packageName = "com.example.member")
        val inputFolder: Folder = Folder(folderId = FOLDER_ID)
        database.getLaunchableCustomizationDao().setName(key = inputCustomApp.key, name = RENAMED_NAME)
        database.getFolderDao().insert(FolderRecord(id = inputFolder.folderId))
        database.getPopupDao().insertItems(
            listOf(PopupItemRecord(ownerKey = inputFolder.key, itemKey = inputFolderMember.key, position = FIRST_POSITION))
        )
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputPrivateApp, inputCustomApp, inputFolderMember)),
            preferencesRepository = createPreferencesRepository(
                launchableCustomizationDao = database.getLaunchableCustomizationDao()
            ),
            mockProfileSource = createProfileSourceMock(profile = inputPrivateProfile),
            launchCountRepository = createLaunchCountRepositoryMock(counts = MutableSharedFlow())
        )
        repository.launchableState.test {
            finishPendingWork()
            val actualHomeState: LaunchableState = expectMostRecentItem()

            assertEquals(LaunchableReadiness.HomeReady, actualHomeState.readiness)
            assertFalse(actualHomeState.isAppListReady)
            assertEquals(RENAMED_NAME, actualHomeState.app(key = inputCustomApp.key).name)
            assertTrue(actualHomeState.listedGroups.flatMap { group -> group.items }.none { item -> item.key == inputFolderMember.key })
            assertTrue(actualHomeState.listedGroups.flatMap { group -> group.items }.any { item -> item.key == inputFolder.key })
            assertTrue(actualHomeState.launchableFor(key = inputFolderMember.key) != null)
            assertNull(actualHomeState.launchableFor(key = inputPrivateApp.key))
        }
    }

    @Test
    fun `builds the App List groups from the Last-known App list once the Launch counts load`() = databaseTest {
        val mockClockSource: MutableClockSource = createSwedishClockSourceMock()
        val inputPrivateProfile: ProfileInfo = createProfileInfo(userId = PRIVATE_USER_ID, kind = ProfileKind.Private, isQuiet = true)
        val inputRenamedApp: App = createApp(
            name = "Zulu",
            packageName = "com.example.zulu",
            firstInstallTime = TEST_NOW_EPOCH_MS - MILLIS_PER_MINUTE
        )
        val inputSecondApp: App = createApp(name = "Alpine", packageName = "com.example.alpine")
        val inputHiddenApp: App = createApp(name = "Beta", packageName = "com.example.beta")
        val inputFolderMember: App = createApp(name = "Member", packageName = "com.example.member")
        val inputLocaleApp: App = createApp(name = "Öl", packageName = "com.example.ol")
        val inputFolder: Folder = Folder(folderId = FOLDER_ID)
        val inputShortcutKey: ShortcutKey = ShortcutKey(
            packageName = APP_PACKAGE_NAME,
            id = FIRST_SHORTCUT_ID,
            profile = createUserHandle(userId = PERSONAL_USER_ID)
        )
        val inputShortcut: ShortcutLaunchable = createShortcut(
            packageName = APP_PACKAGE_NAME,
            profile = inputShortcutKey.profile,
            longLabel = "Example site"
        )
        database.getSettingsDao().upsert(Settings(appListOrder = AppListOrder.MOST_USED, showRecentlyInstalled = true))
        seedFavorite(key = inputRenamedApp.key, position = FIRST_POSITION)
        database.getLaunchableCustomizationDao().setName(key = inputRenamedApp.key, name = "Alpha")
        database.getLaunchableCustomizationDao().setName(key = inputFolder.key, name = "Games")
        database.getLaunchableCustomizationDao().setHidden(key = inputHiddenApp.key, hidden = true)
        database.getFolderDao().insert(FolderRecord(id = FOLDER_ID))
        database.getPopupDao().insertItems(
            listOf(PopupItemRecord(ownerKey = inputFolder.key, itemKey = inputFolderMember.key, position = FIRST_POSITION))
        )
        database.getStandaloneShortcutDao().insert(StandaloneShortcutRecord(key = inputShortcutKey.format(), addedAt = 1L))
        val mockProfileSource: IProfileSource = createProfileSourceMock(
            state = ProfileSourceState(profiles = listOf(createProfileInfo(userId = PERSONAL_USER_ID), inputPrivateProfile))
        )
        val inputHomeApps: MutableStateFlow<HomeApps?> = createLastKnownHomeApps(
            inputApps = listOf(inputRenamedApp, inputSecondApp, inputHiddenApp, inputFolderMember, inputLocaleApp)
        )
        val launchCountRepository: ILaunchCountRepository = createLaunchCountRepository(
            launchCountDao = database.getLaunchCountDao(),
            clockSource = mockClockSource.source,
            dispatcher = databaseDispatcher
        )
        repeat(3) { launchCountRepository.recordLaunch(key = inputSecondApp.key) }
        val preferencesRepository: IPreferencesRepository = createPreferencesRepository()
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputHomeApps = inputHomeApps),
            preferencesRepository = preferencesRepository,
            mockProfileSource = mockProfileSource,
            standaloneShortcutSource = createStandaloneShortcutSource(
                standaloneShortcutDao = database.getStandaloneShortcutDao(),
                shortcutSource = createShortcutSourceMock(
                    resolution = MutableStateFlow(ShortcutResolution(shortcuts = mapOf(inputShortcutKey to inputShortcut)))
                ),
                profileSource = mockProfileSource
            ),
            launchCountRepository = launchCountRepository,
            clockSource = mockClockSource.source
        )
        val favoritesRepository: IFavoritesRepositoryImpl = createFavoritesRepository(
            favoriteDao = database.getFavoriteDao(),
            launchableRepository = repository
        )

        repository.launchableState.test {
            finishPendingWork()
            val actualState: LaunchableState = expectMostRecentItem()

            assertEquals(LaunchableReadiness.LastKnownAppListReady, actualState.readiness)
            assertTrue(actualState.canShowAppList)
            assertFalse(actualState.isAppListReady)
            assertEquals(
                listOf("★", "A", "B", "E", "G", "Ö", "⌂", LaunchableGroup.PrivateSpace.LABEL),
                actualState.groups.map { group -> group.label }
            )
            assertEquals(
                listOf("A", "E", "G", "Ö", "⌂", LaunchableGroup.PrivateSpace.LABEL),
                actualState.listedGroups.map { group -> group.label }
            )
            val actualInitialGroups: List<LaunchableGroup.InitialGroup> =
                actualState.listedGroups.filterIsInstance<LaunchableGroup.InitialGroup>()
            assertEquals(
                listOf(inputSecondApp.key, inputRenamedApp.key),
                actualInitialGroups.single { group -> group.label == "A" }.items.map { item -> item.key }
            )
            assertEquals(
                listOf(inputShortcutKey.format()),
                actualInitialGroups.single { group -> group.label == "E" }.items.map { item -> item.key }
            )
            assertEquals(
                listOf(inputFolder.key),
                actualInitialGroups.single { group -> group.label == "G" }.items.map { item -> item.key }
            )
            assertEquals("Alpha", actualState.app(key = inputRenamedApp.key).name)
            assertTrue(actualState.hiddenKeys.contains(inputHiddenApp.key))
            assertTrue(actualInitialGroups.none { group -> group.label == "B" })
            assertEquals(
                listOf(inputHiddenApp.key),
                actualState.groups.filterIsInstance<LaunchableGroup.InitialGroup>()
                    .single { group -> group.label == "B" }.items.map { item -> item.key }
            )
            assertTrue(actualState.launchableFor(key = inputFolderMember.key) != null)
            assertTrue(actualState.listedGroups.flatMap { group -> group.items }.none { item -> item.key == inputFolderMember.key })
            assertEquals(listOf(inputRenamedApp.key), actualState.recentlyInstalled?.apps?.map { app -> app.key })
            assertTrue(actualState.pickerGroups.isEmpty())
            assertTrue(actualState.groups.last() is LaunchableGroup.PrivateSpace.Locked)
            assertEquals(listOf("Alpha"), favoritesRepository.favorites.first().map { favorite -> favorite.name })
        }
    }

    @Test
    fun `keeps a Last-known Favorite until the live Apps replace the list without it`() = databaseTest {
        val inputLastKnownApp: App = createApp(name = "Gone", packageName = APP_PACKAGE_NAME)
        val inputLiveApp: App = createApp(name = "Present", packageName = "com.example.present")
        seedFavorite(key = inputLastKnownApp.key, position = FIRST_POSITION)
        val inputHomeApps: MutableStateFlow<HomeApps?> = createLastKnownHomeApps(inputApps = listOf(inputLastKnownApp))
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputHomeApps = inputHomeApps)
        )
        val favoritesRepository: IFavoritesRepositoryImpl = createFavoritesRepository(
            favoriteDao = database.getFavoriteDao(),
            launchableRepository = repository
        )
        finishPendingWork()

        favoritesRepository.favorites.test {
            assertEquals(listOf(inputLastKnownApp), awaitItem())

            inputHomeApps.value = HomeApps.Live(apps = listOf(inputLiveApp))

            assertEquals(emptyList<Launchable>(), awaitItem())
        }
    }

    @Test
    fun `builds the Last-known App List groups in the current locale before the Launch counts load`() = databaseTest {
        val mockClockSource: MutableClockSource = createSwedishClockSourceMock()
        val inputLastKnownApp: App = createApp(name = "Öl", packageName = APP_PACKAGE_NAME)
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(
                inputHomeApps = createLastKnownHomeApps(inputApps = listOf(inputLastKnownApp))
            ),
            launchCountRepository = createLaunchCountRepositoryMock(counts = MutableSharedFlow()),
            clockSource = mockClockSource.source
        )

        repository.launchableState.test {
            finishPendingWork()
            val actualState: LaunchableState = expectMostRecentItem()

            assertEquals(LaunchableReadiness.LastKnownHomeReady, actualState.readiness)
            assertFalse(actualState.canShowAppList)
            assertEquals(listOf("★", "Ö", "⌂"), actualState.groups.map { group -> group.label })
            assertTrue(actualState.pickerGroups.isEmpty())
        }
    }

    @Test
    fun `moves a Last-known App List-ready state straight to App List readiness when the live Apps land`() = databaseTest {
        val inputLastKnownApp: App = createApp(name = "Last-known", packageName = APP_PACKAGE_NAME)
        val inputLiveApp: App = createApp(name = ORIGINAL_NAME, packageName = APP_PACKAGE_NAME)
        val inputHomeApps: MutableStateFlow<HomeApps?> = createLastKnownHomeApps(inputApps = listOf(inputLastKnownApp))
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputHomeApps = inputHomeApps)
        )
        repository.launchableState.test {
            finishPendingWork()
            val actualLastKnownState: LaunchableState = expectMostRecentItem()
            assertEquals(LaunchableReadiness.LastKnownAppListReady, actualLastKnownState.readiness)
            assertTrue(actualLastKnownState.canShowAppList)
            assertFalse(actualLastKnownState.isAppListReady)
            assertEquals("Last-known", actualLastKnownState.singleAppName())

            inputHomeApps.value = HomeApps.Live(apps = listOf(inputLiveApp))
            finishPendingWork()
            val actualLiveState: LaunchableState = awaitItem()

            assertEquals(ORIGINAL_NAME, actualLiveState.singleAppName())
            assertEquals(LaunchableReadiness.AppListReady, actualLiveState.readiness)
            assertTrue(actualLiveState.isAppListReady)
        }
    }

    @Test
    fun `leaves an Unlocked Private Space group out of the Last-known App List groups`() = databaseTest {
        val inputPrivateProfile: ProfileInfo = createProfileInfo(userId = PRIVATE_USER_ID, kind = ProfileKind.Private)
        val inputPrivateApp: App = createApp(name = "Secret", packageName = PRIVATE_PACKAGE_NAME, profileInfo = inputPrivateProfile)
        val inputLastKnownApp: App = createApp(name = "Alpha", packageName = APP_PACKAGE_NAME)
        val inputHomeApps: MutableStateFlow<HomeApps?> = createLastKnownHomeApps(inputApps = listOf(inputLastKnownApp))
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputHomeApps = inputHomeApps),
            mockProfileSource = createProfileSourceMock(profile = inputPrivateProfile)
        )
        repository.launchableState.test {
            finishPendingWork()
            val actualLastKnownState: LaunchableState = expectMostRecentItem()

            assertEquals(listOf("★", "A", "⌂"), actualLastKnownState.groups.map { group -> group.label })
            assertTrue(actualLastKnownState.groups.none { group -> group is LaunchableGroup.PrivateSpace })

            inputHomeApps.value = HomeApps.Live(apps = listOf(inputLastKnownApp, inputPrivateApp))
            finishPendingWork()
            val actualLiveState: LaunchableState = expectMostRecentItem()

            val actualPrivateSpace: LaunchableGroup.PrivateSpace =
                actualLiveState.groups.last() as LaunchableGroup.PrivateSpace
            assertFalse(actualPrivateSpace.isLocked)
            assertEquals(listOf(inputPrivateApp.key), actualPrivateSpace.items.map { item -> item.key })
        }
    }

    @Test
    fun `stays Loading without a Last-known App list until the live Apps land`() = databaseTest {
        val inputLiveApp: App = createApp(name = ORIGINAL_NAME, packageName = APP_PACKAGE_NAME)
        val inputHomeApps: MutableStateFlow<HomeApps?> = MutableStateFlow(null)
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputHomeApps = inputHomeApps),
            launchCountRepository = createLaunchCountRepositoryMock(counts = MutableSharedFlow())
        )
        repository.launchableState.test {
            finishPendingWork()
            assertEquals(LaunchableReadiness.Loading, expectMostRecentItem().readiness)

            inputHomeApps.value = HomeApps.Live(apps = listOf(inputLiveApp))
            finishPendingWork()
            val actualLiveState: LaunchableState = awaitItem()

            assertEquals(LaunchableReadiness.HomeReady, actualLiveState.readiness)
            assertEquals(ORIGINAL_NAME, actualLiveState.singleAppName())
        }
    }

    @Test
    fun `keeps the Star and Builtin groups when there are no Apps`() = databaseTest {
        val repository: ILaunchableRepository = createRepository(mockAppRepository = createAppRepositoryMock())

        val actualLabels: List<String> = loadedState(repository).groups.map { group -> group.label }

        assertEquals(listOf("★", "⌂"), actualLabels)
    }

    @Test
    fun `re-keys the Initial groups when the locale changes`() = databaseTest {
        val inputApp: App = createApp(name = "Öl", packageName = "com.example.ol")
        val mockClockSource: MutableClockSource = createMutableClockSourceMock()
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputApp)),
            clockSource = mockClockSource.source
        )

        repository.launchableState.test {
            finishPendingWork()
            assertEquals(
                listOf("O"),
                expectMostRecentItem().groups.filterIsInstance<LaunchableGroup.InitialGroup>().map { group -> group.label }
            )

            mockClockSource.moveToSwedishLocale()
            finishPendingWork()

            assertEquals(
                listOf("Ö"),
                expectMostRecentItem().groups.filterIsInstance<LaunchableGroup.InitialGroup>().map { group -> group.label }
            )
        }
    }

    @Test
    fun `resolves Builtin Launchables alongside Apps`() = databaseTest {
        val repository: ILaunchableRepository = createRepository(mockAppRepository = createAppRepositoryMock())
        val actualState: LaunchableState = loadedState(repository)
        val actualBuiltinItems: List<Launchable> = actualState.groups
            .filterIsInstance<LaunchableGroup.Builtin>()
            .flatMap { group -> group.items }

        assertTrue(actualBuiltinItems.isNotEmpty())
        assertTrue(actualState.launchables.containsAll(actualBuiltinItems))
    }

    @Test
    fun `ranks a recent launch above an older larger total and reorders the emitted groups`() = databaseTest {
        var inputNow: Instant = Instant.ofEpochMilli(TEST_NOW_EPOCH_MS - TEST_FOURTEEN_DAYS_MS)
        val mockClockSource: MutableClockSource = createMutableClockSourceMock(now = { inputNow })
        val fixture: AppListRankingFixture = createAppListRankingFixture(mockClockSource = mockClockSource.source)
        repeat(3) { fixture.launchCountRepository.recordLaunch(key = fixture.firstApp.key) }
        assertEquals(listOf(fixture.firstApp.key, fixture.secondApp.key), appListKeys(fixture.repository))

        inputNow = Instant.ofEpochMilli(TEST_NOW_EPOCH_MS)
        fixture.launchCountRepository.recordLaunch(key = fixture.secondApp.key)

        assertEquals(listOf(fixture.secondApp.key, fixture.firstApp.key), appListKeys(fixture.repository))
    }

    @Test
    fun `follows the stored App List order through the settings flow`() = databaseTest {
        val inputSettings: MutableStateFlow<Settings> =
            MutableStateFlow(Settings(appListOrder = AppListOrder.MOST_USED))
        val fixture: AppListRankingFixture = createAppListRankingFixture(inputSettings = inputSettings)
        repeat(3) { fixture.launchCountRepository.recordLaunch(key = fixture.secondApp.key) }
        val actualMostUsedKeys: List<String> = appListKeys(fixture.repository)

        inputSettings.value = Settings(appListOrder = AppListOrder.ALPHABETICAL)
        val actualAlphabeticalKeys: List<String> = appListKeys(fixture.repository)

        inputSettings.value = Settings(appListOrder = AppListOrder.MOST_USED)
        val actualRestoredMostUsedKeys: List<String> = appListKeys(fixture.repository)

        assertEquals(listOf(fixture.secondApp.key, fixture.firstApp.key), actualMostUsedKeys)
        assertEquals(listOf(fixture.firstApp.key, fixture.secondApp.key), actualAlphabeticalKeys)
        assertEquals(listOf(fixture.secondApp.key, fixture.firstApp.key), actualRestoredMostUsedKeys)
    }

    @Test
    fun `ranks a Folder by use when Rank Folders by use is on and keeps it last when off`() = databaseTest {
        val inputFolder: Folder = Folder(folderId = 1L)
        val inputSettings: MutableStateFlow<Settings> =
            MutableStateFlow(Settings(appListOrder = AppListOrder.MOST_USED, rankFoldersByUse = true))
        val fixture: AppListRankingFixture = createAppListRankingFixture(
            inputFirstApp = createApp(name = "Falcon", packageName = "com.example.falcon"),
            inputSecondApp = createApp(name = "Ferret", packageName = "com.example.ferret"),
            inputFolders = listOf(inputFolder),
            inputSettings = inputSettings
        )
        repeat(2) { fixture.launchCountRepository.recordLaunch(key = inputFolder.key) }

        val actualRankedKeys: List<String> = initialGroupKeys(fixture.repository)

        inputSettings.value = inputSettings.value.copy(rankFoldersByUse = false)
        val actualUnrankedKeys: List<String> = initialGroupKeys(fixture.repository)

        assertEquals(
            listOf(inputFolder.key, fixture.firstApp.key, fixture.secondApp.key),
            actualRankedKeys
        )
        assertEquals(
            listOf(fixture.firstApp.key, fixture.secondApp.key, inputFolder.key),
            actualUnrankedKeys
        )
    }

    @Test
    fun `does not resolve Launchables again when a Launch count changes`() = databaseTest {
        val inputFolder: Folder = Folder(folderId = 1L)
        val inputCustomIcon: CustomIcon = PACK_CUSTOM_ICON.customIcon
        val expectedCustomIcon: Icon = PACK_CUSTOM_ICON.resolvedIcon
        val mockIconRepository: IIconRepository = createIconRepositoryMock(
            inputIcon = Icon.ActivityIcon(inputComponentName, UNKNOWN_APP_UPDATE_TIME),
            availableCustomIcons = setOf(inputCustomIcon)
        )
        val inputSettings: MutableStateFlow<Settings> = MutableStateFlow(
            Settings(appListOrder = AppListOrder.MOST_USED, iconPack = TEST_ICON_PACK_PACKAGE)
        )
        val fixture: AppListRankingFixture = createAppListRankingFixture(
            inputFolders = listOf(inputFolder),
            inputPackCustomIcons = listOf(
                LaunchablePackCustomIconRecord(
                    key = inputFolder.key,
                    iconPack = TEST_ICON_PACK_PACKAGE,
                    icon = inputCustomIcon
                )
            ),
            inputSettings = inputSettings,
            mockIconRepository = mockIconRepository
        )
        val collection: Job = backgroundScope.launch { fixture.repository.launchableState.collect() }
        try {
            finishPendingWork()
            val actualBeforeKeys: List<String> = appListKeys(fixture.repository)

            fixture.launchCountRepository.recordLaunch(key = fixture.secondApp.key)
            finishPendingWork()

            val actualAfterKeys: List<String> = appListKeys(fixture.repository)

            assertEquals(listOf(fixture.firstApp.key, fixture.secondApp.key), actualBeforeKeys)
            assertEquals(listOf(fixture.secondApp.key, fixture.firstApp.key), actualAfterKeys)
            coVerify(exactly = 1) {
                mockIconRepository.getAppIcons(
                    packPackageName = TEST_ICON_PACK_PACKAGE,
                    apps = listOf(fixture.firstApp, fixture.secondApp)
                )
            }
            coVerify(exactly = 1) { mockIconRepository.getAvailableCustomIcons(setOf(inputCustomIcon)) }
        } finally {
            collection.cancel()
        }
    }

    @Test
    fun `emits no new App List order when a Launch count changes in Alphabetical mode`() = databaseTest {
        val inputSettings: MutableStateFlow<Settings> = MutableStateFlow(Settings(appListOrder = AppListOrder.ALPHABETICAL))
        val fixture: AppListRankingFixture = createAppListRankingFixture(inputSettings = inputSettings)
        val actualStates: MutableList<LaunchableState> = mutableListOf()
        val collection: Job = backgroundScope.launch {
            fixture.repository.launchableState.collect { state -> actualStates += state }
        }
        try {
            finishPendingWork()
            val actualStateCountBeforeLaunch: Int = actualStates.size

            fixture.launchCountRepository.recordLaunch(key = fixture.secondApp.key)
            finishPendingWork()

            assertEquals(actualStateCountBeforeLaunch, actualStates.size)
            assertEquals(listOf(fixture.firstApp.key, fixture.secondApp.key), appListKeys(fixture.repository))
        } finally {
            collection.cancel()
        }
    }

    @Test
    fun `lists every activity of a package in the App List and pickers`() = databaseTest {
        val inputRepresentative: App = createApp(name = ORIGINAL_NAME, packageName = APP_PACKAGE_NAME).copy(
            componentName = ComponentName(APP_PACKAGE_NAME, "$APP_PACKAGE_NAME.PolicyManagementActivity")
        )
        val inputOtherActivity: App = inputRepresentative.copy(
            componentName = ComponentName(APP_PACKAGE_NAME, "$APP_PACKAGE_NAME.SetupManagementLaunchActivity")
        )
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputRepresentative, inputOtherActivity))
        )

        val actualState: LaunchableState = loadedState(repository)
        val actualAppListKeys: List<String> = actualState.listedGroups
            .flatMap { group -> group.items }
            .filterIsInstance<App>()
            .map { app -> app.key }
        val actualPickerKeys: List<String> = actualState.pickerGroups
            .flatMap { group -> group.items }
            .filterIsInstance<App>()
            .map { app -> app.key }

        assertEquals(listOf(inputRepresentative.key, inputOtherActivity.key), actualAppListKeys)
        assertEquals(listOf(inputRepresentative.key, inputOtherActivity.key), actualPickerKeys)
    }

    @Test
    fun `resolves a renamed App into a new instance and leaves the original unchanged`() = databaseTest {
        val inputApp: App = createApp(name = ORIGINAL_NAME, packageName = APP_PACKAGE_NAME)
        val mockPreferencesRepository: IPreferencesRepository = createPreferencesRepositoryMock(
            customizations = listOf(LaunchableCustomization(key = inputApp.key, name = RENAMED_NAME))
        )
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputApp)),
            preferencesRepository = mockPreferencesRepository
        )

        val actualApp: App = loadedState(repository).launchables.filterIsInstance<App>().single()

        assertNotSame(inputApp, actualApp)
        assertEquals(RENAMED_NAME, actualApp.name)
        assertEquals(ORIGINAL_NAME, inputApp.name)
        assertEquals(Icon.ActivityIcon(inputComponentName, UNKNOWN_APP_UPDATE_TIME), inputApp.icon)
    }

    @Test
    fun `badges a renamed work App's displayed name for accessibility`() = databaseTest {
        val inputProfile: ProfileInfo = createProfileInfo(userId = WORK_USER_ID, kind = ProfileKind.Work)
        val inputApp: App = App(
            defaultName = ORIGINAL_NAME,
            profileInfo = inputProfile,
            componentName = inputComponentName,
            badgedLabel = "Work $ORIGINAL_NAME",
            isPackageRepresentative = true,
            firstInstallTime = 0L,
            lastUpdateTime = 0L,
            isRemovable = true,
            isSystemApp = false
        )
        val inputProfileState: ProfileSourceState = ProfileSourceState(profiles = listOf(inputProfile)).apply {
            badgedLabel = { label, _ -> "Work $label" }
        }
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputApp)),
            preferencesRepository = createPreferencesRepositoryMock(
                customizations = listOf(LaunchableCustomization(key = inputApp.key, name = RENAMED_NAME))
            ),
            mockProfileSource = createProfileSourceMock(state = inputProfileState)
        )

        val actualApp: App = loadedState(repository).launchables.filterIsInstance<App>().single()

        assertEquals(RENAMED_NAME, actualApp.name)
        assertEquals("Work $RENAMED_NAME", actualApp.accessibilityName)
    }

    @Test
    fun `resolves an icon pack into a new App instance and leaves the original unchanged`() = databaseTest {
        val inputApp: App = createApp(name = ORIGINAL_NAME, packageName = APP_PACKAGE_NAME)
        val expectedIcon: Icon = Icon.PackIcon(
            componentName = inputComponentName,
            packPackageName = TEST_ICON_PACK_PACKAGE,
            resId = ICON_PACK_RES_ID
        )
        val mockIconRepository: IIconRepository = createIconRepositoryMock(inputIcon = expectedIcon)
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputApp)),
            preferencesRepository = createPreferencesRepositoryMock(
                settings = createSettings(iconPack = TEST_ICON_PACK_PACKAGE)
            ),
            mockIconRepository = mockIconRepository
        )

        val actualApp: App = loadedState(repository).launchables.filterIsInstance<App>().single()

        assertNotSame(inputApp, actualApp)
        assertEquals(expectedIcon, actualApp.icon)
        assertEquals(Icon.ActivityIcon(inputComponentName, UNKNOWN_APP_UPDATE_TIME), inputApp.icon)
        coVerify(exactly = 1) {
            mockIconRepository.getAppIcons(packPackageName = TEST_ICON_PACK_PACKAGE, apps = listOf(inputApp))
        }
    }

    @Test
    fun `resolves every App icon from one pack read per resolution and keeps Custom icons ahead of the pack`() = databaseTest {
        val inputWorkProfile: ProfileInfo = createProfileInfo(userId = WORK_USER_ID, kind = ProfileKind.Work)
        val inputMappedApp: App = createApp(name = "Mapped", packageName = APP_PACKAGE_NAME)
        val inputMappedWorkApp: App = createApp(name = "Mapped work", packageName = APP_PACKAGE_NAME, profileInfo = inputWorkProfile)
        val inputUnmappedApp: App = createApp(name = "Unmapped", packageName = "com.example.unmapped")
        val inputCustomApp: App = createApp(name = "Custom", packageName = "com.example.custom")
        val inputAppState: MutableStateFlow<List<App>?> =
            MutableStateFlow(listOf(inputMappedApp, inputMappedWorkApp, inputUnmappedApp, inputCustomApp))
        val expectedPackIcon: Icon.PackIcon = Icon.PackIcon(
            componentName = inputMappedApp.componentName,
            packPackageName = TEST_ICON_PACK_PACKAGE,
            resId = ICON_PACK_RES_ID
        )
        val mockIconPackSource: IIconPackSource = createIconPackSourceMock(
            packPackageName = TEST_ICON_PACK_PACKAGE,
            icons = setOf(expectedPackIcon),
            drawableNames = setOf(TEST_CUSTOM_ICON_DRAWABLE_NAME)
        )
        database.getPackIconDao().insert(expectedPackIcon)
        val mockPackIconDao: PackIconDao = spyk(database.getPackIconDao())
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputAppState = inputAppState),
            preferencesRepository = createPreferencesRepositoryMock(
                packCustomIcons = listOf(
                    LaunchablePackCustomIconRecord(
                        key = inputCustomApp.key,
                        iconPack = TEST_ICON_PACK_PACKAGE,
                        icon = PACK_CUSTOM_ICON.customIcon
                    )
                ),
                settings = createSettings(iconPack = TEST_ICON_PACK_PACKAGE)
            ),
            mockIconRepository = createIconRepository(iconPackSource = mockIconPackSource, packIconDao = mockPackIconDao)
        )
        val collection: Job = backgroundScope.launch { repository.launchableState.collect() }
        try {
            finishPendingWork()
            val actualState: LaunchableState = repository.launchableState.first()
            assertTrue(actualState.isAppListReady)
            assertEquals(expectedPackIcon, actualState.app(key = inputMappedApp.key).icon)
            assertEquals(
                Icon.ProfileIcon(icon = expectedPackIcon, profile = inputWorkProfile.user),
                actualState.app(key = inputMappedWorkApp.key).icon
            )
            assertEquals(inputUnmappedApp.defaultIcon, actualState.app(key = inputUnmappedApp.key).icon)
            assertEquals(PACK_CUSTOM_ICON.resolvedIcon, actualState.app(key = inputCustomApp.key).icon)
            coVerify(exactly = 1) { mockPackIconDao.getAllFromPack(any(), TEST_ICON_PACK_PACKAGE) }

            val inputExtraApps: List<App> = listOf(
                createApp(name = "Extra", packageName = "com.example.extra"),
                createApp(name = "More", packageName = "com.example.more")
            )
            inputAppState.value = inputAppState.value.orEmpty() + inputExtraApps
            finishPendingWork()

            assertEquals(6, repository.launchableState.first().launchables.count { launchable -> launchable is App })
            coVerify(exactly = 2) { mockPackIconDao.getAllFromPack(any(), TEST_ICON_PACK_PACKAGE) }
            coVerify(exactly = 0) { mockPackIconDao.getIcon(any(), any()) }
        } finally {
            collection.cancel()
        }
    }

    @Test
    fun `auto-fills uncovered Apps and keeps covered pack icons and Custom icons ahead of Auto-fill`() = databaseTest {
        // Arrange
        val inputMappedApp: App = createApp(name = "Mapped", packageName = APP_PACKAGE_NAME)
        val inputUncoveredApp: App = createApp(name = "Uncovered", packageName = "com.example.uncovered")
        val inputCustomApp: App = createApp(name = "Custom", packageName = "com.example.custom")
        val expectedPackIcon: Icon = Icon.PackIcon(
            componentName = inputMappedApp.componentName,
            packPackageName = TEST_ICON_PACK_PACKAGE,
            resId = ICON_PACK_RES_ID
        )
        val expectedAutoFilledIcon: Icon = Icon.PackDrawableIcon(packPackageName = SECOND_ICON_PACK_PACKAGE, drawableName = "mail")
        val expectedCustomAppAutoFilledIcon: Icon = Icon.PackDrawableIcon(
            packPackageName = SECOND_ICON_PACK_PACKAGE,
            drawableName = "calendar"
        )
        val mockIconRepository: IIconRepository = createIconRepositoryMock(
            inputIcon = expectedPackIcon,
            availableCustomIcons = setOf(PACK_CUSTOM_ICON.customIcon),
            appIcons = mapOf(inputMappedApp.key to expectedPackIcon),
            autoFilledIcons = mapOf(
                inputUncoveredApp.key to expectedAutoFilledIcon,
                inputCustomApp.key to expectedCustomAppAutoFilledIcon
            )
        )
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputMappedApp, inputUncoveredApp, inputCustomApp)),
            preferencesRepository = createPreferencesRepositoryMock(
                packCustomIcons = listOf(
                    LaunchablePackCustomIconRecord(
                        key = inputCustomApp.key,
                        iconPack = TEST_ICON_PACK_PACKAGE,
                        icon = PACK_CUSTOM_ICON.customIcon
                    )
                ),
                settings = createSettings(iconPack = TEST_ICON_PACK_PACKAGE, autoFill = true)
            ),
            mockIconRepository = mockIconRepository
        )

        // Act
        val actualState: LaunchableState = loadedState(repository)

        // Assert
        assertEquals(expectedPackIcon, actualState.app(key = inputMappedApp.key).icon)
        assertEquals(expectedAutoFilledIcon, actualState.app(key = inputUncoveredApp.key).icon)
        assertEquals(PACK_CUSTOM_ICON.resolvedIcon, actualState.app(key = inputCustomApp.key).icon)
        coVerify(exactly = 1) {
            mockIconRepository.getAutoFilledAppIcons(
                currentPackPackageName = TEST_ICON_PACK_PACKAGE,
                apps = listOf(inputUncoveredApp, inputCustomApp)
            )
        }
    }

    @Test
    fun `applies Auto-fill live when the setting toggles`() = databaseTest {
        // Arrange
        val inputApp: App = createApp(name = "Uncovered", packageName = "com.example.uncovered")
        val expectedAutoFilledIcon: Icon = Icon.PackDrawableIcon(packPackageName = SECOND_ICON_PACK_PACKAGE, drawableName = "mail")
        val inputSettings: MutableStateFlow<Settings> =
            MutableStateFlow(createSettings(iconPack = TEST_ICON_PACK_PACKAGE, autoFill = false))
        val mockIconRepository: IIconRepository = createIconRepositoryMock(
            inputIcon = inputApp.defaultIcon,
            appIcons = emptyMap(),
            autoFilledIcons = mapOf(inputApp.key to expectedAutoFilledIcon)
        )
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputApp)),
            preferencesRepository = createPreferencesRepositoryMock(settingsFlow = inputSettings),
            mockIconRepository = mockIconRepository
        )
        val collection: Job = backgroundScope.launch { repository.launchableState.collect() }
        try {
            finishPendingWork()

            // Act & Assert
            assertEquals(inputApp.defaultIcon, repository.launchableState.first().app(key = inputApp.key).icon)

            inputSettings.value = createSettings(iconPack = TEST_ICON_PACK_PACKAGE, autoFill = true)
            finishPendingWork()

            assertEquals(expectedAutoFilledIcon, repository.launchableState.first().app(key = inputApp.key).icon)
        } finally {
            collection.cancel()
        }
    }

    @Test
    fun `does nothing with Auto-fill on and the System pack`() = databaseTest {
        // Arrange
        val inputApp: App = createApp(name = "Uncovered", packageName = "com.example.uncovered")
        val mockIconRepository: IIconRepository = createIconRepositoryMock(
            inputIcon = inputApp.defaultIcon,
            appIcons = emptyMap(),
            autoFilledIcons = mapOf(
                inputApp.key to Icon.PackDrawableIcon(packPackageName = SECOND_ICON_PACK_PACKAGE, drawableName = "mail")
            )
        )
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputApp)),
            preferencesRepository = createPreferencesRepositoryMock(
                settings = createSettings(iconPack = null, autoFill = true)
            ),
            mockIconRepository = mockIconRepository
        )

        // Act
        val actualState: LaunchableState = loadedState(repository)

        // Assert
        assertEquals(inputApp.defaultIcon, actualState.app(key = inputApp.key).icon)
        coVerify(exactly = 0) { mockIconRepository.getAppIcons(any(), any()) }
        coVerify(exactly = 0) { mockIconRepository.getAutoFilledAppIcons(any(), any()) }
    }

    @Test
    fun `does not apply Auto-fill while the Icon style is Dots`() = databaseTest {
        // Arrange
        val inputApp: App = createApp(name = "Uncovered", packageName = "com.example.uncovered")
        val mockIconRepository: IIconRepository = createIconRepositoryMock(
            inputIcon = inputApp.defaultIcon,
            appIcons = emptyMap(),
            autoFilledIcons = mapOf(
                inputApp.key to Icon.PackDrawableIcon(packPackageName = SECOND_ICON_PACK_PACKAGE, drawableName = "mail")
            )
        )
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputApp)),
            preferencesRepository = createPreferencesRepositoryMock(
                settings = createSettings(
                    iconPack = TEST_ICON_PACK_PACKAGE,
                    iconStyle = IconStyle.DOTS,
                    autoFill = true
                )
            ),
            mockIconRepository = mockIconRepository
        )

        // Act
        val actualState: LaunchableState = loadedState(repository)

        // Assert
        assertEquals(
            Icon.DotIcon.DominantDotIcon(icon = inputApp.defaultIcon),
            actualState.app(key = inputApp.key).icon
        )
        coVerify(exactly = 0) { mockIconRepository.getAutoFilledAppIcons(any(), any()) }
    }

    @Test
    fun `resolves a Custom icon ahead of the global icon pack`() = databaseTest {
        val fixture: CustomIconFixture = createCustomIconFixture()

        val actualState: LaunchableState = loadedState(fixture.repository)
        val actualCustomApp: App = actualState.app(key = fixture.customApp.key)
        val actualPlainApp: App = actualState.app(key = fixture.plainApp.key)

        assertEquals(fixture.expectedCustomIcon, actualCustomApp.icon)
        assertEquals(fixture.expectedFirstPackPlainIcon, actualPlainApp.icon)
    }

    @Test
    fun `restores a Custom icon when switching packs away and back`() = databaseTest {
        val fixture: CustomIconFixture = createCustomIconFixture()
        val collection: Job = backgroundScope.launch { fixture.repository.launchableState.collect() }
        try {
            finishPendingWork()
            val actualBeforeChange: LaunchableState = fixture.repository.launchableState.first()

            fixture.settings.value = createSettings(iconPack = SECOND_ICON_PACK_PACKAGE)
            finishPendingWork()

            val actualAfterChange: LaunchableState = fixture.repository.launchableState.first()
            assertEquals(fixture.expectedCustomIcon, actualBeforeChange.app(key = fixture.customApp.key).icon)
            assertEquals(fixture.expectedFirstPackPlainIcon, actualBeforeChange.app(key = fixture.plainApp.key).icon)
            assertEquals(fixture.customApp.defaultIcon, actualAfterChange.app(key = fixture.customApp.key).icon)
            assertEquals(fixture.expectedSecondPackPlainIcon, actualAfterChange.app(key = fixture.plainApp.key).icon)

            fixture.settings.value = createSettings(iconPack = TEST_ICON_PACK_PACKAGE)
            finishPendingWork()

            val actualRestoredState: LaunchableState = fixture.repository.launchableState.first()
            assertEquals(fixture.expectedCustomIcon, actualRestoredState.app(key = fixture.customApp.key).icon)
            assertEquals(fixture.expectedFirstPackPlainIcon, actualRestoredState.app(key = fixture.plainApp.key).icon)
        } finally {
            collection.cancel()
        }
    }

    @Test
    fun `switching packs never emits the new pack's icons with the old pack's Custom icon`() = databaseTest {
        // Arrange
        val fixture: CustomIconFixture = createCustomIconFixture()

        // Act & Assert
        fixture.repository.launchableState.test {
            finishPendingWork()
            val actualInitialState: LaunchableState = expectMostRecentItem()
            assertEquals(fixture.expectedCustomIcon, actualInitialState.app(key = fixture.customApp.key).icon)
            assertEquals(fixture.expectedFirstPackPlainIcon, actualInitialState.app(key = fixture.plainApp.key).icon)

            fixture.settings.value = createSettings(iconPack = SECOND_ICON_PACK_PACKAGE)

            val actualChangedState: LaunchableState = awaitItem()
            assertEquals(fixture.customApp.defaultIcon, actualChangedState.app(key = fixture.customApp.key).icon)
            assertEquals(fixture.expectedSecondPackPlainIcon, actualChangedState.app(key = fixture.plainApp.key).icon)
            expectNoEvents()
        }
    }

    @Test
    fun `a gallery pick under an active pack choice resolves once with the gallery icon`() = databaseTest {
        // Arrange
        val fixture: PackChoiceFixture = createPackChoiceFixture()
        // Act & Assert
        assertResolvesOnce(fixture = fixture, expectedIcon = Icon.ImageIcon(fileName = TEST_GALLERY_ICON_FILE_NAME)) {
            fixture.preferencesRepository.setCustomIcon(item = fixture.app, icon = CustomIcon.Image(fileName = TEST_GALLERY_ICON_FILE_NAME))
        }
    }

    @Test
    fun `resetting a Custom icon under an active pack choice resolves once with the normal icon`() = databaseTest {
        // Arrange
        val fixture: PackChoiceFixture = createPackChoiceFixture(galleryIcon = CustomIcon.Image(fileName = TEST_GALLERY_ICON_FILE_NAME))
        // Act & Assert
        assertResolvesOnce(fixture = fixture, expectedIcon = fixture.app.defaultIcon) {
            fixture.preferencesRepository.resetCustomIcon(item = fixture.app)
        }
    }

    @Test
    fun `resetting every Custom icon under an active pack choice resolves once with the normal icon`() = databaseTest {
        // Arrange
        val fixture: PackChoiceFixture = createPackChoiceFixture(galleryIcon = CustomIcon.Image(fileName = TEST_GALLERY_ICON_FILE_NAME))
        // Act & Assert
        assertResolvesOnce(fixture = fixture, expectedIcon = fixture.app.defaultIcon) {
            fixture.preferencesRepository.resetCustomIcons()
        }
    }

    @Test
    fun `falls back to the global icon pack when the Custom icon's drawable is gone and keeps it stored`() = databaseTest {
        val inputApp: App = createApp(name = ORIGINAL_NAME, packageName = APP_PACKAGE_NAME)
        val inputCustomIcon: CustomIcon = PACK_CUSTOM_ICON.customIcon
        val expectedGlobalIcon: Icon = Icon.PackIcon(
            componentName = inputComponentName,
            packPackageName = TEST_ICON_PACK_PACKAGE,
            resId = ICON_PACK_RES_ID
        )
        val mockIconRepository: IIconRepository = createIconRepositoryMock(
            inputIcon = expectedGlobalIcon
        )
        seedPackCustomIcon(key = inputApp.key, iconPack = TEST_ICON_PACK_PACKAGE, icon = inputCustomIcon)
        database.getSettingsDao().upsert(createSettings(iconPack = TEST_ICON_PACK_PACKAGE))
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputApp)),
            preferencesRepository = createPreferencesRepository(),
            mockIconRepository = mockIconRepository
        )

        val actualApp: App = loadedState(repository).launchables.filterIsInstance<App>().single()

        assertEquals(expectedGlobalIcon, actualApp.icon)
        assertEquals(
            LaunchablePackCustomIconRecord(key = inputApp.key, iconPack = TEST_ICON_PACK_PACKAGE, icon = inputCustomIcon),
            database.getLaunchablePackCustomIconDao().getAll().single()
        )
    }

    @Test
    fun `falls back to the default icon when the Custom icon's drawable and the global pack are gone`() = databaseTest {
        val inputApp: App = createApp(name = ORIGINAL_NAME, packageName = APP_PACKAGE_NAME)
        val inputCustomIcon: CustomIcon = PACK_CUSTOM_ICON.customIcon
        val mockIconRepository: IIconRepository = createIconRepositoryMock(
            inputIcon = Icon.ActivityIcon(inputComponentName, UNKNOWN_APP_UPDATE_TIME)
        )
        seedPackCustomIcon(key = inputApp.key, iconPack = SYSTEM_ICON_PACK_KEY, icon = inputCustomIcon)
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputApp)),
            preferencesRepository = createPreferencesRepository(),
            mockIconRepository = mockIconRepository
        )

        val actualApp: App = loadedState(repository).launchables.filterIsInstance<App>().single()

        assertEquals(inputApp.defaultIcon, actualApp.icon)
        assertEquals(
            LaunchablePackCustomIconRecord(key = inputApp.key, iconPack = SYSTEM_ICON_PACK_KEY, icon = inputCustomIcon),
            database.getLaunchablePackCustomIconDao().getAll().single()
        )
    }

    @Test
    fun `re-resolves Custom icons when an Icon pack update keeps the pack set and drops its drawables`() = databaseTest {
        val inputProfile: ProfileInfo = createProfileInfo(userId = PERSONAL_USER_ID)
        val inputApp: App = createApp(name = ORIGINAL_NAME, packageName = APP_PACKAGE_NAME, profileInfo = inputProfile)
        val inputKey: ShortcutKey = ShortcutKey(packageName = APP_PACKAGE_NAME, id = FIRST_SHORTCUT_ID, profile = inputProfile.user)
        val inputResolution: MutableStateFlow<ShortcutResolution> = MutableStateFlow(
            ShortcutResolution(
                shortcuts = mapOf(
                    inputKey to createShortcut(
                        packageName = APP_PACKAGE_NAME,
                        profile = inputProfile.user,
                        longLabel = "Example site"
                    )
                )
            )
        )
        val inputFolder: Folder = Folder(folderId = FOLDER_ID)
        val inputCustomIcon: CustomIcon = PACK_CUSTOM_ICON.customIcon
        val expectedCustomIcon: Icon = PACK_CUSTOM_ICON.resolvedIcon
        val inputProfileState: ProfileSourceState = ProfileSourceState(profiles = listOf(inputProfile))
        val mockProfileSource: IProfileSource = createProfileSourceMock(state = inputProfileState)
        val expectedGlobalIcon: Icon.PackIcon = Icon.PackIcon(
            componentName = inputComponentName,
            packPackageName = TEST_ICON_PACK_PACKAGE,
            resId = ICON_PACK_RES_ID
        )
        val mockIconPackSource: IIconPackSource = createIconPackSourceMock(
            packPackageName = TEST_ICON_PACK_PACKAGE,
            icons = setOf(expectedGlobalIcon),
            drawableNames = setOf(TEST_CUSTOM_ICON_DRAWABLE_NAME)
        )
        val iconRepository: IIconRepository = createIconRepository(
            iconPackSource = mockIconPackSource,
            profileSource = mockProfileSource
        )
        database.getFolderDao().insert(FolderRecord(id = inputFolder.folderId))
        seedPackCustomIcon(key = inputApp.key, iconPack = TEST_ICON_PACK_PACKAGE, icon = inputCustomIcon)
        seedPackCustomIcon(key = inputKey.format(), iconPack = TEST_ICON_PACK_PACKAGE, icon = inputCustomIcon)
        seedPackCustomIcon(key = inputFolder.key, iconPack = TEST_ICON_PACK_PACKAGE, icon = inputCustomIcon)
        database.getSettingsDao().upsert(createSettings(iconPack = TEST_ICON_PACK_PACKAGE))
        val launchableRepository: ILaunchableRepository = createStandaloneShortcutRepository(
            inputKey = inputKey,
            inputResolution = inputResolution,
            mockProfileSource = mockProfileSource,
            mockPreferencesRepository = createPreferencesRepository(),
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputApp)),
            mockIconRepository = iconRepository
        )
        val collection: Job = backgroundScope.launch { launchableRepository.launchableState.collect() }
        try {
            finishPendingWork()
            val actualInitialState: LaunchableState = launchableRepository.launchableState.first()
            assertEquals(expectedCustomIcon, actualInitialState.launchableFor(inputApp.key)?.icon)
            assertEquals(expectedCustomIcon, actualInitialState.launchableFor(inputKey.format())?.icon)
            assertEquals(expectedCustomIcon, actualInitialState.launchableFor(inputFolder.key)?.icon)

            every { mockIconPackSource.availableDrawableNames(TEST_ICON_PACK_PACKAGE, any()) } returns emptySet()
            inputProfileState.changes.emit(
                ProfileChange.PackageChanged(user = inputProfile.user, packageName = TEST_ICON_PACK_PACKAGE)
            )
            finishPendingWork()

            val actualGlobalFallbackState: LaunchableState = launchableRepository.launchableState.first()
            assertEquals(expectedGlobalIcon, actualGlobalFallbackState.launchableFor(inputApp.key)?.icon)
            assertEquals(inputFolder.defaultIcon, actualGlobalFallbackState.launchableFor(inputFolder.key)?.icon)
            assertEquals(
                Icon.ShortcutIcon(packageName = APP_PACKAGE_NAME, shortcutId = FIRST_SHORTCUT_ID, profile = inputProfile.user),
                actualGlobalFallbackState.launchableFor(inputKey.format())?.icon
            )
            assertEquals(
                listOf(inputCustomIcon, inputCustomIcon, inputCustomIcon),
                database.getLaunchablePackCustomIconDao().getAll().sortedBy { record: LaunchablePackCustomIconRecord -> record.key }
                    .map { record: LaunchablePackCustomIconRecord -> record.icon }
            )

            every { mockIconPackSource.appIcons(packPackageName = TEST_ICON_PACK_PACKAGE) } returns emptySet()
            inputProfileState.changes.emit(
                ProfileChange.PackageChanged(user = inputProfile.user, packageName = TEST_ICON_PACK_PACKAGE)
            )
            finishPendingWork()

            val actualDefaultFallbackState: LaunchableState = launchableRepository.launchableState.first()
            assertEquals(inputApp.defaultIcon, actualDefaultFallbackState.launchableFor(inputApp.key)?.icon)
            assertEquals(
                listOf(inputCustomIcon, inputCustomIcon, inputCustomIcon),
                database.getLaunchablePackCustomIconDao().getAll().sortedBy { record: LaunchablePackCustomIconRecord -> record.key }
                    .map { record: LaunchablePackCustomIconRecord -> record.icon }
            )

            every {
                mockIconPackSource.availableDrawableNames(TEST_ICON_PACK_PACKAGE, any())
            } returns setOf(TEST_CUSTOM_ICON_DRAWABLE_NAME)
            inputProfileState.changes.emit(
                ProfileChange.PackageChanged(user = inputProfile.user, packageName = TEST_ICON_PACK_PACKAGE)
            )
            finishPendingWork()

            val actualRestoredState: LaunchableState = launchableRepository.launchableState.first()
            assertEquals(expectedCustomIcon, actualRestoredState.launchableFor(inputApp.key)?.icon)
            assertEquals(expectedCustomIcon, actualRestoredState.launchableFor(inputKey.format())?.icon)
            assertEquals(expectedCustomIcon, actualRestoredState.launchableFor(inputFolder.key)?.icon)
        } finally {
            collection.cancel()
        }
    }

    @Test
    fun `keeps the Profile badge on a Custom icon`() = databaseTest {
        val inputWorkProfile: ProfileInfo = createProfileInfo(userId = WORK_USER_ID, kind = ProfileKind.Work)
        val inputApp: App = createApp(name = ORIGINAL_NAME, packageName = APP_PACKAGE_NAME, profileInfo = inputWorkProfile)
        val inputCustomIcon: CustomIcon = PACK_CUSTOM_ICON.customIcon
        val expectedCustomIcon: Icon = Icon.ProfileIcon(
            icon = PACK_CUSTOM_ICON.resolvedIcon,
            profile = inputWorkProfile.user
        )
        val mockIconRepository: IIconRepository = createIconRepositoryMock(
            inputIcon = inputApp.defaultIcon,
            availableCustomIcons = setOf(inputCustomIcon)
        )
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputApp)),
            preferencesRepository = createPreferencesRepositoryMock(
                packCustomIcons = listOf(
                    LaunchablePackCustomIconRecord(
                        key = inputApp.key,
                        iconPack = SYSTEM_ICON_PACK_KEY,
                        icon = inputCustomIcon
                    )
                )
            ),
            mockIconRepository = mockIconRepository
        )

        val actualApp: App = loadedState(repository).launchables.filterIsInstance<App>().single()

        assertEquals(expectedCustomIcon, actualApp.icon)
    }

    @Test
    fun `Folders appear in the group for their resolved names`() = databaseTest {
        val folderDao: FolderDao = database.getFolderDao()
        folderDao.insert(FolderRecord(id = 1L))
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(),
            preferencesRepository = createPreferencesRepositoryMock(
                customizations = listOf(LaunchableCustomization(key = Folder(folderId = 1L).key, name = "Games"))
            ),
            folderDao = folderDao
        )

        val actualState: LaunchableState = loadedState(repository)
        val actualFolder: Folder = actualState.launchables.filterIsInstance<Folder>().single()
        val actualGroup: LaunchableGroup.InitialGroup = actualState.listedGroups
            .filterIsInstance<LaunchableGroup.InitialGroup>()
            .single { group -> group.label == "G" }

        assertEquals("Games", actualFolder.name)
        assertEquals(listOf("★", "G", "⌂"), actualState.groups.map { group -> group.label })
        assertEquals(listOf(actualFolder), actualGroup.items)
    }

    @Test
    fun `groups Folders alongside Apps by their first character`() = databaseTest {
        val folderDao: FolderDao = database.getFolderDao()
        folderDao.insert(FolderRecord(id = 1L))
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(
                inputApps = listOf(createApp(name = ORIGINAL_NAME, packageName = APP_PACKAGE_NAME))
            ),
            folderDao = folderDao
        )

        val actualState: LaunchableState = loadedState(repository)
        val actualFolder: Folder = actualState.launchables.filterIsInstance<Folder>().single()
        val actualFolderGroup: LaunchableGroup.InitialGroup = actualState.listedGroups
            .filterIsInstance<LaunchableGroup.InitialGroup>()
            .single { group -> group.label == "F" }

        assertEquals(listOf("★", "F", "O", "⌂"), actualState.groups.map { group -> group.label })
        assertEquals(listOf(actualFolder), actualFolderGroup.items)
    }

    @Test
    fun `hides Folder members from the App List but keeps them launchable`() = databaseTest {
        val inputApp: App = createApp(name = ORIGINAL_NAME, packageName = APP_PACKAGE_NAME)
        val inputFolder: Folder = Folder(folderId = 1L)
        val folderDao: FolderDao = database.getFolderDao()
        folderDao.insert(FolderRecord(id = 1L))
        val popupDao: PopupDao = database.getPopupDao()
        popupDao.insertItems(listOf(PopupItemRecord(ownerKey = inputFolder.key, itemKey = inputApp.key, position = 0)))
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputApp)),
            folderDao = folderDao,
            popupDao = popupDao
        )

        val actualState: LaunchableState = loadedState(repository)

        assertEquals(listOf("★", "F", "⌂"), actualState.groups.map { group -> group.label })
        assertTrue(actualState.launchables.any { launchable -> launchable.key == inputApp.key })
        assertTrue(actualState.pickerGroups.any { group -> group.items.any { item -> item.key == inputApp.key } })
    }

    @Test
    fun `hides and unhides an app from the App List and Rail marks while keeping it launchable and in the pickers`() = databaseTest {
        val inputApp: App = createApp(name = ORIGINAL_NAME, packageName = APP_PACKAGE_NAME)
        val inputCustomIcon: CustomIcon = PACK_CUSTOM_ICON.customIcon
        val expectedCustomIcon: Icon = PACK_CUSTOM_ICON.resolvedIcon
        val inputCustomizationDao: LaunchableCustomizationDao = database.getLaunchableCustomizationDao()
        inputCustomizationDao.setName(key = inputApp.key, name = RENAMED_NAME)
        seedPackCustomIcon(key = inputApp.key, iconPack = SYSTEM_ICON_PACK_KEY, icon = inputCustomIcon)
        inputCustomizationDao.setHidden(key = inputApp.key, hidden = true)
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputApp)),
            preferencesRepository = createPreferencesRepository(launchableCustomizationDao = inputCustomizationDao),
            mockIconRepository = createIconRepositoryMock(
                inputIcon = Icon.ActivityIcon(inputComponentName, UNKNOWN_APP_UPDATE_TIME),
                availableCustomIcons = setOf(inputCustomIcon)
            )
        )

        val actualState: LaunchableState = loadedState(repository)
        val actualApp: Launchable = actualState.launchableFor(inputApp.key) ?: throw AssertionError("Missing App")

        assertEquals(setOf(inputApp.key), actualState.hiddenKeys)
        assertEquals(listOf("★", "⌂"), actualState.groupsFor(includeHidden = false).map { group -> group.label })
        assertEquals(listOf("★", "R", "⌂"), actualState.groupsFor(includeHidden = true).map { group -> group.label })
        assertTrue(
            actualState.listedGroupsFor(includeHidden = true).any { group -> group.items.any { item -> item.key == inputApp.key } }
        )
        assertTrue(actualState.pickerGroups.any { group -> group.items.any { item -> item.key == inputApp.key } })
        assertEquals(RENAMED_NAME, actualApp.name)
        assertEquals(expectedCustomIcon, actualApp.icon)
        assertEquals(listOf(actualApp), actualState.hiddenApps)

        inputCustomizationDao.setHidden(key = inputApp.key, hidden = false)

        val actualUnhiddenState: LaunchableState = loadedState(repository)
        assertEquals(emptyList<Launchable>(), actualUnhiddenState.hiddenApps)
        assertEquals(listOf("★", "R", "⌂"), actualUnhiddenState.groupsFor(includeHidden = false).map { group -> group.label })
        assertTrue(actualUnhiddenState.listedGroups.any { group -> group.items.any { item -> item.key == inputApp.key } })
    }

    @Test
    fun `keeps a Hidden app's Favorite, Folder membership and Added item in place`() = databaseTest {
        val inputApp: App = createApp(name = ORIGINAL_NAME, packageName = APP_PACKAGE_NAME)
        val inputOwner: App = createApp(name = "Owner", packageName = "com.example.owner")
        val inputFolder: Folder = Folder(folderId = FOLDER_ID)
        database.getFolderDao().insert(FolderRecord(id = FOLDER_ID))
        database.getPopupDao().insertItems(
            listOf(
                PopupItemRecord(ownerKey = inputFolder.key, itemKey = inputApp.key, position = FIRST_POSITION),
                PopupItemRecord(ownerKey = inputOwner.key, itemKey = inputApp.key, position = FIRST_POSITION)
            )
        )
        seedFavorite(key = inputApp.key, position = FIRST_POSITION)
        val inputCustomizationDao: LaunchableCustomizationDao = database.getLaunchableCustomizationDao()
        inputCustomizationDao.setHidden(key = inputApp.key, hidden = true)
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputApp, inputOwner)),
            preferencesRepository = createPreferencesRepository(launchableCustomizationDao = inputCustomizationDao),
            folderDao = database.getFolderDao(),
            popupDao = database.getPopupDao()
        )
        val favoritesRepository: IFavoritesRepositoryImpl = createFavoritesRepository(
            favoriteDao = database.getFavoriteDao(),
            launchableRepository = repository
        )
        val popups: IPopupRepository = createPopupRepository(
            popupDao = database.getPopupDao(),
            launchableRepository = repository,
            scope = backgroundScope,
            shortcutSource = createShortcutSourceMock(),
            widgetAreaRepository = createWidgetAreaRepositoryMock(),
            appWidgetHost = createAppWidgetHostMock()
        )
        val collection: Job = backgroundScope.launch { repository.launchableState.collect() }
        try {
            finishPendingWork()
            val actualState: LaunchableState = repository.launchableState.first()

            assertTrue(actualState.launchables.any { launchable -> launchable.key == inputApp.key })
            assertEquals(listOf(inputApp), favoritesRepository.favorites.first())
            assertEquals(listOf(inputApp.key), visiblePopupItemKeys(popups = popups, owner = inputFolder))
            assertEquals(listOf(inputApp.key), visiblePopupItemKeys(popups = popups, owner = inputOwner))
        } finally {
            collection.cancel()
        }
    }

    @Test
    fun `hides a work App's copy only`() = databaseTest {
        val inputPersonalProfile: ProfileInfo = createProfileInfo(userId = PERSONAL_USER_ID)
        val inputWorkProfile: ProfileInfo = createProfileInfo(userId = WORK_USER_ID, kind = ProfileKind.Work)
        val inputPersonalApp: App = createApp(
            name = "Personal",
            packageName = APP_PACKAGE_NAME,
            profileInfo = inputPersonalProfile
        )
        val inputWorkApp: App = createApp(name = "Work", packageName = APP_PACKAGE_NAME, profileInfo = inputWorkProfile)
        val inputCustomizationDao: LaunchableCustomizationDao = database.getLaunchableCustomizationDao()
        inputCustomizationDao.setHidden(key = inputWorkApp.key, hidden = true)
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputPersonalApp, inputWorkApp)),
            preferencesRepository = createPreferencesRepository(launchableCustomizationDao = inputCustomizationDao),
            mockProfileSource = createProfileSourceMock(
                state = ProfileSourceState(profiles = listOf(inputPersonalProfile, inputWorkProfile))
            )
        )

        val actualState: LaunchableState = loadedState(repository)
        val actualAppListKeys: List<String> = actualState.listedGroups
            .flatMap { group -> group.items }
            .filterIsInstance<App>()
            .map { app -> app.key }

        assertEquals(listOf(inputPersonalApp.key), actualAppListKeys)
        assertEquals(setOf(inputWorkApp.key), actualState.hiddenKeys)
        assertTrue(actualState.launchables.any { launchable -> launchable.key == inputWorkApp.key })
    }

    @Test
    fun `keeps a Hidden private App hidden across the Private Space Lock and Unlock`() = databaseTest {
        val inputPrivateProfile: ProfileInfo = createProfileInfo(userId = PRIVATE_USER_ID, kind = ProfileKind.Private)
        val inputPrivateApp: App = createApp(
            name = "Secret",
            packageName = PRIVATE_PACKAGE_NAME,
            profileInfo = inputPrivateProfile
        )
        val inputProfileState: ProfileSourceState = ProfileSourceState(profiles = listOf(inputPrivateProfile))
        val inputCustomizationDao: LaunchableCustomizationDao = database.getLaunchableCustomizationDao()
        inputCustomizationDao.setHidden(key = inputPrivateApp.key, hidden = true)
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputPrivateApp)),
            preferencesRepository = createPreferencesRepository(launchableCustomizationDao = inputCustomizationDao),
            mockProfileSource = createProfileSourceMock(state = inputProfileState)
        )

        val actualUnlockedState: LaunchableState = loadedState(repository)
        assertTrue(actualUnlockedState.launchables.any { launchable -> launchable.key == inputPrivateApp.key })
        assertTrue(actualUnlockedState.listedGroups.none { group -> group.items.any { item -> item.key == inputPrivateApp.key } })
        assertEquals(listOf(inputPrivateApp), actualUnlockedState.hiddenApps)

        inputProfileState.profiles.value = listOf(inputPrivateProfile.copy(isQuiet = true))
        val actualLockedState: LaunchableState = loadedState(repository)
        assertFalse(actualLockedState.launchables.any { launchable -> launchable.key == inputPrivateApp.key })
        assertEquals(emptyList<Launchable>(), actualLockedState.hiddenApps)

        inputProfileState.profiles.value = listOf(inputPrivateProfile)
        val actualRestoredState: LaunchableState = loadedState(repository)
        assertTrue(actualRestoredState.launchables.any { launchable -> launchable.key == inputPrivateApp.key })
        assertTrue(actualRestoredState.listedGroups.none { group -> group.items.any { item -> item.key == inputPrivateApp.key } })
        assertEquals(listOf(inputPrivateApp), actualRestoredState.hiddenApps)
    }

    @Test
    fun `keeps a Hidden work App hidden while its Profile is Paused`() = databaseTest {
        val inputWorkProfile: ProfileInfo = createProfileInfo(userId = WORK_USER_ID, kind = ProfileKind.Work, isQuiet = true)
        val inputWorkApp: App = createApp(name = "Work", packageName = APP_PACKAGE_NAME, profileInfo = inputWorkProfile)
        val inputCustomizationDao: LaunchableCustomizationDao = database.getLaunchableCustomizationDao()
        inputCustomizationDao.setHidden(key = inputWorkApp.key, hidden = true)
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputWorkApp)),
            preferencesRepository = createPreferencesRepository(launchableCustomizationDao = inputCustomizationDao),
            mockProfileSource = createProfileSourceMock(profile = inputWorkProfile)
        )

        val actualState: LaunchableState = loadedState(repository)
        val actualApp: Launchable = actualState.launchableFor(inputWorkApp.key) ?: throw AssertionError("Missing App")

        assertEquals(listOf("★", "⌂"), actualState.groupsFor(includeHidden = false).map { group -> group.label })
        assertTrue(actualState.listedGroupsFor(includeHidden = true).any { group -> group.items.contains(actualApp) })
        assertTrue(actualApp.isPaused)
    }

    @Test
    fun `removes a Hidden app's customization once the App is uninstalled`() = databaseTest {
        val inputApp: App = createApp(name = ORIGINAL_NAME, packageName = APP_PACKAGE_NAME)
        val inputAppState: MutableStateFlow<List<App>?> = MutableStateFlow(listOf(inputApp))
        val inputCustomizationDao: LaunchableCustomizationDao = database.getLaunchableCustomizationDao()
        inputCustomizationDao.setHidden(key = inputApp.key, hidden = true)
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputAppState = inputAppState),
            preferencesRepository = createPreferencesRepository(launchableCustomizationDao = inputCustomizationDao)
        )
        val collection: Job = backgroundScope.launch { repository.launchableState.collect() }
        try {
            finishPendingWork()
            assertEquals(1, inputCustomizationDao.getAll().size)

            inputAppState.value = emptyList()
            finishPendingWork()

            assertTrue(inputCustomizationDao.getAll().isEmpty())
        } finally {
            collection.cancel()
        }
    }

    @Test
    fun `lists Hidden apps by resolved name with their resolved icons`() = databaseTest {
        val inputApp: App = createApp(name = "Maps", packageName = APP_PACKAGE_NAME)
        val inputRenamedApp: App = createApp(name = "Zeta", packageName = PLAIN_APP_PACKAGE_NAME)
        val inputVisibleApp: App = createApp(name = "Visible", packageName = "com.example.visible")
        val inputCustomIcon: CustomIcon = PACK_CUSTOM_ICON.customIcon
        val expectedCustomIcon: Icon = PACK_CUSTOM_ICON.resolvedIcon
        val inputCustomizationDao: LaunchableCustomizationDao = database.getLaunchableCustomizationDao()
        inputCustomizationDao.setHidden(key = inputApp.key, hidden = true)
        inputCustomizationDao.setHidden(key = inputRenamedApp.key, hidden = true)
        inputCustomizationDao.setName(key = inputRenamedApp.key, name = "Alpha")
        seedPackCustomIcon(key = inputApp.key, iconPack = SYSTEM_ICON_PACK_KEY, icon = inputCustomIcon)
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputApp, inputRenamedApp, inputVisibleApp)),
            preferencesRepository = createPreferencesRepository(launchableCustomizationDao = inputCustomizationDao),
            mockIconRepository = createIconRepositoryMock(
                inputIcon = inputRenamedApp.defaultIcon,
                availableCustomIcons = setOf(inputCustomIcon)
            )
        )

        val actualHiddenApps: List<Launchable> = loadedState(repository).hiddenApps

        assertEquals(listOf("Alpha", "Maps"), actualHiddenApps.map { launchable -> launchable.name })
        assertEquals(listOf(inputRenamedApp.defaultIcon, expectedCustomIcon), actualHiddenApps.map { launchable -> launchable.icon })
    }

    @Test
    fun `ignores and removes a name customization stored under a package-level key`() = databaseTest {
        val inputApp: App = createApp(name = ORIGINAL_NAME, packageName = APP_PACKAGE_NAME)
        val inputPackageKey: String = inputApp.packageLevelKey()
        val inputCustomizationDao: LaunchableCustomizationDao = database.getLaunchableCustomizationDao()
        inputCustomizationDao.setName(key = inputPackageKey, name = RENAMED_NAME)
        inputCustomizationDao.setName(key = inputApp.key, name = CURRENT_NAME)
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputApp)),
            preferencesRepository = createPreferencesRepository(launchableCustomizationDao = inputCustomizationDao)
        )

        val actualState: LaunchableState = loadedState(repository)

        assertEquals(CURRENT_NAME, actualState.singleAppName())
        assertEquals(listOf(LaunchableCustomization(key = inputApp.key, name = CURRENT_NAME)), customizations())
    }

    @Test
    fun `does not hide an App referenced by a package-level Folder member key`() = databaseTest {
        val inputApp: App = createApp(name = ORIGINAL_NAME, packageName = APP_PACKAGE_NAME)
        val inputFolder: Folder = Folder(folderId = 1L)
        val folderDao: FolderDao = database.getFolderDao()
        folderDao.insert(FolderRecord(id = 1L))
        val popupDao: PopupDao = database.getPopupDao()
        popupDao.insertItems(
            listOf(PopupItemRecord(ownerKey = inputFolder.key, itemKey = inputApp.packageLevelKey(), position = 0))
        )
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputApp)),
            folderDao = folderDao,
            popupDao = popupDao
        )

        val actualState: LaunchableState = loadedState(repository)
        val actualAppListKeys: List<String> = actualState.listedGroups
            .flatMap { group -> group.items }
            .filterIsInstance<App>()
            .map { app -> app.key }

        assertEquals(listOf("★", "F", "O", "⌂"), actualState.groups.map { group -> group.label })
        assertEquals(listOf(inputApp.key), actualAppListKeys)
    }

    @Test
    fun `keeps a Favorite, Folder place, Pop-up, name, Custom icons and Hidden state across an activity swap`() = databaseTest {
        val inputOriginalApp: App = createApp(name = ORIGINAL_NAME, packageName = APP_PACKAGE_NAME)
        val inputRemainingApp: App = inputOriginalApp.afterActivityAliasSwap()
        val inputOtherApp: App = createApp(name = "Other", packageName = "com.example.other")
        val inputFolder: Folder = Folder(folderId = FOLDER_ID)
        database.getFolderDao().insert(FolderRecord(id = FOLDER_ID))
        database.getPopupDao().insertItems(
            listOf(
                PopupItemRecord(ownerKey = inputFolder.key, itemKey = inputOriginalApp.key, position = FIRST_POSITION),
                PopupItemRecord(ownerKey = inputOriginalApp.key, itemKey = inputOtherApp.key, position = FIRST_POSITION)
            )
        )
        database.getPopupDao().insertHiddenShortcut(ownerKey = inputOriginalApp.key, shortcutId = FIRST_SHORTCUT_ID)
        seedFavorite(key = inputOriginalApp.key, position = FIRST_POSITION)
        val inputCustomIcon: CustomIcon = PACK_CUSTOM_ICON.customIcon
        val expectedCustomIcon: Icon = PACK_CUSTOM_ICON.resolvedIcon
        val inputCustomizationDao: LaunchableCustomizationDao = database.getLaunchableCustomizationDao()
        inputCustomizationDao.setName(key = inputOriginalApp.key, name = RENAMED_NAME)
        inputCustomizationDao.setIcon(
            key = inputOriginalApp.key,
            icon = CustomIcon.Image(fileName = TEST_CUSTOM_ICON_DRAWABLE_NAME)
        )
        inputCustomizationDao.setHidden(key = inputOriginalApp.key, hidden = true)
        seedPackCustomIcon(key = inputOriginalApp.key, iconPack = SYSTEM_ICON_PACK_KEY, icon = inputCustomIcon)
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputRemainingApp, inputOtherApp)),
            preferencesRepository = createPreferencesRepository(launchableCustomizationDao = inputCustomizationDao),
            mockIconRepository = createIconRepositoryMock(
                inputIcon = Icon.ActivityIcon(inputComponentName, UNKNOWN_APP_UPDATE_TIME),
                availableCustomIcons = setOf(inputCustomIcon)
            ),
            folderDao = database.getFolderDao(),
            popupDao = database.getPopupDao()
        )
        val favoritesRepository: IFavoritesRepositoryImpl = createFavoritesRepository(
            favoriteDao = database.getFavoriteDao(),
            launchableRepository = repository
        )
        val popups: IPopupRepository = createPopupRepository(
            popupDao = database.getPopupDao(),
            launchableRepository = repository,
            scope = backgroundScope,
            shortcutSource = createShortcutSourceMock(),
            widgetAreaRepository = createWidgetAreaRepositoryMock(),
            appWidgetHost = createAppWidgetHostMock()
        )
        val collection: Job = backgroundScope.launch { repository.launchableState.collect() }
        try {
            finishPendingWork()
            val actualState: LaunchableState = repository.launchableState.first()
            val actualApp: Launchable = actualState.launchableFor(inputOriginalApp.key) ?: throw AssertionError("Missing App")

            assertEquals(inputRemainingApp.key, actualApp.key)
            assertEquals(RENAMED_NAME, actualApp.name)
            assertEquals(expectedCustomIcon, actualApp.icon)
            assertTrue(actualState.isHidden(launchable = actualApp))
            assertEquals(listOf(actualApp), actualState.hiddenApps)
            assertEquals(listOf(actualApp), favoritesRepository.favorites.first())
            assertEquals(listOf(inputOriginalApp.key), favoriteRecords().map { record -> record.key })
            assertEquals(
                listOf(
                    LaunchableCustomization(
                        key = inputOriginalApp.key,
                        name = RENAMED_NAME,
                        icon = CustomIcon.Image(fileName = TEST_CUSTOM_ICON_DRAWABLE_NAME),
                        isHidden = true
                    )
                ),
                customizations()
            )
            assertEquals(
                listOf(inputOriginalApp.key),
                database.getLaunchablePackCustomIconDao().getAll().map { record: LaunchablePackCustomIconRecord -> record.key }
            )
            assertTrue(actualState.listedGroups.none { group -> group.items.any { item -> item.key == inputRemainingApp.key } })
            assertEquals(listOf(inputRemainingApp.key), visiblePopupItemKeys(popups = popups, owner = inputFolder))
            assertEquals(listOf(inputOtherApp.key), visiblePopupItemKeys(popups = popups, owner = inputRemainingApp))
            assertEquals(setOf(FIRST_SHORTCUT_ID), popups.hiddenShortcuts(ownerKey = inputRemainingApp.key).first())
            assertEquals(
                setOf(FIRST_SHORTCUT_ID),
                popups.hiddenShortcutsByOwner.first()[inputRemainingApp.key]
            )
        } finally {
            collection.cancel()
        }
    }

    @Test
    fun `lets the current key customization row win entirely over a swapped stored row`() = databaseTest {
        val inputOriginalApp: App = createApp(name = ORIGINAL_NAME, packageName = APP_PACKAGE_NAME)
        val inputRemainingApp: App = inputOriginalApp.afterActivityAliasSwap()
        val inputCurrentName: String = "Current name"
        val inputCustomizationDao: LaunchableCustomizationDao = database.getLaunchableCustomizationDao()
        inputCustomizationDao.setName(key = inputOriginalApp.key, name = RENAMED_NAME)
        inputCustomizationDao.setIcon(
            key = inputOriginalApp.key,
            icon = CustomIcon.Image(fileName = TEST_CUSTOM_ICON_DRAWABLE_NAME)
        )
        inputCustomizationDao.setHidden(key = inputOriginalApp.key, hidden = true)
        inputCustomizationDao.setName(key = inputRemainingApp.key, name = inputCurrentName)
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputRemainingApp)),
            preferencesRepository = createPreferencesRepository(launchableCustomizationDao = inputCustomizationDao),
            mockIconRepository = createIconRepositoryMock(
                inputIcon = Icon.ActivityIcon(inputComponentName, UNKNOWN_APP_UPDATE_TIME),
                availableCustomIcons = setOf(CustomIcon.Image(fileName = TEST_CUSTOM_ICON_DRAWABLE_NAME))
            )
        )

        val actualState: LaunchableState = loadedState(repository)
        val actualApp: Launchable = actualState.launchableFor(inputRemainingApp.key) ?: throw AssertionError("Missing App")

        assertEquals(inputCurrentName, actualApp.name)
        assertEquals(Icon.ActivityIcon(inputComponentName, UNKNOWN_APP_UPDATE_TIME), actualApp.icon)
        assertFalse(actualState.isHidden(launchable = actualApp))
        assertTrue(actualState.hiddenApps.isEmpty())
    }

    @Test
    fun `resolves per-pack Custom icons per pack across an activity swap`() = databaseTest {
        val inputOriginalApp: App = createApp(name = ORIGINAL_NAME, packageName = APP_PACKAGE_NAME)
        val inputRemainingApp: App = inputOriginalApp.afterActivityAliasSwap()
        val inputCurrentName: String = "Current name"
        val inputStoredSystemChoice: CustomIcon.PackDrawable = CustomIcon.PackDrawable(
            packPackageName = TEST_ICON_PACK_PACKAGE,
            drawableName = "stored_system_drawable"
        )
        val inputCurrentSystemChoice: CustomIcon.PackDrawable = CustomIcon.PackDrawable(
            packPackageName = TEST_ICON_PACK_PACKAGE,
            drawableName = "current_system_drawable"
        )
        val inputStoredSecondChoice: CustomIcon.PackDrawable = CustomIcon.PackDrawable(
            packPackageName = SECOND_ICON_PACK_PACKAGE,
            drawableName = "stored_second_drawable"
        )
        val expectedCurrentSystemIcon: Icon = Icon.PackDrawableIcon(
            packPackageName = TEST_ICON_PACK_PACKAGE,
            drawableName = "current_system_drawable"
        )
        val expectedStoredSecondIcon: Icon = Icon.PackDrawableIcon(
            packPackageName = SECOND_ICON_PACK_PACKAGE,
            drawableName = "stored_second_drawable"
        )
        val inputSettings: MutableStateFlow<Settings> = MutableStateFlow(createSettings())
        val mockIconRepository: IIconRepository = createIconRepositoryMock(
            inputIcon = Icon.ActivityIcon(inputComponentName, UNKNOWN_APP_UPDATE_TIME),
            availableCustomIcons = setOf(inputStoredSystemChoice, inputCurrentSystemChoice, inputStoredSecondChoice)
        )
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputRemainingApp)),
            preferencesRepository = createPreferencesRepositoryMock(
                customizations = listOf(
                    LaunchableCustomization(key = inputOriginalApp.key, name = RENAMED_NAME),
                    LaunchableCustomization(key = inputRemainingApp.key, name = inputCurrentName)
                ),
                packCustomIcons = listOf(
                    LaunchablePackCustomIconRecord(
                        key = inputOriginalApp.key,
                        iconPack = SYSTEM_ICON_PACK_KEY,
                        icon = inputStoredSystemChoice
                    ),
                    LaunchablePackCustomIconRecord(
                        key = inputRemainingApp.key,
                        iconPack = SYSTEM_ICON_PACK_KEY,
                        icon = inputCurrentSystemChoice
                    ),
                    LaunchablePackCustomIconRecord(
                        key = inputOriginalApp.key,
                        iconPack = SECOND_ICON_PACK_PACKAGE,
                        icon = inputStoredSecondChoice
                    )
                ),
                settingsFlow = inputSettings
            ),
            mockIconRepository = mockIconRepository
        )

        val actualSystemState: LaunchableState = loadedState(repository)
        val actualSystemApp: Launchable =
            actualSystemState.launchableFor(inputRemainingApp.key) ?: throw AssertionError("Missing App")

        assertEquals(inputCurrentName, actualSystemApp.name)
        assertEquals(expectedCurrentSystemIcon, actualSystemApp.icon)

        inputSettings.value = createSettings(iconPack = SECOND_ICON_PACK_PACKAGE)

        val actualSecondState: LaunchableState = loadedState(repository)
        val actualSecondApp: Launchable =
            actualSecondState.launchableFor(inputRemainingApp.key) ?: throw AssertionError("Missing App")

        assertEquals(expectedStoredSecondIcon, actualSecondApp.icon)
    }

    @Test
    fun `ranks by launches recorded under a swapped stored key`() = databaseTest {
        val inputOriginalApp: App = createApp(name = "Alpine", packageName = "com.example.zulu")
        val inputRemainingApp: App = inputOriginalApp.afterActivityAliasSwap()
        val inputOtherApp: App = createApp(name = "Alpha", packageName = "com.example.alpha")
        val inputSettings: MutableStateFlow<Settings> = MutableStateFlow(Settings(appListOrder = AppListOrder.MOST_USED))
        val fixture: AppListRankingFixture = createAppListRankingFixture(
            inputFirstApp = inputRemainingApp,
            inputSecondApp = inputOtherApp,
            inputSettings = inputSettings
        )
        repeat(2) { fixture.launchCountRepository.recordLaunch(key = inputOriginalApp.key) }
        repeat(2) { fixture.launchCountRepository.recordLaunch(key = inputRemainingApp.key) }
        repeat(3) { fixture.launchCountRepository.recordLaunch(key = inputOtherApp.key) }

        val actualKeys: List<String> = appListKeys(fixture.repository)

        assertEquals(listOf(inputRemainingApp.key, inputOtherApp.key), actualKeys)
    }

    @Test
    fun `ranks by recent launches recorded under a swapped stored key`() = databaseTest {
        var inputNow: Instant = Instant.ofEpochMilli(TEST_NOW_EPOCH_MS - MILLIS_PER_WEEK)
        val mockClockSource: MutableClockSource = createMutableClockSourceMock(now = { inputNow })
        val inputOriginalApp: App = createApp(name = "Alpine", packageName = "com.example.zulu")
        val inputRemainingApp: App = inputOriginalApp.afterActivityAliasSwap()
        val inputOtherApp: App = createApp(name = "Alpha", packageName = "com.example.alpha")
        val inputSettings: MutableStateFlow<Settings> =
            MutableStateFlow(Settings(appListOrder = AppListOrder.RECENTLY_USED))
        val fixture: AppListRankingFixture = createAppListRankingFixture(
            mockClockSource = mockClockSource.source,
            inputFirstApp = inputRemainingApp,
            inputSecondApp = inputOtherApp,
            inputSettings = inputSettings
        )
        fixture.launchCountRepository.recordLaunch(key = inputOriginalApp.key)
        fixture.launchCountRepository.recordLaunch(key = inputRemainingApp.key)

        inputNow = Instant.ofEpochMilli(TEST_NOW_EPOCH_MS - 3 * MILLIS_PER_DAY)
        fixture.launchCountRepository.recordLaunch(key = inputOtherApp.key)

        val actualKeys: List<String> = appListKeys(fixture.repository)

        assertEquals(listOf(inputRemainingApp.key, inputOtherApp.key), actualKeys)
    }

    @Test
    fun `does not apply a stored customization or Favorite when several activities remain`() = databaseTest {
        val inputOriginalApp: App = createApp(name = ORIGINAL_NAME, packageName = APP_PACKAGE_NAME)
        val inputFirstRemainingApp: App = inputOriginalApp.afterActivityAliasSwap()
        val inputSecondRemainingApp: App = inputOriginalApp.copy(
            componentName = ComponentName(APP_PACKAGE_NAME, "$APP_PACKAGE_NAME.OtherActivity")
        )
        seedFavorite(key = inputOriginalApp.key, position = FIRST_POSITION)
        val inputCustomizationDao: LaunchableCustomizationDao = database.getLaunchableCustomizationDao()
        inputCustomizationDao.setName(key = inputOriginalApp.key, name = RENAMED_NAME)
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputFirstRemainingApp, inputSecondRemainingApp)),
            preferencesRepository = createPreferencesRepository(launchableCustomizationDao = inputCustomizationDao)
        )
        val favoritesRepository: IFavoritesRepositoryImpl = createFavoritesRepository(
            favoriteDao = database.getFavoriteDao(),
            launchableRepository = repository
        )

        val actualState: LaunchableState = loadedState(repository)

        assertNull(actualState.launchableFor(key = inputOriginalApp.key))
        assertEquals(
            listOf(ORIGINAL_NAME, ORIGINAL_NAME),
            actualState.launchables.filterIsInstance<App>().map { app -> app.name }
        )
        assertEquals(emptyList<Launchable>(), favoritesRepository.favorites.first())
        assertTrue(customizations().isEmpty())
    }

    @Test
    fun `does not apply a stored customization to an activity in another Profile`() = databaseTest {
        val inputPersonalProfile: ProfileInfo = createProfileInfo(userId = PERSONAL_USER_ID)
        val inputWorkProfile: ProfileInfo = createProfileInfo(userId = WORK_USER_ID, kind = ProfileKind.Work)
        val inputOriginalApp: App = createApp(
            name = ORIGINAL_NAME,
            packageName = APP_PACKAGE_NAME,
            profileInfo = inputPersonalProfile
        )
        val inputWorkApp: App = createApp(
            name = ORIGINAL_NAME,
            packageName = APP_PACKAGE_NAME,
            profileInfo = inputWorkProfile
        ).afterActivityAliasSwap()
        val inputCustomizationDao: LaunchableCustomizationDao = database.getLaunchableCustomizationDao()
        inputCustomizationDao.setName(key = inputOriginalApp.key, name = RENAMED_NAME)
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputWorkApp)),
            preferencesRepository = createPreferencesRepository(launchableCustomizationDao = inputCustomizationDao),
            mockProfileSource = createProfileSourceMock(
                state = ProfileSourceState(profiles = listOf(inputPersonalProfile, inputWorkProfile))
            )
        )

        val actualState: LaunchableState = loadedState(repository)

        assertNull(actualState.launchableFor(key = inputOriginalApp.key))
        assertEquals(ORIGINAL_NAME, actualState.singleAppName())
        assertTrue(customizations().isEmpty())
    }

    @Test
    fun `updates the App List when Folder membership changes`() = databaseTest {
        val inputApp: App = createApp(name = ORIGINAL_NAME, packageName = APP_PACKAGE_NAME)
        val inputFolder: Folder = Folder(folderId = 1L)
        val folderDao: FolderDao = database.getFolderDao()
        folderDao.insert(FolderRecord(id = 1L))
        val popupDao: PopupDao = database.getPopupDao()
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputApp)),
            folderDao = folderDao,
            popupDao = popupDao
        )
        val actualBefore: LaunchableState = loadedState(repository)
        assertTrue(actualBefore.listedGroups.any { group -> group.items.any { item -> item.key == inputApp.key } })

        popupDao.appendItems(ownerKey = inputFolder.key, itemKeys = listOf(inputApp.key))
        val actualHidden: LaunchableState = loadedState(repository)

        assertTrue(actualHidden.launchables.any { launchable -> launchable.key == inputApp.key })

        popupDao.removeItems(ownerKey = inputFolder.key, itemKeys = listOf(inputApp.key))
        val actualShown: LaunchableState = loadedState(repository)

        assertTrue(actualShown.launchables.any { launchable -> launchable.key == inputApp.key })
    }

    @Test
    fun `adds and removes a Folder from the App List and Rail live`() = databaseTest {
        val folderDao: FolderDao = database.getFolderDao()
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(),
            folderDao = folderDao
        )
        val actualBefore: LaunchableState = loadedState(repository)

        val folderId: Long = folderDao.insert(record = FolderRecord())
        val actualAdded: LaunchableState = loadedState(repository)

        folderDao.delete(id = folderId)
        val actualRemoved: LaunchableState = loadedState(repository)

        assertEquals(listOf("★", "⌂"), actualBefore.groups.map { group -> group.label })
        assertEquals(listOf("★", "F", "⌂"), actualAdded.groups.map { group -> group.label })
        assertEquals(listOf("★", "⌂"), actualRemoved.groups.map { group -> group.label })
    }

    @Test
    fun `groups an app named with the Builtin label apart from Builtin`() = databaseTest {
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(createApp(name = "⌂ Game", packageName = APP_PACKAGE_NAME)))
        )

        val actualGroups: List<LaunchableGroup.Listed> = loadedState(repository).listedGroups
        val actualKeys: List<String> = actualGroups.map { group -> group.appListKey() }

        assertEquals(listOf("⌂", "⌂"), actualGroups.map { group -> group.label })
        assertEquals(listOf("initial:⌂", "builtin:⌂"), actualKeys)
    }

    @Test
    fun `icon packs never replace Folder icons`() = databaseTest {
        val folderDao: FolderDao = database.getFolderDao()
        folderDao.insert(FolderRecord(id = 1L))
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(),
            preferencesRepository = createPreferencesRepositoryMock(settings = Settings(iconPack = TEST_ICON_PACK_PACKAGE)),
            folderDao = folderDao
        )

        val actualFolder: Folder = loadedState(repository)
            .launchables.filterIsInstance<Folder>().single()

        assertEquals(Icon.FolderIcon(shade = 1), actualFolder.icon)
    }

    @Test
    fun `resolves a Folder's Custom icon ahead of its tile`() = databaseTest {
        val folderDao: FolderDao = database.getFolderDao()
        folderDao.insert(FolderRecord(id = 1L))
        val inputCustomIcon: CustomIcon = PACK_CUSTOM_ICON.customIcon
        val expectedCustomIcon: Icon = PACK_CUSTOM_ICON.resolvedIcon
        val mockIconRepository: IIconRepository = createIconRepositoryMock(
            inputIcon = Icon.FolderIcon(shade = 1),
            availableCustomIcons = setOf(inputCustomIcon)
        )
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(),
            preferencesRepository = createPreferencesRepositoryMock(
                packCustomIcons = listOf(
                    LaunchablePackCustomIconRecord(
                        key = Folder(folderId = 1L).key,
                        iconPack = SYSTEM_ICON_PACK_KEY,
                        icon = inputCustomIcon
                    )
                )
            ),
            mockIconRepository = mockIconRepository,
            folderDao = folderDao
        )

        val actualFolder: Folder = loadedState(repository).launchables.filterIsInstance<Folder>().single()

        assertEquals(expectedCustomIcon, actualFolder.icon)
        assertEquals(Icon.FolderIcon(shade = 1), actualFolder.defaultIcon)
        coVerify(exactly = 1) { mockIconRepository.getAvailableCustomIcons(setOf(inputCustomIcon)) }
    }

    @Test
    fun `shows a Locked Private Space container last without private Apps`() = databaseTest {
        val inputPrivateProfile: ProfileInfo = createProfileInfo(
            userId = PRIVATE_USER_ID,
            kind = ProfileKind.Private,
            isQuiet = true
        )
        val inputPrivateApp: App = createApp(name = "Secret", packageName = PRIVATE_PACKAGE_NAME, profileInfo = inputPrivateProfile)
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputPrivateApp)),
            mockProfileSource = createProfileSourceMock(profile = inputPrivateProfile)
        )

        val actualState: LaunchableState = loadedState(repository)
        val actualGroup: LaunchableGroup.PrivateSpace = actualState.groups
            .filterIsInstance<LaunchableGroup.PrivateSpace>()
            .single()

        assertTrue(actualGroup.isLocked)
        assertTrue(actualGroup.items.isEmpty())
        assertEquals(listOf("★", "⌂", LaunchableGroup.PrivateSpace.LABEL), actualState.groups.map { group -> group.label })
    }

    @Test
    fun `hides a Locked Private Space while Rail hides it`() = databaseTest {
        val inputPrivateProfile: ProfileInfo = createProfileInfo(
            userId = PRIVATE_USER_ID,
            kind = ProfileKind.Private,
            isQuiet = true
        )
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(),
            preferencesRepository = createPreferencesRepositoryMock(settings = Settings(hidePrivateSpaceWhenLocked = true)),
            mockProfileSource = createProfileSourceMock(profile = inputPrivateProfile)
        )

        val actualGroups: List<LaunchableGroup> = loadedState(repository).groups

        assertEquals(listOf("★", "⌂"), actualGroups.map { group -> group.label })
        assertTrue(actualGroups.none { group -> group is LaunchableGroup.PrivateSpace })
    }

    @Test
    fun `never lists a hidden Locked Private Space before the hide setting loads`() = databaseTest {
        val inputPrivateProfile: ProfileInfo = createProfileInfo(
            userId = PRIVATE_USER_ID,
            kind = ProfileKind.Private,
            isQuiet = true
        )
        val inputSettings: MutableSharedFlow<Settings> = MutableSharedFlow(replay = 1)
        val mockPreferencesRepository: IPreferencesRepository = createPreferencesRepositoryMock(settingsFlow = inputSettings)
        val mockProfileSource: IProfileSource = createProfileSourceMock(profile = inputPrivateProfile)
        val privateSpaceStatus: IPrivateSpaceStatus = createPrivateSpaceStatus(
            profileSource = mockProfileSource,
            preferencesRepository = mockPreferencesRepository
        )
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(),
            preferencesRepository = mockPreferencesRepository,
            mockProfileSource = mockProfileSource,
            privateSpaceStatus = privateSpaceStatus
        )
        val actualStates: MutableList<LaunchableState> = mutableListOf()
        val collection: Job = backgroundScope.launch { repository.launchableState.collect { state -> actualStates += state } }
        try {
            assertTrue(privateSpaceStatus.status.value.isHidden)
            finishPendingWork()

            inputSettings.emit(Settings(hidePrivateSpaceWhenLocked = true))
            finishPendingWork()

            assertTrue(privateSpaceStatus.status.value.isHidden)
            assertTrue(actualStates.any { state -> state.isAppListReady })
            assertTrue(actualStates.none { state -> state.groups.any { group -> group is LaunchableGroup.PrivateSpace } })
        } finally {
            collection.cancel()
        }
    }

    @Test
    fun `hides a Locked Private Space the system hides and shows it again when the flag clears`() = databaseTest {
        val inputPrivateProfile: ProfileInfo = createProfileInfo(
            userId = PRIVATE_USER_ID,
            kind = ProfileKind.Private,
            isQuiet = true
        )
        val inputProfileState: ProfileSourceState = ProfileSourceState(profiles = listOf(inputPrivateProfile))
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(),
            mockProfileSource = createProfileSourceMock(state = inputProfileState)
        )
        assertTrue(loadedState(repository).groups.any { group -> group is LaunchableGroup.PrivateSpace })

        inputProfileState.profiles.value = listOf(inputPrivateProfile.copy(isEntrypointHidden = true))
        assertTrue(loadedState(repository).groups.none { group -> group is LaunchableGroup.PrivateSpace })

        inputProfileState.profiles.value = listOf(inputPrivateProfile)
        assertTrue(loadedState(repository).groups.any { group -> group is LaunchableGroup.PrivateSpace })
    }

    @Test
    fun `shows an Unlocked Private Space while Rail and the system hide it`() = databaseTest {
        val inputPrivateProfile: ProfileInfo = createProfileInfo(userId = PRIVATE_USER_ID, kind = ProfileKind.Private)
        val inputPrivateApp: App = createApp(name = "Secret", packageName = PRIVATE_PACKAGE_NAME, profileInfo = inputPrivateProfile)
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputPrivateApp)),
            preferencesRepository = createPreferencesRepositoryMock(settings = Settings(hidePrivateSpaceWhenLocked = true)),
            mockProfileSource = createProfileSourceMock(profile = inputPrivateProfile.copy(isEntrypointHidden = true))
        )

        val actualGroup: LaunchableGroup.PrivateSpace = loadedState(repository).groups
            .filterIsInstance<LaunchableGroup.PrivateSpace>()
            .single()

        assertFalse(actualGroup.isLocked)
        assertEquals(listOf(inputPrivateApp.key), actualGroup.items.map { item -> item.key })
    }

    @Test
    fun `lists private Apps A-Z in the Unlocked Private Space`() = databaseTest {
        val inputPrivateProfile: ProfileInfo = createProfileInfo(userId = PRIVATE_USER_ID, kind = ProfileKind.Private)
        val inputZulu: App = createApp(name = "Zulu", packageName = "com.example.zulu", profileInfo = inputPrivateProfile)
        val inputAlpha: App = createApp(name = "alpha", packageName = "com.example.alpha", profileInfo = inputPrivateProfile)
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputZulu, inputAlpha)),
            mockProfileSource = createProfileSourceMock(profile = inputPrivateProfile)
        )

        val actualGroup: LaunchableGroup.PrivateSpace = loadedState(repository).groups
            .filterIsInstance<LaunchableGroup.PrivateSpace>()
            .single()

        assertFalse(actualGroup.isLocked)
        assertEquals(listOf(inputAlpha.key, inputZulu.key), actualGroup.items.map { item -> item.key })
    }

    @Test
    fun `lists private Apps in the picker groups while the Private Space is Unlocked`() = databaseTest {
        val inputPrivateProfile: ProfileInfo = createProfileInfo(userId = PRIVATE_USER_ID, kind = ProfileKind.Private)
        val inputPrivateApp: App = createApp(name = "Secret", packageName = PRIVATE_PACKAGE_NAME, profileInfo = inputPrivateProfile)
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputPrivateApp)),
            mockProfileSource = createProfileSourceMock(profile = inputPrivateProfile)
        )

        val actualPickerGroups: List<LaunchableGroup.Listed> = loadedState(repository).pickerGroups

        val actualPrivateGroup: LaunchableGroup.PrivateSpace = actualPickerGroups.filterIsInstance<LaunchableGroup.PrivateSpace>().single()
        assertFalse(actualPrivateGroup.isLocked)
        assertEquals(listOf(inputPrivateApp.key), actualPrivateGroup.items.map { item -> item.key })
        assertTrue(actualPickerGroups.filterIsInstance<LaunchableGroup.InitialGroup>().isEmpty())
    }

    @Test
    fun `keeps private Apps out of the picker groups while the Private Space is Locked`() = databaseTest {
        val inputPrivateProfile: ProfileInfo = createProfileInfo(
            userId = PRIVATE_USER_ID,
            kind = ProfileKind.Private,
            isQuiet = true
        )
        val inputPrivateApp: App = createApp(name = "Secret", packageName = PRIVATE_PACKAGE_NAME, profileInfo = inputPrivateProfile)
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputPrivateApp)),
            mockProfileSource = createProfileSourceMock(profile = inputPrivateProfile)
        )

        val actualState: LaunchableState = loadedState(repository)

        assertTrue(actualState.pickerGroups.none { group -> group is LaunchableGroup.PrivateSpace })
        assertTrue(actualState.pickerGroups.none { group -> group.items.any { item -> item.key == inputPrivateApp.key } })
        assertEquals(setOf(inputPrivateProfile.user.toProfileToken()), actualState.keptKeys)
    }

    @Test
    fun `keeps the keys of a Locked Profile until it is removed`() = databaseTest {
        val inputPrivateProfile: ProfileInfo = createProfileInfo(userId = PRIVATE_USER_ID, kind = ProfileKind.Private)
        val inputProfileState: ProfileSourceState = ProfileSourceState(profiles = listOf(inputPrivateProfile))
        val mockProfileSource: IProfileSource = createProfileSourceMock(state = inputProfileState)
        val privateSpaceStatus: IPrivateSpaceStatus = createPrivateSpaceStatus(profileSource = mockProfileSource)
        privateSpaceStatus.setListedProfiles(setOf(inputPrivateProfile.user))
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputAppState = MutableStateFlow(emptyList())),
            mockProfileSource = mockProfileSource,
            privateSpaceStatus = privateSpaceStatus
        )
        assertTrue(loadedState(repository).keptKeys.isEmpty())

        inputProfileState.profiles.value = listOf(inputPrivateProfile.copy(isQuiet = true))
        assertEquals(setOf(inputPrivateProfile.user.toProfileToken()), loadedState(repository).keptKeys)

        inputProfileState.profiles.value = emptyList()
        assertTrue(loadedState(repository).keptKeys.isEmpty())
    }

    @Test
    fun `keeps private Favorites, Folder members and Header tap actions while the Private Space Unlocks`() = databaseTest {
        val inputPrivateProfile: ProfileInfo = createProfileInfo(userId = PRIVATE_USER_ID, kind = ProfileKind.Private)
        val inputPrivateApp: App = createApp(name = "Secret", packageName = PRIVATE_PACKAGE_NAME, profileInfo = inputPrivateProfile)
        val inputFavorite: FavoriteRecord = FavoriteRecord(key = inputPrivateApp.key, position = FIRST_POSITION)
        seedFavorite(key = inputFavorite.key, position = inputFavorite.position)
        val inputFolder: Folder = Folder(folderId = FOLDER_ID)
        database.getFolderDao().insert(FolderRecord(id = FOLDER_ID))
        val inputMember: PopupItemRecord =
            PopupItemRecord(ownerKey = inputFolder.key, itemKey = inputPrivateApp.key, position = FIRST_POSITION)
        database.getPopupDao().insertItems(listOf(inputMember))
        val inputTapTarget: TapAction = TapAction.Launchable(key = inputPrivateApp.key)
        database.getHeaderSettingsDao().upsert(HeaderSettings(timeTapTarget = inputTapTarget))
        val inputProfileState: ProfileSourceState = ProfileSourceState(profiles = listOf(inputPrivateProfile.copy(isQuiet = true)))
        val inputAppState: MutableStateFlow<List<App>?> = MutableStateFlow(emptyList())
        val repositories: PrivateSpaceRepositories = createPrivateSpaceRepositories(
            profileState = inputProfileState,
            appState = inputAppState
        )
        finishPendingWork()
        assertEquals(listOf(inputFavorite), favoriteRecords())
        assertEquals(emptyList<Launchable>(), repositories.favorites.favorites.first())
        assertEquals(emptyList<PopupItem>(), repositories.popups.items(inputFolder.key).first())
        assertEquals(inputTapTarget, repositories.headerSettings.headerSettings.first().timeTapTarget)

        inputProfileState.profiles.value = listOf(inputPrivateProfile)
        finishPendingWork()

        assertEquals(listOf(inputFavorite), favoriteRecords())
        assertEquals(emptyList<Launchable>(), repositories.favorites.favorites.first())
        assertEquals(emptyList<PopupItem>(), repositories.popups.items(inputFolder.key).first())
        assertEquals(inputTapTarget, repositories.headerSettings.headerSettings.first().timeTapTarget)

        inputAppState.value = listOf(inputPrivateApp)
        repositories.privateSpaceStatus.setListedProfiles(setOf(inputPrivateProfile.user))
        finishPendingWork()

        assertEquals(listOf(inputFavorite), favoriteRecords())
        assertEquals(listOf(inputPrivateApp), repositories.favorites.favorites.first())
        assertEquals(listOf(inputMember), database.getPopupDao().getItems(inputFolder.key))
        assertEquals(
            listOf(inputPrivateApp.key),
            repositories.popups.items(inputFolder.key).first().filterIsInstance<PopupItem.Launchable>().map { item -> item.launchable.key }
        )
        assertEquals(inputTapTarget, repositories.headerSettings.headerSettings.first().timeTapTarget)
        val actualState: LaunchableState = loadedState(repositories.launchables)
        assertTrue(actualState.keptKeys.isEmpty())
        assertTrue(repositories.privateSpaceStatus.status.value.hasListedApps)
    }

    @Test
    fun `removes a private Favorite once the Private Space lists its Apps without it`() = databaseTest {
        val inputPrivateProfile: ProfileInfo = createProfileInfo(userId = PRIVATE_USER_ID, kind = ProfileKind.Private)
        val inputGoneApp: App = createApp(name = "Gone", packageName = "com.example.gone", profileInfo = inputPrivateProfile)
        val inputPrivateApp: App = createApp(name = "Secret", packageName = PRIVATE_PACKAGE_NAME, profileInfo = inputPrivateProfile)
        val inputGoneFavorite: FavoriteRecord = FavoriteRecord(key = inputGoneApp.key, position = FIRST_POSITION)
        val inputFavorite: FavoriteRecord = FavoriteRecord(key = inputPrivateApp.key, position = SECOND_POSITION)
        seedFavorite(key = inputGoneFavorite.key, position = inputGoneFavorite.position)
        seedFavorite(key = inputFavorite.key, position = inputFavorite.position)
        val inputProfileState: ProfileSourceState = ProfileSourceState(profiles = listOf(inputPrivateProfile.copy(isQuiet = true)))
        val inputAppState: MutableStateFlow<List<App>?> = MutableStateFlow(emptyList())
        val repositories: PrivateSpaceRepositories = createPrivateSpaceRepositories(
            profileState = inputProfileState,
            appState = inputAppState
        )
        finishPendingWork()
        assertEquals(setOf(inputGoneFavorite, inputFavorite), favoriteRecords().toSet())

        inputProfileState.profiles.value = listOf(inputPrivateProfile)
        finishPendingWork()
        assertEquals(setOf(inputGoneFavorite, inputFavorite), favoriteRecords().toSet())

        inputAppState.value = listOf(inputPrivateApp)
        repositories.privateSpaceStatus.setListedProfiles(setOf(inputPrivateProfile.user))
        finishPendingWork()

        assertEquals(listOf(inputFavorite), favoriteRecords())
        assertEquals(listOf(inputPrivateApp), repositories.favorites.favorites.first())
    }

    @Test
    fun `removes a private Favorite when the Private Space Unlocks with no Apps`() = databaseTest {
        val inputPrivateProfile: ProfileInfo = createProfileInfo(userId = PRIVATE_USER_ID, kind = ProfileKind.Private)
        val inputPrivateApp: App = createApp(name = "Secret", packageName = PRIVATE_PACKAGE_NAME, profileInfo = inputPrivateProfile)
        val inputFavorite: FavoriteRecord = FavoriteRecord(key = inputPrivateApp.key, position = FIRST_POSITION)
        seedFavorite(key = inputFavorite.key, position = inputFavorite.position)
        val inputProfileState: ProfileSourceState = ProfileSourceState(profiles = listOf(inputPrivateProfile.copy(isQuiet = true)))
        val inputAppState: MutableStateFlow<List<App>?> = MutableStateFlow(emptyList())
        val repositories: PrivateSpaceRepositories = createPrivateSpaceRepositories(
            profileState = inputProfileState,
            appState = inputAppState
        )
        finishPendingWork()
        assertEquals(listOf(inputFavorite), favoriteRecords())

        inputProfileState.profiles.value = listOf(inputPrivateProfile)
        repositories.privateSpaceStatus.setListedProfiles(setOf(inputPrivateProfile.user))
        finishPendingWork()

        assertTrue(favoriteRecords().isEmpty())
        assertTrue(loadedState(repositories.launchables).keptKeys.isEmpty())
    }

    @Test
    fun `keeps a private Favorite when the Lock is not observed`() = databaseTest {
        val inputPrivateProfile: ProfileInfo = createProfileInfo(userId = PRIVATE_USER_ID, kind = ProfileKind.Private)
        val inputPrivateApp: App = createApp(name = "Secret", packageName = PRIVATE_PACKAGE_NAME, profileInfo = inputPrivateProfile)
        val inputFavorite: FavoriteRecord = FavoriteRecord(key = inputPrivateApp.key, position = FIRST_POSITION)
        seedFavorite(key = inputFavorite.key, position = inputFavorite.position)
        val inputProfileState: ProfileSourceState = ProfileSourceState(profiles = listOf(inputPrivateProfile))
        val inputAppState: MutableStateFlow<List<App>?> = MutableStateFlow(emptyList())
        val repositories: PrivateSpaceRepositories = createPrivateSpaceRepositories(
            profileState = inputProfileState,
            appState = inputAppState
        )
        finishPendingWork()
        assertEquals(listOf(inputFavorite), favoriteRecords())

        inputProfileState.profiles.value = listOf(inputPrivateProfile.copy(isQuiet = true))
        inputProfileState.profiles.value = listOf(inputPrivateProfile)
        finishPendingWork()

        assertEquals(listOf(inputFavorite), favoriteRecords())
        assertTrue(repositories.favorites.favorites.first().isEmpty())
    }

    @Test
    fun `hides and restores the private Apps as the Private Space locks`() = databaseTest {
        val inputPrivateProfile: ProfileInfo = createProfileInfo(userId = PRIVATE_USER_ID, kind = ProfileKind.Private)
        val inputPrivateApp: App = createApp(name = "Secret", packageName = PRIVATE_PACKAGE_NAME, profileInfo = inputPrivateProfile)
        val inputProfileState: ProfileSourceState = ProfileSourceState(profiles = listOf(inputPrivateProfile))
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputPrivateApp)),
            mockProfileSource = createProfileSourceMock(state = inputProfileState)
        )
        assertEquals(
            listOf(inputPrivateApp.key),
            loadedState(repository).groups.filterIsInstance<LaunchableGroup.PrivateSpace>().single().items.map { item -> item.key }
        )

        inputProfileState.profiles.value = listOf(inputPrivateProfile.copy(isQuiet = true))
        val actualLockedGroup: LaunchableGroup.PrivateSpace = loadedState(repository).groups
            .filterIsInstance<LaunchableGroup.PrivateSpace>()
            .single()
        assertTrue(actualLockedGroup.isLocked)
        assertTrue(actualLockedGroup.items.isEmpty())

        inputProfileState.profiles.value = listOf(inputPrivateProfile)
        val actualRestoredGroup: LaunchableGroup.PrivateSpace = loadedState(repository).groups
            .filterIsInstance<LaunchableGroup.PrivateSpace>()
            .single()
        assertFalse(actualRestoredGroup.isLocked)
        assertEquals(listOf(inputPrivateApp.key), actualRestoredGroup.items.map { item -> item.key })
    }

    @Test
    fun `hides private Favorites and Folder members while a Lock is requested and restores them when refused`() = databaseTest {
        val inputPrivateProfile: ProfileInfo = createProfileInfo(userId = PRIVATE_USER_ID, kind = ProfileKind.Private)
        val inputPrivateApp: App = createApp(name = "Secret", packageName = PRIVATE_PACKAGE_NAME, profileInfo = inputPrivateProfile)
        val inputFavorite: FavoriteRecord = FavoriteRecord(key = inputPrivateApp.key, position = FIRST_POSITION)
        seedFavorite(key = inputFavorite.key, position = inputFavorite.position)
        val inputFolder: Folder = Folder(folderId = FOLDER_ID)
        database.getFolderDao().insert(FolderRecord(id = FOLDER_ID))
        val inputMember: PopupItemRecord =
            PopupItemRecord(ownerKey = inputFolder.key, itemKey = inputPrivateApp.key, position = FIRST_POSITION)
        database.getPopupDao().insertItems(listOf(inputMember))
        val inputProfileState: ProfileSourceState = ProfileSourceState(profiles = listOf(inputPrivateProfile))
        val inputAppState: MutableStateFlow<List<App>?> = MutableStateFlow(listOf(inputPrivateApp))
        val repositories: PrivateSpaceRepositories = createPrivateSpaceRepositories(
            profileState = inputProfileState,
            appState = inputAppState
        )
        repositories.privateSpaceStatus.setListedProfiles(setOf(inputPrivateProfile.user))
        finishPendingWork()
        assertEquals(listOf(inputPrivateApp), repositories.favorites.favorites.first())
        assertEquals(listOf(inputPrivateApp.key), actualVisiblePopupItemKeys(repositories = repositories, folder = inputFolder))

        repositories.privateSpaceLock.requestLock()
        finishPendingWork()

        assertTrue(repositories.favorites.favorites.first().isEmpty())
        assertTrue(actualVisiblePopupItemKeys(repositories = repositories, folder = inputFolder).isEmpty())
        val actualRequestedState: LaunchableState = loadedState(repositories.launchables)
        assertTrue(actualRequestedState.groups.filterIsInstance<LaunchableGroup.PrivateSpace>().single().isLocked)
        assertFalse(actualRequestedState.launchables.any { launchable -> launchable.key == inputPrivateApp.key })
        assertEquals(setOf(inputPrivateProfile.user.toProfileToken()), actualRequestedState.keptKeys)
        assertEquals(listOf(inputFavorite), favoriteRecords())
        assertEquals(listOf(inputMember), database.getPopupDao().getItems(inputFolder.key))

        repositories.privateSpaceLock.clearLockRequest()
        finishPendingWork()

        assertEquals(listOf(inputPrivateApp), repositories.favorites.favorites.first())
        assertEquals(listOf(inputPrivateApp.key), actualVisiblePopupItemKeys(repositories = repositories, folder = inputFolder))
        assertFalse(loadedState(repositories.launchables).groups.filterIsInstance<LaunchableGroup.PrivateSpace>().single().isLocked)
    }

    @Test
    fun `hides a Hidden Private Space while a Lock is requested and shows it again when refused`() = databaseTest {
        val inputPrivateProfile: ProfileInfo = createProfileInfo(userId = PRIVATE_USER_ID, kind = ProfileKind.Private)
        val inputProfileState: ProfileSourceState = ProfileSourceState(profiles = listOf(inputPrivateProfile))
        val repositories: PrivateSpaceRepositories = createPrivateSpaceRepositories(
            profileState = inputProfileState,
            appState = MutableStateFlow(emptyList()),
            preferencesRepository = createPreferencesRepositoryMock(settings = Settings(hidePrivateSpaceWhenLocked = true))
        )
        repositories.privateSpaceStatus.setListedProfiles(setOf(inputPrivateProfile.user))
        finishPendingWork()
        assertTrue(loadedState(repositories.launchables).groups.any { group -> group is LaunchableGroup.PrivateSpace })

        repositories.privateSpaceLock.requestLock()
        finishPendingWork()
        assertTrue(loadedState(repositories.launchables).groups.none { group -> group is LaunchableGroup.PrivateSpace })

        repositories.privateSpaceLock.clearLockRequest()
        finishPendingWork()
        assertTrue(loadedState(repositories.launchables).groups.any { group -> group is LaunchableGroup.PrivateSpace })
    }

    @Test
    fun `restores personal data and cleans restored keys for missing Profiles`() = databaseTest {
        val inputPersonalProfile: ProfileInfo = createProfileInfo(userId = PERSONAL_USER_ID)
        val inputWorkProfile: ProfileInfo = createProfileInfo(userId = WORK_USER_ID, kind = ProfileKind.Work)
        val inputMissingWorkProfile: ProfileInfo = createProfileInfo(userId = MISSING_WORK_USER_ID, kind = ProfileKind.Work)
        val inputPrivateProfile: ProfileInfo = createProfileInfo(
            userId = PRIVATE_USER_ID,
            kind = ProfileKind.Private,
            isQuiet = true
        )
        val inputMissingPrivateProfile: ProfileInfo = createProfileInfo(
            userId = MISSING_PRIVATE_USER_ID,
            kind = ProfileKind.Private
        )
        val inputPersonalApp: App = createApp(
            name = "Personal",
            packageName = "com.example.personal",
            profileInfo = inputPersonalProfile
        )
        val inputWorkApp: App = createApp(name = "Work", packageName = "com.example.work", profileInfo = inputWorkProfile)
        val inputMissingWorkApp: App = createApp(
            name = "Old work",
            packageName = "com.example.old-work",
            profileInfo = inputMissingWorkProfile
        )
        val inputPrivateApp: App = createApp(name = "Secret", packageName = PRIVATE_PACKAGE_NAME, profileInfo = inputPrivateProfile)
        val inputMissingPrivateApp: App = createApp(
            name = "Old secret",
            packageName = "com.example.old-private",
            profileInfo = inputMissingPrivateProfile
        )
        val inputRestoredApps: List<App> =
            listOf(inputPersonalApp, inputWorkApp, inputMissingWorkApp, inputPrivateApp, inputMissingPrivateApp)
        val inputFolder: Folder = seedRestoredRows(
            apps = inputRestoredApps,
            headerSettings = HeaderSettings(
                timeTapTarget = TapAction.Launchable(key = inputPersonalApp.key),
                dateTapTarget = TapAction.Launchable(key = inputMissingWorkApp.key)
            )
        )
        database.getPopupDao().insertHiddenShortcut(ownerKey = inputPrivateApp.key, shortcutId = FIRST_SHORTCUT_ID)
        database.getPopupDao().insertHiddenShortcut(ownerKey = inputMissingPrivateApp.key, shortcutId = SECOND_SHORTCUT_ID)
        val inputProfileState: ProfileSourceState = ProfileSourceState(
            profiles = listOf(inputPersonalProfile, inputWorkProfile, inputPrivateProfile)
        )
        val inputAppState: MutableStateFlow<List<App>?> = MutableStateFlow(listOf(inputPersonalApp, inputWorkApp))
        val inputPreferencesRepository: IPreferencesRepository = createPreferencesRepository()
        val mockWidgetAreaRepository: IWidgetAreaRepository = createWidgetAreaRepositoryMock()
        val actualRepositories: PrivateSpaceRepositories = createPrivateSpaceRepositories(
            profileState = inputProfileState,
            appState = inputAppState,
            preferencesRepository = inputPreferencesRepository,
            mockWidgetAreaRepository = mockWidgetAreaRepository
        )
        finishPendingWork()

        assertEquals(
            listOf(inputPersonalApp.key, inputWorkApp.key),
            actualRepositories.favorites.favorites.first().map { favorite -> favorite.key }
        )
        assertEquals(
            listOf(inputPersonalApp.key, inputWorkApp.key, inputPrivateApp.key),
            actualFavoriteKeys()
        )
        assertEquals(
            setOf(
                LaunchableCustomization(key = inputPersonalApp.key, name = "Personal restored"),
                LaunchableCustomization(key = inputWorkApp.key, name = "Work restored"),
                LaunchableCustomization(key = inputPrivateApp.key, name = "Secret restored")
            ),
            customizations().toSet()
        )
        val actualHeaderSettings: HeaderSettings = actualRepositories.headerSettings.headerSettings.first()
        assertEquals(TapAction.Launchable(key = inputPersonalApp.key), actualHeaderSettings.timeTapTarget)
        assertEquals(TapAction.SystemDefault, actualHeaderSettings.dateTapTarget)
        assertEquals(TapAction.SystemDefault, database.getHeaderSettingsDao().getRow()?.dateTapTarget)
        assertEquals(
            listOf(inputPersonalApp.key, inputWorkApp.key, inputPrivateApp.key),
            actualPopupItemKeys(folder = inputFolder)
        )
        assertEquals(listOf(FIRST_SHORTCUT_ID), database.getPopupDao().observeHiddenShortcuts(inputPrivateApp.key).first())
        assertEquals(emptyList<String>(), database.getPopupDao().observeHiddenShortcuts(inputMissingPrivateApp.key).first())
        assertEquals(
            listOf(inputPersonalApp.key, inputWorkApp.key),
            actualVisiblePopupItemKeys(repositories = actualRepositories, folder = inputFolder)
        )
        coVerify(exactly = 0) { mockWidgetAreaRepository.removeOwnerPlaces(ownerKey = inputPrivateApp.key) }
        coVerify(exactly = 1) { mockWidgetAreaRepository.removeOwnerPlaces(ownerKey = inputMissingPrivateApp.key) }
    }

    @Test
    fun `keeps a restored Private Space key while Locked and cleans it when the Space is removed`() = databaseTest {
        val inputPersonalProfile: ProfileInfo = createProfileInfo(userId = PERSONAL_USER_ID)
        val inputPrivateProfile: ProfileInfo = createProfileInfo(
            userId = PRIVATE_USER_ID,
            kind = ProfileKind.Private,
            isQuiet = true
        )
        val inputPersonalApp: App = createApp(
            name = "Personal",
            packageName = "com.example.personal",
            profileInfo = inputPersonalProfile
        )
        val inputPrivateApp: App = createApp(name = "Secret", packageName = PRIVATE_PACKAGE_NAME, profileInfo = inputPrivateProfile)
        val inputFolder: Folder = seedRestoredRows(
            apps = listOf(inputPersonalApp, inputPrivateApp),
            headerSettings = HeaderSettings(timeTapTarget = TapAction.Launchable(key = inputPrivateApp.key))
        )
        database.getPopupDao().insertHiddenShortcut(ownerKey = inputPrivateApp.key, shortcutId = FIRST_SHORTCUT_ID)
        val inputProfileState: ProfileSourceState = ProfileSourceState(
            profiles = listOf(inputPersonalProfile, inputPrivateProfile)
        )
        val inputAppState: MutableStateFlow<List<App>?> = MutableStateFlow(listOf(inputPersonalApp))
        val inputPreferencesRepository: IPreferencesRepository = createPreferencesRepository()
        val actualRepositories: PrivateSpaceRepositories = createPrivateSpaceRepositories(
            profileState = inputProfileState,
            appState = inputAppState,
            preferencesRepository = inputPreferencesRepository
        )
        finishPendingWork()

        assertEquals(
            listOf(inputPersonalApp.key),
            actualRepositories.favorites.favorites.first().map { favorite -> favorite.key }
        )
        assertEquals(listOf(inputPersonalApp.key, inputPrivateApp.key), actualFavoriteKeys())
        assertEquals(
            setOf(
                LaunchableCustomization(key = inputPersonalApp.key, name = "Personal restored"),
                LaunchableCustomization(key = inputPrivateApp.key, name = "Secret restored")
            ),
            customizations().toSet()
        )
        assertEquals(listOf(FIRST_SHORTCUT_ID), database.getPopupDao().observeHiddenShortcuts(inputPrivateApp.key).first())
        assertEquals(
            listOf(inputPersonalApp.key, inputPrivateApp.key),
            actualPopupItemKeys(folder = inputFolder)
        )
        assertEquals(
            listOf(inputPersonalApp.key),
            actualVisiblePopupItemKeys(repositories = actualRepositories, folder = inputFolder)
        )
        val actualLockedHeaderSettings: HeaderSettings = actualRepositories.headerSettings.headerSettings.first()
        assertEquals(TapAction.Launchable(key = inputPrivateApp.key), actualLockedHeaderSettings.timeTapTarget)
        assertEquals(
            TapAction.Launchable(key = inputPrivateApp.key),
            database.getHeaderSettingsDao().getRow()?.timeTapTarget
        )

        inputProfileState.profiles.value = listOf(inputPersonalProfile, inputPrivateProfile.copy(isQuiet = false))
        inputAppState.value = listOf(inputPersonalApp, inputPrivateApp)
        actualRepositories.privateSpaceStatus.setListedProfiles(setOf(inputPrivateProfile.user))
        finishPendingWork()

        assertEquals(
            listOf(inputPersonalApp.key, inputPrivateApp.key),
            actualRepositories.favorites.favorites.first().map { favorite -> favorite.key }
        )
        assertEquals(
            listOf(inputPersonalApp.key, inputPrivateApp.key),
            actualVisiblePopupItemKeys(repositories = actualRepositories, folder = inputFolder)
        )
        val actualUnlockedHeaderSettings: HeaderSettings = actualRepositories.headerSettings.headerSettings.first()
        assertEquals(TapAction.Launchable(key = inputPrivateApp.key), actualUnlockedHeaderSettings.timeTapTarget)

        inputProfileState.profiles.value = listOf(inputPersonalProfile)
        inputAppState.value = listOf(inputPersonalApp)
        actualRepositories.privateSpaceStatus.setListedProfiles(emptySet())
        finishPendingWork()

        assertEquals(listOf(inputPersonalApp.key), actualFavoriteKeys())
        assertEquals(
            setOf(LaunchableCustomization(key = inputPersonalApp.key, name = "Personal restored")),
            customizations().toSet()
        )
        assertEquals(listOf(inputPersonalApp.key), actualPopupItemKeys(folder = inputFolder))
        assertEquals(emptyList<String>(), database.getPopupDao().observeHiddenShortcuts(inputPrivateApp.key).first())
        val actualRemovedHeaderSettings: HeaderSettings = actualRepositories.headerSettings.headerSettings.first()
        assertEquals(TapAction.SystemDefault, actualRemovedHeaderSettings.timeTapTarget)
        assertEquals(TapAction.SystemDefault, database.getHeaderSettingsDao().getRow()?.timeTapTarget)
    }

    /** Seeds the rows a restored database holds for [apps] and returns the Folder that owns their Pop-up. */
    private suspend fun seedRestoredRows(apps: List<App>, headerSettings: HeaderSettings): Folder {
        apps.forEachIndexed { position, app -> seedFavorite(key = app.key, position = position) }
        apps.forEach { app -> database.getLaunchableCustomizationDao().setName(key = app.key, name = "${app.name} restored") }
        val folder: Folder = Folder(folderId = FOLDER_ID)
        database.getFolderDao().insert(FolderRecord(id = FOLDER_ID))
        database.getPopupDao().insertItems(
            apps.mapIndexed { position, app ->
                PopupItemRecord(ownerKey = folder.key, itemKey = app.key, position = position)
            }
        )
        database.getHeaderSettingsDao().upsert(headerSettings)
        return folder
    }

    private suspend fun actualFavoriteKeys(): List<String> =
        favoriteRecords().sortedBy { record -> record.position }.map { record -> record.key }

    private suspend fun actualPopupItemKeys(folder: Folder): List<String> =
        database.getPopupDao().getItems(folder.key).sortedBy { item -> item.position }.map { item -> item.itemKey }

    private suspend fun actualVisiblePopupItemKeys(repositories: PrivateSpaceRepositories, folder: Folder): List<String> =
        visiblePopupItemKeys(popups = repositories.popups, owner = folder)

    private suspend fun visiblePopupItemKeys(popups: IPopupRepository, owner: Launchable): List<String> =
        popups.items(ownerKey = owner.key).first()
            .filterIsInstance<PopupItem.Launchable>()
            .map { item -> item.launchable.key }

    private suspend fun TestScope.appListKeys(repository: ILaunchableRepository): List<String> = loadedState(repository).listedGroups
        .flatMap { group -> group.items }
        .filterIsInstance<App>()
        .map { app -> app.key }

    private suspend fun TestScope.initialGroupKeys(repository: ILaunchableRepository): List<String> =
        initialGroupItems(repository).map { item -> item.key }

    private suspend fun TestScope.initialGroupItems(repository: ILaunchableRepository): List<Launchable> =
        loadedState(repository).listedGroups
            .filterIsInstance<LaunchableGroup.InitialGroup>()
            .flatMap { group -> group.items }

    private suspend fun TestScope.loadedState(repository: ILaunchableRepository): LaunchableState {
        val collection: Job = backgroundScope.launch { repository.launchableState.collect { } }
        try {
            finishPendingWork()
            val actualState: LaunchableState = repository.launchableState.first()
            assertTrue(actualState.isAppListReady)
            return actualState
        } finally {
            collection.cancel()
        }
    }

    private fun createLastKnownHomeApps(inputApps: List<App>): MutableStateFlow<HomeApps?> =
        MutableStateFlow(HomeApps.LastKnown(apps = inputApps))

    /**
     * An App with a pack Custom icon chosen under the active Icon pack and the gallery Custom icon
     * [galleryIcon], over real preferences and icon repositories.
     */
    private suspend fun TestScope.createPackChoiceFixture(galleryIcon: CustomIcon.Image? = null): PackChoiceFixture {
        createImageStoreWithFiles(TEST_GALLERY_ICON_FILE_NAME)
        val inputApp: App = createApp(name = ORIGINAL_NAME, packageName = APP_PACKAGE_NAME)
        database.getSettingsDao().upsert(createSettings(iconPack = TEST_ICON_PACK_PACKAGE))
        seedPackCustomIcon(key = inputApp.key, iconPack = TEST_ICON_PACK_PACKAGE, icon = PACK_CUSTOM_ICON.customIcon)
        galleryIcon?.let { icon: CustomIcon.Image -> database.getLaunchableCustomizationDao().setIcon(key = inputApp.key, icon = icon) }
        val preferencesRepository: IPreferencesRepository = createPreferencesRepository()
        val mockIconRepository: IIconRepository = spyk(
            createIconRepository(
                iconPackSource = createIconPackSourceMock(
                    packPackageName = TEST_ICON_PACK_PACKAGE,
                    drawableNames = setOf(TEST_CUSTOM_ICON_DRAWABLE_NAME)
                )
            )
        )
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputApp)),
            preferencesRepository = preferencesRepository,
            mockIconRepository = mockIconRepository
        )
        return PackChoiceFixture(
            app = inputApp,
            preferencesRepository = preferencesRepository,
            mockIconRepository = mockIconRepository,
            repository = repository
        )
    }

    /**
     * Asserts that [changeCustomIcon] on [fixture], drawn with its pack Custom icon first, resolves
     * once: one more state, showing [expectedIcon], from one read of the pack's App icons.
     */
    private suspend fun TestScope.assertResolvesOnce(fixture: PackChoiceFixture, expectedIcon: Icon, changeCustomIcon: () -> Unit) {
        fixture.repository.launchableState.test {
            finishPendingWork()
            assertEquals(PACK_CUSTOM_ICON.resolvedIcon, expectMostRecentItem().app(key = fixture.app.key).icon)
            clearMocks(fixture.mockIconRepository, answers = false, recordedCalls = true)
            changeCustomIcon()
            finishPendingWork()
            assertEquals(expectedIcon, awaitItem().app(key = fixture.app.key).icon)
            expectNoEvents()
            coVerify(exactly = 1) {
                fixture.mockIconRepository.getAppIcons(packPackageName = TEST_ICON_PACK_PACKAGE, apps = any())
            }
        }
    }

    private fun TestScope.createCustomIconFixture(): CustomIconFixture {
        val inputCustomApp: App = createApp(name = ORIGINAL_NAME, packageName = APP_PACKAGE_NAME)
        val inputPlainApp: App = createApp(packageName = PLAIN_APP_PACKAGE_NAME)
        val inputCustomIcon: CustomIcon = PACK_CUSTOM_ICON.customIcon
        val expectedCustomIcon: Icon = PACK_CUSTOM_ICON.resolvedIcon
        val expectedFirstPackCustomIcon: Icon.PackIcon = Icon.PackIcon(
            componentName = inputCustomApp.componentName,
            packPackageName = TEST_ICON_PACK_PACKAGE,
            resId = ICON_PACK_RES_ID
        )
        val expectedFirstPackPlainIcon: Icon.PackIcon = Icon.PackIcon(
            componentName = inputPlainApp.componentName,
            packPackageName = TEST_ICON_PACK_PACKAGE,
            resId = ICON_PACK_RES_ID
        )
        val expectedSecondPackPlainIcon: Icon.PackIcon = Icon.PackIcon(
            componentName = inputPlainApp.componentName,
            packPackageName = SECOND_ICON_PACK_PACKAGE,
            resId = ICON_PACK_RES_ID
        )
        val mockIconPackSource: IIconPackSource = createIconPackSourceMock(
            packPackageName = TEST_ICON_PACK_PACKAGE,
            icons = setOf(expectedFirstPackCustomIcon, expectedFirstPackPlainIcon),
            drawableNames = setOf(TEST_CUSTOM_ICON_DRAWABLE_NAME)
        )
        mockIconPackSource.provideIconPack(
            packPackageName = SECOND_ICON_PACK_PACKAGE,
            icons = setOf(expectedSecondPackPlainIcon)
        )
        val inputSettings: MutableStateFlow<Settings> =
            MutableStateFlow(createSettings(iconPack = TEST_ICON_PACK_PACKAGE))
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputCustomApp, inputPlainApp)),
            preferencesRepository = createPreferencesRepositoryMock(
                packCustomIcons = listOf(
                    LaunchablePackCustomIconRecord(
                        key = inputCustomApp.key,
                        iconPack = TEST_ICON_PACK_PACKAGE,
                        icon = inputCustomIcon
                    )
                ),
                settingsFlow = inputSettings
            ),
            mockIconRepository = createIconRepository(iconPackSource = mockIconPackSource)
        )
        return CustomIconFixture(
            customApp = inputCustomApp,
            plainApp = inputPlainApp,
            expectedCustomIcon = expectedCustomIcon,
            expectedFirstPackPlainIcon = expectedFirstPackPlainIcon,
            expectedSecondPackPlainIcon = expectedSecondPackPlainIcon,
            settings = inputSettings,
            repository = repository
        )
    }

    private suspend fun TestScope.createAppListRankingFixture(
        mockClockSource: IClockSource = createTestClockSourceMock(),
        inputFirstApp: App = createApp(name = "Alpha", packageName = "com.example.alpha"),
        inputSecondApp: App = createApp(name = "Alpine", packageName = "com.example.alpine"),
        inputFolders: List<Folder> = emptyList(),
        inputCustomizations: List<LaunchableCustomization> = emptyList(),
        inputPackCustomIcons: List<LaunchablePackCustomIconRecord> = emptyList(),
        inputSettings: MutableStateFlow<Settings>? = null,
        mockIconRepository: IIconRepository =
            createIconRepositoryMock(inputIcon = Icon.ActivityIcon(inputComponentName, UNKNOWN_APP_UPDATE_TIME))
    ): AppListRankingFixture {
        inputFolders.forEach { folder -> database.getFolderDao().insert(FolderRecord(id = folder.folderId)) }
        val launchCountRepository: ILaunchCountRepository = createLaunchCountRepository(
            launchCountDao = database.getLaunchCountDao(),
            clockSource = mockClockSource,
            dispatcher = databaseDispatcher
        )
        val repository: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputApps = listOf(inputFirstApp, inputSecondApp)),
            preferencesRepository = createPreferencesRepositoryMock(
                customizations = inputCustomizations,
                packCustomIcons = inputPackCustomIcons,
                settingsFlow = inputSettings ?: MutableStateFlow(Settings())
            ),
            launchCountRepository = launchCountRepository,
            mockIconRepository = mockIconRepository
        )
        return AppListRankingFixture(
            firstApp = inputFirstApp,
            secondApp = inputSecondApp,
            launchCountRepository = launchCountRepository,
            repository = repository
        )
    }

    private fun createPausedStandaloneShortcutInputs(): PausedStandaloneShortcutInputs {
        val inputProfile: ProfileInfo = createProfileInfo(userId = WORK_USER_ID, kind = ProfileKind.Work, isQuiet = true)
        return PausedStandaloneShortcutInputs(
            profile = inputProfile,
            key = ShortcutKey(packageName = APP_PACKAGE_NAME, id = FIRST_SHORTCUT_ID, profile = inputProfile.user)
        )
    }

    private suspend fun TestScope.createPausedStandaloneShortcutRepository(
        inputPausedShortcut: PausedStandaloneShortcutInputs,
        inputApps: List<App>,
        inputResolution: StateFlow<ShortcutResolution> = MutableStateFlow(ShortcutResolution())
    ): ILaunchableRepository = createStandaloneShortcutRepository(
        inputKey = inputPausedShortcut.key,
        inputResolution = inputResolution,
        mockProfileSource = createProfileSourceMock(profile = inputPausedShortcut.profile),
        mockAppRepository = createAppRepositoryMock(inputApps = inputApps)
    )

    private suspend fun TestScope.createStandaloneShortcutRepository(
        inputKey: ShortcutKey,
        inputRestored: Boolean = false,
        inputResolution: StateFlow<ShortcutResolution> = MutableStateFlow(ShortcutResolution()),
        mockProfileSource: IProfileSource = createProfileSourceMock(),
        mockPreferencesRepository: IPreferencesRepository = createPreferencesRepositoryMock(),
        mockAppRepository: IAppRepository = createAppRepositoryMock(inputApps = emptyList()),
        mockIconRepository: IIconRepository =
            createIconRepositoryMock(inputIcon = Icon.ActivityIcon(inputComponentName, UNKNOWN_APP_UPDATE_TIME))
    ): ILaunchableRepository {
        database.getStandaloneShortcutDao().insert(StandaloneShortcutRecord(key = inputKey.format(), addedAt = 1L))
        if (inputRestored) {
            database.getShortcutPlaceholderMarkDao().insertAll(listOf(ShortcutPlaceholderMark(key = inputKey.format())))
        }
        return createRepository(
            mockAppRepository = mockAppRepository,
            preferencesRepository = mockPreferencesRepository,
            mockIconRepository = mockIconRepository,
            mockProfileSource = mockProfileSource,
            standaloneShortcutSource = createStandaloneShortcutSource(
                standaloneShortcutDao = database.getStandaloneShortcutDao(),
                shortcutSource = createShortcutSourceMock(resolution = inputResolution),
                profileSource = mockProfileSource,
                shortcutPlaceholderMarkDao = database.getShortcutPlaceholderMarkDao()
            )
        )
    }

    private fun TestScope.createRepository(
        mockAppRepository: IAppRepository,
        preferencesRepository: IPreferencesRepository = createPreferencesRepositoryMock(),
        mockIconRepository: IIconRepository =
            createIconRepositoryMock(inputIcon = Icon.ActivityIcon(inputComponentName, UNKNOWN_APP_UPDATE_TIME)),
        mockProfileSource: IProfileSource = createProfileSourceMock(),
        privateSpaceLock: IPrivateSpaceLock = createPrivateSpaceLock(profileSource = mockProfileSource),
        privateSpaceStatus: IPrivateSpaceStatus = createPrivateSpaceStatus(
            profileSource = mockProfileSource,
            privateSpaceLock = privateSpaceLock,
            preferencesRepository = preferencesRepository
        ),
        folderDao: FolderDao = database.getFolderDao(),
        popupDao: PopupDao = database.getPopupDao(),
        standaloneShortcutSource: IStandaloneShortcutSource = createStandaloneShortcutSource(
            standaloneShortcutDao = database.getStandaloneShortcutDao(),
            shortcutSource = createShortcutSourceMock(),
            profileSource = mockProfileSource,
            shortcutPlaceholderMarkDao = database.getShortcutPlaceholderMarkDao()
        ),
        cleanupShortcutSource: IShortcutSource = createShortcutSourceMock(),
        launchCountRepository: ILaunchCountRepository = createLaunchCountRepository(
            launchCountDao = database.getLaunchCountDao(),
            clockSource = createTestClockSourceMock(),
            dispatcher = databaseDispatcher
        ),
        clockSource: IClockSource = createTestClockSourceMock(),
        scope: CoroutineScope = backgroundScope
    ): ILaunchableRepository {
        val launchableRepository: ILaunchableRepository = ILaunchableRepositoryImpl(
            appRepository = mockAppRepository,
            iconRepository = mockIconRepository,
            profileSource = mockProfileSource,
            preferencesRepository = preferencesRepository,
            folderDao = folderDao,
            popupDao = popupDao,
            standaloneShortcutSource = standaloneShortcutSource,
            privateSpaceStatus = privateSpaceStatus,
            launchCountRepository = launchCountRepository,
            clockSource = clockSource,
            scope = scope
        )
        createStaleKeyCleanup(
            launchableRepository = launchableRepository,
            shortcutSource = cleanupShortcutSource,
            rows = listOf(launchableCustomizationCleanupRow(preferencesRepository = preferencesRepository)),
            scope = backgroundScope
        )
        return launchableRepository
    }

    private fun TestScope.createPrivateSpaceRepositories(
        profileState: ProfileSourceState,
        appState: MutableStateFlow<List<App>?>,
        preferencesRepository: IPreferencesRepository = createPreferencesRepositoryMock(),
        mockWidgetAreaRepository: IWidgetAreaRepository = createWidgetAreaRepositoryMock()
    ): PrivateSpaceRepositories {
        val mockProfileSource: IProfileSource = createProfileSourceMock(state = profileState)
        val privateSpaceLock: IPrivateSpaceLock = createPrivateSpaceLock(profileSource = mockProfileSource)
        val privateSpaceStatus: IPrivateSpaceStatus = createPrivateSpaceStatus(
            profileSource = mockProfileSource,
            privateSpaceLock = privateSpaceLock,
            preferencesRepository = preferencesRepository
        )
        val launchables: ILaunchableRepository = createRepository(
            mockAppRepository = createAppRepositoryMock(inputAppState = appState),
            preferencesRepository = preferencesRepository,
            mockProfileSource = mockProfileSource,
            privateSpaceLock = privateSpaceLock,
            privateSpaceStatus = privateSpaceStatus
        )
        return PrivateSpaceRepositories(
            privateSpaceLock = privateSpaceLock,
            privateSpaceStatus = privateSpaceStatus,
            launchables = launchables,
            favorites = createFavoritesRepository(favoriteDao = database.getFavoriteDao(), launchableRepository = launchables),
            popups = createPopupRepository(
                popupDao = database.getPopupDao(),
                launchableRepository = launchables,
                scope = backgroundScope,
                shortcutSource = createShortcutSourceMock(),
                widgetAreaRepository = mockWidgetAreaRepository,
                appWidgetHost = createAppWidgetHostMock()
            ),
            headerSettings = IWidgetSettingsRepositoryImpl(
                headerSettingsDao = database.getHeaderSettingsDao(),
                eventSettingsDao = database.getEventSettingsDao(),
                widgetAreaSettingsDao = database.getWidgetAreaSettingsDao(),
                mediaPlayerSettingsDao = database.getMediaPlayerSettingsDao()
            )
        ).also { repositories ->
            createStaleKeyCleanup(
                launchableRepository = repositories.launchables,
                shortcutSource = createShortcutSourceMock(),
                rows = listOf(HeaderTapTargetCleanupRow(headerSettingsDao = database.getHeaderSettingsDao())),
                scope = backgroundScope
            )
        }
    }

    private fun LaunchableState.singleAppName(): String = launchables.filterIsInstance<App>().single().name

    /** The loaded App with [key], failing the test when it is missing. */
    private fun LaunchableState.app(key: String): App = launchables.filterIsInstance<App>().single { app -> app.key == key }
}

/** A mock [IIconPackSource] providing the installed pack [packPackageName], which maps [icons] and provides [drawableNames]. */
private fun createIconPackSourceMock(
    packPackageName: String,
    icons: Set<Icon.PackIcon> = emptySet(),
    drawableNames: Set<String> = emptySet()
): IIconPackSource = mockk<IIconPackSource>().apply {
    provideIconPack(packPackageName = packPackageName, icons = icons, drawableNames = drawableNames)
}

/** Stubs [this] mock to provide the installed pack [packPackageName], which maps [icons] and provides [drawableNames]. */
private fun IIconPackSource.provideIconPack(
    packPackageName: String,
    icons: Set<Icon.PackIcon> = emptySet(),
    drawableNames: Set<String> = emptySet(),
    label: String = "Icon pack"
) {
    every { appIcons(packPackageName = packPackageName) } returns icons
    every { availableDrawableNames(packPackageName, any()) } answers { secondArg<Set<String>>() intersect drawableNames }
    addIconPackActivity(packageName = packPackageName, label = label)
}

private data class AppListRankingFixture(
    val firstApp: App,
    val secondApp: App,
    val launchCountRepository: ILaunchCountRepository,
    val repository: ILaunchableRepository
)

private data class PackChoiceFixture(
    val app: App,
    val preferencesRepository: IPreferencesRepository,
    val mockIconRepository: IIconRepository,
    val repository: ILaunchableRepository
)

private data class CustomIconFixture(
    val customApp: App,
    val plainApp: App,
    val expectedCustomIcon: Icon,
    val expectedFirstPackPlainIcon: Icon,
    val expectedSecondPackPlainIcon: Icon,
    val settings: MutableStateFlow<Settings>,
    val repository: ILaunchableRepository
)

private data class PrivateSpaceRepositories(
    val privateSpaceLock: IPrivateSpaceLock,
    val privateSpaceStatus: IPrivateSpaceStatus,
    val launchables: ILaunchableRepository,
    val favorites: IFavoritesRepositoryImpl,
    val popups: IPopupRepository,
    val headerSettings: IWidgetSettingsRepository
)

private data class PausedStandaloneShortcutInputs(val profile: ProfileInfo, val key: ShortcutKey)
