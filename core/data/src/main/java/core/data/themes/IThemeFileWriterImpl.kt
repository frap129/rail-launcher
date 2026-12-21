package core.data.themes

import core.data.appearance.FontId
import core.data.files.ZipFormat
import core.data.files.fileCrc32
import core.data.files.writeStoredDirectoryEntry
import core.data.files.writeStoredEntry
import core.data.files.writeStoredFileEntry
import core.data.fonts.isFontFile
import core.data.wallpapers.isUsableWallpaperFile
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.time.Instant
import java.util.zip.ZipOutputStream
import timber.log.Timber

/** Plans and writes `.rlt` Theme files, leaving out fonts and a wallpaper that are missing, unreadable or do not fit. */
class IThemeFileWriterImpl(private val maxFileSizeBytes: Long = ThemeFileFormat.MAX_FILE_SIZE_BYTES) : IThemeFileWriter {
    override fun prepare(
        name: String,
        snapshot: ThemeSnapshot,
        createdAt: Instant,
        fontFiles: Map<FontId, File>,
        wallpaper: ThemeFileWallpaperInput?
    ): ThemeFilePlan? {
        val context: ThemeFileContext = createContext(
            name = name,
            snapshot = snapshot,
            createdAt = createdAt,
            fontFiles = fontFiles,
            wallpaperInput = wallpaper
        )
        val includedFonts: List<ThemeFileFont> = selectFontsThatFit(context = context)
        val includedWallpaper: ThemeFileAsset? = selectWallpaperThatFits(context = context, includedFonts = includedFonts)
        val isWallpaperLeftOut: Boolean = context.wallpaperInput != null && includedWallpaper == null
        val manifestBytes: ByteArray = manifestBytes(
            context = context,
            includedFonts = includedFonts,
            includedWallpaper = includedWallpaper,
            isWallpaperLeftOut = isWallpaperLeftOut
        )
        if (fileSize(manifestBytes = manifestBytes, fonts = includedFonts, wallpaper = includedWallpaper) > maxFileSizeBytes) return null
        return ThemeFilePlan(
            manifestBytes = manifestBytes,
            fonts = includedFonts,
            wallpaper = includedWallpaper,
            leftOutFontNames = omittedFontIds(context = context, includedFonts = includedFonts).map(::importedFontDisplayName),
            isWallpaperLeftOut = isWallpaperLeftOut
        )
    }

    override fun write(output: OutputStream, plan: ThemeFilePlan) {
        val entryTime: Long = ThemeFileFormat.fixedZipEntryTimeMillis()
        val limitedOutput: LimitedOutputStream = LimitedOutputStream(output = output, limit = maxFileSizeBytes)
        ZipOutputStream(limitedOutput).use { zip ->
            zip.writeStoredEntry(name = ZipFormat.MANIFEST_ENTRY, content = plan.manifestBytes, time = entryTime)
            zip.writeStoredDirectoryEntry(name = ThemeFileFormat.ASSETS_ENTRY, time = entryTime)
            zip.writeStoredDirectoryEntry(name = ThemeFileFormat.FONTS_ENTRY, time = entryTime)
            plan.fonts.forEach { font ->
                zip.writeAssetEntry(
                    name = ThemeFileFormat.fontEntryName(fontId = font.fontId),
                    asset = font.asset,
                    time = entryTime,
                    failureMessage = "Could not write a Theme font"
                )
            }
            plan.wallpaper?.let { wallpaper: ThemeFileAsset ->
                zip.writeAssetEntry(
                    name = ThemeFileFormat.WALLPAPER_ENTRY,
                    asset = wallpaper,
                    time = entryTime,
                    failureMessage = "Could not write the Theme wallpaper"
                )
            }
        }
    }

    private fun ZipOutputStream.writeAssetEntry(name: String, asset: ThemeFileAsset, time: Long, failureMessage: String) {
        try {
            writeStoredFileEntry(name = name, file = asset.file, size = asset.size, crc = asset.crc, time = time)
        } catch (exception: IOException) {
            throw IOException(failureMessage)
        }
    }

    private fun createContext(
        name: String,
        snapshot: ThemeSnapshot,
        createdAt: Instant,
        fontFiles: Map<FontId, File>,
        wallpaperInput: ThemeFileWallpaperInput?
    ): ThemeFileContext {
        val usedFontIds: List<FontId> = snapshot.usedImportedFontIds()
        val readableFonts: Map<FontId, ThemeFileFont> = usedFontIds
            .mapNotNull { fontId -> readFont(fontId = fontId, file = fontFiles[fontId])?.let { font -> fontId to font } }
            .toMap()
        return ThemeFileContext(
            name = name,
            snapshot = snapshot,
            createdAt = createdAt,
            usedFontIds = usedFontIds,
            readableFonts = readableFonts,
            wallpaperInput = wallpaperInput,
            readableWallpaper = readWallpaper(file = wallpaperInput?.file)
        )
    }

    private fun readFont(fontId: FontId, file: File?): ThemeFileFont? = readAsset(
        file = file,
        isUsable = ::isFontFile,
        failureMessage = "Could not read an Imported font file for the Theme file"
    )?.let { asset: ThemeFileAsset -> ThemeFileFont(fontId = fontId, asset = asset) }

    private fun readWallpaper(file: File?): ThemeFileAsset? = readAsset(
        file = file,
        isUsable = ::isUsableWallpaperFile,
        failureMessage = "Could not read a Theme wallpaper file"
    )

