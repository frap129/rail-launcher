package core.data.folders

import app.cash.turbine.test
import core.data.favorites.IFavoritesRepository
import core.data.icons.IIconImageStore
import core.data.icons.IIconRepository
import core.data.icons.model.CustomIcon
import core.data.icons.model.DotColor
import core.data.icons.model.Icon
import core.data.icons.model.IconPack
import core.data.icons.model.IconShape
import core.data.icons.model.IconStyle
import core.data.icons.model.SYSTEM_ICON_PACK_KEY
import core.data.popups.IPopupRepository
import core.data.popups.IPopupRepositoryImpl
import core.data.prefs.IPreferencesRepository
import core.data.prefs.LaunchableCustomization
import core.data.room.dao.FolderDao
import core.data.room.dao.LaunchableCustomizationDao
import core.data.testing.InMemoryDatabaseTest
import core.data.testing.SECOND_ICON_PACK_PACKAGE
import core.data.testing.TEST_CUSTOM_ICON_DRAWABLE_NAME
import core.data.testing.TEST_GALLERY_ICON_FILE_NAME
import core.data.testing.TEST_ICON_PACK_PACKAGE
import core.data.testing.createAppWidgetHostMock
import core.data.testing.createCustomIconPack
import core.data.testing.createFavoritesRepositoryMock
import core.data.testing.createIconPackFlow
import core.data.testing.createIconRepositoryMock
import core.data.testing.createLaunchableRepositoryMock
import core.data.testing.createLaunchableState
import core.data.testing.createPopupRepository
import core.data.testing.createPopupRepositoryMock
import core.data.testing.createPreferencesRepositoryMock
import core.data.testing.createSettings
import core.data.testing.createShortcutSourceMock
import core.data.testing.createWidgetAreaRepositoryMock
import core.data.widgets.AppWidgetId
import core.data.widgets.IAppWidgetHostSource
import core.data.widgets.IWidgetAreaRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.verify
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val ITEM_KEY: String = "com.example.app_0"
private const val SECOND_ITEM_KEY: String = "com.example.app_1"
private const val FOLDER_NAME: String = "Games"

class IFolderRepositoryImplTest : InMemoryDatabaseTest() {
    @Test
    fun `create derives the shade from the id and stores the name and items`() = databaseTest {
        val customizationDao: LaunchableCustomizationDao = database.getLaunchableCustomizationDao()
        val mockFavoritesRepository: IFavoritesRepository = createFavoritesRepositoryMock()
        val mockPopupRepository: IPopupRepository = createPopupRepositoryMock()
        val repository: IFolderRepository = createRepository(
            customizationDao = customizationDao,
            mockFavoritesRepository = mockFavoritesRepository,
            mockPopupRepository = mockPopupRepository
        )

        val actualFolder: Folder = repository.create(name = FOLDER_NAME, initialItems = listOf(ITEM_KEY, SECOND_ITEM_KEY))

        assertEquals(1L, actualFolder.folderId)
        assertEquals(Icon.FolderIcon(shade = 1), actualFolder.icon)
        assertEquals(FOLDER_NAME, actualFolder.name)
        assertEquals(listOf(LaunchableCustomization(actualFolder.key, FOLDER_NAME)), customizations())
        coVerify(exactly = 1) { mockFavoritesRepository.add(actualFolder) }
        coVerify(exactly = 1) {
            mockPopupRepository.setItems(
                ownerKey = actualFolder.key,
                add = listOf(ITEM_KEY, SECOND_ITEM_KEY),
                remove = emptySet()
            )
        }
    }

    @Test
    fun `create keeps the default name when the name is blank or the default`() = databaseTest {
        val repository: IFolderRepository = createRepository(
            mockFavoritesRepository = createFavoritesRepositoryMock()
        )

        val blankNamedFolder: Folder = repository.create(name = "   ")
        val defaultNamedFolder: Folder = repository.create(name = Folder.DEFAULT_NAME)

        assertEquals(Folder.DEFAULT_NAME, blankNamedFolder.name)
        assertEquals(Folder.DEFAULT_NAME, defaultNamedFolder.name)
        assertTrue(customizations().isEmpty())
    }

