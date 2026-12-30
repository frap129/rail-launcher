package core.data.prefs

import kotlinx.coroutines.flow.Flow

/** Resolves the Floating button's stored Tap action against the Launchables and Shortcuts as they change. */
interface IFloatingButtonTargetResolver {
    /** The latest Floating button settings paired with the target of their Tap action. */
    fun observe(settings: Flow<FloatingButtonSettings>): Flow<FloatingButtonResolution>
}
