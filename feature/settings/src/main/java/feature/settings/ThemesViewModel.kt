package feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import core.data.files.FileShareRequest
import core.data.fonts.IImportedFontStore
import core.data.themes.IReadyMadeThemeRepository
import core.data.themes.IThemeExportRepository
import core.data.themes.IThemeRepository
import core.data.themes.ReadyMadeTheme
import core.data.themes.Theme
import core.data.themes.ThemeDuplicateNameFormatter
import core.data.themes.ThemeExportState
import core.data.themes.ThemeSnapshot
import core.util.EventChannel
import core.util.WHILE_SUBSCRIBED_TIMEOUT_MS
import core.util.runLogged
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A Theme event carrying the look before the Theme was applied, so Undo can restore that look. */
data class ThemeAppliedEvent(val themeName: String, val previousLook: ThemeSnapshot)

/** A Theme editor request carrying the saved Theme [themeId] to open. */
data class ThemeEditorRequestedEvent(val themeId: Long)

/**
 * Owns the Themes screen's saved and ready-made Themes: saving, applying and undoing, renaming,
 * duplicating and deleting saved Themes, and duplicating and opening a ready-made Theme in the editor.
 */
class ThemesViewModel(
    private val themeRepository: IThemeRepository,
    readyMadeThemeRepository: IReadyMadeThemeRepository,
    importedFontStore: IImportedFontStore,
    private val themeExportRepository: IThemeExportRepository,
    private val keptDraftStore: IKeptThemeDraftStore
) : ViewModel() {
    private val themeAppliedEventChannel: EventChannel<ThemeAppliedEvent> = EventChannel()
    private val themeEditorRequestedChannel: EventChannel<ThemeEditorRequestedEvent> = EventChannel()
    private var isEditingReadyMadeTheme: Boolean = false
    private val themeActionFailedStore: MutableStateFlow<Boolean> = MutableStateFlow(false)

    /** Whether the last Theme action failed, until the next action starts. */
    val hasThemeActionFailed: StateFlow<Boolean> = themeActionFailedStore.asStateFlow()

    /** The Kept Theme draft the user can resume or discard, or null while there is none. */
    val keptDraft: StateFlow<ThemeEditorDraft?> = keptDraftStore.keptDraft

    /** Every Theme applied, for the screen's Undo Snackbar. */
    val themeAppliedEvents: Flow<ThemeAppliedEvent> = themeAppliedEventChannel.flow

    /** Every editor request for a duplicated ready-made Theme, for the screen to open the Theme editor. */
    val openThemeEditorEvents: Flow<ThemeEditorRequestedEvent> = themeEditorRequestedChannel.flow

    /** The saved Themes with the current one pinned first, or null until they load. */
    val themes: StateFlow<List<Theme>?> = themeRepository.themes.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(WHILE_SUBSCRIBED_TIMEOUT_MS),
        initialValue = null
    )

    /** The bundled ready-made Themes, or null until they load. */
    val readyMadeThemes: StateFlow<List<ReadyMadeTheme>?> = readyMadeThemeRepository.themes.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(WHILE_SUBSCRIBED_TIMEOUT_MS),
        initialValue = null
    )

    /** Whether a Theme file is being written, and the last Theme file, write failure or share failure. */
    val themeExportState: StateFlow<ThemeExportState> = themeExportRepository.state

    /** The Theme files Themes must show in the system share sheet. */
    val themeShareRequests: Flow<FileShareRequest> = themeExportRepository.shareRequests

    init {
        loadImportedFonts(importedFontStore = importedFontStore)
    }

    /** Launches [action], logging any failure with [message] and reporting it until the next action starts. */
    private fun launchThemeAction(message: String, action: suspend () -> Unit) {
        clearThemeActionFailure()
        viewModelScope.launch {
            var isFinished: Boolean = false
            runLogged(message = message) {
                action()
                isFinished = true
            }
            if (!isFinished) themeActionFailedStore.value = true
        }
    }

    private fun clearThemeActionFailure() {
        themeActionFailedStore.value = false
    }

    /** Saves the current look under [name] as a new Theme. */
    fun saveTheme(name: String) {
        launchThemeAction(message = "Failed to save the current look as a Theme") {
            themeRepository.saveTheme(name = name)
        }
    }

    /** Renames [theme] to [name]. */
    fun renameTheme(theme: Theme, name: String) {
        launchThemeAction(message = "Failed to rename a Theme") {
            themeRepository.renameTheme(theme = theme, name = name)
        }
    }

    /** Saves a duplicate of [theme] with a name from [formatDuplicateName]. */
    fun duplicateTheme(theme: Theme, formatDuplicateName: ThemeDuplicateNameFormatter) {
        launchThemeAction(message = "Failed to duplicate a Theme") {
            themeRepository.duplicateTheme(theme = theme, formatDuplicateName = formatDuplicateName)
        }
    }

    /** Deletes [theme] and its Kept Theme draft, leaving the live look unchanged. */
    fun deleteTheme(theme: Theme) {
        launchThemeAction(message = "Failed to delete a Theme") {
            withContext(NonCancellable) {
                themeRepository.deleteTheme(theme = theme)
                keptDraftStore.discardDeletedTheme(themeId = theme.id)
            }
        }
    }

    /** Applies [snapshot] and announces it with [name] and the look before it for Undo. */
    fun applyTheme(name: String, snapshot: ThemeSnapshot) {
        launchThemeAction(message = "Failed to apply a Theme") {
            val previousLook: ThemeSnapshot = themeRepository.applyTheme(snapshot = snapshot)
            themeAppliedEventChannel.send(event = ThemeAppliedEvent(themeName = name, previousLook = previousLook))
        }
    }

    /**
     * Saves a duplicate of the read-only [theme] named from [formatDuplicateName] and announces
     * the new saved Theme's id so the screen opens the Theme editor on it. A second call before
     * the screen handles the opened Theme is ignored, so a double tap saves one duplicate.
     */
    fun editReadyMadeTheme(theme: ReadyMadeTheme, name: String, formatDuplicateName: ThemeDuplicateNameFormatter) {
        if (isEditingReadyMadeTheme) return
        isEditingReadyMadeTheme = true
        launchThemeAction(message = "Failed to duplicate a ready-made Theme") {
            val newThemeId: Long = try {
                checkNotNull(
                    themeRepository.duplicateTheme(
                        theme = theme,
                        sourceName = name,
                        formatDuplicateName = formatDuplicateName
                    )
                ) { "No name could be formed for the duplicate" }
            } catch (exception: Exception) {
                isEditingReadyMadeTheme = false
                throw exception
            }
            themeEditorRequestedChannel.send(event = ThemeEditorRequestedEvent(themeId = newThemeId))
        }
    }

    /** Clears the ready-made Theme edit latch once the screen has opened the new saved Theme. */
    fun finishEditingReadyMadeTheme() {
        isEditingReadyMadeTheme = false
    }

    /** Writes [theme]'s stored snapshot as a `.rlt` file in Downloads, unless one is already being written. */
    fun saveThemeToFile(theme: Theme) {
        clearThemeActionFailure()
        themeExportRepository.saveThemeToFile(theme)
    }

    /** Writes [theme]'s stored snapshot as a `.rlt` file in Downloads and asks the screen to share it, unless one is already being written. */
    fun shareTheme(theme: Theme) {
        clearThemeActionFailure()
        themeExportRepository.shareTheme(theme)
    }

    /** Shows that the written Theme file could not be shared, keeping the file in Downloads. */
    fun reportThemeShareFailure() = themeExportRepository.reportShareFailure()

    /** Deletes the Kept Theme draft [draft]. */
    fun discardKeptDraft(draft: ThemeEditorDraft) {
        clearThemeActionFailure()
        keptDraftStore.discardDraft(themeId = draft.themeId)
    }

    /** Restores [previousLook], the look before a Theme was applied. */
    fun undoApply(previousLook: ThemeSnapshot) {
        launchThemeAction(message = "Failed to undo applying a Theme") {
            themeRepository.undoApply(previousLook = previousLook)
        }
    }
}
