package core.data.fonts

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import core.data.appearance.FontId
import java.io.File
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import timber.log.Timber

private const val MAX_IMPORTED_FONT_BYTES: Long = 50L * 1024 * 1024

/** The name and extension of the font file the user picked. */
private data class PickedFontFile(val name: String, val extension: String)

class IImportedFontImporterImpl(
    private val context: Context,
    private val fontStore: IImportedFontStore,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val maxFontBytes: Long = MAX_IMPORTED_FONT_BYTES
) : IImportedFontImporter {
    override suspend fun importFont(uri: Uri): FontImportResult {
        var fileName: String? = null
        return try {
            withContext(dispatcher) {
                val pickedFont: PickedFontFile = uri.pickedFontFile() ?: return@withContext FontImportResult.NotAFont
                val importedFileName: String =
                    ImportedFontFileName.generate(baseName = pickedFont.name, extension = pickedFont.extension)
                fileName = importedFileName
                when (val writeResult: FontWriteResult = copyFont(uri = uri, fileName = importedFileName)) {
                    FontWriteResult.TooLarge -> {
                        Timber.w("Could not import a font: it is too large")
                        FontImportResult.TooLarge
                    }

                    FontWriteResult.Failed -> {
                        Timber.w("Could not import a font: it could not be read")
                        FontImportResult.NotAFont
                    }

                    is FontWriteResult.Written -> {
                        if (isFontFile(file = writeResult.file)) {
                            FontImportResult.Success(
                                importedFont = ImportedFont(
                                    fontId = FontId(value = importedFileName),
                                    name = pickedFont.name
                                )
                            )
                        } else {
                            fontStore.deleteFont(fontId = FontId(value = importedFileName))
                            Timber.w("Could not import a font: it is not a font Rail can read")
                            FontImportResult.NotAFont
                        }
                    }
                }
            }
        } catch (exception: CancellationException) {
            deleteStoredFontIfAny(importedFileName = fileName)
            throw exception
        } catch (exception: Exception) {
            deleteStoredFontIfAny(importedFileName = fileName)
            Timber.w(exception, "Could not import a font")
            FontImportResult.NotAFont
        }
    }

    private suspend fun deleteStoredFontIfAny(importedFileName: String?) {
        importedFileName ?: return
        withContext(NonCancellable) { fontStore.deleteFont(fontId = FontId(value = importedFileName)) }
    }

    private suspend fun copyFont(uri: Uri, fileName: String): FontWriteResult = try {
        context.contentResolver.openInputStream(uri)?.use { source ->
            fontStore.write(fileName = fileName, source = source, maxBytes = maxFontBytes)
        } ?: FontWriteResult.Failed
    } catch (exception: IOException) {
        Timber.w(exception, "Could not read the picked font file")
        FontWriteResult.Failed
    }

    private fun Uri.pickedFontFile(): PickedFontFile? {
        val pickedName: String = displayName() ?: lastPathSegment ?: run {
            Timber.w("Could not import a font: the picked file has no name")
            return null
        }
        val fileName: String = File(pickedName).name
        val extension: String = fileName
            .substringAfterLast(FONT_FILE_EXTENSION_SEPARATOR, missingDelimiterValue = "")
            .lowercase(Locale.ROOT)
        if (extension !in FONT_FILE_EXTENSIONS) {
            Timber.w("The picked file %s is not a .ttf or .otf font", fileName)
            return null
        }
        return PickedFontFile(
            name = ImportedFontFileName.sanitize(baseName = fileName.substringBeforeLast(FONT_FILE_EXTENSION_SEPARATOR)),
            extension = extension
        )
    }

    private fun Uri.displayName(): String? = runCatching {
        context.contentResolver.query(this, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getString(0) else null
        }
    }.onFailure { exception -> Timber.w(exception, "Could not read the picked font file's name") }
        .getOrNull()
}
