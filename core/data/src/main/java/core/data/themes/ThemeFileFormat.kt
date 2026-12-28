package core.data.themes

import core.data.appearance.FontId
import core.data.files.ZIP_DOCUMENT_MIME_TYPES
import core.data.files.ZIP_MIME_TYPE
import core.data.wallpapers.WALLPAPER_FILE_NAME
import java.time.LocalDate
import java.time.Month
import java.time.ZoneId

/** Where a `.rlt` Theme file stores its parts and how the system identifies it. */
object ThemeFileFormat {
    /** The file extension Rail writes a Theme file with. */
    const val FILE_EXTENSION: String = ".rlt"

    /** The MIME type Rail shares a Theme file with. */
    const val MIME_TYPE: String = ZIP_MIME_TYPE

    /**
     * The MIME types the document picker offers. Android registers no `.rlt` MIME type, so a
     * provider may report one as [MIME_TYPE] or as the generic `application/octet-stream`.
     */
    val MIME_TYPES: List<String> = ZIP_DOCUMENT_MIME_TYPES

    /** The largest Theme file Rail writes or reads, in bytes. */
    const val MAX_FILE_SIZE_BYTES: Long = 20L * 1024L * 1024L

    /** The most entries Rail reads from a Theme file. */
    internal const val MAX_ENTRY_COUNT: Int = 64

    /** The most uncompressed bytes one Theme file entry may hold. */
    internal const val MAX_ENTRY_SIZE_BYTES: Long = MAX_FILE_SIZE_BYTES

    /** The most uncompressed bytes Rail reads from a Theme file's entries. */
    internal const val MAX_TOTAL_SIZE_BYTES: Long = 64L * 1024L * 1024L

    /** The longest Font id a Theme file may name. */
    internal const val MAX_FONT_ID_LENGTH: Int = 255

    /** The longest Icon pack package name a Theme file may name. */
    internal const val MAX_ICON_PACK_LENGTH: Int = 255

    /** The most fonts each of the Manifest's font lists may name, as many as a Theme file may hold entries. */
    internal const val MAX_LISTED_FONT_COUNT: Int = MAX_ENTRY_COUNT

    /** Bump when the Theme file layout or its Manifest changes in a way an older Rail cannot read. */
    internal const val CURRENT_FORMAT_VERSION: Int = 1

    internal const val ASSETS_ENTRY: String = "assets/"
    internal const val FONTS_ENTRY: String = "assets/fonts/"
    internal const val WALLPAPER_ENTRY: String = ASSETS_ENTRY + WALLPAPER_FILE_NAME

    internal const val KEY_FORMAT_VERSION: String = "format_version"
    internal const val KEY_CREATED_AT: String = "created_at"
    internal const val KEY_NAME: String = "name"
    internal const val KEY_THEME: String = "theme"
    internal const val KEY_FONTS: String = "fonts"
    internal const val KEY_OMITTED_FONTS: String = "omitted_fonts"
    internal const val KEY_WALLPAPER: String = "wallpaper"
    internal const val KEY_OMITTED_WALLPAPER: String = "omitted_wallpaper"
    internal const val KEY_ID: String = "id"
    internal const val KEY_ENTRY: String = "entry"

    /** The entry that carries [fontId] under the Theme file's fonts folder. */
    internal fun fontEntryName(fontId: FontId): String = FONTS_ENTRY + fontId.value

    /**
     * The fixed local date of every Theme file entry, safely after the zip DOS floor. Converting it
     * through the default zone makes java.util.zip store the same DOS date and time bytes everywhere.
     */
    internal fun fixedZipEntryTimeMillis(): Long = FIXED_ZIP_ENTRY_DATE.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private const val FIXED_ZIP_ENTRY_YEAR: Int = 1980
    private const val FIXED_ZIP_ENTRY_DAY_OF_MONTH: Int = 1
    private val FIXED_ZIP_ENTRY_DATE: LocalDate =
        LocalDate.of(FIXED_ZIP_ENTRY_YEAR, Month.FEBRUARY, FIXED_ZIP_ENTRY_DAY_OF_MONTH)
}
