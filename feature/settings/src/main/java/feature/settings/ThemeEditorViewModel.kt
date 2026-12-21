package feature.settings

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import core.data.appearance.AccentColor
import core.data.appearance.DimLevel
import core.data.appearance.FontId
import core.data.appearance.IconSize
import core.data.appearance.TextColor
import core.data.appearance.TextSize
import core.data.appearance.ThemeMode
import core.data.fonts.IImportedFontImporter
import core.data.fonts.IImportedFontStore
import core.data.fonts.ImportedFont
import core.data.icons.IIconRepository
import core.data.icons.model.DotColor
import core.data.icons.model.IconPack
import core.data.icons.model.IconShape
import core.data.icons.model.IconStyle
import core.data.icons.model.selectedIconPack
import core.data.icons.readInstalledIconPackPackages
import core.data.prefs.BatteryVisibility
import core.data.prefs.ClockStyle
import core.data.prefs.DateFormatPreset
import core.data.prefs.HeaderAlignment
import core.data.prefs.HeaderSettings
import core.data.prefs.HeaderSize
import core.data.prefs.TimeFormat
import core.data.prefs.canShowAmPm
import core.data.themes.IThemeRepository
import core.data.themes.Theme
import core.data.themes.ThemeSnapshot
import core.data.themes.ThemeWallpaper
import core.data.themes.ThemeWallpaperChange
import core.data.themes.ThemeWallpaperException
import core.data.themes.parseThemeSnapshot
import core.data.themes.toHeaderSettings
import core.data.themes.toJson
import core.data.themes.withBatteryVisibility
import core.data.themes.withClockStyle
import core.data.themes.withClockVisible
import core.data.themes.withDateVisible
import core.data.time.ClockReading
import core.data.time.IClockSource
import core.data.wallpapers.IThemeWallpaperStore
import core.data.wallpapers.WallpaperImportFailure
import core.data.wallpapers.WallpaperImportResult
import core.data.wallpapers.deleteUnsavedWallpaper
import core.ui.model.data.NO_THEME_ID
import core.ui.model.data.THEME_EDITOR_THEME_ID_ARGUMENT
import core.ui.settings.DateFormatOption
import core.ui.settings.FontImportFailure
import core.ui.settings.FontsUiState
import core.ui.settings.IAppearanceActions
import core.ui.settings.IHeaderActions
import core.ui.settings.createFontsUiState
import core.ui.settings.dateFormatOptions
import core.ui.settings.importFont
import core.ui.widgets.HeaderFormatter
import core.ui.widgets.HeaderModel
import core.util.EventChannel
import core.util.WHILE_SUBSCRIBED_TIMEOUT_MS
import core.util.launchLogged
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber

private const val KEY_DRAFT_SNAPSHOT: String = "theme_editor_draft_snapshot"
private const val KEY_BASELINE_SNAPSHOT: String = "theme_editor_baseline_snapshot"
private const val KEY_THEME_NAME: String = "theme_editor_theme_name"
private const val KEY_DRAFT_WALLPAPER: String = "theme_editor_draft_wallpaper"
private const val KEY_BASELINE_WALLPAPER: String = "theme_editor_baseline_wallpaper"
private const val WALLPAPER_STORED_PREFIX: String = "stored:"
private const val WALLPAPER_DRAFT_PREFIX: String = "draft:"

/** Why saving the Theme editor's draft failed. */
enum class ThemeEditorSaveFailure {
    WALLPAPER,
    GENERAL
}

/** What the Theme editor is editing: a new Theme, or the saved Theme [themeId] named [name]. */
sealed interface ThemeEditorMode {
    data object Create : ThemeEditorMode

    data class Edit(val themeId: Long, val name: String) : ThemeEditorMode
}

/** A Theme editor event that closes the editor. */
sealed interface ThemeEditorEvent {
    data object Saved : ThemeEditorEvent

    data object ThemeNotFound : ThemeEditorEvent
}

