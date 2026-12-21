package core.data.themes

import core.data.appearance.FontId
import java.io.File

/** What Rail found in a `.rlt` Theme file, without storing anything. */
sealed interface ThemeImportPreviewResult {
    data class Ready(val preview: ThemeImportPreview) : ThemeImportPreviewResult

    data class Rejected(val rejection: ThemeImportRejection) : ThemeImportPreviewResult
}

/** A validated Theme file ready to preview and import. */
data class ThemeImportPreview(
    val name: String,
    val snapshot: ThemeSnapshot,
    val missingIconPackPackage: String?,
    val missingFontNames: List<String>,
    val previewFontFiles: Map<FontId, File>
)

/** Why Rail refused a `.rlt` Theme file. */
enum class ThemeImportRejection {
    /** The file is not a zip, holds no Manifest or holds entries Rail does not know. */
    NOT_A_THEME_FILE,

    /** The Manifest is not valid JSON or lacks a required value. */
    MALFORMED_MANIFEST,

    /** The Manifest's format version is not one Rail reads. */
    UNSUPPORTED_VERSION,

    /** The Theme file's format version is newer than this Rail's. */
    MADE_BY_NEWER_RAIL,

    /** An entry's name would escape the Theme file. */
    UNSAFE_PATH,

    /** An entry is larger than Rail reads. */
    ENTRY_TOO_LARGE,

    /** The Theme file holds more entries or uncompressed bytes than Rail reads, or a compression bomb. */
    TOO_LARGE,

    /** The Theme file ends before its entries or Manifest do. */
    TRUNCATED,

    /** A font the Manifest carries is not a font Rail can draw with. */
    UNLOADABLE_FONT,

    /** The picked file could not be opened or read. */
    READ_FAILED
}

/** How importing a previewed Theme ended. */
sealed interface ThemeImportCommitResult {
    /** The Theme was added; [previousLook] is the look it replaced when it was also applied, else null. */
    data class Imported(val themeName: String, val previousLook: ThemeSnapshot?) : ThemeImportCommitResult

    /** Rail could not store the Theme or its fonts, so it left both unchanged. */
    data object Failed : ThemeImportCommitResult
}

/** What saving an Imported Theme did. */
sealed interface ThemeImportSaveResult {
    /** Saved and applied; [previousLook] is the look it replaced. */
    data class Applied(val previousLook: ThemeSnapshot) : ThemeImportSaveResult

    /** Saved without applying. */
    data object NotApplied : ThemeImportSaveResult

    /** The blank name saved nothing. */
    data object BlankName : ThemeImportSaveResult
}
