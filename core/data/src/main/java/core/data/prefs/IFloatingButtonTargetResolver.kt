package core.data.prefs

import kotlinx.coroutines.flow.Flow

/** Resolves the Floating button's stored Tap and Swipe-up actions against the Launchables and Shortcuts as they change. */
interface IFloatingButtonTargetResolver {
    /** The latest Floating button settings paired with the targets of their Tap and Swipe-up actions. */
    fun observe(settings: Flow<FloatingButtonSettings>): Flow<FloatingButtonResolution>
}
