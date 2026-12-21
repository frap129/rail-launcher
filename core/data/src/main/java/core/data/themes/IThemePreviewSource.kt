package core.data.themes

import core.data.appearance.FontId
import java.io.File
import kotlinx.coroutines.flow.Flow

/**
 * Builds the mock Home a Theme preview shows from a Theme snapshot, reading only the installed
 * Icon packs, the Imported fonts and sample Apps, never the live Appearance or Header settings.
 */
interface IThemePreviewSource {
    /**
     * Emits the preview for [snapshot], with [accentColorArgb] the resolved Accent colour of its
     * Dots, updating as the installed Icon packs, Imported fonts or Apps change. [previewFontFiles]
     * holds unstored Imported fonts the preview draws with, treating each map key as an available
     * Font id while its file is read from the map.
     */
    fun preview(snapshot: ThemeSnapshot, accentColorArgb: Int, previewFontFiles: Map<FontId, File> = emptyMap()): Flow<ThemePreviewContent>
}
