package core.data.themes

import core.data.appearance.FontId
import core.data.files.isSafeEntryName
import core.data.fonts.ImportedFontFileName
import core.util.MAX_LAUNCHABLE_NAME_LENGTH
import core.util.takeWithinLength
import org.json.JSONArray
import org.json.JSONObject

private val PACKAGE_NAME: Regex = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")

internal data class FileFontReference(val fileFontId: String, val entryName: String)

internal data class OmittedFileFont(val fileFontId: String, val displayName: String)

internal data class ParsedThemeManifest(
    val name: String,
    val snapshot: ThemeSnapshot,
    val fontReferences: List<FileFontReference>,
    val omittedFonts: List<OmittedFileFont>,
    val wallpaperEntryName: String?,
    val hasOmittedWallpaper: Boolean
)

internal sealed interface ManifestParseResult {
    data class Parsed(val manifest: ParsedThemeManifest) : ManifestParseResult

    data class Rejected(val rejection: ThemeImportRejection) : ManifestParseResult
}

internal fun parseThemeFileManifest(json: String): ManifestParseResult {
    val data: JSONObject? = runCatching { JSONObject(json) }.getOrNull()
    val formatVersion: Long? = data?.let { parseFormatVersion(value = data.opt(ThemeFileFormat.KEY_FORMAT_VERSION)) }
    val currentFormatVersion: Long = ThemeFileFormat.CURRENT_FORMAT_VERSION.toLong()
    return when {
        data == null || formatVersion == null -> ManifestParseResult.Rejected(rejection = ThemeImportRejection.MALFORMED_MANIFEST)

        formatVersion > currentFormatVersion -> ManifestParseResult.Rejected(rejection = ThemeImportRejection.MADE_BY_NEWER_RAIL)

        formatVersion != currentFormatVersion -> ManifestParseResult.Rejected(rejection = ThemeImportRejection.UNSUPPORTED_VERSION)

        else -> parseManifestContent(data = data)
            ?.let { manifest: ParsedThemeManifest -> ManifestParseResult.Parsed(manifest = manifest) }
            ?: ManifestParseResult.Rejected(rejection = ThemeImportRejection.MALFORMED_MANIFEST)
    }
}

/** Reads a Manifest of the current format version, or returns null when any part of it is malformed. */
private fun parseManifestContent(data: JSONObject): ParsedThemeManifest? {
    val name: String = (data.opt(ThemeFileFormat.KEY_NAME) as? String)?.let(::sanitizeThemeName) ?: return null
    val snapshot: ThemeSnapshot = data.optJSONObject(ThemeFileFormat.KEY_THEME)
        ?.let { themeObject: JSONObject -> parseThemeSnapshot(data = themeObject) }
        ?.takeIf { parsed: ThemeSnapshot -> parsed.hasSafeIdentifiers() }
        ?: return null
    val fontReferences: List<FileFontReference> = parseFontReferences(data = data) ?: return null
    val omittedFonts: List<OmittedFileFont> = parseOmittedFonts(data = data) ?: return null
    val referencedFontIds: Set<String> = fontReferences.mapTo(mutableSetOf()) { reference -> reference.fileFontId }
    if (omittedFonts.any { font -> font.fileFontId in referencedFontIds }) return null
    val wallpaperEntryName: String? = when (val reference: WallpaperReferenceParse = parseWallpaperReference(data = data)) {
        WallpaperReferenceParse.Absent -> null
        WallpaperReferenceParse.Malformed -> return null
        is WallpaperReferenceParse.Present -> reference.entryName
    }
    val hasOmittedWallpaper: Boolean = parseOmittedWallpaper(data = data) ?: return null
    if (wallpaperEntryName != null && hasOmittedWallpaper) return null
    return ParsedThemeManifest(
        name = name,
        snapshot = snapshot,
        fontReferences = fontReferences,
        omittedFonts = omittedFonts,
        wallpaperEntryName = wallpaperEntryName,
        hasOmittedWallpaper = hasOmittedWallpaper
    )
}

private fun parseFormatVersion(value: Any?): Long? = when (value) {
    is Int -> value.toLong()

    is Long -> value

    is Number -> {
        val asDouble: Double = value.toDouble()
        if (!asDouble.isFinite() || asDouble % 1.0 != 0.0) null else asDouble.toLong()
    }

    else -> null
}

private fun parseFontReferences(data: JSONObject): List<FileFontReference>? =
    parseFontList(data = data, key = ThemeFileFormat.KEY_FONTS) { fileFontId: String, font: JSONObject ->
        (font.opt(ThemeFileFormat.KEY_ENTRY) as? String)
            ?.takeIf { entryName: String -> entryName == ThemeFileFormat.fontEntryName(fontId = FontId(value = fileFontId)) }
            ?.let { entryName: String -> FileFontReference(fileFontId = fileFontId, entryName = entryName) }
    }