    @Test
    fun `create can leave the Folder out of Favorites`() = databaseTest {
        val mockFavoritesRepository: IFavoritesRepository = createFavoritesRepositoryMock()
        val repository: IFolderRepository = createRepository(
            mockFavoritesRepository = mockFavoritesRepository
        )

        repository.create(name = FOLDER_NAME, addToFavorites = false)

        coVerify(exactly = 0) { mockFavoritesRepository.add(any()) }
    }

    @Test
    fun `delete cascades through its Pop-up, Favorites and customizations`() = databaseTest {
        val inputFolder: Folder = Folder(folderId = 3L)
        val folderDao: FolderDao = database.getFolderDao()
        folderDao.insert(FolderRecord(id = inputFolder.folderId))
        val inputImageStore: IIconImageStore = createImageStoreWithFiles(TEST_GALLERY_ICON_FILE_NAME)
        val customizationDao: LaunchableCustomizationDao = database.getLaunchableCustomizationDao()
        customizationDao.setName(key = inputFolder.key, name = FOLDER_NAME)
        customizationDao.setIcon(key = inputFolder.key, icon = CustomIcon.Image(fileName = TEST_GALLERY_ICON_FILE_NAME))
        val mockFavoritesRepository: IFavoritesRepository = createFavoritesRepositoryMock()
        val mockPopupRepository: IPopupRepository = createPopupRepositoryMock()
        val repository: IFolderRepository = createRepository(
            folderDao = folderDao,
            customizationDao = customizationDao,
            preferencesRepository = createPreferencesRepository(
                launchableCustomizationDao = customizationDao,
                iconImageStore = inputImageStore
            ),
            mockFavoritesRepository = mockFavoritesRepository,
            mockPopupRepository = mockPopupRepository
        )

        repository.delete(inputFolder)

        assertTrue(folderDao.observeAll().first().isEmpty())
        coVerify(exactly = 1) { mockPopupRepository.deleteOwner(ownerKey = inputFolder.key) }
        coVerify(exactly = 1) { mockPopupRepository.deleteItemsByKey(itemKeys = listOf(inputFolder.key)) }
        coVerify(exactly = 1) { mockFavoritesRepository.remove(inputFolder) }
        assertTrue(customizations().isEmpty())
        assertFalse(inputImageStore.hasImage(fileName = TEST_GALLERY_ICON_FILE_NAME))
        assertEquals(Icon.FolderIcon(shade = 0), inputFolder.icon)
    }

    @Test
    fun `resolves a Folder's Custom icon and falls back when its pack no longer provides its drawable`() = databaseTest {
        val folderId: Long = database.getFolderDao().insert(FolderRecord())
        val inputFolder: Folder = Folder(folderId = folderId)
        val inputCustomIcon: CustomIcon = CustomIcon.PackDrawable(
            packPackageName = TEST_ICON_PACK_PACKAGE,
            drawableName = TEST_CUSTOM_ICON_DRAWABLE_NAME
        )
        val expectedCustomIcon: Icon = Icon.PackDrawableIcon(
            packPackageName = TEST_ICON_PACK_PACKAGE,
            drawableName = TEST_CUSTOM_ICON_DRAWABLE_NAME
        )
        val customizationDao: LaunchableCustomizationDao = database.getLaunchableCustomizationDao()
        seedPackCustomIcon(key = inputFolder.key, iconPack = SYSTEM_ICON_PACK_KEY, icon = inputCustomIcon)
        val inputIconPacks: Set<IconPack> = setOf(IconPack.SystemIconPack, createCustomIconPack())
        val inputIconPackFlow: MutableSharedFlow<Set<IconPack>> = createIconPackFlow(packs = inputIconPacks)
        val mockIconRepository: IIconRepository = createIconRepositoryMock(
            inputIcon = inputFolder.defaultIcon,
            availableCustomIcons = setOf(inputCustomIcon),
            iconPacks = inputIconPackFlow
        )
        val repository: IFolderRepository = createRepository(
            customizationDao = customizationDao,
            preferencesRepository = createPreferencesRepository(launchableCustomizationDao = customizationDao),
            mockIconRepository = mockIconRepository
        )

        repository.folders.test {
            val actualCustomFolder: Folder = awaitItem().single()
            assertEquals(expectedCustomIcon, actualCustomFolder.icon)
            assertEquals(Icon.FolderIcon(shade = 1), actualCustomFolder.defaultIcon)
            coVerify(exactly = 1) { mockIconRepository.getAvailableCustomIcons(setOf(inputCustomIcon)) }
            coEvery { mockIconRepository.getAvailableCustomIcons(any()) } returns emptySet()
            // A pack update that keeps the same installed set must still re-resolve the Folder.
            inputIconPackFlow.tryEmit(inputIconPacks)

            val actualFallbackFolder: Folder = awaitItem().single()
            assertEquals(Icon.FolderIcon(shade = 1), actualFallbackFolder.icon)
            assertEquals(Icon.FolderIcon(shade = 1), actualFallbackFolder.defaultIcon)
        }
    }

