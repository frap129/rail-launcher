package core.data.testing

import android.content.Context
import java.io.File

private const val PRIVATE_FONT_DIRECTORY: String = "fonts"

/** The private fonts directory Rail stores Imported fonts in. */
fun privateFontDirectory(context: Context): File = File(context.filesDir, PRIVATE_FONT_DIRECTORY)

/** The files Rail stores in its private fonts directory. */
fun privateFontFiles(context: Context): List<File> = privateFontDirectory(context = context).listFiles()?.toList().orEmpty()

/** The bytes of a real TrueType font the font tests copy. */
val TEST_FONT_BYTES: ByteArray = requireNotNull(object {}.javaClass.getResourceAsStream("/fonts/imported-font.ttf"))
    .use { stream -> stream.readBytes() }

/** Bytes that are not a font. */
val TEST_CORRUPT_FONT_BYTES: ByteArray = "This is not a font".toByteArray()

/** Writes [bytes] as [fileName] in [directory] and returns the file. */
fun createTestFontFile(directory: File, fileName: String = "imported-font.ttf", bytes: ByteArray = TEST_FONT_BYTES): File =
    File(directory, fileName).apply { writeBytes(bytes) }
