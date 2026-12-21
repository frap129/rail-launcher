package core.data.icons

import android.content.ComponentName
import android.os.UserHandle
import app.cash.turbine.test
import core.data.apps.model.App
import core.data.folders.Folder
import core.data.icons.model.CustomIcon
import core.data.icons.model.Icon
import core.data.icons.model.IconPack
import core.data.icons.model.IconPackCategory
import core.data.icons.model.IconShape
import core.data.icons.model.IconStyle
import core.data.icons.model.UNKNOWN_APP_UPDATE_TIME
import core.data.launchables.model.Launchable
import core.data.launchables.model.LaunchableIcons
import core.data.launchables.model.resolveCustomIcon
import core.data.launchables.model.resolveLaunchableIcons
import core.data.prefs.IPreferencesRepository
import core.data.prefs.toCustomIconChoices
import core.data.profiles.ProfileChange
import core.data.profiles.ProfileInfo
import core.data.profiles.ProfileKind
import core.data.room.dao.PackIconDao
import core.data.shortcuts.ShortcutLaunchable
import core.data.testing.InMemoryDatabaseTest
import core.data.testing.PERSONAL_USER_ID
import core.data.testing.PRIVATE_USER_ID
import core.data.testing.ProfileSourceState
import core.data.testing.SECOND_ICON_PACK_PACKAGE
import core.data.testing.TEST_GALLERY_ICON_FILE_NAME
import core.data.testing.TimberLogRecorder
import core.data.testing.WORK_USER_ID
import core.data.testing.addIconPackActivity
import core.data.testing.createApp
import core.data.testing.createCustomIconPack
import core.data.testing.createProfileInfo
import core.data.testing.createProfileSourceMock
import core.data.testing.createUserHandle
import core.data.testing.removeIconPackActivity
import core.util.DrawableCategory
import io.mockk.clearMocks
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.spyk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val ICON_PACK_PACKAGE_NAME: String = "com.example.iconpack"
private const val ICON_PACK_LABEL: String = "Example icon pack"
private const val OTHER_ICON_PACK_LABEL: String = "Second icon pack"
private const val UNMAPPED_ICON_PACK_PACKAGE_NAME: String = "com.example.unmappediconpack"
private const val UNMAPPED_ICON_PACK_LABEL: String = "Third icon pack"
private const val APP_PACKAGE_NAME: String = "com.example.app"
private const val APP_ACTIVITY_NAME: String = "com.example.app.MainActivity"
private const val PACK_ICON_RES_ID: Int = 42
private const val OTHER_PACK_ICON_RES_ID: Int = 43

/** The cached icon [ICON_PACK_PACKAGE_NAME] holds for [ComponentName] [APP_PACKAGE_NAME]/[APP_ACTIVITY_NAME]. */
private val PACK_ICON: Icon.PackIcon = Icon.PackIcon(
    componentName = ComponentName(APP_PACKAGE_NAME, APP_ACTIVITY_NAME),
    packPackageName = ICON_PACK_PACKAGE_NAME,
    resId = PACK_ICON_RES_ID
)

@OptIn(ExperimentalCoroutinesApi::class)
class IIconRepositoryImplTest : InMemoryDatabaseTest() {
    private val inputPersonalUser: UserHandle = createUserHandle(userId = PERSONAL_USER_ID)
    private val inputWorkUser: UserHandle = createUserHandle(userId = WORK_USER_ID)
    private val inputPrivateUser: UserHandle = createUserHandle(userId = PRIVATE_USER_ID)
    private val inputComponentName: ComponentName = ComponentName(APP_PACKAGE_NAME, APP_ACTIVITY_NAME)
    private val mockIconPackSource: IIconPackSource = mockk()

    init {
        every { mockIconPackSource.appIcons(any()) } returns emptySet()
        every { mockIconPackSource.availableDrawableNames(any(), any()) } returns emptySet()
    }

    @Test
    fun `leaves a personal Profile's icon unbadged`() = databaseTest {
        val inputProfile: ProfileInfo = createProfileInfo(userId = PERSONAL_USER_ID)
        val inputState: ProfileSourceState = ProfileSourceState(profiles = listOf(inputProfile))
        val repository: IIconRepositoryImpl = createRepository(state = inputState)

        val actualIcon: Icon = repository.getIcon(
            packPackageName = ICON_PACK_PACKAGE_NAME,
            componentName = inputComponentName,
            profile = inputProfile
        )

        assertEquals(Icon.ActivityIcon(inputComponentName, UNKNOWN_APP_UPDATE_TIME), actualIcon)
    }

    @Test
    fun `badges a non-personal Profile's icon`() = databaseTest {
        val inputProfile: ProfileInfo = createProfileInfo(userId = WORK_USER_ID, kind = ProfileKind.Work)
        val inputState: ProfileSourceState = ProfileSourceState(profiles = listOf(inputProfile))
        val repository: IIconRepositoryImpl = createRepository(state = inputState)

        val actualIcon: Icon = repository.getIcon(
            packPackageName = ICON_PACK_PACKAGE_NAME,
            componentName = inputComponentName,
            profile = inputProfile
        )

        assertEquals(
            Icon.ProfileIcon(icon = Icon.ActivityIcon(inputComponentName, UNKNOWN_APP_UPDATE_TIME), profile = inputWorkUser),
            actualIcon
        )
    }

    @Test
    fun `falls back to a Private Space Profile's activity icon`() = databaseTest {
        val inputProfile: ProfileInfo = createProfileInfo(userId = PRIVATE_USER_ID, kind = ProfileKind.Private)
        val inputState: ProfileSourceState = ProfileSourceState(profiles = listOf(inputProfile))
        val repository: IIconRepositoryImpl = createRepository(state = inputState)

        val actualIcon: Icon = repository.getIcon(
            packPackageName = ICON_PACK_PACKAGE_NAME,
            componentName = inputComponentName,
            profile = inputProfile
        )

        assertEquals(
            Icon.ProfileIcon(icon = Icon.ActivityIcon(inputComponentName, UNKNOWN_APP_UPDATE_TIME), profile = inputPrivateUser),
            actualIcon
        )
    }

    @Test
    fun `wraps a Private Space Profile's pack icon`() = databaseTest {
        val inputProfile: ProfileInfo = createProfileInfo(userId = PRIVATE_USER_ID, kind = ProfileKind.Private)
        val inputState: ProfileSourceState = ProfileSourceState(profiles = listOf(inputProfile))
        val repository: IIconRepositoryImpl = createRepository(state = inputState)
        database.getPackIconDao().insert(PACK_ICON)

        val actualIcon: Icon = repository.getIcon(
            packPackageName = ICON_PACK_PACKAGE_NAME,
            componentName = inputComponentName,
            profile = inputProfile
        )

        assertEquals(Icon.ProfileIcon(icon = PACK_ICON, profile = inputPrivateUser), actualIcon)
    }

