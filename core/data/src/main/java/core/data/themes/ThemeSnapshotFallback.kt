package core.data.themes

import core.data.appearance.FontId
import core.data.appearance.canDrawFont

/**
 * This snapshot with an Icon pack that is not installed replaced by the System pack and a Font
 * that cannot be drawn replaced by the system font. Null [installedIconPackPackages] means the
 * installed Icon packs are unknown and keeps the Icon pack.
 */
internal fun ThemeSnapshot.resolved(installedIconPackPackages: Set<String>?, availableImportedFontIds: Set<FontId>): ThemeSnapshot = copy(
    iconPack = iconPack?.takeIf { packageName -> installedIconPackPackages == null || packageName in installedIconPackPackages },
    fontId = fontId.resolvedFont(availableImportedFontIds = availableImportedFontIds),
    decorativeFontId = decorativeFontId?.resolvedFont(availableImportedFontIds = availableImportedFontIds)
)

private fun FontId.resolvedFont(availableImportedFontIds: Set<FontId>): FontId =
    if (canDrawFont(fontId = this, importedFontIds = availableImportedFontIds)) this else FontId.SYSTEM
