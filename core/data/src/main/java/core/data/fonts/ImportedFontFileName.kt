package core.data.fonts

import core.util.takeWithinLength
import java.util.UUID

private const val MAX_IMPORTED_FONT_NAME_LENGTH: Int = 48
private const val FONT_NAME_SEPARATOR: Char = '_'
internal const val FONT_FILE_EXTENSION_SEPARATOR: Char = '.'
internal const val FONT_TRUETYPE_EXTENSION: String = "ttf"
internal const val FONT_OPENTYPE_EXTENSION: String = "otf"
internal val FONT_FILE_EXTENSIONS: Set<String> = setOf(FONT_TRUETYPE_EXTENSION, FONT_OPENTYPE_EXTENSION)
private val IMPORTED_FONT_FILE_NAME: Regex = Regex(
    "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}(_.+)?" +
        Regex.escape(FONT_FILE_EXTENSION_SEPARATOR.toString()) +
        "(${FONT_FILE_EXTENSIONS.joinToString(separator = "|") { extension -> Regex.escape(extension) }})"
)
private val UNSAFE_FONT_NAME_CHARACTERS: Regex = Regex("""[/\\\u0000-\u001F\u007F]""")

/** The file names Rail generates for Imported fonts: a generated id and the picked name, ending in .ttf or .otf. */
internal object ImportedFontFileName {
    /** A new file name for the picked [baseName] with [extension]. */
    fun generate(baseName: String, extension: String): String {
        val generatedName: String = UUID.randomUUID().toString()
        return if (baseName.isEmpty()) {
            "$generatedName$FONT_FILE_EXTENSION_SEPARATOR$extension"
        } else {
            "$generatedName$FONT_NAME_SEPARATOR$baseName$FONT_FILE_EXTENSION_SEPARATOR$extension"
        }
    }

    /** Whether [fileName] is an Imported font file name Rail generated. */
    fun matches(fileName: String): Boolean = IMPORTED_FONT_FILE_NAME.matches(fileName)

    /** The name stored in [fileName], or an empty string when the picked file carried none. */
    fun displayName(fileName: String): String = fileName
        .substringAfter(FONT_NAME_SEPARATOR, missingDelimiterValue = "")
        .substringBeforeLast(FONT_FILE_EXTENSION_SEPARATOR)

    /** [baseName] with every path separator and control character replaced, short enough for a file name. */
    fun sanitize(baseName: String): String = baseName
        .replace(UNSAFE_FONT_NAME_CHARACTERS, "_")
        .trim { character -> character == ' ' || character == FONT_FILE_EXTENSION_SEPARATOR }
        .takeWithinLength(MAX_IMPORTED_FONT_NAME_LENGTH)
}
