package feature.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import core.data.files.FileShareRequest
import core.data.fonts.IImportedFontStore
import core.data.themes.IReadyMadeThemeRepository
import core.data.themes.IThemeExportRepository
import core.data.themes.IThemeImportRepository
import core.data.themes.IThemeRepository
import core.data.themes.ReadyMadeTheme
import core.data.themes.Theme
import core.data.themes.ThemeDuplicateNameFormatter
import core.data.themes.ThemeExportState
import core.data.themes.ThemeImportCommitResult
import core.data.themes.ThemeImportPreview
import core.data.themes.ThemeImportPreviewResult
import core.data.themes.ThemeImportRejection
import core.data.themes.ThemeSnapshot
import core.data.themes.ThemeWallpaper
import core.data.wallpapers.IThemeWallpaperStore
import core.data.wallpapers.IWallpaperSource
import core.data.wallpapers.WallpaperTarget
import core.util.EventChannel
import core.util.WHILE_SUBSCRIBED_TIMEOUT_MS
import core.util.runLogged
import java.io.File
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber

/** What the Themes screen's Theme import is doing or last reported. */
sealed interface ThemeImportState {
    data object Idle : ThemeImportState

    data object Reading : ThemeImportState

    /** The validated Theme file waiting for Add to My themes or Add and apply. */
    data class Previewing(val preview: ThemeImportPreview) : ThemeImportState

    /** The previewed Theme file is being stored, with its preview still shown disabled. */
    data class Importing(val preview: ThemeImportPreview) : ThemeImportState

    /** The Theme named [themeName] was added to My themes. */
    data class Added(val themeName: String) : ThemeImportState

    /** Rail refused the picked file for [rejection]. */
    data class Rejected(val rejection: ThemeImportRejection) : ThemeImportState

    data object Failed : ThemeImportState
}

/** The preview whose full-screen dialog covers Themes while it waits for an action or is stored, or null while none does. */
internal val ThemeImportState.shownPreview: ThemeImportPreview?
    get() = when (this) {
        is ThemeImportState.Previewing -> preview
        is ThemeImportState.Importing -> preview
        else -> null
    }

/** What applying a Theme does about its wallpaper: nothing, its known unavailable wallpaper or a target. */
sealed interface ThemeWallpaperApplication {
    data object None : ThemeWallpaperApplication

    data object Unavailable : ThemeWallpaperApplication

    data class ToTarget(val wallpaper: ThemeWallpaper.Stored, val target: WallpaperTarget) : ThemeWallpaperApplication
}

/** How applying a Theme's wallpaper ended. */
enum class ThemeWallpaperOutcome {
    NONE,
    APPLIED,
    UNAVAILABLE,
    FAILED
}

/**
 * A Theme application carrying the look before it was applied, so Undo can restore that look.
 * [wallpaperOutcome] tells what happened to its wallpaper, and [id] gives each application its
 * own identity so equal applications never conflate.
 */
