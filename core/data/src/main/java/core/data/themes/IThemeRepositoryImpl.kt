package core.data.themes

import core.data.fonts.IImportedFontStore
import core.data.fonts.ImportedFont
import core.data.icons.IIconRepository
import core.data.room.dao.AppearanceSettingsDao
import core.data.room.dao.HeaderSettingsDao
import core.data.room.dao.SettingsDao
import core.data.room.dao.ThemeDao
import core.data.wallpapers.IThemeWallpaperStore
import core.util.MAX_LAUNCHABLE_NAME_LENGTH
import java.io.File
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber

private data class StoredThemes(val records: List<ThemeRecord>, val liveLook: ThemeSnapshot)

class IThemeRepositoryImpl(
    private val themeDao: ThemeDao,
    private val appearanceSettingsDao: AppearanceSettingsDao,
    private val settingsDao: SettingsDao,
    private val headerSettingsDao: HeaderSettingsDao,
    private val iconRepository: IIconRepository,
    private val importedFontStore: IImportedFontStore,
    private val wallpaperStore: IThemeWallpaperStore
) : IThemeRepository {
    /** Serialises Theme row changes and wallpaper file lifetime decisions so cleanup never deletes a referenced file. */
    private val mutationMutex: Mutex = Mutex()

    override val themes: Flow<List<Theme>> = combine(
        themeDao.observeThemeAndLookChanges().map { themeDao.inTransaction { readStoredThemes() } },
        iconRepository.iconPacks,
        importedFontStore.importedFonts
    ) { stored: StoredThemes, _, importedFonts: List<ImportedFont>? ->
        val availableLook: AvailableThemeLook? = availableThemeLook(
            liveLook = stored.liveLook,
            iconRepository = iconRepository,
            importedFonts = importedFonts
        )
        stored.records
            .mapNotNull { record: ThemeRecord ->
                val snapshot: ThemeSnapshot? = parseThemeSnapshot(json = record.snapshot)
                if (snapshot == null) {
                    Timber.w("Could not read the snapshot of the Theme %d", record.id)
                    null
                } else {
                    Theme(
                        id = record.id,
                        name = record.name,
                        snapshot = snapshot,
                        isCurrent = snapshot.matchesThemeLook(availableLook = availableLook),
                        wallpaper = record.wallpaperFileName?.let(ThemeWallpaper::Stored)
                    )
                }
            }
            .sortedWith(compareByDescending { theme -> theme.isCurrent })
    }

    override suspend fun currentLook(): ThemeSnapshot = themeDao.readLiveSnapshot().withValidHeaderLayout()

    override suspend fun saveTheme(name: String) {
        val resolvedName: String = normalizedThemeName(name = name) ?: return
        mutationMutex.withLock {
            themeDao.inTransaction {
                insertTheme(
                    name = resolvedName,
                    snapshot = currentLook(),
                    wallpaperFileName = null
                )
            }
        }
    }

    override suspend fun saveTheme(name: String, snapshot: ThemeSnapshot, wallpaperSource: File?) {
        val resolvedName: String = normalizedThemeName(name = name) ?: return
        val validSnapshot: ThemeSnapshot = snapshot.withValidHeaderLayout()
        mutationMutex.withLock {
            commitWithStoredWallpaper(wallpaperSource = wallpaperSource) { storedWallpaper: ThemeWallpaper.Stored? ->
                insertTheme(name = resolvedName, snapshot = validSnapshot, wallpaperFileName = storedWallpaper?.fileName)
            }
        }
    }

    override suspend fun importTheme(name: String, snapshot: ThemeSnapshot, apply: Boolean, wallpaperSource: File?): ThemeImportSaveResult {
        val resolvedName: String = normalizedThemeName(name = name) ?: return ThemeImportSaveResult.BlankName
        val validSnapshot: ThemeSnapshot = snapshot.withValidHeaderLayout()
        val resolvedSnapshot: ThemeSnapshot = if (apply) {
            resolveThemeSnapshot(snapshot = validSnapshot, iconRepository = iconRepository, importedFontStore = importedFontStore)
        } else {
            validSnapshot
        }
        return mutationMutex.withLock {
            commitWithStoredWallpaper(wallpaperSource = wallpaperSource) { storedWallpaper: ThemeWallpaper.Stored? ->
                themeDao.inTransaction {
                    insertTheme(name = resolvedName, snapshot = validSnapshot, wallpaperFileName = storedWallpaper?.fileName)
                    if (apply) {
                        ThemeImportSaveResult.Applied(
                            previousLook = applySnapshot(snapshot = resolvedSnapshot),
                            wallpaper = storedWallpaper
                        )
                    } else {
                        ThemeImportSaveResult.NotApplied
                    }
                }
            }
        }
    }

    override suspend fun updateTheme(themeId: Long, snapshot: ThemeSnapshot, wallpaper: ThemeWallpaperChange): Boolean =
        mutationMutex.withLock {
            val source: ThemeRecord? = themeDao.getById(id = themeId)
            if (source == null) {
                Timber.w("Could not find the Theme %d to update", themeId)
                return@withLock false
            }
            val oldWallpaperFileName: String? = source.wallpaperFileName
            val wallpaperSource: File? = (wallpaper as? ThemeWallpaperChange.New)?.source
            commitWithStoredWallpaper(wallpaperSource = wallpaperSource) { storedWallpaper: ThemeWallpaper.Stored? ->
                val newWallpaperFileName: String? = when (wallpaper) {
                    ThemeWallpaperChange.Keep -> oldWallpaperFileName
                    ThemeWallpaperChange.Remove -> null
                    is ThemeWallpaperChange.New -> requireNotNull(storedWallpaper).fileName
                }
                themeDao.update(
                    id = themeId,
                    snapshot = snapshot.withValidHeaderLayout().toJson(),
                    wallpaperFileName = newWallpaperFileName
                )
            }
            true
        }

    override suspend fun renameTheme(theme: Theme, name: String) {
        val resolvedName: String = normalizedThemeName(name = name) ?: return
        themeDao.rename(id = theme.id, name = resolvedName)
    }

    override suspend fun duplicateTheme(theme: Theme, formatDuplicateName: ThemeDuplicateNameFormatter) {
        mutationMutex.withLock {
            themeDao.inTransaction {
                val records: List<ThemeRecord> = themeDao.getAll()
                val source: ThemeRecord? = records.firstOrNull { record -> record.id == theme.id }
                if (source == null) {
                    Timber.w("Could not find the Theme %d to duplicate", theme.id)
                    return@inTransaction
                }
                insertDuplicateTheme(
                    records = records,
                    sourceName = source.name,
                    snapshotJson = source.snapshot,
                    wallpaperFileName = source.wallpaperFileName,
                    formatDuplicateName = formatDuplicateName
                )
            }
        }
    }

    override suspend fun duplicateTheme(
        theme: ReadyMadeTheme,
        sourceName: String,
        formatDuplicateName: ThemeDuplicateNameFormatter
    ): Long? = mutationMutex.withLock {
        themeDao.inTransaction {
            val records: List<ThemeRecord> = themeDao.getAll()
            insertDuplicateTheme(
                records = records,
                sourceName = sourceName,
                snapshotJson = theme.snapshot.toJson(),
                wallpaperFileName = null,
                formatDuplicateName = formatDuplicateName
            )
        }
    }

    override suspend fun deleteTheme(theme: Theme) {
        mutationMutex.withLock {
            themeDao.delete(id = theme.id)
            withContext(NonCancellable) { pruneUnreferencedWallpapers() }
        }
    }

    override suspend fun applyTheme(snapshot: ThemeSnapshot): ThemeSnapshot {
        val resolvedSnapshot: ThemeSnapshot = resolveThemeSnapshot(
            snapshot = snapshot.withValidHeaderLayout(),
            iconRepository = iconRepository,
            importedFontStore = importedFontStore
        )
        return themeDao.inTransaction {
            applySnapshot(snapshot = resolvedSnapshot)
        }
    }

    /** Writes [snapshot] to the live rows and returns the look it replaced; call inside a transaction. */
    private suspend fun applySnapshot(snapshot: ThemeSnapshot): ThemeSnapshot {
        val previousLook: ThemeSnapshot = themeDao.readLiveSnapshot()
        writeSnapshot(snapshot = snapshot)
        return previousLook
    }

    override suspend fun undoApply(previousLook: ThemeSnapshot) {
        themeDao.inTransaction {
            writeSnapshot(snapshot = previousLook)
        }
    }

    /**
     * Persists [wallpaperSource], runs [commit] so the row and its new wallpaper commit together
     * without cancellation interrupting the pair, deletes the new file only when [commit] fails,
     * and then prunes unreferenced files without letting a prune failure fail the saved Theme.
     */
    private suspend fun <T> commitWithStoredWallpaper(wallpaperSource: File?, commit: suspend (ThemeWallpaper.Stored?) -> T): T {
        val result: T = withContext(NonCancellable) {
            val storedWallpaper: ThemeWallpaper.Stored? = persistWallpaperOrThrow(source = wallpaperSource)
            try {
                commit(storedWallpaper)
            } catch (throwable: Throwable) {
                deletePersistedWallpaper(wallpaper = storedWallpaper)
                throw throwable
            }
        }
        withContext(NonCancellable) { pruneUnreferencedWallpapers() }
        return result
    }

    private suspend fun persistWallpaperOrThrow(source: File?): ThemeWallpaper.Stored? {
        if (source == null) return null
        return wallpaperStore.persistFile(source = source) ?: throw ThemeWallpaperException()
    }

    private suspend fun deletePersistedWallpaper(wallpaper: ThemeWallpaper.Stored?) {
        if (wallpaper == null) return
        try {
            wallpaperStore.deleteStored(wallpaper = wallpaper)
        } catch (_: Exception) {
            Timber.w("Could not remove a newly stored Theme wallpaper after a failed save")
        }
    }

    private suspend fun pruneUnreferencedWallpapers() {
        try {
            val referencedFileNames: Set<String> = themeDao.getAll().mapNotNullTo(mutableSetOf()) { record: ThemeRecord ->
                record.wallpaperFileName
            }
            wallpaperStore.pruneStored(keepFileNames = referencedFileNames)
        } catch (_: Exception) {
            Timber.w("Could not clean up unreferenced Theme wallpaper files")
        }
    }

    private suspend fun insertTheme(name: String, snapshot: ThemeSnapshot, wallpaperFileName: String?) {
        themeDao.insert(
            record = ThemeRecord(
                name = name,
                snapshot = snapshot.toJson(),
                wallpaperFileName = wallpaperFileName
            )
        )
    }

    private suspend fun readStoredThemes(): StoredThemes = StoredThemes(
        records = themeDao.getAll(),
        liveLook = themeDao.readLiveSnapshot()
    )

    private suspend fun insertDuplicateTheme(
        records: List<ThemeRecord>,
        sourceName: String,
        snapshotJson: String,
        wallpaperFileName: String?,
        formatDuplicateName: ThemeDuplicateNameFormatter
    ): Long? {
        val existingNames: Set<String> = records.mapTo(mutableSetOf()) { record -> record.name }
        val duplicateName: String? = uniqueDuplicateThemeName(
            sourceName = sourceName,
            existingNames = existingNames,
            formatDuplicateName = formatDuplicateName
        )
        if (duplicateName == null) {
            Timber.w("Could not name a duplicate of a Theme")
            return null
        }
        return themeDao.insert(
            record = ThemeRecord(name = duplicateName, snapshot = snapshotJson, wallpaperFileName = wallpaperFileName)
        )
    }

    private suspend fun writeSnapshot(snapshot: ThemeSnapshot) {
        appearanceSettingsDao.upsert(row = snapshot.toAppearanceSettings())
        settingsDao.update { settings -> settings.withThemeSnapshot(snapshot = snapshot) }
        headerSettingsDao.update { header -> header.withThemeSnapshot(snapshot = snapshot) }
    }
}

