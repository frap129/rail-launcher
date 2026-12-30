package core.data.prefs

import core.data.launchables.LaunchableState
import core.data.launchables.model.Launchable
import core.data.shortcuts.ShortcutKey

internal const val TAP_ACTION_LAUNCHABLE_PREFIX: String = "launchable:"

/** What a tappable target opens when tapped: one of its owner's fixed choices or a chosen Launchable. */
sealed interface TapAction {
    /** The owner's default action; a null database value stands for this. */
    data object SystemDefault : TapAction

    data object Nothing : TapAction

    data object OpenAgenda : TapAction

    data object OpenSearch : TapAction

    data object OpenAppList : TapAction

    data class Launchable(val key: String) : TapAction
}

/** The Shortcut this Tap action names, or null when it names none or another Launchable. */
val TapAction?.shortcutKey: ShortcutKey? get() = (this as? TapAction.Launchable)?.key?.let(ShortcutKey::parse)

/** Whether this Tap action is unset or explicitly [TapAction.Nothing]. */
fun TapAction?.isUnset(): Boolean = when (this) {
    null, TapAction.SystemDefault, TapAction.Nothing -> true
    is TapAction.Launchable, TapAction.OpenSearch, TapAction.OpenAppList, TapAction.OpenAgenda -> false
}

/** This Tap action, or null when it names a Launchable whose key is in [keys]. */
fun TapAction?.withoutTapTargets(keys: Set<String>): TapAction? =
    takeUnless { action -> action is TapAction.Launchable && action.key in keys }

/** The Launchable this Tap action names in [state], or null when it names none or its Launchable is gone. */
fun TapAction?.resolveLaunchable(state: LaunchableState): Launchable? =
    (this as? TapAction.Launchable)?.let { setting -> state.launchableFor(key = setting.key) }

/**
 * Reports whether this Tap action can be used in [state]: a Launchable action is usable once
 * Launchables have loaded when its Launchable resolves and [offers] accepts it; other actions
 * are always usable.
 */
fun TapAction?.isDisplayable(state: LaunchableState, offers: (Launchable) -> Boolean): Boolean = when {
    this !is TapAction.Launchable -> true
    !state.isAppListReady -> true
    else -> resolveLaunchable(state = state)?.let(offers) == true
}
