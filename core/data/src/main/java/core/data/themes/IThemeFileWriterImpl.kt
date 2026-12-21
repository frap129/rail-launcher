package core.data.themes

import core.data.appearance.FontId
import core.data.files.fileCrc32
import core.data.files.writeStoredDirectoryEntry
import core.data.files.writeStoredEntry
import core.data.files.writeStoredFileEntry
import core.data.fonts.isFontFile
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.time.Instant
import java.util.zip.ZipOutputStream
import timber.log.Timber

private const val LOCAL_FILE_HEADER_SIZE_BYTES: Long = 30L
private const val CENTRAL_DIRECTORY_HEADER_SIZE_BYTES: Long = 46L
private const val END_OF_CENTRAL_DIRECTORY_SIZE_BYTES: Long = 22L

/** Plans and writes `.rlt` Theme files, leaving out fonts that are missing, unreadable or do not fit. */
class IThemeFileWriterImpl(private val maxFileSizeBytes: Long = ThemeFileFormat.MAX_FILE_SIZE_BYTES) : IThemeFileWriter {
    override fun prepare(name: String, snapshot: ThemeSnapshot, createdAt: Instant, fontFiles: Map<FontId, File>): ThemeFilePlan? {
        val context: ThemeFileContext = createContext(name = name, snapshot = snapshot, createdAt = createdAt, fontFiles = fontFiles)
        val includedFonts: List<ThemeFileFont> = selectFontsThatFit(context = context)
        val manifestBytes: ByteArray = manifestBytes(context = context, includedFonts = includedFonts)
        if (fileSize(manifestBytes = manifestBytes, fonts = includedFonts) > maxFileSizeBytes) return null
        return ThemeFilePlan(
            manifestBytes = manifestBytes,
            fonts = includedFonts,
            leftOutFontNames = omittedFontIds(context = context, includedFonts = includedFonts).map(::importedFontDisplayName)
        )
    }

    override fun write(output: OutputStream, plan: ThemeFilePlan) {
        val entryTime: Long = ThemeFileFormat.fixedZipEntryTimeMillis()
        val limitedOutput: LimitedOutputStream = LimitedOutputStream(output = output, limit = maxFileSizeBytes)
        ZipOutputStream(limitedOutput).use { zip ->
            zip.writeStoredEntry(name = ThemeFileFormat.MANIFEST_ENTRY, content = plan.manifestBytes, time = entryTime)
            zip.writeStoredDirectoryEntry(name = ThemeFileFormat.ASSETS_ENTRY, time = entryTime)
            zip.writeStoredDirectoryEntry(name = ThemeFileFormat.FONTS_ENTRY, time = entryTime)
            plan.fonts.forEach { font -> writeFontEntry(zip = zip, font = font, time = entryTime) }
        }
    }

    private fun writeFontEntry(zip: ZipOutputStream, font: ThemeFileFont, time: Long) {
        try {
            zip.writeStoredFileEntry(
                name = ThemeFileFormat.fontEntryName(fontId = font.fontId),
                file = font.file,
                size = font.size,
                crc = font.crc,
                time = time
            )
        } catch (exception: IOException) {
            throw IOException("Could not write a Theme font")
        }
    }

    private fun createContext(name: String, snapshot: ThemeSnapshot, createdAt: Instant, fontFiles: Map<FontId, File>): ThemeFileContext {
        val usedFontIds: List<FontId> = snapshot.usedImportedFontIds()
        val readableFonts: Map<FontId, ThemeFileFont> = usedFontIds
            .mapNotNull { fontId -> readFontFile(fontId = fontId, file = fontFiles[fontId])?.let { font -> fontId to font } }
            .toMap()
        return ThemeFileContext(
            name = name,
            snapshot = snapshot,
            createdAt = createdAt,
            usedFontIds = usedFontIds,
            readableFonts = readableFonts
        )
    }

    private fun readFontFile(fontId: FontId, file: File?): ThemeFileFont? {
        if (file == null) return null
        val size: Long = file.length()
        if (size > maxFileSizeBytes || !isFontFile(file = file)) return null
        return try {
            val crc: Long = fileCrc32(file = file)
            ThemeFileFont(fontId = fontId, file = file, size = size, crc = crc)
        } catch (exception: IOException) {
            Timber.w("Could not read an Imported font file for the Theme file")
            null
        }
    }

    /** Includes usable fonts in priority order (primary, then decorative) when the finished file still fits the limit. */
    private fun selectFontsThatFit(context: ThemeFileContext): List<ThemeFileFont> {
        var includedFonts: List<ThemeFileFont> = emptyList()
        context.usedFontIds.forEach { fontId ->
            val font: ThemeFileFont = context.readableFonts[fontId] ?: return@forEach
            val candidateFonts: List<ThemeFileFont> = includedFonts + font
            val candidateManifest: ByteArray = manifestBytes(context = context, includedFonts = candidateFonts)
            if (fileSize(manifestBytes = candidateManifest, fonts = candidateFonts) <= maxFileSizeBytes) {
                includedFonts = candidateFonts
            }
        }
        return includedFonts
    }

    private fun manifestBytes(context: ThemeFileContext, includedFonts: List<ThemeFileFont>): ByteArray = ThemeFileManifest(
        name = context.name,
        snapshot = context.snapshot,
        createdAt = context.createdAt,
        fontIds = includedFonts.map { font -> font.fontId },
        omittedFontIds = omittedFontIds(context = context, includedFonts = includedFonts)
    ).toJson().toByteArray(Charsets.UTF_8)

    private fun omittedFontIds(context: ThemeFileContext, includedFonts: List<ThemeFileFont>): List<FontId> {
        val includedFontIds: Set<FontId> = includedFonts.mapTo(mutableSetOf()) { font -> font.fontId }
        return context.usedFontIds.filter { fontId -> fontId !in includedFontIds }
    }

    private fun fileSize(manifestBytes: ByteArray, fonts: List<ThemeFileFont>): Long {
        var size: Long = END_OF_CENTRAL_DIRECTORY_SIZE_BYTES
        size += storedEntrySize(name = ThemeFileFormat.MANIFEST_ENTRY, contentSize = manifestBytes.size.toLong())
        size += storedEntrySize(name = ThemeFileFormat.ASSETS_ENTRY, contentSize = 0L)
        size += storedEntrySize(name = ThemeFileFormat.FONTS_ENTRY, contentSize = 0L)
        fonts.forEach { font ->
            size += storedEntrySize(name = ThemeFileFormat.fontEntryName(fontId = font.fontId), contentSize = font.size)
        }
        return size
    }

    private fun storedEntrySize(name: String, contentSize: Long): Long =
        LOCAL_FILE_HEADER_SIZE_BYTES + CENTRAL_DIRECTORY_HEADER_SIZE_BYTES +
            2L * name.toByteArray(Charsets.UTF_8).size + contentSize

    private data class ThemeFileContext(
        val name: String,
        val snapshot: ThemeSnapshot,
        val createdAt: Instant,
        val usedFontIds: List<FontId>,
        val readableFonts: Map<FontId, ThemeFileFont>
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