private fun normalizedThemeName(name: String): String? = name.trim().takeUnless { trimmedName -> trimmedName.isEmpty() }

private fun uniqueDuplicateThemeName(
    sourceName: String,
    existingNames: Set<String>,
    formatDuplicateName: ThemeDuplicateNameFormatter
): String? {
    var copyNumber: Int = FIRST_THEME_COPY_NUMBER
    while (true) {
        val candidate: String = fittedDuplicateThemeName(
            sourceName = sourceName,
            copyNumber = copyNumber,
            formatDuplicateName = formatDuplicateName
        ) ?: return null
        if (candidate !in existingNames) return candidate
        copyNumber++
    }
}

private fun fittedDuplicateThemeName(sourceName: String, copyNumber: Int, formatDuplicateName: ThemeDuplicateNameFormatter): String? {
    var shortenedSourceName: String = sourceName
    while (true) {
        val candidate: String = normalizedThemeName(name = formatDuplicateName(shortenedSourceName, copyNumber)) ?: return null
        if (candidate.length <= MAX_LAUNCHABLE_NAME_LENGTH) return candidate
        if (shortenedSourceName.isEmpty()) return null
        shortenedSourceName = shortenedSourceName.dropLastCodePoint().trimEnd()
    }
}

private fun String.dropLastCodePoint(): String = substring(0, length - Character.charCount(codePointBefore(length)))