private fun parseOmittedFonts(data: JSONObject): List<OmittedFileFont>? =
    parseFontList(data = data, key = ThemeFileFormat.KEY_OMITTED_FONTS) { fileFontId: String, font: JSONObject ->
        parseOmittedFontName(fileFontId = fileFontId, rawName = font.opt(ThemeFileFormat.KEY_NAME))
            ?.let { displayName: String -> OmittedFileFont(fileFontId = fileFontId, displayName = displayName) }
    }

/** The name to show for the omitted font [fileFontId], or null when [rawName] is present but not text. */
private fun parseOmittedFontName(fileFontId: String, rawName: Any?): String? = when (rawName) {
    null, JSONObject.NULL -> importedFontDisplayName(fontId = FontId(value = fileFontId))

    is String -> ImportedFontFileName.sanitize(baseName = rawName).ifEmpty {
        importedFontDisplayName(fontId = FontId(value = fileFontId))
    }

    else -> null
}

/**
 * Reads the font list at [key], empty when absent, with [parseFont] reading each font from its file
 * Font id and object. Returns null when the list is too long, an id is unsafe or repeated, or
 * [parseFont] refuses a font.
 */
private fun <T : Any> parseFontList(data: JSONObject, key: String, parseFont: (String, JSONObject) -> T?): List<T>? {
    if (!data.has(key) || data.isNull(key)) return emptyList()
    val array: JSONArray = data.optJSONArray(key) ?: return null
    if (array.length() > ThemeFileFormat.MAX_LISTED_FONT_COUNT) return null
    val fileFontIds: MutableSet<String> = mutableSetOf()
    val fonts: MutableList<T> = mutableListOf()
    for (index: Int in 0 until array.length()) {
        val font: JSONObject = array.optJSONObject(index) ?: return null
        val fileFontId: String = font.opt(ThemeFileFormat.KEY_ID) as? String ?: return null
        if (!isSafeFileFontId(value = fileFontId) || !fileFontIds.add(fileFontId)) return null
        fonts += parseFont(fileFontId, font) ?: return null
    }
    return fonts
}

private sealed interface WallpaperReferenceParse {
    data object Absent : WallpaperReferenceParse

    data class Present(val entryName: String) : WallpaperReferenceParse

    data object Malformed : WallpaperReferenceParse
}

private fun parseWallpaperReference(data: JSONObject): WallpaperReferenceParse {
    if (!data.has(ThemeFileFormat.KEY_WALLPAPER) || data.isNull(ThemeFileFormat.KEY_WALLPAPER)) return WallpaperReferenceParse.Absent
    val wallpaper: JSONObject = data.optJSONObject(ThemeFileFormat.KEY_WALLPAPER) ?: return WallpaperReferenceParse.Malformed
    val entryName: String = wallpaper.opt(ThemeFileFormat.KEY_ENTRY) as? String ?: return WallpaperReferenceParse.Malformed
    return if (entryName == ThemeFileFormat.WALLPAPER_ENTRY) {
        WallpaperReferenceParse.Present(entryName = entryName)
    } else {
        WallpaperReferenceParse.Malformed
    }
}

private fun parseOmittedWallpaper(data: JSONObject): Boolean? {
    if (!data.has(ThemeFileFormat.KEY_OMITTED_WALLPAPER) || data.isNull(ThemeFileFormat.KEY_OMITTED_WALLPAPER)) return false
    return when (val value: Any? = data.opt(ThemeFileFormat.KEY_OMITTED_WALLPAPER)) {
        is Boolean -> value
        else -> null
    }
}

/** Whether the only free text a snapshot stores, its Font ids and Icon pack, is safe and short enough to store. */
private fun ThemeSnapshot.hasSafeIdentifiers(): Boolean =
    listOfNotNull(fontId, decorativeFontId).all { fontId -> isSafeFileFontId(value = fontId.value) } &&
        (iconPack == null || isPackageName(value = iconPack))

private fun isPackageName(value: String): Boolean = value.length <= ThemeFileFormat.MAX_ICON_PACK_LENGTH && PACKAGE_NAME.matches(value)

private fun isSafeFileFontId(value: String): Boolean = value.length <= ThemeFileFormat.MAX_FONT_ID_LENGTH &&
    '/' !in value &&
    value != "." &&
    value.isSafeEntryName()

/** This Manifest's Theme name with control characters replaced and capped to the Theme name limit. */
private fun sanitizeThemeName(rawName: String): String? {
    val sanitized: String = buildString {
        rawName.forEach { character: Char -> append(if (character.isISOControl()) ' ' else character) }
    }.trim()
    if (sanitized.isEmpty()) return null
    return sanitized.takeWithinLength(MAX_LAUNCHABLE_NAME_LENGTH).trimEnd().ifEmpty { null }
}
