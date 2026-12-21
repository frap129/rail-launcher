package core.data.themes

import core.data.appearance.FontId
import core.data.appearance.isImportedFont
import core.data.files.ZipArchive
import core.data.files.ZipRejection
import core.data.files.filesHaveSameContent
import core.data.fonts.IImportedFontStore
import core.data.fonts.ImportedFont
import core.data.fonts.ImportedFontFileName
import core.data.fonts.fontFileExtension
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry

internal const val STAGED_FONT_FILE_PREFIX: String = "font-"

internal data class ThemeImportFont(val fontId: FontId, val stagedFile: File)

internal sealed interface FontExtractionResult {
    data class Extracted(val fonts: List<ExtractedFont>) : FontExtractionResult

    data class Rejected(val rejection: ThemeImportRejection) : FontExtractionResult
}

internal data class ExtractedFont(val fileFontId: String, val stagedFile: File, val baseName: String, val extension: String)

private data class ExistingFont(val fontId: FontId, val file: File)

/** The matched local fonts, remapped snapshot and missing font names a validated Theme file produces. */
internal data class MatchedImportFonts(
    val previewFontFiles: Map<FontId, File>,
    val fontsToWrite: List<ThemeImportFont>,
    val snapshot: ThemeSnapshot,
    val missingFontNames: List<String>
)

/** Extracts every Manifest font present in the zip into staging, rejecting one that is not a font. */
internal fun extractManifestFonts(
    archive: ZipArchive,
    stagingDirectory: File,
    fontReferences: List<FileFontReference>,
    entriesByName: Map<String, ZipEntry>
): FontExtractionResult {
    val extracted: MutableList<ExtractedFont> = mutableListOf()
    for (index: Int in fontReferences.indices) {
        val reference: FileFontReference = fontReferences[index]
        val entry: ZipEntry = entriesByName[reference.entryName] ?: continue
        val stagedFile: File = File(stagingDirectory, STAGED_FONT_FILE_PREFIX + index)
        val rejection: ZipRejection? = FileOutputStream(stagedFile).use { output ->
            archive.extractEntry(entry = entry, output = output)
        }
        rejection?.let { zipRejection: ZipRejection ->
            return FontExtractionResult.Rejected(rejection = zipRejection.toThemeRejection())
        }
        val extension: String = fontFileExtension(file = stagedFile)
            ?: return FontExtractionResult.Rejected(rejection = ThemeImportRejection.UNLOADABLE_FONT)
        extracted += ExtractedFont(
            fileFontId = reference.fileFontId,
            stagedFile = stagedFile,
            baseName = importedFontBaseName(fontId = FontId(value = reference.fileFontId)),
            extension = extension
        )
    }
    return FontExtractionResult.Extracted(fonts = extracted)
}

/** Matches extracted fonts against stored fonts and each other, remaps the snapshot and lists missing names. */
internal suspend fun matchImportFonts(
    extractedFonts: List<ExtractedFont>,
    manifest: ParsedThemeManifest,
    importedFontStore: IImportedFontStore
): MatchedImportFonts {
    importedFontStore.refresh()
    val existingFonts: List<ExistingFont> = importedFontStore.readExistingFonts()
    val localFonts: LocalImportFonts = LocalImportFonts()
    extractedFonts.forEach { extracted: ExtractedFont ->
        val existingMatch: ExistingFont? = findExistingFont(extracted = extracted, existingFonts = existingFonts)
        if (existingMatch == null) {
            localFonts.addExtracted(extracted = extracted)
        } else {
            localFonts.addExisting(fileFontId = extracted.fileFontId, existing = existingMatch)
        }
    }
    return MatchedImportFonts(
        previewFontFiles = localFonts.previewFontFiles,
        fontsToWrite = localFonts.fontsToWrite,
        snapshot = remapSnapshotFonts(snapshot = manifest.snapshot, localFontIds = localFonts.fontIds),
        missingFontNames = missingFontNames(
            manifest = manifest,
            localFontIds = localFonts.fontIds,
            presentFontIds = extractedFonts.mapTo(mutableSetOf()) { font -> font.fileFontId }
        )
    )
}

private suspend fun IImportedFontStore.readExistingFonts(): List<ExistingFont> =
    importedFonts.value.orEmpty().mapNotNull { font: ImportedFont ->
        fontFile(fontId = font.fontId)?.let { file -> ExistingFont(fontId = font.fontId, file = file) }
    }