    @Test
    fun `maps every App the pack has an icon for and badges it for the App's Profile`() = databaseTest {
        val inputWorkProfile: ProfileInfo = createProfileInfo(userId = WORK_USER_ID, kind = ProfileKind.Work)
        val inputMappedApp: App = createApp(name = "Mapped", packageName = APP_PACKAGE_NAME)
        val inputMappedWorkApp: App = createApp(name = "Mapped work", packageName = APP_PACKAGE_NAME, profileInfo = inputWorkProfile)
        val inputUnmappedApp: App = createApp(name = "Unmapped", packageName = "com.example.unmapped")
        addIconPackActivity(packageName = ICON_PACK_PACKAGE_NAME, label = ICON_PACK_LABEL)
        every { mockIconPackSource.appIcons(ICON_PACK_PACKAGE_NAME) } returns setOf(PACK_ICON)
        database.getPackIconDao().insert(PACK_ICON)
        val repository: IIconRepositoryImpl = createRepository(state = ProfileSourceState())

        val actualIcons: Map<String, Icon> = repository.getAppIcons(
            packPackageName = ICON_PACK_PACKAGE_NAME,
            apps = listOf(inputMappedApp, inputMappedWorkApp, inputUnmappedApp)
        )

        assertEquals(setOf(inputMappedApp.key, inputMappedWorkApp.key), actualIcons.keys)
        assertEquals(PACK_ICON, actualIcons[inputMappedApp.key])
        assertEquals(Icon.ProfileIcon(icon = PACK_ICON, profile = inputWorkUser), actualIcons[inputMappedWorkApp.key])
    }

    @Test
    fun `maps a pack's drawable categories to icons in the order its source gives them`() = databaseTest {
        val inputState: ProfileSourceState = ProfileSourceState()
        every { mockIconPackSource.drawableCategories(ICON_PACK_PACKAGE_NAME) } returns listOf(
            DrawableCategory(name = "Calendar", drawableNames = listOf("calendar", "mail")),
            DrawableCategory(name = null, drawableNames = listOf("phone"))
        )
        val repository: IIconRepositoryImpl = createRepository(state = inputState)

        val actualCategories: List<IconPackCategory> = repository.getPackCategories(packPackageName = ICON_PACK_PACKAGE_NAME)

        assertEquals(
            listOf(
                IconPackCategory(
                    name = "Calendar",
                    icons = listOf(
                        Icon.PackDrawableIcon(packPackageName = ICON_PACK_PACKAGE_NAME, drawableName = "calendar"),
                        Icon.PackDrawableIcon(packPackageName = ICON_PACK_PACKAGE_NAME, drawableName = "mail")
                    )
                ),
                IconPackCategory(
                    name = null,
                    icons = listOf(Icon.PackDrawableIcon(packPackageName = ICON_PACK_PACKAGE_NAME, drawableName = "phone"))
                )
            ),
            actualCategories
        )
    }

