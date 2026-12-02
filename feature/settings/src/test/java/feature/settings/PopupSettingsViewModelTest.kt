package feature.settings

import app.cash.turbine.TurbineTestContext
import app.cash.turbine.test
import core.data.folders.Folder
import core.data.folders.IFolderRepository
import core.data.launchables.model.Launchable
import core.data.prefs.IPreferencesRepository
import core.data.prefs.Settings
import core.data.testing.FavoritesRepositoryFixture
import core.data.testing.TEST_SDK
import core.data.testing.createFavoritesRepositoryFixture
import core.data.testing.createFolderRepositoryMock
import core.data.testing.createPreferencesRepositoryMock
import core.data.testing.createRailLaunchable
import core.data.testing.setFavorites
import core.ui.popups.PopupTestBase
import io.mockk.coVerify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val FOLDER_NAME: String = "Work"
private const val OTHER_FOLDER_NAME: String = "Play"
private const val TRAVEL_FOLDER_NAME: String = "Travel"
private const val GAMES_FOLDER_NAME: String = "Games"
private const val NEW_FOLDER_NAME: String = "Trips"

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class PopupSettingsViewModelTest : PopupTestBase() {
    private val mockFavoritesFixture: FavoritesRepositoryFixture = createFavoritesRepositoryFixture()

    @Test
    fun `lists every Folder with its item count and location`() = runTest {
        val inputHomeFolder: Folder = Folder(folderId = 1L, name = FOLDER_NAME)
        val inputOtherFolder: Folder = Folder(folderId = 2L, name = OTHER_FOLDER_NAME)
        val inputTravelFolder: Folder = Folder(folderId = 3L, name = TRAVEL_FOLDER_NAME)
        val inputGamesFolder: Folder = Folder(folderId = 4L, name = GAMES_FOLDER_NAME)
        val inputFolders: List<Folder> = listOf(inputHomeFolder, inputOtherFolder, inputTravelFolder, inputGamesFolder)
        val inputItem: Launchable = createRailLaunchable(name = "First")
        val inputOtherItem: Launchable = createRailLaunchable(name = "Second")
        setFolders(inputFolders)
        setPopupLaunchables(ownerKey = inputHomeFolder.key, launchables = listOf(inputItem, inputOtherItem))
        mockFavoritesFixture.state.setFavorites(listOf(inputHomeFolder, inputTravelFolder))
        val viewModel: PopupSettingsViewModel = createViewModel()

        viewModel.uiState.test {
            val actualState: PopupSettingsUiState = expectMostRecentItem()
            assertEquals(inputFolders, actualState.folders.map { row -> row.folder })
            assertEquals(listOf(2, 0, 0, 0), actualState.folders.map { row -> row.itemCount })
            assertEquals(
                listOf(
                    FolderLocation.HomeAndAppList,
                    FolderLocation.AppList,
                    FolderLocation.HomeAndAppList,
                    FolderLocation.AppList
                ),
                actualState.folders.map { row -> row.location }
            )
        }
    }

    @Test
    fun `creates a Folder without a favorite`() = runTest {
        val viewModel: PopupSettingsViewModel = createViewModel()

        viewModel.createFolder(name = NEW_FOLDER_NAME)
        advanceUntilIdle()

        coVerify(exactly = 1) {
            mockFolderRepository.create(name = NEW_FOLDER_NAME, initialItems = emptyList(), addToFavorites = false)
        }
    }

    @Test
    fun `emits a created Folder for the Snackbar`() = runTest {
        val viewModel: PopupSettingsViewModel = createViewModel(
            mockFolderRepository = createFolderRepositoryMock(
                createdFolder = Folder(folderId = 1L, name = NEW_FOLDER_NAME)
            )
        )

        viewModel.createdFolders.test {
            viewModel.createFolder(name = NEW_FOLDER_NAME)
            assertEquals(NEW_FOLDER_NAME, awaitItem().name)
        }
    }

    @Test
    fun `On Home adds the selected Folder to the Favorites`() = runTest {
        val viewModel: PopupSettingsViewModel = createViewModel()

        viewModel.uiState.test {
            viewModel.openActions(inputFolder)
            viewModel.setOnHome(true)
            advanceUntilIdle()
            mockFavoritesFixture.state.setFavorites(listOf(inputFolder))
            assertEquals(FolderLocation.HomeAndAppList, expectMostRecentItem().selectedFolder?.location)
        }
        coVerify(exactly = 1) { mockFavoritesFixture.mockFavoritesRepository.add(inputFolder) }
    }

    @Test
    fun `deleting the open Folder closes its sheet and removes its row`() = runTest {
        setFolders(listOf(inputFolder))
        val viewModel: PopupSettingsViewModel = createViewModel()

        viewModel.uiState.test {
            viewModel.openActions(inputFolder)
            assertEquals(inputFolder, expectMostRecentItem().selectedFolder?.folder)
            viewModel.collaborators.folder.requestDeleteFolder(inputFolder)
            viewModel.collaborators.folder.confirmDeleteFolder()
            advanceUntilIdle()
            deleteFolder(inputFolder)
            val actualState: PopupSettingsUiState = expectMostRecentItem()
            assertNull(actualState.selectedFolder)
            assertTrue(actualState.folders.isEmpty())
        }
        coVerify(exactly = 1) { mockFolderRepository.delete(inputFolder) }
    }

    @Test
    fun `opens and closes the new Folder name dialog`() = runTest {
        val viewModel: PopupSettingsViewModel = createViewModel()

        viewModel.uiState.test {
            viewModel.openNewFolderDialog()
            assertTrue(expectMostRecentItem().isNewFolderDialogOpen)
            viewModel.closeNewFolderDialog()
            assertFalse(expectMostRecentItem().isNewFolderDialogOpen)
        }
    }

    @Test
    fun `adds the selected Folder to the Favorites before the list is collected`() = runTest {
        val viewModel: PopupSettingsViewModel = createViewModel()
        advanceUntilIdle()

        viewModel.openActions(inputFolder)
        viewModel.setOnHome(true)
        advanceUntilIdle()

        coVerify(exactly = 1) { mockFavoritesFixture.mockFavoritesRepository.add(inputFolder) }
    }

    @Test
    fun `shows the notification switch and access status`() = runTest {
        val viewModel: PopupSettingsViewModel = createViewModel(accessCheck = { true })

        viewModel.uiState.test {
            val actualState: PopupSettingsUiState = expectMostRecentItem()
            assertFalse(actualState.notificationsEnabled)
            assertTrue(actualState.notificationAccess)
        }
    }

    @Test
    fun `turning notifications on without access asks to allow it`() = runTest {
        val viewModel: PopupSettingsViewModel = createViewModel(accessCheck = { false })

        viewModel.events.test {
            assertAsksForAccess { viewModel.setNotificationsEnabled(true) }
        }
    }

    @Test
    fun `turning notifications on with access does not ask to allow it`() = runTest {
        val viewModel: PopupSettingsViewModel = createViewModel(accessCheck = { true })

        viewModel.events.test {
            viewModel.setNotificationsEnabled(true)
            expectNoEvents()
        }
    }

    @Test
    fun `persists whether Pop-ups show notifications`() = runTest {
        val viewModel: PopupSettingsViewModel = createViewModel()

        viewModel.setNotificationsEnabled(true)
        advanceUntilIdle()

        coVerify(exactly = 1) { mockPopupRepository.setNotificationsEnabled(true) }
    }

    @Test
    fun `shows notifications as on when the repository has them on`() = runTest {
        setNotificationsEnabled(true)
        val viewModel: PopupSettingsViewModel = createViewModel()

        viewModel.uiState.test {
            assertTrue(expectMostRecentItem().notificationsEnabled)
        }
    }

    @Test
    fun `turning Home Notifications on without access asks to allow it`() = runTest {
        val viewModel: PopupSettingsViewModel = createViewModel(accessCheck = { false })

        viewModel.events.test {
            assertAsksForAccess { viewModel.setHomeNotificationsEnabled(enabled = true) }
        }
        coVerify(exactly = 1) { mockPreferencesRepository.setHomeNotificationsEnabled(true) }
    }

    @Test
    fun `turning Home Notifications on with access does not ask to allow it`() = runTest {
        val viewModel: PopupSettingsViewModel = createViewModel(accessCheck = { true })

        viewModel.events.test {
            viewModel.setHomeNotificationsEnabled(enabled = true)
            expectNoEvents()
        }
    }

    @Test
    fun `shows Home Notifications off without access even when it is stored on`() = runTest {
        val viewModel: PopupSettingsViewModel = createViewModel(
            accessCheck = { false },
            mockPreferencesRepository = createPreferencesRepositoryMock(
                settings = Settings(homeNotificationsEnabled = true)
            )
        )

        viewModel.uiState.test {
            assertFalse(expectMostRecentItem().homeNotificationsEnabled)
        }
    }

    @Test
    fun `shows Home Notifications on with access and the setting on`() = runTest {
        val viewModel: PopupSettingsViewModel = createViewModel(
            accessCheck = { true },
            mockPreferencesRepository = createPreferencesRepositoryMock(
                settings = Settings(homeNotificationsEnabled = true)
            )
        )

        viewModel.uiState.test {
            assertTrue(expectMostRecentItem().homeNotificationsEnabled)
        }
    }

    @Test
    fun `shows Home Notifications off with access and the setting off`() = runTest {
        val viewModel: PopupSettingsViewModel = createViewModel(
            accessCheck = { true },
            mockPreferencesRepository = createPreferencesRepositoryMock(
                settings = Settings(homeNotificationsEnabled = false)
            )
        )

        viewModel.uiState.test {
            assertFalse(expectMostRecentItem().homeNotificationsEnabled)
        }
    }

    @Test
    fun `persists the Home Notifications switch`() = runTest {
        val viewModel: PopupSettingsViewModel = createViewModel()

        viewModel.setHomeNotificationsEnabled(enabled = false)
        advanceUntilIdle()

        coVerify(exactly = 1) { mockPreferencesRepository.setHomeNotificationsEnabled(false) }
    }

    @Test
    fun `turning Show notifications in the App List on without access persists it without asking to allow it`() = runTest {
        val viewModel: PopupSettingsViewModel = createViewModel(accessCheck = { false })

        viewModel.events.test {
            viewModel.setShowNotificationsInAppList(enabled = true)
            expectNoEvents()
        }
        coVerify(exactly = 1) { mockPreferencesRepository.setShowNotificationsInAppList(true) }
    }

    @Test
    fun `turning Show notifications in the App List on with access does not ask to allow it`() = runTest {
        val viewModel: PopupSettingsViewModel = createViewModel(accessCheck = { true })

        viewModel.events.test {
            viewModel.setShowNotificationsInAppList(enabled = true)
            expectNoEvents()
        }
    }

    @Test
    fun `shows the stored Show notifications in the App List switch`() = runTest {
        val viewModel: PopupSettingsViewModel = createViewModel(
            mockPreferencesRepository = createPreferencesRepositoryMock(
                settings = Settings(showNotificationsInAppList = true)
            )
        )

        viewModel.uiState.test {
            assertTrue(expectMostRecentItem().showNotificationsInAppList)
        }
    }

    @Test
    fun `persists the Show notifications in the App List switch`() = runTest {
        val viewModel: PopupSettingsViewModel = createViewModel()

        viewModel.setShowNotificationsInAppList(enabled = true)
        advanceUntilIdle()

        coVerify(exactly = 1) { mockPreferencesRepository.setShowNotificationsInAppList(true) }
    }

    @Test
    fun `starts Home Notifications off before the setting loads`() = runTest {
        val viewModel: PopupSettingsViewModel = createViewModel(
            mockPreferencesRepository = createPreferencesRepositoryMock(settingsFlow = emptyFlow())
        )

        assertFalse(viewModel.uiState.value.homeNotificationsEnabled)
    }

    @Test
    fun `starts Show notifications in the App List off before the setting loads`() = runTest {
        val viewModel: PopupSettingsViewModel = createViewModel(
            mockPreferencesRepository = createPreferencesRepositoryMock(settingsFlow = emptyFlow())
        )

        assertFalse(viewModel.uiState.value.showNotificationsInAppList)
    }

    private suspend fun TurbineTestContext<WidgetSettingsEvent>.assertAsksForAccess(trigger: () -> Unit) {
        trigger()
        assertEquals(WidgetSettingsEvent.RequestNotificationAccess, awaitItem())
    }

    private fun TestScope.createViewModel(
        accessCheck: () -> Boolean = { true },
        mockFolderRepository: IFolderRepository = this@PopupSettingsViewModelTest.mockFolderRepository,
        mockPreferencesRepository: IPreferencesRepository = this@PopupSettingsViewModelTest.mockPreferencesRepository
    ): PopupSettingsViewModel = createPopupSettingsViewModel(
        scope = backgroundScope,
        collaborators = createCollaborators(),
        mockPreferencesRepository = mockPreferencesRepository,
        accessCheck = accessCheck,
        mockFolderRepository = mockFolderRepository,
        mockPopupRepository = mockPopupRepository,
        mockFavoritesRepository = mockFavoritesFixture.mockFavoritesRepository
    )
}
