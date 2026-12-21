package core.data.themes

import core.data.appearance.FontId
import java.io.File
import java.io.OutputStream
import java.time.Instant

/** Plans and streams a `.rlt` Theme file for a saved Theme's snapshot and its Imported fonts. */
interface IThemeFileWriter {
    /**
     * Chooses the Imported fonts in [fontFiles] that fit the Theme file for [name], [snapshot] and
     * [createdAt], or returns null when even the file without fonts exceeds the size limit.
     */
    fun prepare(name: String, snapshot: ThemeSnapshot, createdAt: Instant, fontFiles: Map<FontId, File>): ThemeFilePlan?

    /**
     * Streams [plan] to [output], refusing any byte past the size limit and failing when a chosen
     * font file no longer matches the size and checksum it was planned with.
     */
    fun write(output: OutputStream, plan: ThemeFilePlan)
}
