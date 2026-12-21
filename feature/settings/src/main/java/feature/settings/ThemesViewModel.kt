package feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import core.data.fonts.IImportedFontStore
import core.data.themes.IThemeRepository
import core.data.themes.Theme
import core.data.themes.ThemeDuplicateNameFormatter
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

/** Owns the Themes screen's saved Themes: saving, applying and undoing, renaming, duplicating and deleting. */
class ThemesViewModel(
    private val themeRepository: IThemeRepository,
    importedFontStore: IImportedFontStore,
    private val keptDraftStore: IKeptThemeDraftStore
) : ViewModel() {
    private val themeAppliedEventChannel: EventChannel<ThemeAppliedEvent> = EventChannel()
    private val themeActionFailedStore: MutableStateFlow<Boolean> = MutableStateFlow(false)

    /** Whether the last Theme action failed, until the next action starts. */
    val hasThemeActionFailed: StateFlow<Boolean> = themeActionFailedStore.asStateFlow()

    /** The Kept Theme draft the user can resume or discard, or null while there is none. */
    val keptDraft: StateFlow<ThemeEditorDraft?> = keptDraftStore.keptDraft

    /** Every Theme applied, for the screen's Undo Snackbar. */
    val themeAppliedEvents: Flow<ThemeAppliedEvent> = themeAppliedEventChannel.flow

    /** The saved Themes with the current one pinned first, or null until they load. */
    val themes: StateFlow<List<Theme>?> = themeRepository.themes.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(WHILE_SUBSCRIBED_TIMEOUT_MS),
        initialValue = null
    )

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

    /** Applies [theme] and announces it with the look before it for Undo. */
    fun applyTheme(theme: Theme) {
        launchThemeAction(message = "Failed to apply a Theme") {
            val previousLook: ThemeSnapshot = themeRepository.applyTheme(theme = theme)
            themeAppliedEventChannel.send(event = ThemeAppliedEvent(themeName = theme.name, previousLook = previousLook))
        }
    }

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
