package core.ui.widgets

import core.data.launchables.LaunchableState
import core.data.launchables.model.Launchable
import core.util.WHILE_SUBSCRIBED_TIMEOUT_MS
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * Holds one owner's Tap action picker target and Search query, projecting its picker rows from
 * [launchableState]. The picker lists only the Launchables [offers] accepts, and its owner closes
 * it after selecting an action.
 */
class TapActionPickerStateHolder<Target>(
    private val launchableState: Flow<LaunchableState>,
    private val offers: (Launchable) -> Boolean,
    scope: CoroutineScope
) {
    private val target: MutableStateFlow<Target?> = MutableStateFlow(null)
    private val query: MutableStateFlow<String> = MutableStateFlow("")

    /** The open picker state, or null while the picker is closed. */
    val state: StateFlow<TapActionPickerState<Target>?> = combine(
        target,
        query,
        launchableState
    ) { currentTarget, currentQuery, currentState ->
        currentTarget?.let { openTarget ->
            createTapActionPickerState<Target>(
                target = openTarget,
                state = currentState,
                query = currentQuery,
                offers = offers
            )
        }
    }.stateIn(
        scope = scope,
        started = SharingStarted.WhileSubscribed(WHILE_SUBSCRIBED_TIMEOUT_MS),
        initialValue = null
    )

    /** Opens the picker for [target] with an empty query. */
    fun open(target: Target) {
        query.value = ""
        this.target.value = target
    }

    /** Closes the picker. */
    fun close() {
        target.value = null
    }

    /** Updates the picker's Search query. */
    fun setQuery(query: String) {
        this.query.value = query
    }
}
