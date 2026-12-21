package core.data.wallpapers

import android.content.Context
import android.net.Uri
import core.data.files.ActiveReadFiles
import core.data.files.CacheFiles
import core.data.files.PRIVATE_FILE_TEMP_SUFFIX
import core.data.files.PrivateAssetDirectory
import core.data.files.TruncatedZipException
import core.data.files.copyToLimited
import core.data.files.readDetached
import core.data.themes.ThemeWallpaper
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber

internal const val THEME_WALLPAPER_DRAFT_DIRECTORY: String = "theme-wallpaper-drafts"

/** Removes every Theme editor draft from the draft cache, as a committed Restore replaces the setup they belonged to. */
internal fun deleteThemeWallpaperDrafts(context: Context) {
    CacheFiles.deleteEntry(
        entry = File(context.cacheDir, THEME_WALLPAPER_DRAFT_DIRECTORY),
        onDeleteFailed = { Timber.w("Could not remove the Theme wallpaper drafts after a Restore") }
    )
}

/** How long a draft file an earlier process picked may sit in the cache before a later pick treats it as abandoned. */
internal const val THEME_WALLPAPER_DRAFT_MAX_AGE_MILLIS: Long = 24L * 60L * 60L * 1000L

private const val PICKED_IMAGE_FILE_PREFIX: String = "source-"