    @Test
    fun `suggests an App's original icon then every installed pack that maps it`() = databaseTest {
        addIconPackActivity(packageName = UNMAPPED_ICON_PACK_PACKAGE_NAME, label = UNMAPPED_ICON_PACK_LABEL)
        addIconPackActivity(packageName = SECOND_ICON_PACK_PACKAGE, label = OTHER_ICON_PACK_LABEL)
        addIconPackActivity(packageName = ICON_PACK_PACKAGE_NAME, label = ICON_PACK_LABEL)
        stubDrawableNames(
            packPackageName = ICON_PACK_PACKAGE_NAME,
            drawableNamesByResId = mapOf(PACK_ICON_RES_ID to "calendar")
        )
        stubDrawableNames(
            packPackageName = SECOND_ICON_PACK_PACKAGE,
            drawableNamesByResId = mapOf(OTHER_PACK_ICON_RES_ID to "mail")
        )
        stubDrawableNames(packPackageName = UNMAPPED_ICON_PACK_PACKAGE_NAME, drawableNamesByResId = emptyMap())
        val inputApp: App =
            createApp(name = "Example", packageName = APP_PACKAGE_NAME, profileInfo = createProfileInfo(userId = PERSONAL_USER_ID))
        val repository: IIconRepositoryImpl = createRepository(state = ProfileSourceState())
        finishPendingWork()
        database.getPackIconDao().insert(PACK_ICON)
        database.getPackIconDao().insert(
            Icon.PackIcon(
                componentName = inputComponentName,
                packPackageName = SECOND_ICON_PACK_PACKAGE,
                resId = OTHER_PACK_ICON_RES_ID
            )
        )

        repository.getSuggestedIcons(launchable = inputApp).test {
            runCurrent()

            assertEquals(listOf(inputApp.defaultIcon), awaitItem())
            assertEquals(
                listOf(
                    inputApp.defaultIcon,
                    Icon.PackDrawableIcon(packPackageName = ICON_PACK_PACKAGE_NAME, drawableName = "calendar"),
                    Icon.PackDrawableIcon(packPackageName = SECOND_ICON_PACK_PACKAGE, drawableName = "mail")
                ),
                awaitItem()
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `suggests an App's package and name-similar icons after its exact component matches`() = databaseTest {
        // Arrange
        val inputPackageIconResId: Int = 44
        val inputFirstNameIconResId: Int = 47
        val inputSecondNameIconResId: Int = 48
        addIconPackActivity(packageName = ICON_PACK_PACKAGE_NAME, label = ICON_PACK_LABEL)
        addIconPackActivity(packageName = SECOND_ICON_PACK_PACKAGE, label = OTHER_ICON_PACK_LABEL)
        stubDrawableNames(
            packPackageName = ICON_PACK_PACKAGE_NAME,
            drawableNamesByResId = mapOf(
                PACK_ICON_RES_ID to "calendar",
                inputFirstNameIconResId to "example_app"
            )
        )
        stubDrawableNames(
            packPackageName = SECOND_ICON_PACK_PACKAGE,
            drawableNamesByResId = mapOf(
                inputPackageIconResId to "mail_alt",
                inputSecondNameIconResId to "example_tool"
            )
        )
        every { mockIconPackSource.drawableCategories(ICON_PACK_PACKAGE_NAME) } returns listOf(
            DrawableCategory(name = null, drawableNames = listOf("example_xml_only"))
        )
        every { mockIconPackSource.drawableCategories(SECOND_ICON_PACK_PACKAGE) } returns listOf(
            DrawableCategory(name = null, drawableNames = listOf("example_xml_only"))
        )
        val inputApp: App =
            createApp(name = "Example", packageName = APP_PACKAGE_NAME, profileInfo = createProfileInfo(userId = PERSONAL_USER_ID))
        val repository: IIconRepositoryImpl = createRepository(state = ProfileSourceState())
        finishPendingWork()
        database.getPackIconDao().insert(PACK_ICON)
        database.getPackIconDao().insert(
            Icon.PackIcon(
                componentName = ComponentName(APP_PACKAGE_NAME, "$APP_PACKAGE_NAME.AltActivity"),
                packPackageName = SECOND_ICON_PACK_PACKAGE,
                resId = inputPackageIconResId
            )
        )
        database.getPackIconDao().insert(
            Icon.PackIcon(
                componentName = ComponentName("com.example.other", "com.example.other.MainActivity"),
                packPackageName = ICON_PACK_PACKAGE_NAME,
                resId = inputFirstNameIconResId
            )
        )
        database.getPackIconDao().insert(
            Icon.PackIcon(
                componentName = ComponentName("com.example.other", "com.example.other.MainActivity"),
                packPackageName = SECOND_ICON_PACK_PACKAGE,
                resId = inputSecondNameIconResId
            )
        )

        // Act & Assert
        repository.getSuggestedIcons(launchable = inputApp).test {
            runCurrent()

            assertEquals(
                listOf(
                    inputApp.defaultIcon,
                    Icon.PackDrawableIcon(packPackageName = ICON_PACK_PACKAGE_NAME, drawableName = "calendar"),
                    Icon.PackDrawableIcon(packPackageName = SECOND_ICON_PACK_PACKAGE, drawableName = "mail_alt"),
                    Icon.PackDrawableIcon(packPackageName = ICON_PACK_PACKAGE_NAME, drawableName = "example_app"),
                    Icon.PackDrawableIcon(packPackageName = SECOND_ICON_PACK_PACKAGE, drawableName = "example_tool")
                ),
                expectMostRecentItem()
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `suggests a package icon only for the App's exact package when it contains an underscore`() = databaseTest {
        // Arrange
        val inputUnderscorePackageName: String = "com.example.my_app"
        val inputCollisionPackageName: String = "com.example.myXapp"
        val inputPackageIconResId: Int = 44
        val inputCollisionIconResId: Int = 45
        addIconPackActivity(packageName = ICON_PACK_PACKAGE_NAME, label = ICON_PACK_LABEL)
        stubDrawableNames(
            packPackageName = ICON_PACK_PACKAGE_NAME,
            drawableNamesByResId = mapOf(
                inputPackageIconResId to "mail_alt",
                inputCollisionIconResId to "wrong_icon"
            )
        )
        val inputApp: App = createApp(
            name = "Example",
            packageName = inputUnderscorePackageName,
            profileInfo = createProfileInfo(userId = PERSONAL_USER_ID)
        )
        val repository: IIconRepositoryImpl = createRepository(state = ProfileSourceState())
        finishPendingWork()
        database.getPackIconDao().insert(
            Icon.PackIcon(
                componentName = ComponentName(inputUnderscorePackageName, "$inputUnderscorePackageName.AltActivity"),
                packPackageName = ICON_PACK_PACKAGE_NAME,
                resId = inputPackageIconResId
            )
        )
        database.getPackIconDao().insert(
            Icon.PackIcon(
                componentName = ComponentName(inputCollisionPackageName, "$inputCollisionPackageName.MainActivity"),
                packPackageName = ICON_PACK_PACKAGE_NAME,
                resId = inputCollisionIconResId
            )
        )

        // Act & Assert
        repository.getSuggestedIcons(launchable = inputApp).test {
            runCurrent()

            assertEquals(
                listOf(
                    inputApp.defaultIcon,
                    Icon.PackDrawableIcon(packPackageName = ICON_PACK_PACKAGE_NAME, drawableName = "mail_alt")
                ),
                expectMostRecentItem()
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `auto-fills uncovered Apps from other Icon packs in one pack read and leaves Apps without a mapped suggestion without one`() =
        databaseTest {
            // Arrange
            val inputExampleToolResId: Int = 49
            val inputMappedApp: App =
                createApp(name = "Example", packageName = APP_PACKAGE_NAME, profileInfo = createProfileInfo(userId = PERSONAL_USER_ID))
            val inputNameMatchedApp: App =
                createApp(name = "Example", packageName = "com.example.other", profileInfo = createProfileInfo(userId = PERSONAL_USER_ID))
            val inputUnmatchedApp: App =
                createApp(name = "Zebra", packageName = "com.example.zebra", profileInfo = createProfileInfo(userId = PERSONAL_USER_ID))
            val mockPackIconDao: PackIconDao = spyk(database.getPackIconDao())
            val repository: IIconRepositoryImpl = createAutoFillRepository(
                inputIconPackLabels = mapOf(
                    ICON_PACK_PACKAGE_NAME to ICON_PACK_LABEL,
                    SECOND_ICON_PACK_PACKAGE to OTHER_ICON_PACK_LABEL
                ),
                inputDrawableNamesByPack = mapOf(
                    ICON_PACK_PACKAGE_NAME to mapOf(PACK_ICON_RES_ID to "calendar"),
                    SECOND_ICON_PACK_PACKAGE to mapOf(
                        OTHER_PACK_ICON_RES_ID to "mail",
                        inputExampleToolResId to "example_tool"
                    )
                ),
                inputPackIcons = listOf(
                    PACK_ICON,
                    Icon.PackIcon(
                        componentName = inputComponentName,
                        packPackageName = SECOND_ICON_PACK_PACKAGE,
                        resId = OTHER_PACK_ICON_RES_ID
                    ),
                    Icon.PackIcon(
                        componentName = ComponentName("com.example.third", "com.example.third.MainActivity"),
                        packPackageName = SECOND_ICON_PACK_PACKAGE,
                        resId = inputExampleToolResId
                    )
                ),
                packIconDao = mockPackIconDao
            )
            clearMocks(mockPackIconDao, mockIconPackSource, answers = false)

            // Act
            val actualIcons: Map<String, Icon> = repository.getAutoFilledAppIcons(
                currentPackPackageName = ICON_PACK_PACKAGE_NAME,
                apps = listOf(inputMappedApp, inputNameMatchedApp, inputUnmatchedApp)
            )

            // Assert: the current pack's exact icon and a name-only match never fill, one query reads only the packs' entries
            // for the Apps' packages, and each pack's drawable names are read in one batch of those entries.
            assertEquals(
                Icon.PackDrawableIcon(packPackageName = SECOND_ICON_PACK_PACKAGE, drawableName = "mail"),
                actualIcons[inputMappedApp.key]
            )
            assertEquals(setOf(inputMappedApp.key), actualIcons.keys)
            coVerify(exactly = 0) { mockPackIconDao.getAll() }
            coVerify(exactly = 1) { mockPackIconDao.getAllForPackages(any(), any()) }
            verify(exactly = 1) {
                mockIconPackSource.resolveDrawableNames(ICON_PACK_PACKAGE_NAME, listOf(PACK_ICON_RES_ID))
            }
            verify(exactly = 1) {
                mockIconPackSource.resolveDrawableNames(SECOND_ICON_PACK_PACKAGE, listOf(OTHER_PACK_ICON_RES_ID))
            }
        }

    @Test
    fun `badges an auto-filled icon and leaves it unshaped for Launchable resolution`() = databaseTest {
        // Arrange
        setIconShape(shape = IconShape.CIRCLE)
        val inputWorkProfile: ProfileInfo = createProfileInfo(userId = WORK_USER_ID, kind = ProfileKind.Work)
        val inputApp: App = createApp(name = "Example", packageName = APP_PACKAGE_NAME, profileInfo = inputWorkProfile)
        val repository: IIconRepositoryImpl = createAutoFillRepository(
            inputIconPackLabels = mapOf(SECOND_ICON_PACK_PACKAGE to OTHER_ICON_PACK_LABEL),
            inputDrawableNamesByPack = mapOf(SECOND_ICON_PACK_PACKAGE to mapOf(OTHER_PACK_ICON_RES_ID to "mail")),
            inputPackIcons = listOf(
                Icon.PackIcon(
                    componentName = inputComponentName,
                    packPackageName = SECOND_ICON_PACK_PACKAGE,
                    resId = OTHER_PACK_ICON_RES_ID
                )
            ),
            inputState = ProfileSourceState(profiles = listOf(inputWorkProfile))
        )

        // Act
        val actualIcons: Map<String, Icon> = repository.getAutoFilledAppIcons(
            currentPackPackageName = ICON_PACK_PACKAGE_NAME,
            apps = listOf(inputApp)
        )

        // Assert
        assertEquals(
            Icon.ProfileIcon(
                icon = Icon.PackDrawableIcon(packPackageName = SECOND_ICON_PACK_PACKAGE, drawableName = "mail"),
                profile = inputWorkUser
            ),
            actualIcons[inputApp.key]
        )
    }

    @Test
    fun `fills from the active pack's package match before another pack's exact match`() = databaseTest {
        // Arrange
        val inputApp: App =
            createApp(name = "Example", packageName = APP_PACKAGE_NAME, profileInfo = createProfileInfo(userId = PERSONAL_USER_ID))
        val repository: IIconRepositoryImpl = createAutoFillRepository(
            inputIconPackLabels = mapOf(
                ICON_PACK_PACKAGE_NAME to ICON_PACK_LABEL,
                SECOND_ICON_PACK_PACKAGE to OTHER_ICON_PACK_LABEL
            ),
            inputDrawableNamesByPack = mapOf(
                ICON_PACK_PACKAGE_NAME to mapOf(PACK_ICON_RES_ID to "calendar"),
                SECOND_ICON_PACK_PACKAGE to mapOf(OTHER_PACK_ICON_RES_ID to "mail")
            ),
            inputPackIcons = listOf(
                Icon.PackIcon(
                    componentName = ComponentName(APP_PACKAGE_NAME, "$APP_PACKAGE_NAME.AltActivity"),
                    packPackageName = ICON_PACK_PACKAGE_NAME,
                    resId = PACK_ICON_RES_ID
                ),
                Icon.PackIcon(
                    componentName = inputComponentName,
                    packPackageName = SECOND_ICON_PACK_PACKAGE,
                    resId = OTHER_PACK_ICON_RES_ID
                )
            )
        )

        // Act
        val actualIcons: Map<String, Icon> = repository.getAutoFilledAppIcons(
            currentPackPackageName = ICON_PACK_PACKAGE_NAME,
            apps = listOf(inputApp)
        )

        // Assert
        assertEquals(
            Icon.PackDrawableIcon(packPackageName = ICON_PACK_PACKAGE_NAME, drawableName = "calendar"),
            actualIcons[inputApp.key]
        )
    }

    @Test
    fun `does not warn on every pass about a drawable that no longer resolves but warns again after it resolves and breaks`() =
        databaseTest {
            // Arrange
            val inputApp: App =
                createApp(name = "Example", packageName = APP_PACKAGE_NAME, profileInfo = createProfileInfo(userId = PERSONAL_USER_ID))
            val repository: IIconRepositoryImpl = createAutoFillRepository(
                inputIconPackLabels = mapOf(SECOND_ICON_PACK_PACKAGE to OTHER_ICON_PACK_LABEL),
                inputDrawableNamesByPack = mapOf(SECOND_ICON_PACK_PACKAGE to emptyMap()),
                inputPackIcons = listOf(
                    Icon.PackIcon(
                        componentName = inputComponentName,
                        packPackageName = SECOND_ICON_PACK_PACKAGE,
                        resId = OTHER_PACK_ICON_RES_ID
                    )
                )
            )
            val mockLogRecorder: TimberLogRecorder = TimberLogRecorder()
            var actualIconsAfterRecovery: Map<String, Icon> = emptyMap()

            // Act
            mockLogRecorder.recordSuspending {
                repository.getAutoFilledAppIcons(currentPackPackageName = ICON_PACK_PACKAGE_NAME, apps = listOf(inputApp))
                repository.getAutoFilledAppIcons(currentPackPackageName = ICON_PACK_PACKAGE_NAME, apps = listOf(inputApp))
                stubDrawableNames(
                    packPackageName = SECOND_ICON_PACK_PACKAGE,
                    drawableNamesByResId = mapOf(OTHER_PACK_ICON_RES_ID to "mail")
                )
                actualIconsAfterRecovery =
                    repository.getAutoFilledAppIcons(currentPackPackageName = ICON_PACK_PACKAGE_NAME, apps = listOf(inputApp))
                stubDrawableNames(packPackageName = SECOND_ICON_PACK_PACKAGE, drawableNamesByResId = emptyMap())
                repository.getAutoFilledAppIcons(currentPackPackageName = ICON_PACK_PACKAGE_NAME, apps = listOf(inputApp))
            }

            // Assert: the stale entry warns once per breakage, and the recovered pass fills from it without warning.
            assertEquals(
                Icon.PackDrawableIcon(packPackageName = SECOND_ICON_PACK_PACKAGE, drawableName = "mail"),
                actualIconsAfterRecovery[inputApp.key]
            )
            assertEquals(2, mockLogRecorder.countLogged(text = "no longer provides"))
        }

    @Test
    fun `matches each word of a multi-word Folder label`() = databaseTest {
        assertLabelSuggestions(
            launchable = Folder(folderId = 1L, name = "Music Player"),
            drawableNames = listOf("music_note", "video_player", "calculator"),
            expectedDrawableNames = listOf("music_note", "video_player")
        )
    }

    @Test
    fun `matches a Folder label by whole word and prefix`() = databaseTest {
        assertLabelSuggestions(
            launchable = Folder(folderId = 1L, name = "Car"),
            drawableNames = listOf("car", "car_rental", "card", "scarlet"),
            expectedDrawableNames = listOf("car", "car_rental", "card")
        )
    }

    @Test
    fun `matches a Shortcut label by whole word and prefix`() = databaseTest {
        val inputShortcut: ShortcutLaunchable = ShortcutLaunchable(
            packageName = APP_PACKAGE_NAME,
            shortcutId = "shortcut-id",
            profile = inputPersonalUser,
            shortLabel = "Car",
            longLabel = "Car"
        )

        assertLabelSuggestions(
            launchable = inputShortcut,
            drawableNames = listOf("car", "car_rental", "card", "scarlet"),
            expectedDrawableNames = listOf("car", "car_rental", "card")
        )
    }

    @Test
    fun `matches an exact short Folder label only`() = databaseTest {
        assertLabelSuggestions(
            launchable = Folder(folderId = 1L, name = "TV"),
            drawableNames = listOf("tv", "tv_channel"),
            expectedDrawableNames = listOf("tv")
        )
    }

    @Test
    fun `ranks a later pack's exact label match above an earlier pack's typo match`() = databaseTest {
        // Arrange
        addIconPackActivity(packageName = ICON_PACK_PACKAGE_NAME, label = ICON_PACK_LABEL)
        addIconPackActivity(packageName = SECOND_ICON_PACK_PACKAGE, label = OTHER_ICON_PACK_LABEL)
        every { mockIconPackSource.drawableCategories(ICON_PACK_PACKAGE_NAME) } returns listOf(
            DrawableCategory(name = null, drawableNames = listOf("musc"))
        )
        every { mockIconPackSource.drawableCategories(SECOND_ICON_PACK_PACKAGE) } returns listOf(
            DrawableCategory(name = null, drawableNames = listOf("music"))
        )
        val repository: IIconRepositoryImpl = createRepository(state = ProfileSourceState())
        finishPendingWork()

        repository.getSuggestedIcons(launchable = Folder(folderId = 1L, name = "Music")).test {
            // Act
            runCurrent()

            // Assert
            assertEquals(
                listOf(
                    Icon.PackDrawableIcon(packPackageName = SECOND_ICON_PACK_PACKAGE, drawableName = "music"),
                    Icon.PackDrawableIcon(packPackageName = ICON_PACK_PACKAGE_NAME, drawableName = "musc")
                ),
                expectMostRecentItem()
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `caps label suggestions at 12`() = databaseTest {
        assertLabelSuggestions(
            launchable = Folder(folderId = 1L, name = "Music"),
            drawableNames = (1..13).map { index -> "music_$index" },
            expectedDrawableNames = (1..12).map { index -> "music_$index" }
        )
    }

    @Test
    fun `reads Custom icon availability in one batch read per Icon pack`() = databaseTest {
        // Arrange
        val inputFileName: String = TEST_GALLERY_ICON_FILE_NAME
        createImageStoreWithFiles(inputFileName)
        val inputCalendarIcon: CustomIcon = CustomIcon.PackDrawable(packPackageName = ICON_PACK_PACKAGE_NAME, drawableName = "calendar")
        val inputMailIcon: CustomIcon = CustomIcon.PackDrawable(packPackageName = ICON_PACK_PACKAGE_NAME, drawableName = "mail")
        val inputDroppedIcon: CustomIcon = CustomIcon.PackDrawable(packPackageName = ICON_PACK_PACKAGE_NAME, drawableName = "phone")
        val inputSecondPackIcon: CustomIcon = CustomIcon.PackDrawable(packPackageName = SECOND_ICON_PACK_PACKAGE, drawableName = "mail")
        val inputGalleryIcon: CustomIcon = CustomIcon.Image(fileName = inputFileName)
        val inputMissingGalleryIcon: CustomIcon = CustomIcon.Image(fileName = "missing.png")
        stubAvailableDrawables(packPackageName = ICON_PACK_PACKAGE_NAME, drawableNames = setOf("calendar", "mail"))
        stubAvailableDrawables(packPackageName = SECOND_ICON_PACK_PACKAGE, drawableNames = setOf("mail"))
        val repository: IIconRepositoryImpl = createRepository(state = ProfileSourceState())

        // Act
        val actualIcons: Set<CustomIcon> = repository.getAvailableCustomIcons(
            customIcons = setOf(
                inputCalendarIcon,
                inputGalleryIcon,
                inputMailIcon,
                inputMissingGalleryIcon,
                inputDroppedIcon,
                inputSecondPackIcon
            )
        )

        // Assert
        assertEquals(setOf(inputCalendarIcon, inputMailIcon, inputSecondPackIcon, inputGalleryIcon), actualIcons)
        verify(exactly = 1) {
            mockIconPackSource.availableDrawableNames(ICON_PACK_PACKAGE_NAME, setOf("calendar", "mail", "phone"))
        }
        verify(exactly = 1) { mockIconPackSource.availableDrawableNames(SECOND_ICON_PACK_PACKAGE, setOf("mail")) }
    }

    @Test
    fun `finds no Custom icon available when its pack dropped the drawable or its image is gone`() = databaseTest {
        // Arrange
        val inputCustomIcons: Set<CustomIcon> = setOf(
            CustomIcon.PackDrawable(packPackageName = ICON_PACK_PACKAGE_NAME, drawableName = "calendar"),
            CustomIcon.Image(fileName = "missing.png")
        )
        val repository: IIconRepositoryImpl = createRepository(state = ProfileSourceState())

        // Act
        val actualIcons: Set<CustomIcon> = repository.getAvailableCustomIcons(customIcons = inputCustomIcons)

        // Assert
        assertEquals(emptySet<CustomIcon>(), actualIcons)
    }

    @Test
    fun `reads installed Icon packs from the system`() = databaseTest {
        addIconPackActivity(packageName = ICON_PACK_PACKAGE_NAME, label = ICON_PACK_LABEL)
        val repository: IIconRepositoryImpl = createRepository(state = ProfileSourceState())

        val actualPacks: Set<IconPack> = repository.getInstalledIconPacks()

        assertEquals(
            setOf(IconPack.SystemIconPack, createCustomIconPack(name = ICON_PACK_LABEL, packageName = ICON_PACK_PACKAGE_NAME)),
            actualPacks
        )
    }

    @Test
    fun `re-emits an unchanged pack set only for a pack update`() = databaseTest {
        addIconPackActivity(packageName = ICON_PACK_PACKAGE_NAME, label = ICON_PACK_LABEL)
        val repository: IIconRepositoryImpl = createRepository(state = ProfileSourceState())

        repository.iconPacks.test {
            assertEquals(setOf(IconPack.SystemIconPack), awaitItem())
            finishPendingWork()
            val expectedPacks: Set<IconPack> = awaitItem()
            assertTrue(repository.hasIconPack())

            repository.updateIconPacks()
            finishPendingWork()
            expectNoEvents()

            repository.updateIconPacks(reemitUnchanged = true)
            finishPendingWork()
            assertEquals(expectedPacks, awaitItem())
        }
    }

    @Test
    fun `refreshes icon packs when an icon pack changes`() = databaseTest {
        val inputState: ProfileSourceState = ProfileSourceState()
        val repository: IIconRepositoryImpl = createRepository(state = inputState)
        finishPendingWork()
        assertFalse(repository.hasIconPack())
        addIconPackActivity(packageName = ICON_PACK_PACKAGE_NAME, label = ICON_PACK_LABEL)

        inputState.changes.emit(
            ProfileChange.PackageChanged(
                user = inputPersonalUser,
                packageName = ICON_PACK_PACKAGE_NAME
            )
        )
        finishPendingWork()

        assertTrue(repository.hasIconPack())
    }

    @Test
    fun `refreshes icon packs when an icon pack is installed`() = databaseTest {
        val inputState: ProfileSourceState = ProfileSourceState()
        val repository: IIconRepositoryImpl = createRepository(state = inputState)
        finishPendingWork()
        addIconPackActivity(packageName = ICON_PACK_PACKAGE_NAME, label = ICON_PACK_LABEL)

        inputState.changes.emit(
            ProfileChange.PackageAdded(
                user = inputPersonalUser,
                packageName = ICON_PACK_PACKAGE_NAME
            )
        )
        finishPendingWork()

        assertTrue(repository.hasIconPack())
    }

    @Test
    fun `refreshes icon packs when an icon pack is removed`() = databaseTest {
        addIconPackActivity(packageName = ICON_PACK_PACKAGE_NAME, label = ICON_PACK_LABEL)
        val inputState: ProfileSourceState = ProfileSourceState()
        val repository: IIconRepositoryImpl = createRepository(state = inputState)
        finishPendingWork()
        assertTrue(repository.hasIconPack())
        removeIconPackActivity(packageName = ICON_PACK_PACKAGE_NAME)

        inputState.changes.emit(
            ProfileChange.PackageRemoved(
                user = inputPersonalUser,
                packageName = ICON_PACK_PACKAGE_NAME
            )
        )
        finishPendingWork()

        assertFalse(repository.hasIconPack())
    }

    @Test
    fun `does not refresh icon packs when another package changes in any Profile`() = databaseTest {
        val inputState: ProfileSourceState = ProfileSourceState()
        val repository: IIconRepositoryImpl = createRepository(state = inputState)
        finishPendingWork()
        addIconPackActivity(packageName = ICON_PACK_PACKAGE_NAME, label = ICON_PACK_LABEL)
        val inputChanges: List<ProfileChange> = listOf(
            ProfileChange.PackageAdded(user = inputPersonalUser, packageName = APP_PACKAGE_NAME),
            ProfileChange.PackageChanged(user = inputWorkUser, packageName = APP_PACKAGE_NAME),
            ProfileChange.PackageRemoved(user = inputPrivateUser, packageName = APP_PACKAGE_NAME)
        )

        inputChanges.forEach { change -> inputState.changes.emit(change) }
        finishPendingWork()

        assertFalse(repository.hasIconPack())
    }

    @Test
    fun `leaves pack icons unshaped for Launchable resolution to draw in the Icon appearance`() = databaseTest {
        // Arrange
        setIconShape(shape = IconShape.CIRCLE)
        val inputProfile: ProfileInfo = createProfileInfo(userId = WORK_USER_ID, kind = ProfileKind.Work)
        val inputApp: App = createApp(name = "Mapped", packageName = APP_PACKAGE_NAME, profileInfo = inputProfile)
        addIconPackActivity(packageName = ICON_PACK_PACKAGE_NAME, label = ICON_PACK_LABEL)
        every { mockIconPackSource.appIcons(ICON_PACK_PACKAGE_NAME) } returns setOf(PACK_ICON)
        database.getPackIconDao().insert(PACK_ICON)
        val repository: IIconRepositoryImpl = createRepository(state = ProfileSourceState(profiles = listOf(inputProfile)))

        // Act
        val actualPackIcons: Map<String, Icon> = repository.getAppIcons(packPackageName = ICON_PACK_PACKAGE_NAME, apps = listOf(inputApp))

        // Assert
        assertEquals(Icon.ProfileIcon(icon = PACK_ICON, profile = inputWorkUser), actualPackIcons[inputApp.key])
    }

    @Test
    fun `shapes suggested icons with the stored Icon shape`() = databaseTest {
        setIconShape(shape = IconShape.ROUNDED_SQUARE)
        addIconPackActivity(packageName = ICON_PACK_PACKAGE_NAME, label = ICON_PACK_LABEL)
        every { mockIconPackSource.drawableCategories(ICON_PACK_PACKAGE_NAME) } returns listOf(
            DrawableCategory(name = null, drawableNames = listOf("music_note"))
        )
        val repository: IIconRepositoryImpl = createRepository(state = ProfileSourceState())
        finishPendingWork()

        repository.getSuggestedIcons(launchable = Folder(folderId = 1L, name = "Music")).test {
            runCurrent()

            assertEquals(
                listOf(
                    Icon.ShapedIcon(
                        icon = Icon.PackDrawableIcon(packPackageName = ICON_PACK_PACKAGE_NAME, drawableName = "music_note"),
                        shape = IconShape.ROUNDED_SQUARE
                    )
                ),
                expectMostRecentItem()
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `returns undotted pack categories with the Dots style so picker artwork stays the icon itself`() = databaseTest {
        // Arrange
        setIconStyle(style = IconStyle.DOTS)
        every { mockIconPackSource.drawableCategories(ICON_PACK_PACKAGE_NAME) } returns listOf(
            DrawableCategory(name = "Calendar", drawableNames = listOf("calendar"))
        )
        val repository: IIconRepositoryImpl = createRepository(state = ProfileSourceState())

        // Act
        val actualCategories: List<IconPackCategory> = repository.getPackCategories(packPackageName = ICON_PACK_PACKAGE_NAME)

        // Assert
        assertEquals(
            listOf(
                IconPackCategory(
                    name = "Calendar",
                    icons = listOf(
                        Icon.PackDrawableIcon(packPackageName = ICON_PACK_PACKAGE_NAME, drawableName = "calendar")
                    )
                )
            ),
            actualCategories
        )
    }

    @Test
    fun `returns undotted suggested icons with the Dots style so picker artwork stays the icon itself`() = databaseTest {
        // Arrange
        setIconStyle(style = IconStyle.DOTS)
        addIconPackActivity(packageName = ICON_PACK_PACKAGE_NAME, label = ICON_PACK_LABEL)
        every { mockIconPackSource.drawableCategories(ICON_PACK_PACKAGE_NAME) } returns listOf(
            DrawableCategory(name = null, drawableNames = listOf("music_note"))
        )
        val repository: IIconRepositoryImpl = createRepository(state = ProfileSourceState())
        finishPendingWork()

        // Act & Assert
        repository.getSuggestedIcons(launchable = Folder(folderId = 1L, name = "Music")).test {
            runCurrent()

            assertEquals(
                listOf(Icon.PackDrawableIcon(packPackageName = ICON_PACK_PACKAGE_NAME, drawableName = "music_note")),
                expectMostRecentItem()
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `restores each pack's Custom icon when switching away and back`() = databaseTest {
        // Arrange
        stubAvailableDrawables(packPackageName = ICON_PACK_PACKAGE_NAME, drawableNames = setOf("calendar"))
        stubAvailableDrawables(packPackageName = SECOND_ICON_PACK_PACKAGE, drawableNames = setOf("mail"))
        val inputApp: App = createApp(name = "Example", packageName = APP_PACKAGE_NAME)
        val preferencesRepository: IPreferencesRepository = createPreferencesRepository()
        val repository: IIconRepositoryImpl = createRepository(state = ProfileSourceState())
        setActivePackCustomIcon(
            preferencesRepository = preferencesRepository,
            item = inputApp,
            activeIconPackPackageName = ICON_PACK_PACKAGE_NAME,
            icon = CustomIcon.PackDrawable(packPackageName = ICON_PACK_PACKAGE_NAME, drawableName = "calendar")
        )
        setActivePackCustomIcon(
            preferencesRepository = preferencesRepository,
            item = inputApp,
            activeIconPackPackageName = SECOND_ICON_PACK_PACKAGE,
            icon = CustomIcon.PackDrawable(packPackageName = SECOND_ICON_PACK_PACKAGE, drawableName = "mail")
        )

        // Act & Assert
        assertEquals(
            Icon.PackDrawableIcon(packPackageName = ICON_PACK_PACKAGE_NAME, drawableName = "calendar"),
            storedLaunchableIcons(repository = repository, currentIconPackPackageName = ICON_PACK_PACKAGE_NAME)
                .resolveCustomIcon(key = inputApp.key)
        )
        assertEquals(
            Icon.PackDrawableIcon(packPackageName = SECOND_ICON_PACK_PACKAGE, drawableName = "mail"),
            storedLaunchableIcons(repository = repository, currentIconPackPackageName = SECOND_ICON_PACK_PACKAGE)
                .resolveCustomIcon(key = inputApp.key)
        )
        assertNull(
            storedLaunchableIcons(repository = repository, currentIconPackPackageName = null)
                .resolveCustomIcon(key = inputApp.key)
        )
        assertNull(
            storedLaunchableIcons(repository = repository, currentIconPackPackageName = UNMAPPED_ICON_PACK_PACKAGE_NAME)
                .resolveCustomIcon(key = inputApp.key)
        )
    }

    @Test
    fun `keeps a drawable chosen from another pack under the active pack`() = databaseTest {
        // Arrange
        stubAvailableDrawables(packPackageName = SECOND_ICON_PACK_PACKAGE, drawableNames = setOf("mail"))
        val inputApp: App = createApp(name = "Example", packageName = APP_PACKAGE_NAME)
        val preferencesRepository: IPreferencesRepository = createPreferencesRepository()
        val repository: IIconRepositoryImpl = createRepository(state = ProfileSourceState())
        setActivePackCustomIcon(
            preferencesRepository = preferencesRepository,
            item = inputApp,
            activeIconPackPackageName = ICON_PACK_PACKAGE_NAME,
            icon = CustomIcon.PackDrawable(packPackageName = SECOND_ICON_PACK_PACKAGE, drawableName = "mail")
        )

        // Act & Assert
        assertEquals(
            Icon.PackDrawableIcon(packPackageName = SECOND_ICON_PACK_PACKAGE, drawableName = "mail"),
            storedLaunchableIcons(repository = repository, currentIconPackPackageName = ICON_PACK_PACKAGE_NAME)
                .resolveCustomIcon(key = inputApp.key)
        )
        assertNull(
            storedLaunchableIcons(repository = repository, currentIconPackPackageName = SECOND_ICON_PACK_PACKAGE)
                .resolveCustomIcon(key = inputApp.key)
        )
        assertNull(
            storedLaunchableIcons(repository = repository, currentIconPackPackageName = null)
                .resolveCustomIcon(key = inputApp.key)
        )
    }

    @Test
    fun `restores another pack's choice after resetting under the active pack`() = databaseTest {
        // Arrange
        stubAvailableDrawables(packPackageName = ICON_PACK_PACKAGE_NAME, drawableNames = setOf("calendar"))
        stubAvailableDrawables(packPackageName = SECOND_ICON_PACK_PACKAGE, drawableNames = setOf("mail"))
        val inputFileName: String = TEST_GALLERY_ICON_FILE_NAME
        createImageStoreWithFiles(inputFileName)
        val inputApp: App = createApp(name = "Example", packageName = APP_PACKAGE_NAME)
        val preferencesRepository: IPreferencesRepository = createPreferencesRepository()
        val repository: IIconRepositoryImpl = createRepository(state = ProfileSourceState())
        preferencesRepository.setCustomIcon(item = inputApp, icon = CustomIcon.Image(fileName = inputFileName))
        setActivePackCustomIcon(
            preferencesRepository = preferencesRepository,
            item = inputApp,
            activeIconPackPackageName = ICON_PACK_PACKAGE_NAME,
            icon = CustomIcon.PackDrawable(packPackageName = ICON_PACK_PACKAGE_NAME, drawableName = "calendar")
        )
        setActivePackCustomIcon(
            preferencesRepository = preferencesRepository,
            item = inputApp,
            activeIconPackPackageName = SECOND_ICON_PACK_PACKAGE,
            icon = CustomIcon.PackDrawable(packPackageName = SECOND_ICON_PACK_PACKAGE, drawableName = "mail")
        )
        preferencesRepository.setIconPack(iconPack = createCustomIconPack(packageName = ICON_PACK_PACKAGE_NAME))
        finishPendingWork()
        preferencesRepository.resetCustomIcon(item = inputApp)
        finishPendingWork()

        // Act & Assert
        assertNull(
            storedLaunchableIcons(repository = repository, currentIconPackPackageName = ICON_PACK_PACKAGE_NAME)
                .resolveCustomIcon(key = inputApp.key)
        )
        assertEquals(
            Icon.PackDrawableIcon(packPackageName = SECOND_ICON_PACK_PACKAGE, drawableName = "mail"),
            storedLaunchableIcons(repository = repository, currentIconPackPackageName = SECOND_ICON_PACK_PACKAGE)
                .resolveCustomIcon(key = inputApp.key)
        )
    }

    @Test
    fun `keeps a gallery Custom icon across pack switches behind each pack's choice`() = databaseTest {
        // Arrange
        stubAvailableDrawables(packPackageName = SECOND_ICON_PACK_PACKAGE, drawableNames = setOf("mail"))
        val inputFileName: String = TEST_GALLERY_ICON_FILE_NAME
        createImageStoreWithFiles(inputFileName)
        val inputApp: App = createApp(name = "Example", packageName = APP_PACKAGE_NAME)
        val preferencesRepository: IPreferencesRepository = createPreferencesRepository()
        val repository: IIconRepositoryImpl = createRepository(state = ProfileSourceState())
        preferencesRepository.setCustomIcon(item = inputApp, icon = CustomIcon.Image(fileName = inputFileName))
        setActivePackCustomIcon(
            preferencesRepository = preferencesRepository,
            item = inputApp,
            activeIconPackPackageName = SECOND_ICON_PACK_PACKAGE,
            icon = CustomIcon.PackDrawable(packPackageName = SECOND_ICON_PACK_PACKAGE, drawableName = "mail")
        )
        val expectedGalleryIcon: Icon = Icon.ImageIcon(fileName = inputFileName)

        // Act & Assert
        assertEquals(
            expectedGalleryIcon,
            storedLaunchableIcons(repository = repository, currentIconPackPackageName = null)
                .resolveCustomIcon(key = inputApp.key)
        )
        assertEquals(
            expectedGalleryIcon,
            storedLaunchableIcons(repository = repository, currentIconPackPackageName = ICON_PACK_PACKAGE_NAME)
                .resolveCustomIcon(key = inputApp.key)
        )
        assertEquals(
            Icon.PackDrawableIcon(packPackageName = SECOND_ICON_PACK_PACKAGE, drawableName = "mail"),
            storedLaunchableIcons(repository = repository, currentIconPackPackageName = SECOND_ICON_PACK_PACKAGE)
                .resolveCustomIcon(key = inputApp.key)
        )
    }

    @Test
    fun `shows a gallery Custom icon picked after a pack choice under the same pack`() = databaseTest {
        // Arrange
        stubAvailableDrawables(packPackageName = ICON_PACK_PACKAGE_NAME, drawableNames = setOf("calendar"))
        stubAvailableDrawables(packPackageName = SECOND_ICON_PACK_PACKAGE, drawableNames = setOf("mail"))
        val inputFileName: String = TEST_GALLERY_ICON_FILE_NAME
        createImageStoreWithFiles(inputFileName)
        val inputApp: App = createApp(name = "Example", packageName = APP_PACKAGE_NAME)
        val preferencesRepository: IPreferencesRepository = createPreferencesRepository()
        val repository: IIconRepositoryImpl = createRepository(state = ProfileSourceState())
        setActivePackCustomIcon(
            preferencesRepository = preferencesRepository,
            item = inputApp,
            activeIconPackPackageName = ICON_PACK_PACKAGE_NAME,
            icon = CustomIcon.PackDrawable(packPackageName = ICON_PACK_PACKAGE_NAME, drawableName = "calendar")
        )
        setActivePackCustomIcon(
            preferencesRepository = preferencesRepository,
            item = inputApp,
            activeIconPackPackageName = SECOND_ICON_PACK_PACKAGE,
            icon = CustomIcon.PackDrawable(packPackageName = SECOND_ICON_PACK_PACKAGE, drawableName = "mail")
        )
        preferencesRepository.setIconPack(iconPack = createCustomIconPack(packageName = ICON_PACK_PACKAGE_NAME))
        finishPendingWork()

        // Act
        preferencesRepository.setCustomIcon(item = inputApp, icon = CustomIcon.Image(fileName = inputFileName))
        finishPendingWork()
        val expectedGalleryIcon: Icon = Icon.ImageIcon(fileName = inputFileName)

        // Assert
        assertEquals(
            expectedGalleryIcon,
            storedLaunchableIcons(repository = repository, currentIconPackPackageName = ICON_PACK_PACKAGE_NAME)
                .resolveCustomIcon(key = inputApp.key)
        )
        assertEquals(
            Icon.PackDrawableIcon(packPackageName = SECOND_ICON_PACK_PACKAGE, drawableName = "mail"),
            storedLaunchableIcons(repository = repository, currentIconPackPackageName = SECOND_ICON_PACK_PACKAGE)
                .resolveCustomIcon(key = inputApp.key)
        )
        assertEquals(
            expectedGalleryIcon,
            storedLaunchableIcons(repository = repository, currentIconPackPackageName = null)
                .resolveCustomIcon(key = inputApp.key)
        )
    }

    @Test
    fun `resolves a Custom icon chosen under the System pack only under the System pack`() = databaseTest {
        // Arrange
        stubAvailableDrawables(packPackageName = ICON_PACK_PACKAGE_NAME, drawableNames = setOf("calendar"))
        val inputApp: App = createApp(name = "Example", packageName = APP_PACKAGE_NAME)
        val preferencesRepository: IPreferencesRepository = createPreferencesRepository()
        val repository: IIconRepositoryImpl = createRepository(state = ProfileSourceState())
        preferencesRepository.setCustomIcon(
            item = inputApp,
            icon = CustomIcon.PackDrawable(packPackageName = ICON_PACK_PACKAGE_NAME, drawableName = "calendar")
        )
        finishPendingWork()

        // Act & Assert
        assertEquals(
            Icon.PackDrawableIcon(packPackageName = ICON_PACK_PACKAGE_NAME, drawableName = "calendar"),
            storedLaunchableIcons(repository = repository, currentIconPackPackageName = null)
                .resolveCustomIcon(key = inputApp.key)
        )
        assertNull(
            storedLaunchableIcons(repository = repository, currentIconPackPackageName = ICON_PACK_PACKAGE_NAME)
                .resolveCustomIcon(key = inputApp.key)
        )
    }

    private fun TestScope.setActivePackCustomIcon(
        preferencesRepository: IPreferencesRepository,
        item: Launchable,
        activeIconPackPackageName: String,
        icon: CustomIcon.PackDrawable
    ) {
        preferencesRepository.setIconPack(iconPack = createCustomIconPack(packageName = activeIconPackPackageName))
        finishPendingWork()
        preferencesRepository.setCustomIcon(item = item, icon = icon)
        finishPendingWork()
    }

    private suspend fun TestScope.storedLaunchableIcons(repository: IIconRepository, currentIconPackPackageName: String?): LaunchableIcons =
        repository.resolveLaunchableIcons(
            choices = customizations().toCustomIconChoices(
                packCustomIcons = database.getLaunchablePackCustomIconDao().getAll(),
                currentIconPackPackageName = currentIconPackPackageName
            )
        )

    /** Stubs the pack source so [packPackageName] provides only [drawableNames]. */
    private fun stubAvailableDrawables(packPackageName: String, drawableNames: Set<String>) {
        every { mockIconPackSource.availableDrawableNames(packPackageName, any()) } answers
            { secondArg<Set<String>>() intersect drawableNames }
    }

    private fun TestScope.createRepository(state: ProfileSourceState): IIconRepositoryImpl =
        createIconRepository(iconPackSource = mockIconPackSource, profileSource = createProfileSourceMock(state = state))

    /**
     * Arranges an Auto-fill pass: registers each pack in [inputIconPackLabels], stubs each pack's drawable names from
     * [inputDrawableNamesByPack], starts the repository, then inserts [inputPackIcons] into the pack-icon table.
     */
    private suspend fun TestScope.createAutoFillRepository(
        inputIconPackLabels: Map<String, String>,
        inputDrawableNamesByPack: Map<String, Map<Int, String>>,
        inputPackIcons: List<Icon.PackIcon>,
        inputState: ProfileSourceState = ProfileSourceState(),
        packIconDao: PackIconDao = database.getPackIconDao()
    ): IIconRepositoryImpl {
        inputIconPackLabels.forEach { (packPackageName, packLabel) ->
            addIconPackActivity(packageName = packPackageName, label = packLabel)
        }
        inputDrawableNamesByPack.forEach { (packPackageName, drawableNamesByResId) ->
            stubDrawableNames(packPackageName = packPackageName, drawableNamesByResId = drawableNamesByResId)
        }
        val repository: IIconRepositoryImpl = createIconRepository(
            iconPackSource = mockIconPackSource,
            profileSource = createProfileSourceMock(state = inputState),
            packIconDao = packIconDao
        )
        finishPendingWork()
        inputPackIcons.forEach { packIcon -> database.getPackIconDao().insert(packIcon) }
        return repository
    }

    private fun stubDrawableNames(packPackageName: String, drawableNamesByResId: Map<Int, String>) {
        every { mockIconPackSource.resolveDrawableNames(packPackageName, any()) } answers {
            secondArg<List<Int>>()
                .mapNotNull { resId -> drawableNamesByResId[resId]?.let { drawableName -> resId to drawableName } }
                .toMap()
        }
    }

    private suspend fun TestScope.assertLabelSuggestions(
        launchable: Launchable,
        drawableNames: List<String>,
        expectedDrawableNames: List<String>
    ) {
        addIconPackActivity(packageName = ICON_PACK_PACKAGE_NAME, label = ICON_PACK_LABEL)
        every { mockIconPackSource.drawableCategories(ICON_PACK_PACKAGE_NAME) } returns listOf(
            DrawableCategory(name = null, drawableNames = drawableNames)
        )
        val repository: IIconRepositoryImpl = createRepository(state = ProfileSourceState())
        finishPendingWork()

        repository.getSuggestedIcons(launchable = launchable).test {
            runCurrent()

            assertEquals(
                expectedDrawableNames.map { drawableName ->
                    Icon.PackDrawableIcon(packPackageName = ICON_PACK_PACKAGE_NAME, drawableName = drawableName)
                },
                expectMostRecentItem()
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    private suspend fun IIconRepositoryImpl.hasIconPack(): Boolean = iconPacks.first().any { pack ->
        pack is IconPack.CustomIconPack && pack.packageName == ICON_PACK_PACKAGE_NAME
    }
}
