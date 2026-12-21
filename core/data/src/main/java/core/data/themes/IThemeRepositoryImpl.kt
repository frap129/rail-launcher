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
        themeDao.inTransaction {
            val snapshot: ThemeSnapshot = themeDao.readLiveSnapshot().withValidHeaderLayout()
            themeDao.insert(record = ThemeRecord(name = name, snapshot = snapshot.toJson()))
        }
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