data class ThemeAppliedEvent(
    val themeName: String,
    val previousLook: ThemeSnapshot,
    val wallpaperOutcome: ThemeWallpaperOutcome,
    val id: Long
)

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
    private val themeImportRepository: IThemeImportRepository,
    private val wallpaperStore: IThemeWallpaperStore,
    private val wallpaperSource: IWallpaperSource,
    private val keptDraftStore: IKeptThemeDraftStore
) : ViewModel() {
    private val themeAppliedStateStore: MutableStateFlow<ThemeAppliedEvent?> = MutableStateFlow(null)
    private val themeEditorRequestedChannel: EventChannel<ThemeEditorRequestedEvent> = EventChannel()
    private val themeImportStateStore: MutableStateFlow<ThemeImportState> = MutableStateFlow(ThemeImportState.Idle)
    private var themeImportJob: Job? = null
    private var pendingThemeImportUri: Uri? = null
    private var isEditingReadyMadeTheme: Boolean = false
    private val applyingThemeStore: MutableStateFlow<Boolean> = MutableStateFlow(false)
    private val themeActionFailedStore: MutableStateFlow<Boolean> = MutableStateFlow(false)
    private var nextAppliedEventId: Long = 0L

    /** Whether the last Theme action failed, until the next action starts. */
    val hasThemeActionFailed: StateFlow<Boolean> = themeActionFailedStore.asStateFlow()

    /** The Kept Theme draft the user can resume or discard, or null while there is none. */
    val keptDraft: StateFlow<ThemeEditorDraft?> = keptDraftStore.keptDraft

    /** The last Theme applied while its Undo Snackbar is still pending, kept across Activity recreation. */
    val themeAppliedState: StateFlow<ThemeAppliedEvent?> = themeAppliedStateStore.asStateFlow()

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

    /** What the last Theme import read, previewed, stored, refused or failed at. */
    val themeImportState: StateFlow<ThemeImportState> = themeImportStateStore.asStateFlow()

    /** Whether a Theme or an imported Theme's settings are being applied. */
    val isApplyingTheme: StateFlow<Boolean> = applyingThemeStore.asStateFlow()

    init {
        loadImportedFonts(importedFontStore = importedFontStore)
    }

    override fun onCleared() {
        themeImportJob?.cancel()
        themeImportRepository.discardPreviewedTheme()
        super.onCleared()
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

    /**
     * Applies [snapshot], then [wallpaperApplication]'s wallpaper on its target when given, and
     * announces it with [name] and the look before it for Undo. Ignores a second request while
     * one is applying. Leaving Themes does not stop an application that has started, so its
     * wallpaper always follows its settings.
     */
    fun applyTheme(name: String, snapshot: ThemeSnapshot, wallpaperApplication: ThemeWallpaperApplication) {
        if (applyingThemeStore.value) return
        applyingThemeStore.value = true
        launchThemeAction(message = "Failed to apply a Theme") {
            try {
                withContext(NonCancellable) {
                    val previousLook: ThemeSnapshot = themeRepository.applyTheme(snapshot = snapshot)
                    announceAppliedTheme(themeName = name, previousLook = previousLook, wallpaperApplication = wallpaperApplication)
                }
            } finally {
                applyingThemeStore.value = false
            }
        }
    }

    /** Clears the shown applied Theme only while it is still [event], keeping a newer application. */
    fun clearThemeApplied(event: ThemeAppliedEvent) {
        themeAppliedStateStore.compareAndSet(expect = event, update = null)
    }

    private suspend fun announceAppliedTheme(
        themeName: String,
        previousLook: ThemeSnapshot,
        wallpaperApplication: ThemeWallpaperApplication
    ) {
        val wallpaperOutcome: ThemeWallpaperOutcome = when (wallpaperApplication) {
            ThemeWallpaperApplication.None -> ThemeWallpaperOutcome.NONE
            ThemeWallpaperApplication.Unavailable -> ThemeWallpaperOutcome.UNAVAILABLE
            is ThemeWallpaperApplication.ToTarget -> applyWallpaper(wallpaperApplication = wallpaperApplication)
        }
        nextAppliedEventId++
        themeAppliedStateStore.value = ThemeAppliedEvent(
            themeName = themeName,
            previousLook = previousLook,
            wallpaperOutcome = wallpaperOutcome,
            id = nextAppliedEventId
        )
    }

    private suspend fun applyWallpaper(wallpaperApplication: ThemeWallpaperApplication.ToTarget): ThemeWallpaperOutcome {
        val file: File? = wallpaperStore.usableFile(wallpaper = wallpaperApplication.wallpaper)
        if (file == null) {
            Timber.w("The Theme's wallpaper file is missing or unreadable")
            return ThemeWallpaperOutcome.UNAVAILABLE
        }
        return if (wallpaperSource.setWallpaper(file = file, target = wallpaperApplication.target)) {
            ThemeWallpaperOutcome.APPLIED
        } else {
            ThemeWallpaperOutcome.FAILED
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

    /**
     * Reads the picked or received `.rlt` file and shows its preview or why Rail refused it,
     * replacing any open preview. A file that arrives while an import runs is previewed once the
     * import finishes, so it is not lost.
     */
    fun previewThemeImport(uri: Uri) {
        clearThemeActionFailure()
        if (themeImportStateStore.value is ThemeImportState.Importing) {
            pendingThemeImportUri = uri
            return
        }
        startThemeImportPreview(uri = uri)
    }

    private fun startThemeImportPreview(uri: Uri) {
        themeImportJob?.cancel()
        themeImportStateStore.value = ThemeImportState.Reading
        themeImportJob = viewModelScope.launch {
            runLogged(message = "Failed to read the Theme file") {
                when (val result: ThemeImportPreviewResult = themeImportRepository.previewTheme(uri = uri)) {
                    is ThemeImportPreviewResult.Ready -> themeImportStateStore.value = ThemeImportState.Previewing(preview = result.preview)

                    is ThemeImportPreviewResult.Rejected ->
                        themeImportStateStore.value = ThemeImportState.Rejected(rejection = result.rejection)
                }
            }
            if (themeImportStateStore.value == ThemeImportState.Reading) {
                themeImportStateStore.value = ThemeImportState.Rejected(rejection = ThemeImportRejection.READ_FAILED)
            }
        }
    }

    /** Closes the import preview and discards its staged files, ignoring a close while an import runs. */
    fun dismissThemeImportPreview() {
        if (themeImportStateStore.value is ThemeImportState.Importing) return
        themeImportJob?.cancel()
        themeImportJob = null
        themeImportStateStore.value = ThemeImportState.Idle
        themeImportRepository.discardPreviewedTheme()
    }

    /**
     * Adds the previewed Theme to My themes and its fonts, also applying it when [apply] is set, and
     * announces it for Undo. The Importing state set synchronously ignores a second quick tap, so
     * only one Theme is added, and lasts until the Theme and its wallpaper are applied. Leaving
     * Themes does not stop an import that has started.
     */
    fun addThemeImport(apply: Boolean, wallpaperTarget: WallpaperTarget?) {
        val currentState: ThemeImportState = themeImportStateStore.value
        if (currentState !is ThemeImportState.Previewing) return
        if (apply && applyingThemeStore.value) {
            Timber.w("Ignoring Add and apply while another Theme is applying")
            return
        }
        clearThemeActionFailure()
        val preview: ThemeImportPreview = currentState.preview
        themeImportStateStore.value = ThemeImportState.Importing(preview = preview)
        if (apply) applyingThemeStore.value = true
        themeImportJob = viewModelScope.launch {
            try {
                withContext(NonCancellable) {
                    importTheme(preview = preview, apply = apply, wallpaperTarget = wallpaperTarget)
                }
            } finally {
                if (apply) applyingThemeStore.value = false
                if (themeImportJob === coroutineContext[Job]) themeImportJob = null
            }
            takePendingThemeImportUri()?.let { pendingUri: Uri ->
                previewThemeImport(uri = pendingUri)
            }
        }
    }

    private suspend fun importTheme(preview: ThemeImportPreview, apply: Boolean, wallpaperTarget: WallpaperTarget?) {
        var finishedState: ThemeImportState = ThemeImportState.Failed
        runLogged(message = "Failed to import a Theme") {
            val result: ThemeImportCommitResult = themeImportRepository.importPreviewedTheme(apply = apply)
            if (result is ThemeImportCommitResult.Imported) {
                finishedState = ThemeImportState.Added(themeName = result.themeName)
                result.previousLook?.let { previousLook: ThemeSnapshot ->
                    announceAppliedTheme(
                        themeName = result.themeName,
                        previousLook = previousLook,
                        wallpaperApplication = wallpaperApplicationFor(
                            preview = preview,
                            storedWallpaper = result.wallpaper,
                            target = wallpaperTarget
                        )
                    )
                }
            }
        }
        themeImportStateStore.value = finishedState
    }

    private fun wallpaperApplicationFor(
        preview: ThemeImportPreview,
        storedWallpaper: ThemeWallpaper.Stored?,
        target: WallpaperTarget?
    ): ThemeWallpaperApplication = when {
        preview.previewWallpaperFile == null -> ThemeWallpaperApplication.None
        target != null && storedWallpaper != null -> ThemeWallpaperApplication.ToTarget(wallpaper = storedWallpaper, target = target)
        else -> ThemeWallpaperApplication.Unavailable
    }

    private fun takePendingThemeImportUri(): Uri? = pendingThemeImportUri.also { pendingThemeImportUri = null }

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