    @Test
    fun `switching packs never draws a Folder with the old pack's Custom icon`() = databaseTest {
        // Arrange
        val folderId: Long = database.getFolderDao().insert(FolderRecord())
        val inputFolder: Folder = Folder(folderId = folderId)
        val inputCustomIcon: CustomIcon = CustomIcon.PackDrawable(
            packPackageName = TEST_ICON_PACK_PACKAGE,
            drawableName = TEST_CUSTOM_ICON_DRAWABLE_NAME
        )
        val expectedCustomIcon: Icon = Icon.PackDrawableIcon(
            packPackageName = TEST_ICON_PACK_PACKAGE,
            drawableName = TEST_CUSTOM_ICON_DRAWABLE_NAME
        )
        seedPackCustomIcon(key = inputFolder.key, iconPack = TEST_ICON_PACK_PACKAGE, icon = inputCustomIcon)
        database.getSettingsDao().upsert(createSettings(iconPack = TEST_ICON_PACK_PACKAGE))
        val repository: IFolderRepository = createRepository(
            preferencesRepository = createPreferencesRepository(),
            mockIconRepository = createIconRepositoryMock(
                inputIcon = inputFolder.defaultIcon,
                availableCustomIcons = setOf(inputCustomIcon)
            )
        )

        repository.folders.test {
            assertEquals(expectedCustomIcon, awaitItem().single().icon)

            // Act
            database.getSettingsDao().upsert(createSettings(iconPack = SECOND_ICON_PACK_PACKAGE))

            // Assert
            assertEquals(Icon.FolderIcon(shade = 1), awaitItem().single().icon)
            expectNoEvents()
        }
    }

    @Test
    fun `a gallery pick under an active pack choice resolves the Folders once with the gallery icon`() = databaseTest {
        // Arrange
        val folderId: Long = database.getFolderDao().insert(FolderRecord())
        val inputFolder: Folder = Folder(folderId = folderId)
        val inputPackCustomIcon: CustomIcon = CustomIcon.PackDrawable(
            packPackageName = TEST_ICON_PACK_PACKAGE,
            drawableName = TEST_CUSTOM_ICON_DRAWABLE_NAME
        )
        val inputGalleryCustomIcon: CustomIcon = CustomIcon.Image(fileName = TEST_GALLERY_ICON_FILE_NAME)
        val expectedPackIcon: Icon = Icon.PackDrawableIcon(
            packPackageName = TEST_ICON_PACK_PACKAGE,
            drawableName = TEST_CUSTOM_ICON_DRAWABLE_NAME
        )
        val expectedGalleryIcon: Icon = Icon.ImageIcon(fileName = TEST_GALLERY_ICON_FILE_NAME)
        seedPackCustomIcon(key = inputFolder.key, iconPack = TEST_ICON_PACK_PACKAGE, icon = inputPackCustomIcon)
        database.getSettingsDao().upsert(createSettings(iconPack = TEST_ICON_PACK_PACKAGE))
        val mockIconRepository: IIconRepository = createIconRepositoryMock(
            inputIcon = inputFolder.defaultIcon,
            availableCustomIcons = setOf(inputPackCustomIcon, inputGalleryCustomIcon)
        )
        val preferencesRepository: IPreferencesRepository = createPreferencesRepository()
        val repository: IFolderRepository = createRepository(
            preferencesRepository = preferencesRepository,
            mockIconRepository = mockIconRepository
        )
        repository.folders.test {
            assertEquals(expectedPackIcon, awaitItem().single().icon)
            // Act
            preferencesRepository.setCustomIcon(item = inputFolder, icon = inputGalleryCustomIcon)
            finishPendingWork()
            // Assert
            assertEquals(expectedGalleryIcon, awaitItem().single().icon)
            expectNoEvents()
        }
    }