/** The Theme editor's draft, its baseline and the live look sources its controls and preview read. */
data class ThemeEditorUiState(
    val mode: ThemeEditorMode,
    val draft: ThemeSnapshot,
    val baseline: ThemeSnapshot,
    val isDirty: Boolean,
    val wallpaper: ThemeWallpaper?,
    val baselineWallpaper: ThemeWallpaper?,
    val fonts: FontsUiState?,
    val fontImportFailure: FontImportFailure?,
    val wallpaperImportFailure: WallpaperImportFailure?,
    val saveFailure: ThemeEditorSaveFailure?,
    val isSaving: Boolean,
    val iconPacks: Set<IconPack>,
    val selectedIconPack: IconPack,
    val isIconPackUnavailable: Boolean?,
    val canHideClock: Boolean,
    val canHideDate: Boolean,
    val canShowAmPm: Boolean,
    val clockStylePreviews: List<HeaderModel>,
    val dateFormatOptions: List<DateFormatOption>
)

private data class EditorIconPackSources(val iconPacks: Set<IconPack>, val installedIconPackPackages: Set<String>?)

private data class EditorStatus(
    val fontImportFailure: FontImportFailure?,
    val wallpaperImportFailure: WallpaperImportFailure?,
    val saveFailure: ThemeEditorSaveFailure?,
    val isSaving: Boolean
)

