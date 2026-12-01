package feature.settings

import core.data.favorites.IFavoritesRepository
import core.data.folders.IFolderRepository
import core.data.notifications.INotificationListenerRelayImpl
import core.data.popups.IPopupRepository
import core.data.prefs.IPreferencesRepository
import core.data.testing.createFavoritesRepositoryMock
import core.data.testing.createFolderRepositoryMock
import core.data.testing.createPopupRepositoryMock
import core.data.testing.createPreferencesRepositoryMock
import core.data.testing.createTestNotificationSource
import core.ui.popups.IPopupCollaborators
import kotlinx.coroutines.CoroutineScope
import org.robolectric.RuntimeEnvironment

/** A [PopupSettingsViewModel] over mocks, with the notification source its switches read access from. */
fun createPopupSettingsViewModel(
    scope: CoroutineScope,
    collaborators: IPopupCollaborators,
    mockPreferencesRepository: IPreferencesRepository = createPreferencesRepositoryMock(),
    accessCheck: () -> Boolean = { true },
    mockFolderRepository: IFolderRepository = createFolderRepositoryMock(),
    mockPopupRepository: IPopupRepository = createPopupRepositoryMock(),
    mockFavoritesRepository: IFavoritesRepository = createFavoritesRepositoryMock()
): PopupSettingsViewModel = PopupSettingsViewModel(
    folderRepository = mockFolderRepository,
    popupRepository = mockPopupRepository,
    preferencesRepository = mockPreferencesRepository,
    notificationSource = createTestNotificationSource(
        context = RuntimeEnvironment.getApplication(),
        scope = scope,
        mockPopupRepository = mockPopupRepository,
        mockPreferencesRepository = mockPreferencesRepository,
        relay = INotificationListenerRelayImpl(),
        isAccessGranted = accessCheck
    ),
    favoritesRepository = mockFavoritesRepository,
    collaborators = collaborators
)
