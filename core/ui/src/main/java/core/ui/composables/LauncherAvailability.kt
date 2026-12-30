package core.ui.composables

import core.data.launchables.model.Launchable
import core.ui.layout.UNAVAILABLE_ALPHA

/** Whether [this] draws with the existing unavailable presentation: Paused, Disabled or a Shortcut placeholder. */
internal fun Launchable.isUnavailable(): Boolean = isPaused || isDisabled || isPlaceholder

/** The alpha [this] draws at: [UNAVAILABLE_ALPHA] while unavailable, otherwise opaque. */
fun Launchable.unavailableAlpha(): Float = if (isUnavailable()) UNAVAILABLE_ALPHA else 1f
