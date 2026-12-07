package core.data.fonts

import android.content.Context
import core.data.appearance.FontId
import core.data.files.PrivateAssetDirectory
import core.data.icons.isSafeFileName
import java.io.File
import java.io.InputStream
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber

internal const val FONT_TEMP_FILE_SUFFIX: String = ".tmp"
private const val FONT_COPY_BUFFER_SIZE: Int = 8 * 1024

class IImportedFontStoreImpl(context: Context, private val dispatcher: CoroutineDispatcher = Dispatchers.IO) : IImportedFontStore {
    private val directory: File = PrivateAssetDirectory.FONTS.liveDirectory(context)
    private val importedFontsState: MutableStateFlow<List<ImportedFont>?> = MutableStateFlow(null)
    override val importedFonts: StateFlow<List<ImportedFont>?> = importedFontsState.asStateFlow()

    /** Serialises the directory changes and the list they publish, so a slower pass cannot publish a stale list. */
    private val directoryMutex: Mutex = Mutex()

    /** Whether this process has removed the temporary files an earlier process left; guarded by [directoryMutex]. */
    private var hasDeletedLeftoverTemporaryFiles: Boolean = false

    override suspend fun refresh() {
        withContext(dispatcher) {
            directoryMutex.withLock {
                deleteLeftoverTemporaryFontFiles()
                refreshState()
            }
        }
    }

    override suspend fun fontFile(fontId: FontId): File? = withContext(dispatcher) {
        if (isSafeFileName(name = fontId.value)) File(directory, fontId.value).takeIf { file -> file.isFile } else null
    }

    override suspend fun write(fileName: String, source: InputStream, maxBytes: Long): FontWriteResult = withContext(dispatcher) {
        if (!isSafeFileName(name = fileName)) return@withContext FontWriteResult.Failed
        directoryMutex.withLock {
            directory.mkdirs()
            deleteLeftoverTemporaryFontFiles()
        }
        val file: File = File(directory, fileName)
        val tempFile: File = File(directory, fileName + FONT_TEMP_FILE_SUFFIX)
        try {
            var written: Long = 0L
            var isTooLarge: Boolean = false
            tempFile.outputStream().use { output ->
                val buffer: ByteArray = ByteArray(FONT_COPY_BUFFER_SIZE)
                while (true) {
                    ensureActive()
                    val read: Int = source.read(buffer)
                    if (read < 0) break
                    ensureActive()
                    written += read
                    if (written > maxBytes) {
                        isTooLarge = true
                        return@use
                    }
                    output.write(buffer, 0, read)
                }
            }
            ensureActive()
            if (isTooLarge) return@withContext FontWriteResult.TooLarge
            directoryMutex.withLock {
                if (!tempFile.renameTo(file)) return@withContext FontWriteResult.Failed
                refreshState()
            }
            FontWriteResult.Written(file = file)
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Timber.w(exception, "Could not store an Imported font file")
            FontWriteResult.Failed
        } finally {
            tempFile.delete()
        }
    }

    override suspend fun deleteFont(fontId: FontId) {
        withContext(dispatcher) {
            if (isSafeFileName(name = fontId.value)) {
                directoryMutex.withLock {
                    File(directory, fontId.value).delete()
                    refreshState()
                }
            }
        }
    }

    /**
     * Removes the temporary files an earlier process left when it stopped mid-import. It runs once,
     * before this process starts its first import, so it never removes an import in progress.
     */
    private fun deleteLeftoverTemporaryFontFiles() {
        if (hasDeletedLeftoverTemporaryFiles) return
        hasDeletedLeftoverTemporaryFiles = true
        directory.listFiles().orEmpty()
            .filter { file -> file.isFile && file.name.endsWith(FONT_TEMP_FILE_SUFFIX) }
            .forEach { file -> file.delete() }
    }

    private fun refreshState() {
        importedFontsState.value = directory
            .listFiles()
            .orEmpty()
            .filter { file -> file.isFile && ImportedFontFileName.matches(fileName = file.name) }
            .mapNotNull { file ->
                if (!isFontFile(file = file)) {
                    Timber.w("The Imported font file %s is not a font Rail can read", file.name)
                    return@mapNotNull null
                }
                ImportedFont(
                    fontId = FontId(value = file.name),
                    name = ImportedFontFileName.displayName(fileName = file.name)
                )
            }
            .sortedWith(compareBy({ font -> font.name.lowercase(Locale.ROOT) }, { font -> font.fontId.value }))
    }
}
