package core.data.themes

import core.data.appearance.FontId
import core.data.fonts.ImportedFont
import core.data.fonts.importedFontIds
import core.data.icons.IIconRepository
import core.data.icons.readInstalledIconPackPackages

internal data class AvailableThemeLook(
    val installedIconPackPackages: Set<String>,
    val availableImportedFontIds: Set<FontId>,
    val liveLook: ThemeSnapshot
)

internal suspend fun availableThemeLook(
    liveLook: ThemeSnapshot,
    iconRepository: IIconRepository,
    importedFonts: List<ImportedFont>?
): AvailableThemeLook? {
    val installedIconPackPackages: Set<String> = iconRepository.readInstalledIconPackPackages() ?: return null
    val storedImportedFonts: List<ImportedFont> = importedFonts ?: return null
    val availableImportedFontIds: Set<FontId> = storedImportedFonts.importedFontIds()
    return AvailableThemeLook(
        installedIconPackPackages = installedIconPackPackages,
        availableImportedFontIds = availableImportedFontIds,
        liveLook = liveLook.withValidHeaderLayout().resolved(
            installedIconPackPackages = installedIconPackPackages,
            availableImportedFontIds = availableImportedFontIds
        )
    )
}

internal fun ThemeSnapshot.matchesThemeLook(availableLook: AvailableThemeLook?): Boolean = availableLook != null &&
    resolved(
        installedIconPackPackages = availableLook.installedIconPackPackages,
        availableImportedFontIds = availableLook.availableImportedFontIds
    ) == availableLook.liveLook
