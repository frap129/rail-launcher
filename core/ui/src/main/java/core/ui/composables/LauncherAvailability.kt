package core.ui.composables

import core.data.launchables.model.Launchable

/** Whether [this] draws with the existing unavailable presentation: Paused, Disabled or a Shortcut placeholder. */
internal fun Launchable.isUnavailable(): Boolean = isPaused || isDisabled || isPlaceholder