    /** Plans [file] with its size and checksum, or returns null when it is missing, too large, not [isUsable] or unreadable. */
    private fun readAsset(file: File?, isUsable: (File) -> Boolean, failureMessage: String): ThemeFileAsset? {
        if (file == null) return null
        val size: Long = file.length()
        if (size > maxFileSizeBytes || !isUsable(file)) return null
        return try {
            ThemeFileAsset(file = file, size = size, crc = fileCrc32(file = file))
        } catch (exception: IOException) {
            Timber.w(failureMessage)
            null
        }
    }

    /** Includes usable fonts in priority order (primary, then decorative) when the finished file still fits the limit. */
    private fun selectFontsThatFit(context: ThemeFileContext): List<ThemeFileFont> {
        var includedFonts: List<ThemeFileFont> = emptyList()
        context.usedFontIds.forEach { fontId ->
            val font: ThemeFileFont = context.readableFonts[fontId] ?: return@forEach
            val candidateFonts: List<ThemeFileFont> = includedFonts + font
            val candidateManifest: ByteArray = manifestBytes(
                context = context,
                includedFonts = candidateFonts,
                includedWallpaper = null,
                isWallpaperLeftOut = context.wallpaperInput != null
            )
            if (fileSize(manifestBytes = candidateManifest, fonts = candidateFonts, wallpaper = null) <= maxFileSizeBytes) {
                includedFonts = candidateFonts
            }
        }
        return includedFonts
    }

    /** Includes the wallpaper after the fonts when the finished file with both still fits the limit. */
    private fun selectWallpaperThatFits(context: ThemeFileContext, includedFonts: List<ThemeFileFont>): ThemeFileAsset? {
        val wallpaper: ThemeFileAsset = context.readableWallpaper ?: return null
        val manifest: ByteArray = manifestBytes(
            context = context,
            includedFonts = includedFonts,
            includedWallpaper = wallpaper,
            isWallpaperLeftOut = false
        )
        return wallpaper.takeIf {
            fileSize(manifestBytes = manifest, fonts = includedFonts, wallpaper = wallpaper) <= maxFileSizeBytes
        }
    }

    private fun manifestBytes(
        context: ThemeFileContext,
        includedFonts: List<ThemeFileFont>,
        includedWallpaper: ThemeFileAsset?,
        isWallpaperLeftOut: Boolean
    ): ByteArray = ThemeFileManifest(
        name = context.name,
        snapshot = context.snapshot,
        createdAt = context.createdAt,
        fontIds = includedFonts.map { font -> font.fontId },
        omittedFontIds = omittedFontIds(context = context, includedFonts = includedFonts),
        includesWallpaper = includedWallpaper != null,
        omitsWallpaper = isWallpaperLeftOut
    ).toJson().toByteArray(Charsets.UTF_8)

    private fun omittedFontIds(context: ThemeFileContext, includedFonts: List<ThemeFileFont>): List<FontId> {
        val includedFontIds: Set<FontId> = includedFonts.mapTo(mutableSetOf()) { font -> font.fontId }
        return context.usedFontIds.filter { fontId -> fontId !in includedFontIds }
    }

    private fun fileSize(manifestBytes: ByteArray, fonts: List<ThemeFileFont>, wallpaper: ThemeFileAsset?): Long {
        var size: Long = ZipFormat.END_OF_CENTRAL_DIRECTORY_SIZE.toLong()
        size += storedEntrySize(name = ZipFormat.MANIFEST_ENTRY, contentSize = manifestBytes.size.toLong())
        size += storedEntrySize(name = ThemeFileFormat.ASSETS_ENTRY, contentSize = 0L)
        size += storedEntrySize(name = ThemeFileFormat.FONTS_ENTRY, contentSize = 0L)
        fonts.forEach { font ->
            size += storedEntrySize(name = ThemeFileFormat.fontEntryName(fontId = font.fontId), contentSize = font.asset.size)
        }
        wallpaper?.let { chosenWallpaper: ThemeFileAsset ->
            size += storedEntrySize(name = ThemeFileFormat.WALLPAPER_ENTRY, contentSize = chosenWallpaper.size)
        }
        return size
    }

    private fun storedEntrySize(name: String, contentSize: Long): Long =
        ZipFormat.LOCAL_FILE_HEADER_SIZE.toLong() + ZipFormat.CENTRAL_DIRECTORY_ENTRY_HEADER_SIZE.toLong() +
            2L * name.toByteArray(Charsets.UTF_8).size + contentSize

    private data class ThemeFileContext(
        val name: String,
        val snapshot: ThemeSnapshot,
        val createdAt: Instant,
        val usedFontIds: List<FontId>,
        val readableFonts: Map<FontId, ThemeFileFont>,
        val wallpaperInput: ThemeFileWallpaperInput?,
        val readableWallpaper: ThemeFileAsset?
    )

    private class LimitedOutputStream(private val output: OutputStream, private val limit: Long) : OutputStream() {
        private var written: Long = 0L

        override fun write(byte: Int) {
            ensureCapacity(count = 1L)
            output.write(byte)
            written += 1L
        }

        override fun write(bytes: ByteArray, offset: Int, length: Int) {
            ensureCapacity(count = length.toLong())
            output.write(bytes, offset, length)
            written += length.toLong()
        }

        override fun flush() = output.flush()

        override fun close() = output.close()

        private fun ensureCapacity(count: Long) {
            if (written + count > limit) throw IOException("The Theme file exceeds the size limit")
        }
    }
}
