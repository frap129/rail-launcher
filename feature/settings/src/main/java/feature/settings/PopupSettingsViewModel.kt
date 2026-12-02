package feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import core.data.favorites.IFavoritesRepository
import core.data.folders.Folder
import core.data.folders.IFolderRepository
import core.data.notifications.INotificationSource
import core.data.popups.IPopupRepository
import core.data.prefs.IPreferencesRepository
import core.ui.popups.IPopupCollaborators
import core.util.EventChannel
import core.util.WHILE_SUBSCRIBED_TIMEOUT_MS
import core.util.launchLogged
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** Where a Folder shows, summarised under its name in Settings. */
enum class FolderLocation {
    AppList,
    HomeAndAppList
}

/** One Folder as the Settings list shows it. */
data class PopupSettingsFolder(val folder: Folder, val itemCount: Int, val isOnHome: Boolean) {
    val location: FolderLocation = if (isOnHome) FolderLocation.HomeAndAppList else FolderLocation.AppList
}

data class PopupSettingsUiState(
    val folders: List<PopupSettingsFolder> = emptyList(),
    val selectedFolder: PopupSettingsFolder? = null,
    val isNewFolderDialogOpen: Boolean = false,
    val notificationsEnabled: Boolean = false,
    val homeNotificationsEnabled: Boolean = false,
    val showNotificationsInAppList: Boolean = false,
    val notificationAccess: Boolean = false
)

private data class PopupSettingsRows(
    val folders: List<PopupSettingsFolder>,
    val notificationsEnabled: Boolean,
    val homeNotificationsEnabled: Boolean,
    val showNotificationsInAppList: Boolean,
    val notificationAccess: Boolean
)