    @Test
    fun `shapes a Folder icon with the stored Icon shape`() = databaseTest {
        setIconShape(shape = IconShape.CIRCLE)
        val folderId: Long = database.getFolderDao().insert(FolderRecord())
        val repository: IFolderRepository = createRepository(
            preferencesRepository = createPreferencesRepository()
        )

        val actualFolder: Folder = repository.folders.first().single()

        assertEquals(Icon.FolderIcon(shade = 1), actualFolder.defaultIcon)
        assertEquals(
            Icon.ShapedIcon(icon = Icon.FolderIcon(shade = 1), shape = IconShape.CIRCLE),
            actualFolder.icon
        )
        assertEquals(folderId, actualFolder.folderId)
    }

    @Test
    fun `resolves a Folder icon as a dot with the Dots style and keeps its accessibility name`() = databaseTest {
        // Arrange
        setIconStyle(style = IconStyle.DOTS)
        setDotColor(dotColor = DotColor.DOMINANT)
        val folderId: Long = database.getFolderDao().insert(FolderRecord())
        val repository: IFolderRepository = createRepository(
            preferencesRepository = createPreferencesRepository()
        )

        // Act
        val actualFolder: Folder = repository.folders.first().single()

        // Assert
        assertEquals(Icon.FolderIcon(shade = 1), actualFolder.defaultIcon)
        assertEquals(
            Icon.DotIcon.DominantDotIcon(icon = Icon.FolderIcon(shade = 1)),
            actualFolder.icon
        )
        assertEquals(actualFolder.name, actualFolder.accessibilityName)
        assertEquals(folderId, actualFolder.folderId)
    }

    @Test
    fun `delete frees the Folder's widget place and App Widget ids`() = databaseTest {
        val inputFolder: Folder = Folder(folderId = 3L)
        val mockWidgetAreaRepository: IWidgetAreaRepository = createWidgetAreaRepositoryMock(
            removeOwnerPlacesAnswer = { listOf(AppWidgetId(55)) }
        )
        val mockAppWidgetHost: IAppWidgetHostSource = createAppWidgetHostMock()
        val mockPopupRepository: IPopupRepositoryImpl = createPopupRepository(
            popupDao = database.getPopupDao(),
            launchableRepository = createLaunchableRepositoryMock(
                MutableStateFlow(createLaunchableState(groups = emptyList(), folders = listOf(inputFolder)))
            ),
            scope = backgroundScope,
            shortcutSource = createShortcutSourceMock(),
            widgetAreaRepository = mockWidgetAreaRepository,
            appWidgetHost = mockAppWidgetHost
        )
        database.getFolderDao().insert(FolderRecord(id = inputFolder.folderId))
        val repository: IFolderRepository = IFolderRepositoryImpl(
            folderDao = database.getFolderDao(),
            favoritesRepository = createFavoritesRepositoryMock(),
            popupRepository = mockPopupRepository,
            preferencesRepository = createPreferencesRepositoryMock(),
            launchableCustomizationDao = database.getLaunchableCustomizationDao(),
            iconRepository = createIconRepositoryMock(inputIcon = Icon.FolderIcon(shade = 0))
        )

        val actualFreedIds: List<AppWidgetId> = repository.delete(inputFolder)

        assertEquals(listOf(AppWidgetId(55)), actualFreedIds)
        coVerify(exactly = 1) { mockWidgetAreaRepository.removeOwnerPlaces(ownerKey = inputFolder.key) }
        verify(exactly = 1) { mockAppWidgetHost.deleteId(id = AppWidgetId(55)) }
    }

    private fun createRepository(
        folderDao: FolderDao = database.getFolderDao(),
        customizationDao: LaunchableCustomizationDao = database.getLaunchableCustomizationDao(),
        preferencesRepository: IPreferencesRepository = createPreferencesRepositoryMock(),
        mockFavoritesRepository: IFavoritesRepository = createFavoritesRepositoryMock(),
        mockPopupRepository: IPopupRepository = createPopupRepositoryMock(),
        mockIconRepository: IIconRepository = createIconRepositoryMock(inputIcon = Icon.FolderIcon(shade = 0))
    ): IFolderRepository = IFolderRepositoryImpl(
        folderDao = folderDao,
        favoritesRepository = mockFavoritesRepository,
        popupRepository = mockPopupRepository,
        preferencesRepository = preferencesRepository,
        launchableCustomizationDao = customizationDao,
        iconRepository = mockIconRepository
    )
}