/** Owns the Theme editor's draft snapshot, saving it without ever writing the live settings. */
class ThemeEditorViewModel(
    private val themeRepository: IThemeRepository,
    private val iconRepository: IIconRepository,
    private val importedFontStore: IImportedFontStore,
    private val importedFontImporter: IImportedFontImporter,
    private val wallpaperStore: IThemeWallpaperStore,
    private val keptDraftStore: IKeptThemeDraftStore,
    private val clockSource: IClockSource,
    private val formatter: HeaderFormatter,
    private val savedStateHandle: SavedStateHandle
) : ViewModel(),
    IAppearanceActions,
    IHeaderActions {
    private val themeId: Long = savedStateHandle.get<Long>(THEME_EDITOR_THEME_ID_ARGUMENT) ?: NO_THEME_ID
    private val draftState: MutableStateFlow<ThemeEditorDraft?> = MutableStateFlow(restoredDraftState())
    private val fontImportFailure: MutableStateFlow<FontImportFailure?> = MutableStateFlow(null)
    private val wallpaperImportFailure: MutableStateFlow<WallpaperImportFailure?> = MutableStateFlow(null)
    private val saveFailure: MutableStateFlow<ThemeEditorSaveFailure?> = MutableStateFlow(null)
    private val savingState: MutableStateFlow<Boolean> = MutableStateFlow(false)
    private val installedIconPackPackages: MutableStateFlow<Set<String>?> = MutableStateFlow(null)
    private val eventChannel: EventChannel<ThemeEditorEvent> = EventChannel()
    private var wallpaperImportJob: Job? = null
    private var hasSaved: Boolean = false
    private var hasDiscarded: Boolean = false
    private var isCleared: Boolean = false

    /** Whether the user already saved or discarded the draft, so the editor is closing. */
    private val isDraftClosed: Boolean get() = hasSaved || hasDiscarded

    /** The events that close the editor after a save or when the Theme being edited is gone. */
    val events: Flow<ThemeEditorEvent> = eventChannel.flow

    private val iconPackSources: Flow<EditorIconPackSources> = combine(
        iconRepository.iconPacks,
        installedIconPackPackages
    ) { iconPacks: Set<IconPack>, installed: Set<String>? ->
        EditorIconPackSources(iconPacks = iconPacks, installedIconPackPackages = installed)
    }

    private val status: Flow<EditorStatus> = combine(
        fontImportFailure,
        wallpaperImportFailure,
        saveFailure,
        savingState
    ) {
            fontFailure: FontImportFailure?,
            wallpaperFailure: WallpaperImportFailure?,
            savingFailure: ThemeEditorSaveFailure?,
            isSaving: Boolean
        ->
        EditorStatus(
            fontImportFailure = fontFailure,
            wallpaperImportFailure = wallpaperFailure,
            saveFailure = savingFailure,
            isSaving = isSaving
        )
    }

    /** The draft and the look sources its controls and preview show, or null until the editor loads. */
    val uiState: StateFlow<ThemeEditorUiState?> = combine(
        draftState,
        status,
        importedFontStore.importedFonts,
        iconPackSources,
        clockSource.readings
    ) {
            currentDraftState: ThemeEditorDraft?,
            currentStatus: EditorStatus,
            importedFonts: List<ImportedFont>?,
            iconSources: EditorIconPackSources,
            reading: ClockReading
        ->
        currentDraftState?.let { state: ThemeEditorDraft ->
            val headerSettings: HeaderSettings = state.draft.toHeaderSettings()
            ThemeEditorUiState(
                mode = state.mode,
                draft = state.draft,
                baseline = state.baseline,
                isDirty = state.isDirty,
                wallpaper = state.wallpaper,
                baselineWallpaper = state.baselineWallpaper,
                fonts = importedFonts?.let { fonts: List<ImportedFont> ->
                    createFontsUiState(
                        fontId = state.draft.fontId,
                        decorativeFontId = state.draft.decorativeFontId,
                        importedFonts = fonts
                    )
                },
                fontImportFailure = currentStatus.fontImportFailure,
                wallpaperImportFailure = currentStatus.wallpaperImportFailure,
                saveFailure = currentStatus.saveFailure,
                isSaving = currentStatus.isSaving,
                iconPacks = iconSources.iconPacks,
                selectedIconPack = iconSources.iconPacks.selectedIconPack(packageName = state.draft.iconPack),
                isIconPackUnavailable = iconSources.installedIconPackPackages?.let { installed ->
                    state.draft.iconPack != null && state.draft.iconPack !in installed
                },
                canHideClock = headerSettings.canHideClock,
                canHideDate = headerSettings.canHideDate,
                canShowAmPm = headerSettings.timeFormat.canShowAmPm(isSystem24Hour = reading.isSystem24Hour),
                clockStylePreviews = formatter.previews(reading = reading, settings = headerSettings),
                dateFormatOptions = formatter.dateFormatOptions(reading = reading)
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(WHILE_SUBSCRIBED_TIMEOUT_MS),
        initialValue = null
    )

    init {
        loadImportedFonts(importedFontStore = importedFontStore)
        val restoredDraft: ThemeEditorDraft? = draftState.value
        if (restoredDraft == null) {
            loadInitialDraft()
        } else {
            (restoredDraft.wallpaper as? ThemeWallpaper.Draft)?.let { wallpaper: ThemeWallpaper.Draft ->
                wallpaperStore.retainDraft(fileName = wallpaper.fileName)
            }
            keptDraftStore.releaseDraft(draft = restoredDraft)
        }
        followInstalledIconPackages()
    }

    override fun onCleared() {
        isCleared = true
        if (!savingState.value) keepUnsavedDraft()
        super.onCleared()
    }

    /** Keeps a changed draft the user neither saved nor discarded, so closing the editor does not lose it. */
    private fun keepUnsavedDraft() {
        if (isDraftClosed) return
        draftState.value?.takeIf { state: ThemeEditorDraft -> state.isDirty }?.let(keptDraftStore::keepDraft)
    }

    private fun followInstalledIconPackages() {
        viewModelScope.launchLogged(message = "Failed to follow the installed Icon packs") {
            iconRepository.iconPacks.collect {
                installedIconPackPackages.value = iconRepository.readInstalledIconPackPackages()
            }
        }
    }

    private fun restoredDraftState(): ThemeEditorDraft? {
        val storedDraft: ThemeSnapshot = savedStateHandle.get<String>(KEY_DRAFT_SNAPSHOT)?.let(::parseThemeSnapshot) ?: return null
        val storedBaseline: ThemeSnapshot = savedStateHandle.get<String>(KEY_BASELINE_SNAPSHOT)?.let(::parseThemeSnapshot) ?: return null
        val storedWallpaper: ThemeWallpaper? = decodeWallpaper(encoded = savedStateHandle.get<String>(KEY_DRAFT_WALLPAPER))
        val storedBaselineWallpaper: ThemeWallpaper.Stored? = savedStateHandle.get<String>(KEY_BASELINE_WALLPAPER)
            ?.let { fileName: String -> ThemeWallpaper.Stored(fileName = fileName) }
        val mode: ThemeEditorMode = restoredMode() ?: return null
        return ThemeEditorDraft(
            mode = mode,
            draft = storedDraft,
            baseline = storedBaseline,
            wallpaper = storedWallpaper,
            baselineWallpaper = storedBaselineWallpaper
        )
    }

    private fun restoredMode(): ThemeEditorMode? {
        if (themeId == NO_THEME_ID) return ThemeEditorMode.Create
        return savedStateHandle.get<String>(KEY_THEME_NAME)?.let { name: String -> ThemeEditorMode.Edit(themeId = themeId, name = name) }
    }

    private fun loadInitialDraft() {
        viewModelScope.launchLogged(message = "Failed to load the Theme editor") {
            if (themeId == NO_THEME_ID) {
                storeDraftState(keptDraftStore.takeDraft(themeId = themeId) ?: createNewThemeDraft())
            } else {
                val theme: Theme? = themeRepository.themes.first().firstOrNull { savedTheme -> savedTheme.id == themeId }
                if (theme == null) {
                    Timber.w("Could not find the Theme %d to edit", themeId)
                    keptDraftStore.discardDraft(themeId = themeId)
                    eventChannel.send(ThemeEditorEvent.ThemeNotFound)
                } else {
                    val mode: ThemeEditorMode = ThemeEditorMode.Edit(themeId = themeId, name = theme.name)
                    storeDraftState(
                        keptDraftStore.takeDraft(themeId = themeId)?.copy(mode = mode) ?: ThemeEditorDraft(
                            mode = mode,
                            draft = theme.snapshot,
                            baseline = theme.snapshot,
                            wallpaper = theme.wallpaper,
                            baselineWallpaper = theme.wallpaper
                        )
                    )
                }
            }
        }
    }

    private suspend fun createNewThemeDraft(): ThemeEditorDraft {
        val currentLook: ThemeSnapshot = themeRepository.currentLook()
        return ThemeEditorDraft(
            mode = ThemeEditorMode.Create,
            draft = currentLook,
            baseline = currentLook,
            wallpaper = null,
            baselineWallpaper = null
        )
    }

    private fun storeDraftState(state: ThemeEditorDraft) {
        draftState.value = state
        savedStateHandle[KEY_DRAFT_SNAPSHOT] = state.draft.toJson()
        savedStateHandle[KEY_BASELINE_SNAPSHOT] = state.baseline.toJson()
        savedStateHandle[KEY_DRAFT_WALLPAPER] = encodeWallpaper(wallpaper = state.wallpaper)
        savedStateHandle[KEY_BASELINE_WALLPAPER] = state.baselineWallpaper?.fileName
        when (val mode = state.mode) {
            ThemeEditorMode.Create -> savedStateHandle.remove<String>(KEY_THEME_NAME)
            is ThemeEditorMode.Edit -> savedStateHandle[KEY_THEME_NAME] = mode.name
        }
    }

    private fun updateDraft(transform: (ThemeSnapshot) -> ThemeSnapshot) {
        val state: ThemeEditorDraft = draftState.value ?: return
        storeDraftState(state.copy(draft = transform(state.draft)))
    }

    override fun setThemeMode(themeMode: ThemeMode) = updateDraft { draft -> draft.copy(themeMode = themeMode) }

    override fun setAccentColor(accentColor: AccentColor) = updateDraft { draft -> draft.copy(accentColor = accentColor) }

    override fun setTextColor(textColor: TextColor) = updateDraft { draft -> draft.copy(textColor = textColor) }

    override fun setTextSize(textSize: TextSize) = updateDraft { draft -> draft.copy(textSize = textSize) }

    override fun setFont(fontId: FontId) = updateDraft { draft -> draft.copy(fontId = fontId) }

    override fun setTwoFontMode(enabled: Boolean) = updateDraft { draft -> draft.copy(twoFontMode = enabled) }

    override fun setDecorativeFont(fontId: FontId) = updateDraft { draft -> draft.copy(decorativeFontId = fontId) }

    override fun setIconSize(iconSize: IconSize) = updateDraft { draft -> draft.copy(iconSize = iconSize) }

    override fun setHideStatusBar(hideStatusBar: Boolean) = updateDraft { draft -> draft.copy(hideStatusBar = hideStatusBar) }

    override fun setDimLevel(dimLevel: DimLevel) = updateDraft { draft -> draft.copy(dimLevel = dimLevel) }

    override fun setIconPack(iconPack: IconPack) = updateDraft { draft ->
        draft.copy(iconPack = (iconPack as? IconPack.CustomIconPack)?.packageName)
    }

    override fun setIconShape(iconShape: IconShape) = updateDraft { draft -> draft.copy(iconShape = iconShape) }

    override fun setReshapeOldIcons(enabled: Boolean) = updateDraft { draft -> draft.copy(reshapeOldIcons = enabled) }

    override fun setIconStyle(iconStyle: IconStyle) = updateDraft { draft -> draft.copy(iconStyle = iconStyle) }

    override fun setDotColor(dotColor: DotColor) = updateDraft { draft -> draft.copy(dotColor = dotColor) }

    override fun setAutoFill(enabled: Boolean) = updateDraft { draft -> draft.copy(autoFill = enabled) }

    override fun setClockVisible(visible: Boolean) = updateDraft { draft -> draft.withClockVisible(visible = visible) }

    override fun setDateVisible(visible: Boolean) = updateDraft { draft -> draft.withDateVisible(visible = visible) }

    override fun setClockStyle(clockStyle: ClockStyle) = updateDraft { draft -> draft.withClockStyle(style = clockStyle) }

    override fun setTimeFormat(timeFormat: TimeFormat) = updateDraft { draft -> draft.copy(timeFormat = timeFormat) }

    override fun setShowAmPm(showAmPm: Boolean) = updateDraft { draft -> draft.copy(showAmPm = showAmPm) }

    override fun setDateFormat(dateFormat: DateFormatPreset) = updateDraft { draft -> draft.copy(dateFormat = dateFormat) }

    override fun setAlignment(alignment: HeaderAlignment) = updateDraft { draft -> draft.copy(alignment = alignment) }

    override fun setHeaderSize(headerSize: HeaderSize) = updateDraft { draft -> draft.copy(headerSize = headerSize) }

    override fun setBatteryVisibility(visibility: BatteryVisibility) = updateDraft { draft ->
        draft.withBatteryVisibility(visibility = visibility)
    }

    override fun importFont(uri: Uri) {
        viewModelScope.launchLogged(message = "Failed to import a font") {
            fontImportFailure.importFont(importer = importedFontImporter, uri = uri)
        }
    }

    /** Imports the wallpaper image at [uri] into a draft file, replacing the draft's wallpaper when it succeeds. */
    fun importWallpaper(uri: Uri) {
        if (savingState.value || isDraftClosed) return
        wallpaperImportFailure.value = null
        cancelWallpaperPick()
        wallpaperImportJob = viewModelScope.launchLogged(message = "Failed to import a wallpaper") {
            if (draftState.value == null) return@launchLogged
            when (val result: WallpaperImportResult = wallpaperStore.importPickedImage(uri = uri)) {
                is WallpaperImportResult.Rejected -> wallpaperImportFailure.value = result.failure
                is WallpaperImportResult.Imported -> replaceWallpaper { ThemeWallpaper.Draft(fileName = result.fileName) }
            }
        }
    }

    /** Removes the draft's wallpaper, deleting its draft file when it was not already saved. */
    fun removeWallpaper() {
        if (savingState.value) return
        cancelWallpaperPick()
        replaceWallpaper { null }
    }

    /** Abandons the draft: deletes its picked but unsaved wallpaper file and restores its saved wallpaper reference. */
    fun discardDraft() {
        if (savingState.value) return
        hasDiscarded = true
        cancelWallpaperPick()
        replaceWallpaper { state: ThemeEditorDraft -> state.baselineWallpaper }
    }

    /** Gives the draft the wallpaper [selectWallpaper] returns, deleting the file of one it had not saved. */
    private fun replaceWallpaper(selectWallpaper: (ThemeEditorDraft) -> ThemeWallpaper?) {
        val state: ThemeEditorDraft = draftState.value ?: return
        wallpaperStore.deleteUnsavedWallpaper(wallpaper = state.wallpaper)
        wallpaperImportFailure.value = null
        saveFailure.value = null
        storeDraftState(state.copy(wallpaper = selectWallpaper(state)))
    }

    /** Saves the draft as a new Theme named [name] and announces the save. */
    fun saveNewTheme(name: String) {
        val state: ThemeEditorDraft = draftState.value ?: return
        executeSave(state = state, action = {
            themeRepository.saveTheme(
                name = name,
                snapshot = state.draft,
                wallpaperSource = state.wallpaper?.let(::wallpaperFileOrThrow)
            )
            true
        })
    }

    /** Updates the edited Theme's saved snapshot with the draft and announces the save. */
    fun saveEditedTheme() {
        val state: ThemeEditorDraft = draftState.value ?: return
        val mode: ThemeEditorMode.Edit = state.mode as? ThemeEditorMode.Edit ?: return
        executeSave(state = state, action = {
            themeRepository.updateTheme(
                themeId = mode.themeId,
                snapshot = state.draft,
                wallpaper = wallpaperChange(state = state)
            )
        })
    }

    private fun wallpaperChange(state: ThemeEditorDraft): ThemeWallpaperChange {
        if (state.wallpaper == state.baselineWallpaper) return ThemeWallpaperChange.Keep
        val wallpaper: ThemeWallpaper = state.wallpaper ?: return ThemeWallpaperChange.Remove
        return ThemeWallpaperChange.New(source = wallpaperFileOrThrow(wallpaper = wallpaper))
    }

    private fun wallpaperFileOrThrow(wallpaper: ThemeWallpaper): File =
        wallpaperStore.file(wallpaper = wallpaper) ?: throw ThemeWallpaperException("Could not read the Theme wallpaper")

    private fun cancelWallpaperPick() {
        wallpaperImportJob?.cancel()
        wallpaperImportJob = null
    }

    private fun executeSave(state: ThemeEditorDraft, action: suspend () -> Boolean) {
        if (savingState.value || hasSaved) return
        cancelWallpaperPick()
        savingState.value = true
        saveFailure.value = null
        viewModelScope.launch {
            withContext(NonCancellable) { saveDraft(state = state, action = action) }
            if (hasSaved) eventChannel.send(ThemeEditorEvent.Saved)
        }
    }

    /**
     * Runs [action], which returns whether it saved, to its end even when the editor is cleared
     * meanwhile, keeping the draft when it then fails.
     */
    private suspend fun saveDraft(state: ThemeEditorDraft, action: suspend () -> Boolean) {
        try {
            if (action()) {
                hasSaved = true
                wallpaperStore.deleteUnsavedWallpaper(wallpaper = state.wallpaper)
            } else {
                reportGeneralSaveFailure()
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: ThemeWallpaperException) {
            Timber.w("Could not save the Theme wallpaper")
            saveFailure.value = ThemeEditorSaveFailure.WALLPAPER
        } catch (_: Exception) {
            reportGeneralSaveFailure()
        } finally {
            savingState.value = false
            if (isCleared) keepUnsavedDraft()
        }
    }

    private fun reportGeneralSaveFailure() {
        Timber.w("Could not save the Theme")
        saveFailure.value = ThemeEditorSaveFailure.GENERAL
    }

    private fun encodeWallpaper(wallpaper: ThemeWallpaper?): String? = when (wallpaper) {
        null -> null
        is ThemeWallpaper.Stored -> WALLPAPER_STORED_PREFIX + wallpaper.fileName
        is ThemeWallpaper.Draft -> WALLPAPER_DRAFT_PREFIX + wallpaper.fileName
    }

    private fun decodeWallpaper(encoded: String?): ThemeWallpaper? = when {
        encoded == null -> null

        encoded.startsWith(WALLPAPER_STORED_PREFIX) -> ThemeWallpaper.Stored(fileName = encoded.removePrefix(WALLPAPER_STORED_PREFIX))

        encoded.startsWith(WALLPAPER_DRAFT_PREFIX) -> ThemeWallpaper.Draft(fileName = encoded.removePrefix(WALLPAPER_DRAFT_PREFIX))

        else -> {
            Timber.w("Could not read a saved Theme editor wallpaper reference")
            null
        }
    }
}