/** Stores Theme wallpapers under [context]'s private wallpapers directory and cache draft directory. */
class IThemeWallpaperStoreImpl(
    private val context: Context,
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val currentTimeMillis: () -> Long = System::currentTimeMillis
) : IThemeWallpaperStore {
    private val storedDirectory: File = PrivateAssetDirectory.WALLPAPERS.liveDirectory(context)
    private val draftDirectory: File = File(context.cacheDir, THEME_WALLPAPER_DRAFT_DIRECTORY)
    private val sourceFiles: ActiveReadFiles = ActiveReadFiles(
        directory = draftDirectory,
        namePrefix = PICKED_IMAGE_FILE_PREFIX,
        onDeleteFailed = ::logWallpaperDeleteFailure
    )

    /** The names of the draft files this process picked or retained and has not deleted, which age cleanup spares. */
    private val liveDraftNames: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val mutex: Mutex = Mutex()

    @Volatile
    private var isDiscarded: Boolean = false

    override suspend fun importPickedImage(uri: Uri): WallpaperImportResult {
        var importedFileName: String? = null
        try {
            return withContext(dispatcher) {
                if (!prepareDraftDirectory()) {
                    return@withContext WallpaperImportResult.Rejected(failure = WallpaperImportFailure.READ_FAILED)
                }
                val copy: PickedImageCopy = scope.readDetached(
                    dispatcher = dispatcher,
                    onUnclaimed = { unclaimed: PickedImageCopy ->
                        if (unclaimed is PickedImageCopy.Copied) sourceFiles.delete(file = unclaimed.sourceFile)
                    }
                ) { copyPickedImage(uri = uri) }
                when (copy) {
                    is PickedImageCopy.Rejected -> WallpaperImportResult.Rejected(failure = copy.failure)

                    is PickedImageCopy.Copied -> try {
                        mutex.withLock { importDraft(sourceFile = copy.sourceFile) }.also { result: WallpaperImportResult ->
                            if (result is WallpaperImportResult.Imported) importedFileName = result.fileName
                        }
                    } finally {
                        sourceFiles.delete(file = copy.sourceFile)
                    }
                }
            }
        } catch (exception: CancellationException) {
            importedFileName?.let { fileName: String ->
                withContext(NonCancellable + dispatcher) { deleteDraft(fileName = fileName) }
            }
            throw exception
        }
    }

    /** Readies the draft directory for a pick, or returns false once a Restore discarded this store. */
    private suspend fun prepareDraftDirectory(): Boolean = mutex.withLock {
        if (isDiscarded) return@withLock false
        deleteStaleDrafts()
        draftDirectory.mkdirs()
        true
    }

    /** Normalizes the copied [sourceFile] into a new draft file, unless a Restore discarded this store during the copy. */
    private fun importDraft(sourceFile: File): WallpaperImportResult {
        if (isDiscarded) return WallpaperImportResult.Rejected(failure = WallpaperImportFailure.READ_FAILED)
        val fileName: String = generateWallpaperFileName()
        val outputFile: File = File(draftDirectory, fileName)
        val failure: WallpaperImportFailure? = try {
            normalizeWallpaperImage(source = sourceFile, target = outputFile, requireJpeg = false)
        } catch (_: Exception) {
            Timber.w("Could not import a Theme wallpaper image")
            WallpaperImportFailure.READ_FAILED
        }
        if (failure == null) {
            liveDraftNames += fileName
            return WallpaperImportResult.Imported(fileName = fileName)
        }
        outputFile.delete()
        return WallpaperImportResult.Rejected(failure = failure)
    }

    override fun file(wallpaper: ThemeWallpaper): File? {
        if (isDiscarded || !isSafeThemeWallpaperFileName(name = wallpaper.fileName)) return null
        val directory: File = when (wallpaper) {
            is ThemeWallpaper.Stored -> storedDirectory
            is ThemeWallpaper.Draft -> draftDirectory
        }
        return File(directory, wallpaper.fileName).takeIf { file: File -> file.isFile }
    }

    override suspend fun usableFile(wallpaper: ThemeWallpaper): File? = withContext(dispatcher) {
        mutex.withLock {
            file(wallpaper = wallpaper)?.takeIf { candidate: File -> isUsableWallpaperFile(file = candidate) }
        }
    }

    override suspend fun persistFile(source: File): ThemeWallpaper.Stored? = withContext(dispatcher) {
        mutex.withLock {
            if (isDiscarded || !isUsableWallpaperFile(file = source)) return@withLock null
            storedDirectory.mkdirs()
            val fileName: String = generateWallpaperFileName()
            val targetFile: File = File(storedDirectory, fileName)
            val tempFile: File = File(storedDirectory, fileName + PRIVATE_FILE_TEMP_SUFFIX)
            try {
                if (!copyBounded(source = source, target = tempFile)) return@withLock null
                if (!tempFile.renameTo(targetFile)) return@withLock null
                ThemeWallpaper.Stored(fileName = fileName)
            } catch (_: Exception) {
                Timber.w("Could not store a Theme wallpaper file")
                null
            } finally {
                tempFile.delete()
            }
        }
    }

    override suspend fun deleteStored(wallpaper: ThemeWallpaper.Stored) {
        withContext(dispatcher) {
            mutex.withLock { file(wallpaper = wallpaper)?.let(::deleteWallpaperFile) }
        }
    }

    override fun retainDraft(fileName: String) {
        liveDraftNames += fileName
    }

    override fun deleteDraft(fileName: String) {
        liveDraftNames -= fileName
        file(wallpaper = ThemeWallpaper.Draft(fileName = fileName))?.let(::deleteWallpaperFile)
    }

    override suspend fun pruneStored(keepFileNames: Set<String>) {
        withContext(dispatcher) {
            mutex.withLock {
                if (isDiscarded) return@withLock
                storedDirectory.listFiles().orEmpty()
                    .filter { file: File -> file.isFile && (file.name !in keepFileNames || file.name.endsWith(PRIVATE_FILE_TEMP_SUFFIX)) }
                    .forEach { file: File -> deleteWallpaperFile(file = file) }
            }
        }
    }

    override suspend fun acquireRestoreLock() {
        mutex.lock()
    }

    override fun releaseRestoreLock(committed: Boolean) {
        try {
            if (committed) {
                isDiscarded = true
                deleteThemeWallpaperDrafts(context = context)
            }
        } finally {
            mutex.unlock()
        }
    }

    private fun deleteStaleDrafts() {
        val staleBefore: Long = currentTimeMillis() - THEME_WALLPAPER_DRAFT_MAX_AGE_MILLIS
        draftDirectory.listFiles().orEmpty()
            .filter { file: File ->
                file.isFile &&
                    file !in sourceFiles &&
                    file.name !in liveDraftNames &&
                    (file.name.endsWith(PRIVATE_FILE_TEMP_SUFFIX) || file.lastModified() < staleBefore)
            }
            .forEach { file: File -> deleteWallpaperFile(file = file) }
    }

    /** Copies the provider's image into a private source file, which the result owns only when it is copied. */
    private fun copyPickedImage(uri: Uri): PickedImageCopy {
        val sourceFile: File = sourceFiles.reserve()
        val failure: WallpaperImportFailure? = try {
            copyUriIntoFile(uri = uri, sourceFile = sourceFile)
        } catch (_: Exception) {
            WallpaperImportFailure.READ_FAILED
        }
        if (failure == null) return PickedImageCopy.Copied(sourceFile = sourceFile)
        Timber.w("Could not copy a Theme wallpaper image")
        sourceFiles.delete(file = sourceFile)
        return PickedImageCopy.Rejected(failure = failure)
    }

    /** Copies [uri] into [sourceFile]; any exception it throws is a failure to read the provider. */
    private fun copyUriIntoFile(uri: Uri, sourceFile: File): WallpaperImportFailure? {
        val input: InputStream = context.contentResolver.openInputStream(uri) ?: return WallpaperImportFailure.READ_FAILED
        return input.use { stream: InputStream -> copyStreamIntoFile(stream = stream, sourceFile = sourceFile) }
    }

    private fun copyStreamIntoFile(stream: InputStream, sourceFile: File): WallpaperImportFailure? = try {
        val copied: Long? = FileOutputStream(sourceFile).use { output: FileOutputStream ->
            stream.copyToLimited(output = output, limit = WALLPAPER_SOURCE_MAX_BYTES)
        }
        if (copied == null) WallpaperImportFailure.TOO_LARGE else null
    } catch (exception: TruncatedZipException) {
        throw exception
    } catch (_: IOException) {
        WallpaperImportFailure.SAVE_FAILED
    }

    private fun copyBounded(source: File, target: File): Boolean = try {
        copyStoredWallpaper(source = source, target = target) != null
    } catch (_: IOException) {
        false
    }
}

private fun deleteWallpaperFile(file: File) = CacheFiles.deleteEntry(entry = file, onDeleteFailed = ::logWallpaperDeleteFailure)

private fun logWallpaperDeleteFailure() = Timber.w("Could not delete a Theme wallpaper file")

/** The outcome of copying a picked image out of its provider. */
private sealed interface PickedImageCopy {
    data class Copied(val sourceFile: File) : PickedImageCopy

    data class Rejected(val failure: WallpaperImportFailure) : PickedImageCopy
}