/** The stored font with [extracted]'s content, preferring the one that already has its Font id. */
private fun findExistingFont(extracted: ExtractedFont, existingFonts: List<ExistingFont>): ExistingFont? {
    val (sameIdFonts: List<ExistingFont>, otherFonts: List<ExistingFont>) =
        existingFonts.partition { existing: ExistingFont -> existing.fontId.value == extracted.fileFontId }
    return (sameIdFonts + otherFonts).firstOrNull { existing: ExistingFont ->
        filesHaveSameContent(first = extracted.stagedFile, second = existing.file)
    }
}

/** Collects the local Font id, preview file and pending write of each font a Theme file carries. */
private class LocalImportFonts {
    /** The local Font ids by the Font id the Theme file uses. */
    val fontIds: MutableMap<String, FontId> = mutableMapOf()
    val previewFontFiles: MutableMap<FontId, File> = mutableMapOf()
    val fontsToWrite: MutableList<ThemeImportFont> = mutableListOf()

    /** Uses the stored font [existing] for [fileFontId]. */
    fun addExisting(fileFontId: String, existing: ExistingFont) {
        fontIds[fileFontId] = existing.fontId
        previewFontFiles[existing.fontId] = existing.file
    }

    /** Uses a font already waiting to be written with [extracted]'s content, or adds [extracted] under a new Font id. */
    fun addExtracted(extracted: ExtractedFont) {
        val stagedMatch: ThemeImportFont? = fontsToWrite.firstOrNull { font: ThemeImportFont ->
            filesHaveSameContent(first = extracted.stagedFile, second = font.stagedFile)
        }
        fontIds[extracted.fileFontId] = stagedMatch?.fontId ?: addFontToWrite(extracted = extracted)
    }

    private fun addFontToWrite(extracted: ExtractedFont): FontId {
        val fontId: FontId = FontId(
            value = ImportedFontFileName.generate(baseName = extracted.baseName, extension = extracted.extension)
        )
        fontsToWrite += ThemeImportFont(fontId = fontId, stagedFile = extracted.stagedFile)
        previewFontFiles[fontId] = extracted.stagedFile
        return fontId
    }
}

private fun remapSnapshotFonts(snapshot: ThemeSnapshot, localFontIds: Map<String, FontId>): ThemeSnapshot {
    val mainFontId: FontId = snapshot.fontId.remapUsedFont(localFontIds = localFontIds)
    val decorativeFontId: FontId? = snapshot.decorativeFontId?.let { fontId: FontId ->
        if (!isImportedFont(fontId = fontId)) {
            fontId
        } else {
            localFontIds[fontId.value] ?: if (snapshot.twoFontMode) FontId.SYSTEM else fontId
        }
    }
    return snapshot.copy(fontId = mainFontId, decorativeFontId = decorativeFontId)
}

private fun FontId.remapUsedFont(localFontIds: Map<String, FontId>): FontId = if (!isImportedFont(fontId = this)) {
    this
} else {
    localFontIds[value] ?: FontId.SYSTEM
}

private fun missingFontNames(manifest: ParsedThemeManifest, localFontIds: Map<String, FontId>, presentFontIds: Set<String>): List<String> {
    val names: LinkedHashSet<String> = linkedSetOf()
    val omittedNamesById: Map<String, String> = manifest.omittedFonts.associate { font -> font.fileFontId to font.displayName }
    manifest.snapshot.usedImportedFontIds().forEach { fontId: FontId ->
        if (fontId.value in localFontIds) return@forEach
        names.add(omittedNamesById[fontId.value] ?: importedFontDisplayName(fontId = fontId))
    }
    manifest.fontReferences.forEach { reference: FileFontReference ->
        if (reference.fileFontId !in presentFontIds) {
            names.add(importedFontDisplayName(fontId = FontId(value = reference.fileFontId)))
        }
    }
    manifest.omittedFonts.forEach { font: OmittedFileFont ->
        names.add(font.displayName)
    }
    return names.toList()
}

internal fun ZipRejection.toThemeRejection(): ThemeImportRejection = when (this) {
    ZipRejection.NOT_A_ZIP -> ThemeImportRejection.NOT_A_THEME_FILE
    ZipRejection.UNSAFE_PATH -> ThemeImportRejection.UNSAFE_PATH
    ZipRejection.ENTRY_TOO_LARGE -> ThemeImportRejection.ENTRY_TOO_LARGE
    ZipRejection.TOO_LARGE -> ThemeImportRejection.TOO_LARGE
    ZipRejection.TRUNCATED -> ThemeImportRejection.TRUNCATED
}
