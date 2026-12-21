package core.data.themes

import android.content.Context
import android.net.Uri
import core.data.appearance.FontId
import core.data.files.TruncatedZipException
import core.data.files.ZipArchive
import core.data.files.ZipArchiveReader
import core.data.files.ZipEntryLimits
import core.data.files.ZipFormat
import core.data.files.ZipOpenResult
import core.data.files.ZipReadLog
import core.data.files.ZipRejection
import core.data.files.readDetached
import core.data.fonts.FontWriteResult
import core.data.fonts.IImportedFontStore
import core.data.icons.IIconRepository
import core.data.icons.readInstalledIconPackPackages
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.UUID
import java.util.concurrent.locks.ReentrantLock
import java.util.zip.ZipEntry
import kotlin.concurrent.withLock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber

internal const val THEME_READ_FILE_PREFIX: String = "rail-theme-read-"
internal const val THEME_IMPORT_STAGING_PREFIX: String = "rail-theme-import-"

/** Reads, validates, previews and imports `.rlt` Theme files without trusting any part of them. */
class IThemeImportRepositoryImpl(
    private val context: Context,
    private val themeRepository: IThemeRepository,
    private val importedFontStore: IImportedFontStore,
    private val iconRepository: IIconRepository,
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val maxFileSizeBytes: Long = ThemeFileFormat.MAX_FILE_SIZE_BYTES,
    private val maxEntryCount: Int = ThemeFileFormat.MAX_ENTRY_COUNT,
    private val maxEntrySizeBytes: Long = ThemeFileFormat.MAX_ENTRY_SIZE_BYTES,
    private val maxTotalSizeBytes: Long = ThemeFileFormat.MAX_TOTAL_SIZE_BYTES,
    private val maxManifestSizeBytes: Long = ZipFormat.MAX_MANIFEST_SIZE_BYTES
) : IThemeImportRepository {
    private val archiveReader: ZipArchiveReader = ZipArchiveReader(
        context = context,
        readFilePrefix = THEME_READ_FILE_PREFIX,
        maxFileSizeBytes = maxFileSizeBytes,
        maxEntryCount = maxEntryCount,
        log = ZipReadLog(formatName = "Theme", includesCause = false)
    )
    private val operationMutex: Mutex = Mutex()
    private val sessionLock: ReentrantLock = ReentrantLock()
    private var storedPreview: StoredPreview? = null
    private var previewGeneration: Long = 0L

    override suspend fun previewTheme(uri: Uri): ThemeImportPreviewResult {
        val callingJob: Job? = currentCoroutineContext()[Job]
        val request: PreviewRequest = sessionLock.withLock {
            previewGeneration++
            PreviewRequest(generation = previewGeneration, job = callingJob)
        }
        return try {
            withContext(dispatcher) {
                if (!prepareForPreview(request = request)) {
                    return@withContext ThemeImportPreviewResult.Rejected(rejection = ThemeImportRejection.READ_FAILED)
                }
                val pickedFile: PickedThemeFile = scope.readDetached(
                    dispatcher = dispatcher,
                    onUnclaimed = { unclaimed: PickedThemeFile ->
                        if (unclaimed is PickedThemeFile.Opened) unclaimed.archive.close()
                    }
                ) { openPickedTheme(uri = uri) }
                when (pickedFile) {
                    is PickedThemeFile.Rejected -> ThemeImportPreviewResult.Rejected(rejection = pickedFile.rejection)

                    is PickedThemeFile.Opened -> pickedFile.archive.use { archive: ZipArchive ->
                        operationMutex.withLock { previewArchive(request = request, archive = archive) }
                    }
                }
            }
        } catch (exception: CancellationException) {
            discardStoredPreviewFor(request = request)
            throw exception
        }
    }

    override suspend fun importPreviewedTheme(apply: Boolean): ThemeImportCommitResult = operationMutex.withLock {
        val current: ImportSession = sessionLock.withLock { storedPreview?.session }
            ?: return@withLock ThemeImportCommitResult.Failed
        val writtenFontIds: MutableList<FontId> = mutableListOf()
        var committed: ThemeImportCommitResult.Imported? = null
        try {
            withContext(dispatcher) {
                current.fontsToWrite.forEach { font: ThemeImportFont ->
                    writtenFontIds += font.fontId
                    val result: FontWriteResult = font.stagedFile.inputStream().use { input ->
                        importedFontStore.write(fileName = font.fontId.value, source = input, maxBytes = maxEntrySizeBytes)
                    }
                    if (result !is FontWriteResult.Written) throw IOException("Could not store an Imported font")
                }
                withContext(NonCancellable) {
                    committed = commitImportedTheme(current = current, apply = apply)
                }
            }
            committed ?: ThemeImportCommitResult.Failed
        } catch (exception: CancellationException) {
            if (committed == null) withContext(NonCancellable + dispatcher) { rollbackFonts(fontIds = writtenFontIds) }
            throw exception
        } catch (_: Exception) {
            if (committed == null) withContext(NonCancellable + dispatcher) { rollbackFonts(fontIds = writtenFontIds) }
            Timber.w("Could not import the Theme file")
            ThemeImportCommitResult.Failed
        } finally {
            takeStoredPreview { stored -> stored.session === current }
            withContext(NonCancellable + dispatcher) { current.stagingDirectory.deleteRecursively() }
        }
    }

    /** Removes the earlier preview and any stale staging for [request], or returns false when a newer one replaced it. */
    private suspend fun prepareForPreview(request: PreviewRequest): Boolean = operationMutex.withLock {
        if (!request.isCurrent()) return@withLock false
        discardStoredPreview()
        deleteStaleImportFiles()
        true
    }

    /** Stages and stores [archive]'s preview, unless a newer request or a discard replaced [request] during the copy. */
    private suspend fun previewArchive(request: PreviewRequest, archive: ZipArchive): ThemeImportPreviewResult {
        val stagingDirectory: File = (if (request.isCurrent()) createStagingDirectory() else null)
            ?: return ThemeImportPreviewResult.Rejected(rejection = ThemeImportRejection.READ_FAILED)
        return when (
            val outcome: ThemeImportReadOutcome = readAndStorePreview(
                request = request,
                archive = archive,
                stagingDirectory = stagingDirectory
            )
        ) {
            is ThemeImportReadOutcome.Rejected -> ThemeImportPreviewResult.Rejected(rejection = outcome.rejection)
            is ThemeImportReadOutcome.Ready -> ThemeImportPreviewResult.Ready(preview = outcome.session.preview)
        }
    }

    private suspend fun readAndStorePreview(request: PreviewRequest, archive: ZipArchive, stagingDirectory: File): ThemeImportReadOutcome {
        var stored: Boolean = false
        try {
            return when (val outcome: ThemeImportReadOutcome = readOpenArchive(archive = archive, stagingDirectory = stagingDirectory)) {
                is ThemeImportReadOutcome.Rejected -> outcome

                is ThemeImportReadOutcome.Ready -> {
                    stored = storePreviewIfCurrent(request = request, session = outcome.session)
                    if (stored) outcome else ThemeImportReadOutcome.Rejected(rejection = ThemeImportRejection.READ_FAILED)
                }
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            return ThemeImportReadOutcome.Rejected(rejection = exception.toReadRejection())
        } finally {
            if (!stored) stagingDirectory.deleteRecursively()
        }
    }

    private fun storePreviewIfCurrent(request: PreviewRequest, session: ImportSession): Boolean = sessionLock.withLock {
        if (!request.isCurrent()) return@withLock false
        storedPreview = StoredPreview(generation = request.generation, session = session)
        true
    }

    private suspend fun commitImportedTheme(current: ImportSession, apply: Boolean): ThemeImportCommitResult.Imported = when (
        val saveResult: ThemeImportSaveResult = themeRepository.importTheme(
            name = current.preview.name,
            snapshot = current.preview.snapshot,
            apply = apply,
            wallpaperSource = current.preview.previewWallpaperFile
        )
    ) {
        is ThemeImportSaveResult.Applied -> ThemeImportCommitResult.Imported(
            themeName = current.preview.name,
            previousLook = saveResult.previousLook,
            wallpaper = saveResult.wallpaper
        )

        ThemeImportSaveResult.NotApplied -> ThemeImportCommitResult.Imported(
            themeName = current.preview.name,
            previousLook = null,
            wallpaper = null
        )

        ThemeImportSaveResult.BlankName -> throw IOException("Could not save the imported Theme")
    }

    override fun discardPreviewedTheme() {
        val detached: ImportSession? = sessionLock.withLock {
            previewGeneration++
            takeStoredPreview { true }
        }
        detached?.let { current -> deleteStagingLater(directory = current.stagingDirectory) }
    }

    private fun PreviewRequest.isCurrent(): Boolean = sessionLock.withLock {
        job?.isActive != false && generation == previewGeneration
    }

    private fun discardStoredPreview() {
        takeStoredPreview { true }?.let { current -> current.stagingDirectory.deleteRecursively() }
    }

    private fun discardStoredPreviewFor(request: PreviewRequest) {
        takeStoredPreview { current -> current.generation == request.generation }?.let { current ->
            deleteStagingLater(directory = current.stagingDirectory)
        }
    }

    private fun takeStoredPreview(predicate: (StoredPreview) -> Boolean): ImportSession? = sessionLock.withLock {
        val current: StoredPreview = storedPreview?.takeIf(predicate) ?: return@withLock null
        storedPreview = null
        current.session
    }

    private fun deleteStagingLater(directory: File) {
        scope.launch {
            operationMutex.withLock {
                withContext(dispatcher) { directory.deleteRecursively() }
            }
        }
    }

    private suspend fun rollbackFonts(fontIds: List<FontId>) {
        fontIds.asReversed().forEach { fontId: FontId ->
            try {
                importedFontStore.deleteFont(fontId = fontId)
            } catch (_: Exception) {
                Timber.w("Could not remove an Imported font after a failed Theme import")
            }
        }
    }

    private fun deleteStaleImportFiles() {
        context.cacheDir.listFiles().orEmpty()
            .filter { file -> file.name.startsWith(THEME_IMPORT_STAGING_PREFIX) }
            .forEach { file ->
                if (!file.deleteRecursively()) Timber.w("Could not remove stale Theme import files")
            }
    }

    private fun createStagingDirectory(): File? {
        val directory: File = File(context.cacheDir, THEME_IMPORT_STAGING_PREFIX + UUID.randomUUID())
        if (directory.mkdirs()) return directory
        Timber.w("Could not create Theme import staging")
        return null
    }

    /** Copies the provider's Theme file into a private read file and opens it, without reading any entry. */
    private fun openPickedTheme(uri: Uri): PickedThemeFile {
        val input: InputStream? = try {
            context.contentResolver.openInputStream(uri)
        } catch (_: Exception) {
            null
        }
        if (input == null) {
            Timber.w("Could not open the Theme file")
            return PickedThemeFile.Rejected(rejection = ThemeImportRejection.READ_FAILED)
        }
        return try {
            when (val open: ZipOpenResult = archiveReader.open(input = input)) {
                is ZipOpenResult.Rejected -> PickedThemeFile.Rejected(rejection = open.rejection.toThemeRejection())
                is ZipOpenResult.Ready -> PickedThemeFile.Opened(archive = open.archive)
            }
        } catch (exception: Exception) {
            PickedThemeFile.Rejected(rejection = exception.toReadRejection())
        } finally {
            // The opened archive no longer needs the stream, so a failed close must not lose it.
            runCatching { input.close() }.onFailure { Timber.w("Could not close the Theme file") }
        }
    }

    /** Validates [archive] and its Manifest before staging anything it carries. */
    private suspend fun readOpenArchive(archive: ZipArchive, stagingDirectory: File): ThemeImportReadOutcome {
        validateEntries(archive = archive)?.let { rejection: ZipRejection ->
            return ThemeImportReadOutcome.Rejected(rejection = rejection.toThemeRejection())
        }
        return when (val parsed: ManifestParseResult = readManifest(archive = archive)) {
            is ManifestParseResult.Rejected -> ThemeImportReadOutcome.Rejected(rejection = parsed.rejection)

            is ManifestParseResult.Parsed ->
                stageManifestAssets(archive = archive, stagingDirectory = stagingDirectory, manifest = parsed.manifest)
        }
    }

    private fun validateEntries(archive: ZipArchive): ZipRejection? {
        val limits: ZipEntryLimits = ZipEntryLimits(
            maxEntrySizeBytes = maxEntrySizeBytes,
            maxTotalSizeBytes = maxTotalSizeBytes,
            maxManifestSizeBytes = maxManifestSizeBytes,
            manifestEntryName = ZipFormat.MANIFEST_ENTRY,
            compressionRatioLimitFor = { ZipFormat.MAX_COMPRESSION_RATIO }
        )
        return limits.validate(entries = archive.entries) { name -> name.isThemeEntry() }
    }

    private fun readManifest(archive: ZipArchive): ManifestParseResult {
        val manifestEntry: ZipEntry = archive.entries.firstOrNull { entry -> entry.name == ZipFormat.MANIFEST_ENTRY }
            ?: return ManifestParseResult.Rejected(rejection = ThemeImportRejection.NOT_A_THEME_FILE)
        val manifestContent: ByteArrayOutputStream = ByteArrayOutputStream()
        archive.extractEntry(entry = manifestEntry, output = manifestContent)?.let { rejection: ZipRejection ->
            return ManifestParseResult.Rejected(rejection = rejection.toThemeRejection())
        }
        return parseThemeFileManifest(json = manifestContent.toByteArray().toString(Charsets.UTF_8))
    }

    /** Stages the fonts and wallpaper [manifest] names and builds the session that previews them. */
    private suspend fun stageManifestAssets(
        archive: ZipArchive,
        stagingDirectory: File,
        manifest: ParsedThemeManifest
    ): ThemeImportReadOutcome {
        val entriesByName: Map<String, ZipEntry> = archive.entries.associateBy { entry -> entry.name }
        val extractedFonts: List<ExtractedFont> = when (
            val extraction: FontExtractionResult = extractManifestFonts(
                archive = archive,
                stagingDirectory = stagingDirectory,
                fontReferences = manifest.fontReferences,
                entriesByName = entriesByName
            )
        ) {
            is FontExtractionResult.Rejected -> return ThemeImportReadOutcome.Rejected(rejection = extraction.rejection)
            is FontExtractionResult.Extracted -> extraction.fonts
        }
        val matchedFonts: MatchedImportFonts = matchImportFonts(
            extractedFonts = extractedFonts,
            manifest = manifest,
            importedFontStore = importedFontStore
        )
        val missingIconPack: String? = findMissingIconPack(snapshot = manifest.snapshot)
        val stagedWallpaper: File? = manifest.wallpaperEntryName?.let { entryName: String ->
            when (
                val extraction: WallpaperExtractionResult = extractManifestWallpaper(
                    archive = archive,
                    stagingDirectory = stagingDirectory,
                    wallpaperEntryName = entryName,
                    entriesByName = entriesByName
                )
            ) {
                is WallpaperExtractionResult.Rejected ->
                    return ThemeImportReadOutcome.Rejected(rejection = extraction.rejection)

                is WallpaperExtractionResult.Extracted -> extraction.stagedFile
            }
        }
        val preview: ThemeImportPreview = ThemeImportPreview(
            name = manifest.name,
            snapshot = matchedFonts.snapshot,
            missingIconPackPackage = missingIconPack,
            missingFontNames = matchedFonts.missingFontNames,
            previewFontFiles = matchedFonts.previewFontFiles,
            previewWallpaperFile = stagedWallpaper,
            hasOmittedWallpaper = manifest.hasOmittedWallpaper
        )
        return ThemeImportReadOutcome.Ready(
            session = ImportSession(
                stagingDirectory = stagingDirectory,
                preview = preview,
                fontsToWrite = matchedFonts.fontsToWrite
            )
        )
    }

    /** The Icon pack [snapshot] uses when it is not installed, or null when it is or the installed packs are unknown. */
    private suspend fun findMissingIconPack(snapshot: ThemeSnapshot): String? {
        val installedIconPacks: Set<String>? = iconRepository.readInstalledIconPackPackages()
        return snapshot.iconPack?.takeIf { packageName ->
            installedIconPacks != null && packageName !in installedIconPacks
        }
    }
}

/** The outcome of copying a picked Theme file out of its provider. */
private sealed interface PickedThemeFile {
    class Opened(val archive: ZipArchive) : PickedThemeFile

    data class Rejected(val rejection: ThemeImportRejection) : PickedThemeFile
}

/** Logs a failed Theme file read without its message, which could name the file, and returns why Rail refuses it. */
private fun Exception.toReadRejection(): ThemeImportRejection {
    Timber.w("Could not read the Theme file")
    return if (this is TruncatedZipException) ThemeImportRejection.TRUNCATED else ThemeImportRejection.READ_FAILED
}

private sealed interface ThemeImportReadOutcome {
    data class Ready(val session: ImportSession) : ThemeImportReadOutcome

    data class Rejected(val rejection: ThemeImportRejection) : ThemeImportReadOutcome
}

private class ImportSession(val stagingDirectory: File, val preview: ThemeImportPreview, val fontsToWrite: List<ThemeImportFont>)

private data class PreviewRequest(val generation: Long, val job: Job?)

private class StoredPreview(val generation: Long, val session: ImportSession)

private fun String.isThemeEntry(): Boolean = this == ZipFormat.MANIFEST_ENTRY || startsWith(ThemeFileFormat.ASSETS_ENTRY)
