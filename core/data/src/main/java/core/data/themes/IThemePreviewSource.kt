package core.data.themes

import kotlinx.coroutines.flow.Flow

/**
 * Builds the mock Home a Theme preview shows from a Theme snapshot, reading only the installed
 * Icon packs, the Imported fonts and sample Apps, never the live Appearance or Header settings.
 */
interface IThemePreviewSource {
    /**
     * Emits the preview for [snapshot], with [accentColorArgb] the resolved Accent colour of its
     * Dots, updating as the installed Icon packs, Imported fonts or Apps change.
     */
    fun preview(snapshot: ThemeSnapshot, accentColorArgb: Int): Flow<ThemePreviewContent>
}
