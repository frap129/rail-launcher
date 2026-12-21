package core.data.themes

import core.data.launchables.model.Launchable

/** The mock Home a Theme preview shows: the fallback-resolved snapshot and sample Launchables. */
data class ThemePreviewContent(val snapshot: ThemeSnapshot, val launchables: List<Launchable>)
