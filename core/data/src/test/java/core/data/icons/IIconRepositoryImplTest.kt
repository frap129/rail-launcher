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
import core.data.icons.model.UNKNOWN_APP_UPDATE_TIME
import core.data.launchables.model.Launchable
import core.data.profiles.ProfileChange
import core.data.profiles.ProfileInfo
import core.data.profiles.ProfileKind
import core.data.shortcuts.ShortcutLaunchable
import core.data.testing.InMemoryDatabaseTest
import core.data.testing.PERSONAL_USER_ID
import core.data.testing.PRIVATE_USER_ID
import core.data.testing.ProfileSourceState
import core.data.testing.SECOND_ICON_PACK_PACKAGE
import core.data.testing.TEST_GALLERY_ICON_FILE_NAME
import core.data.testing.WORK_USER_ID
import core.data.testing.addIconPackActivity
import core.data.testing.createApp
import core.data.testing.createProfileInfo
import core.data.testing.createProfileSourceMock
import core.data.testing.createUserHandle
import core.data.testing.removeIconPackActivity
import core.util.DrawableCategory
import io.mockk.every
import io.mockk.mockk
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
        every { mockIconPackSource.resolveDrawableName(ICON_PACK_PACKAGE_NAME, PACK_ICON_RES_ID) } returns "calendar"
        every { mockIconPackSource.resolveDrawableName(SECOND_ICON_PACK_PACKAGE, OTHER_PACK_ICON_RES_ID) } returns "mail"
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
                    Icon.PackDrawableIcon(packPackageName = ICON_PACK_PACKAGE_NAME, drawableName = "calendar")
                ),
                awaitItem()
            )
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
    fun `matches each word of a multi-word Folder label`() = databaseTest {
        assertLabelSuggestions(
            launchable = Folder(folderId = 1L, name = "Music Player"),
            drawableNames = listOf("music_note", "video_player", "calculator"),
            expectedDrawableNames = listOf("music_note", "video_player")
        )
    }

    @Test
    fun `matches a Folder label word as a whole drawable-name word`() = databaseTest {
        assertLabelSuggestions(
            launchable = Folder(folderId = 1L, name = "Car"),
            drawableNames = listOf("car", "car_rental", "card", "scarlet"),
            expectedDrawableNames = listOf("car", "car_rental")
        )
    }

    @Test
    fun `matches a Shortcut label word as a whole drawable-name word`() = databaseTest {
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
            expectedDrawableNames = listOf("car", "car_rental")
        )
    }

    @Test
    fun `ignores label words shorter than three characters`() = databaseTest {
        assertLabelSuggestions(
            launchable = Folder(folderId = 1L, name = "TV"),
            drawableNames = listOf("tv_channel"),
            expectedDrawableNames = emptyList()
        )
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
    fun `resolves a pack drawable Custom icon and badges it for every non-personal Profile`() = databaseTest {
        val inputCustomIcon: CustomIcon = CustomIcon.PackDrawable(
            packPackageName = ICON_PACK_PACKAGE_NAME,
            drawableName = "calendar"
        )
        every { mockIconPackSource.hasDrawable(ICON_PACK_PACKAGE_NAME, "calendar") } returns true
        val inputProfiles: List<ProfileInfo> = listOf(
            createProfileInfo(userId = WORK_USER_ID, kind = ProfileKind.Work),
            createProfileInfo(userId = PRIVATE_USER_ID, kind = ProfileKind.Private)
        )
        val repository: IIconRepositoryImpl =
            createRepository(state = ProfileSourceState(profiles = inputProfiles))

        inputProfiles.forEach { inputProfile ->
            val actualIcon: Icon? = repository.getCustomIcon(customIcon = inputCustomIcon, profile = inputProfile)

            assertEquals(
                Icon.ProfileIcon(
                    icon = Icon.PackDrawableIcon(packPackageName = ICON_PACK_PACKAGE_NAME, drawableName = "calendar"),
                    profile = inputProfile.user
                ),
                actualIcon
            )
        }
    }

    @Test
    fun `resolves an image Custom icon and badges it for every non-personal Profile`() = databaseTest {
        val inputFileName: String = TEST_GALLERY_ICON_FILE_NAME
        createImageStoreWithFiles(inputFileName)
        val inputProfiles: List<ProfileInfo> = listOf(
            createProfileInfo(userId = WORK_USER_ID, kind = ProfileKind.Work),
            createProfileInfo(userId = PRIVATE_USER_ID, kind = ProfileKind.Private)
        )
        val repository: IIconRepositoryImpl =
            createRepository(state = ProfileSourceState(profiles = inputProfiles))

        inputProfiles.forEach { inputProfile ->
            val actualIcon: Icon? = repository.getCustomIcon(
                customIcon = CustomIcon.Image(fileName = inputFileName),
                profile = inputProfile
            )

            assertEquals(
                Icon.ProfileIcon(icon = Icon.ImageIcon(fileName = inputFileName), profile = inputProfile.user),
                actualIcon
            )
        }
    }

    @Test
    fun `returns no Custom icon when its image file is gone`() = databaseTest {
        val repository: IIconRepositoryImpl = createRepository(state = ProfileSourceState())

        val actualIcon: Icon? = repository.getCustomIcon(
            customIcon = CustomIcon.Image(fileName = "missing.png"),
            profile = createProfileInfo(userId = PERSONAL_USER_ID)
        )

        assertNull(actualIcon)
    }

    @Test
    fun `returns no Custom icon when its pack dropped the drawable`() = databaseTest {
        val inputCustomIcon: CustomIcon = CustomIcon.PackDrawable(
            packPackageName = ICON_PACK_PACKAGE_NAME,
            drawableName = "calendar"
        )
        every { mockIconPackSource.hasDrawable(ICON_PACK_PACKAGE_NAME, "calendar") } returns false
        val repository: IIconRepositoryImpl = createRepository(state = ProfileSourceState())

        val actualIcon: Icon? = repository.getCustomIcon(
            customIcon = inputCustomIcon,
            profile = createProfileInfo(userId = PERSONAL_USER_ID)
        )

        assertNull(actualIcon)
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
    fun `shapes pack icons with the stored Icon shape and leaves getIcon unshaped`() = databaseTest {
        setIconShape(shape = IconShape.CIRCLE)
        val inputProfile: ProfileInfo = createProfileInfo(userId = PERSONAL_USER_ID)
        val inputApp: App = createApp(name = "Mapped", packageName = APP_PACKAGE_NAME)
        addIconPackActivity(packageName = ICON_PACK_PACKAGE_NAME, label = ICON_PACK_LABEL)
        every { mockIconPackSource.appIcons(ICON_PACK_PACKAGE_NAME) } returns setOf(PACK_ICON)
        database.getPackIconDao().insert(PACK_ICON)
        val repository: IIconRepositoryImpl = createRepository(state = ProfileSourceState(profiles = listOf(inputProfile)))

        val actualActivityIcon: Icon = repository.getIcon(
            packPackageName = ICON_PACK_PACKAGE_NAME,
            componentName = ComponentName(APP_PACKAGE_NAME, "com.example.app.OtherActivity"),
            profile = inputProfile
        )
        val actualPackIcons: Map<String, Icon> = repository.getAppIcons(
            packPackageName = ICON_PACK_PACKAGE_NAME,
            apps = listOf(inputApp)
        )

        // getIcon serves App Widget hosts, which are not a shaped surface.
        assertEquals(
            Icon.ActivityIcon(
                ComponentName(APP_PACKAGE_NAME, "com.example.app.OtherActivity"),
                UNKNOWN_APP_UPDATE_TIME
            ),
            actualActivityIcon
        )
        assertEquals(Icon.ShapedIcon(icon = PACK_ICON, shape = IconShape.CIRCLE), actualPackIcons[inputApp.key])
    }

    @Test
    fun `shapes a gallery Custom icon inside its Profile badge with the stored Icon shape`() = databaseTest {
        setIconShape(shape = IconShape.SQUIRCLE)
        val inputFileName: String = TEST_GALLERY_ICON_FILE_NAME
        createImageStoreWithFiles(inputFileName)
        val inputProfile: ProfileInfo = createProfileInfo(userId = WORK_USER_ID, kind = ProfileKind.Work)
        val repository: IIconRepositoryImpl =
            createRepository(state = ProfileSourceState(profiles = listOf(inputProfile)))

        val actualIcon: Icon? = repository.getCustomIcon(
            customIcon = CustomIcon.Image(fileName = inputFileName),
            profile = inputProfile
        )

        assertEquals(
            Icon.ProfileIcon(
                icon = Icon.ShapedIcon(icon = Icon.ImageIcon(fileName = inputFileName), shape = IconShape.SQUIRCLE),
                profile = inputWorkUser
            ),
            actualIcon
        )
    }

    @Test
    fun `shapes a pack drawable Custom icon with the stored Icon shape`() = databaseTest {
        setIconShape(shape = IconShape.SQUARE)
        val inputCustomIcon: CustomIcon = CustomIcon.PackDrawable(
            packPackageName = ICON_PACK_PACKAGE_NAME,
            drawableName = "calendar"
        )
        every { mockIconPackSource.hasDrawable(ICON_PACK_PACKAGE_NAME, "calendar") } returns true
        val repository: IIconRepositoryImpl = createRepository(state = ProfileSourceState())

        val actualIcon: Icon? = repository.getCustomIcon(customIcon = inputCustomIcon)

        assertEquals(
            Icon.ShapedIcon(
                icon = Icon.PackDrawableIcon(packPackageName = ICON_PACK_PACKAGE_NAME, drawableName = "calendar"),
                shape = IconShape.SQUARE
            ),
            actualIcon
        )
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
    fun `reshapes pack icons with the stored Icon shape when Reshape old icons is on`() = databaseTest {
        // Arrange
        setIconShape(shape = IconShape.CIRCLE)
        setReshapeOldIcons(enabled = true)
        val inputApp: App = createApp(name = "Mapped", packageName = APP_PACKAGE_NAME)
        addIconPackActivity(packageName = ICON_PACK_PACKAGE_NAME, label = ICON_PACK_LABEL)
        every { mockIconPackSource.appIcons(ICON_PACK_PACKAGE_NAME) } returns setOf(PACK_ICON)
        database.getPackIconDao().insert(PACK_ICON)
        val repository: IIconRepositoryImpl = createRepository(state = ProfileSourceState())

        // Act
        val actualPackIcons: Map<String, Icon> = repository.getAppIcons(
            packPackageName = ICON_PACK_PACKAGE_NAME,
            apps = listOf(inputApp)
        )

        // Assert
        assertEquals(
            Icon.ReshapedIcon(icon = PACK_ICON, shape = IconShape.CIRCLE),
            actualPackIcons[inputApp.key]
        )
    }

    @Test
    fun `reshapes a pack icon in the system default shape when on and keeps it plain when off`() = databaseTest {
        // Arrange
        val inputApp: App = createApp(name = "Mapped", packageName = APP_PACKAGE_NAME)
        addIconPackActivity(packageName = ICON_PACK_PACKAGE_NAME, label = ICON_PACK_LABEL)
        every { mockIconPackSource.appIcons(ICON_PACK_PACKAGE_NAME) } returns setOf(PACK_ICON)
        database.getPackIconDao().insert(PACK_ICON)
        val repository: IIconRepositoryImpl = createRepository(state = ProfileSourceState())
        finishPendingWork()

        // Act
        setReshapeOldIcons(enabled = true)
        val actualReshapedIcons: Map<String, Icon> = repository.getAppIcons(
            packPackageName = ICON_PACK_PACKAGE_NAME,
            apps = listOf(inputApp)
        )
        setReshapeOldIcons(enabled = false)
        val actualPlainIcons: Map<String, Icon> = repository.getAppIcons(
            packPackageName = ICON_PACK_PACKAGE_NAME,
            apps = listOf(inputApp)
        )

        // Assert
        assertEquals(
            Icon.ReshapedIcon(icon = PACK_ICON, shape = IconShape.SYSTEM_DEFAULT),
            actualReshapedIcons[inputApp.key]
        )
        assertEquals(PACK_ICON, actualPlainIcons[inputApp.key])
    }

    @Test
    fun `reshapes a pack drawable Custom icon when Reshape old icons is on`() = databaseTest {
        // Arrange
        setIconShape(shape = IconShape.SQUARE)
        setReshapeOldIcons(enabled = true)
        val inputCustomIcon: CustomIcon = CustomIcon.PackDrawable(
            packPackageName = ICON_PACK_PACKAGE_NAME,
            drawableName = "calendar"
        )
        every { mockIconPackSource.hasDrawable(ICON_PACK_PACKAGE_NAME, "calendar") } returns true
        val repository: IIconRepositoryImpl = createRepository(state = ProfileSourceState())

        // Act
        val actualIcon: Icon? = repository.getCustomIcon(customIcon = inputCustomIcon)

        // Assert
        assertEquals(
            Icon.ReshapedIcon(
                icon = Icon.PackDrawableIcon(packPackageName = ICON_PACK_PACKAGE_NAME, drawableName = "calendar"),
                shape = IconShape.SQUARE
            ),
            actualIcon
        )
    }

    private fun TestScope.createRepository(state: ProfileSourceState): IIconRepositoryImpl =
        createIconRepository(iconPackSource = mockIconPackSource, profileSource = createProfileSourceMock(state = state))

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
