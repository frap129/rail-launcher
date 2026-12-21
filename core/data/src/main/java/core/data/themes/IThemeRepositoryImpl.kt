package core.data.themes

import core.data.appearance.FontId
import core.data.appearance.isImportedFont
import core.data.fonts.IImportedFontStore
import core.data.fonts.ImportedFont
import core.data.fonts.importedFontIds
import core.data.fonts.isFontFile
import core.data.icons.IIconRepository
import core.data.icons.model.IconPack
import core.data.room.dao.AppearanceSettingsDao
import core.data.room.dao.HeaderSettingsDao
import core.data.room.dao.SettingsDao
import core.data.room.dao.ThemeDao
import core.util.MAX_LAUNCHABLE_NAME_LENGTH
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import timber.log.Timber

private data class StoredThemes(val records: List<ThemeRecord>, val liveLook: ThemeSnapshot)

private data class AvailableLook(val installedIconPackPackages: Set<String>, val importedFontIds: Set<FontId>, val liveLook: ThemeSnapshot)

class IThemeRepositoryImpl(
    private val themeDao: ThemeDao,
    private val appearanceSettingsDao: AppearanceSettingsDao,
    private val settingsDao: SettingsDao,
    private val headerSettingsDao: HeaderSettingsDao,
    private val iconRepository: IIconRepository,
    private val importedFontStore: IImportedFontStore
) : IThemeRepository {
    override val themes: Flow<List<Theme>> = combine(
        themeDao.observeThemeAndLookChanges().map { themeDao.inTransaction { readStoredThemes() } },
        iconRepository.iconPacks,
        importedFontStore.importedFonts
    ) { stored: StoredThemes, _: Set<IconPack>, importedFonts: List<ImportedFont>? ->
        val installedIconPackPackages: Set<String>? = readInstalledIconPackPackages()
        val availableLook: AvailableLook? = if (installedIconPackPackages == null || importedFonts == null) {
            null
        } else {
            val importedFontIds: Set<FontId> = importedFonts.importedFontIds()
            AvailableLook(
                installedIconPackPackages = installedIconPackPackages,
                importedFontIds = importedFontIds,
                liveLook = stored.liveLook.withValidHeaderLayout().resolved(
                    installedIconPackPackages = installedIconPackPackages,
                    availableImportedFontIds = importedFontIds
                )
            )
        }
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
                        isCurrent = availableLook != null &&
                            snapshot.resolved(
                                installedIconPackPackages = availableLook.installedIconPackPackages,
                                availableImportedFontIds = availableLook.importedFontIds
                            ) == availableLook.liveLook
                    )
                }
            }
            .sortedWith(compareByDescending { theme -> theme.isCurrent })
    }

    override suspend fun saveTheme(name: String) {
        val resolvedName: String = normalizedThemeName(name = name) ?: return
        themeDao.inTransaction {
            val snapshot: ThemeSnapshot = themeDao.readLiveSnapshot().withValidHeaderLayout()
            themeDao.insert(record = ThemeRecord(name = resolvedName, snapshot = snapshot.toJson()))
        }
    }

    override suspend fun renameTheme(theme: Theme, name: String) {
        val resolvedName: String = normalizedThemeName(name = name) ?: return
        themeDao.rename(id = theme.id, name = resolvedName)
    }

    override suspend fun duplicateTheme(theme: Theme, formatDuplicateName: ThemeDuplicateNameFormatter) {
        themeDao.inTransaction {
            val records: List<ThemeRecord> = themeDao.getAll()
            val source: ThemeRecord? = records.firstOrNull { record -> record.id == theme.id }
            if (source == null) {
                Timber.w("Could not find the Theme %d to duplicate", theme.id)
                return@inTransaction
            }
            val existingNames: Set<String> = records.mapTo(mutableSetOf()) { record -> record.name }
            val duplicateName: String? = uniqueDuplicateThemeName(
                sourceName = source.name,
                existingNames = existingNames,
                formatDuplicateName = formatDuplicateName
            )
            if (duplicateName == null) {
                Timber.w("Could not name a duplicate of the Theme %d", source.id)
                return@inTransaction
            }
            themeDao.insert(record = ThemeRecord(name = duplicateName, snapshot = source.snapshot))
        }
    }

    override suspend fun deleteTheme(theme: Theme) {
        themeDao.delete(id = theme.id)
    }

    override suspend fun applyTheme(theme: Theme): ThemeSnapshot {
        val installedIconPackPackages: Set<String>? = readInstalledIconPackPackages()
        val importedFontIds: Set<FontId> = listOfNotNull(theme.snapshot.fontId, theme.snapshot.decorativeFontId)
            .filter(::isImportedFont)
            .distinct()
            .filterTo(mutableSetOf()) { fontId ->
                val file: File? = importedFontStore.fontFile(fontId = fontId)
                file != null && isFontFile(file = file)
            }
        val resolvedSnapshot: ThemeSnapshot = theme.snapshot.withValidHeaderLayout().resolved(
            installedIconPackPackages = installedIconPackPackages,
            availableImportedFontIds = importedFontIds
        )
        return themeDao.inTransaction {
            val previousLook: ThemeSnapshot = themeDao.readLiveSnapshot()
            writeSnapshot(snapshot = resolvedSnapshot)
            previousLook
        }
    }

    override suspend fun undoApply(previousLook: ThemeSnapshot) {
        themeDao.inTransaction {
            writeSnapshot(snapshot = previousLook)
        }
    }

    private suspend fun readStoredThemes(): StoredThemes = StoredThemes(
        records = themeDao.getAll(),
        liveLook = themeDao.readLiveSnapshot()
    )

    private suspend fun writeSnapshot(snapshot: ThemeSnapshot) {
        appearanceSettingsDao.upsert(row = snapshot.toAppearanceSettings())
        settingsDao.update { settings -> settings.withThemeSnapshot(snapshot = snapshot) }
        headerSettingsDao.update { header -> header.withThemeSnapshot(snapshot = snapshot) }
    }

    private fun Set<IconPack>.installedIconPackPackages(): Set<String> =
        filterIsInstance<IconPack.CustomIconPack>().mapTo(mutableSetOf()) { pack -> pack.packageName }

    private suspend fun readInstalledIconPackPackages(): Set<String>? = try {
        iconRepository.getInstalledIconPacks().installedIconPackPackages()
    } catch (exception: CancellationException) {
        throw exception
    } catch (exception: Exception) {
        Timber.w(exception, "Could not read the installed Icon packs")
        null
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