/** Owns the Settings list of every Folder, its actions sheet, its dialogs and the Notifications section. */
class PopupSettingsViewModel(
    private val folderRepository: IFolderRepository,
    private val popupRepository: IPopupRepository,
    private val preferencesRepository: IPreferencesRepository,
    private val notificationSource: INotificationSource,
    private val favoritesRepository: IFavoritesRepository,
    val collaborators: IPopupCollaborators
) : ViewModel() {
    private val selectedFolderKey: MutableStateFlow<String?> = MutableStateFlow(null)
    private val newFolderDialogOpen: MutableStateFlow<Boolean> = MutableStateFlow(false)
    private val folderCreations: EventChannel<Folder> = EventChannel()
    private val eventChannel: EventChannel<WidgetSettingsEvent> = EventChannel()

    /** Folders created from Settings, for its "Folder created" Snackbar. */
    val createdFolders: Flow<Folder> = folderCreations.flow

    /** Events the Notifications section asks the screen to run. */
    val events: Flow<WidgetSettingsEvent> = eventChannel.flow

    // Held eagerly so actions can resolve the selected Folder without a UI collector.
    private val folders: StateFlow<List<PopupSettingsFolder>> = combine(
        folderRepository.folders,
        popupRepository.itemCounts,
        favoritesRepository.favorites
    ) { folders, itemCounts, favorites ->
        val favoriteKeys: Set<String> = favorites.mapTo(mutableSetOf()) { favorite -> favorite.key }
        folders.map { folder ->
            PopupSettingsFolder(
                folder = folder,
                itemCount = itemCounts[folder.key] ?: 0,
                isOnHome = folder.key in favoriteKeys
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = emptyList()
    )

    private val rows: StateFlow<PopupSettingsRows> = combine(
        folders,
        popupRepository.notificationsEnabled,
        preferencesRepository.settings,
        notificationSource.hasAccess
    ) { folderRows, notificationsEnabled, settings, notificationAccess ->
        PopupSettingsRows(
            folders = folderRows,
            notificationsEnabled = notificationsEnabled,
            homeNotificationsEnabled = settings.homeNotificationsEnabled && notificationAccess,
            showNotificationsInAppList = settings.showNotificationsInAppList,
            notificationAccess = notificationAccess
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(WHILE_SUBSCRIBED_TIMEOUT_MS),
        initialValue = PopupSettingsRows(
            folders = emptyList(),
            notificationsEnabled = false,
            homeNotificationsEnabled = false,
            showNotificationsInAppList = false,
            notificationAccess = false
        )
    )

    val uiState: StateFlow<PopupSettingsUiState> = combine(
        rows,
        selectedFolderKey,
        newFolderDialogOpen
    ) { settingsRows, selectedKey, isNaming ->
        val selectedFolder: PopupSettingsFolder? = settingsRows.folders.firstOrNull { row -> row.folder.key == selectedKey }
        PopupSettingsUiState(
            folders = settingsRows.folders,
            selectedFolder = selectedFolder,
            isNewFolderDialogOpen = isNaming,
            notificationsEnabled = settingsRows.notificationsEnabled,
            homeNotificationsEnabled = settingsRows.homeNotificationsEnabled,
            showNotificationsInAppList = settingsRows.showNotificationsInAppList,
            notificationAccess = settingsRows.notificationAccess
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(WHILE_SUBSCRIBED_TIMEOUT_MS),
        initialValue = PopupSettingsUiState()
    )

    /** Persists whether Pop-ups show notifications, explaining access when it is missing. */
    fun setNotificationsEnabled(enabled: Boolean) = persistNotificationSetting(
        message = "Failed to change whether Pop-ups show notifications",
        enabled = enabled,
        persist = popupRepository::setNotificationsEnabled
    )

    /** Persists whether Home rows show Notification previews, asking for access when it turns on without it. */
    fun setHomeNotificationsEnabled(enabled: Boolean) = persistNotificationSetting(
        message = "Failed to change whether Home shows Notification previews",
        enabled = enabled,
        persist = preferencesRepository::setHomeNotificationsEnabled
    )

    /** Persists whether App List rows show Notification previews. */
    fun setShowNotificationsInAppList(enabled: Boolean) {
        viewModelScope.launchLogged(message = "Failed to change whether the App List shows Notification previews") {
            preferencesRepository.setShowNotificationsInAppList(enabled)
        }
    }

    /** Stores a Notifications switch, then asks for access when it turns on without it. */
    private fun persistNotificationSetting(message: String, enabled: Boolean, persist: suspend (Boolean) -> Unit) {
        viewModelScope.launchLogged(message = message) { persist(enabled) }
        requestNotificationAccessIfEnabled(enabled = enabled)
    }

    /** Asks for notification access when a Notifications switch turns on without it. */
    private fun requestNotificationAccessIfEnabled(enabled: Boolean) {
        if (enabled && !notificationSource.hasAccess.value) {
            eventChannel.trySend(WidgetSettingsEvent.RequestNotificationAccess)
        }
    }

    fun openActions(folder: Folder) {
        selectedFolderKey.value = folder.key
    }

    fun closeActions() {
        selectedFolderKey.value = null
    }

    fun openNewFolderDialog() {
        newFolderDialogOpen.value = true
    }

    fun closeNewFolderDialog() {
        newFolderDialogOpen.value = false
    }

    fun createFolder(name: String) {
        closeNewFolderDialog()
        viewModelScope.launchLogged(message = "Failed to create Folder") {
            val folder: Folder = folderRepository.create(name = name, addToFavorites = false)
            folderCreations.send(folder)
        }
    }

    fun setOnHome(onHome: Boolean) {
        val row: PopupSettingsFolder = selectedFolder() ?: return
        if (onHome == row.isOnHome) {
            return
        }
        viewModelScope.launchLogged(message = "Failed to change ${row.folder.key}'s Home placement") {
            if (onHome) {
                favoritesRepository.add(row.folder)
            } else {
                favoritesRepository.remove(row.folder)
            }
        }
    }

    override fun onCleared() {
        collaborators.release()
    }

    private fun selectedFolder(): PopupSettingsFolder? = folders.value.firstOrNull { row -> row.folder.key == selectedFolderKey.value }
}
