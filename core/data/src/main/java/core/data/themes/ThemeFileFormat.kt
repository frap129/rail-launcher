package core.data.themes

import core.data.appearance.FontId
import java.time.LocalDate
import java.time.Month
import java.time.ZoneId

/** Where a `.rlt` Theme file stores its parts and how the system identifies it. */
object ThemeFileFormat {
    /** The file extension Rail writes a Theme file with. */
    const val FILE_EXTENSION: String = ".rlt"

    /** The MIME type Rail writes a Theme file with. */
    const val MIME_TYPE: String = "application/zip"

    /** The largest Theme file Rail writes, in bytes. */
    const val MAX_FILE_SIZE_BYTES: Long = 20L * 1024L * 1024L

    /** Bump when the Theme file layout or its Manifest changes in a way an older Rail cannot read. */
    internal const val CURRENT_FORMAT_VERSION: Int = 1

    internal const val MANIFEST_ENTRY: String = "manifest.json"
    internal const val ASSETS_ENTRY: String = "assets/"
    internal const val FONTS_ENTRY: String = "assets/fonts/"

    internal const val KEY_FORMAT_VERSION: String = "format_version"
    internal const val KEY_CREATED_AT: String = "created_at"
    internal const val KEY_NAME: String = "name"
    internal const val KEY_THEME: String = "theme"
    internal const val KEY_FONTS: String = "fonts"
    internal const val KEY_OMITTED_FONTS: String = "omitted_fonts"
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
