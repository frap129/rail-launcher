package core.ui.layout

import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/** How long a hold waits for the layout changes an editing surface leaves behind. */
internal const val HOME_SCROLL_HOLD_MILLIS: Long = 1_000L

/**
 * Holds [listState] at its end for [HOME_SCROLL_HOLD_MILLIS] after an editing surface leaves while
 * [isFloatingButtonOn]. The hold starts when the list is scrolled to its end on leaving, or was
 * before entering and did not scroll during editing; a list short enough to fit is never at its
 * end. While [isResizing], only a touch drag counts as a scroll, because the resize scrolls the list
 * itself. While holding, a layout change that leaves the list short of its end scrolls it to the end;
 * any other scroll, another editing surface, a disabled button or a replaced [listState] ends the
 * hold early.
 */
@Composable
fun HomeScrollHoldEffect(listState: LazyListState, isFloatingButtonOn: Boolean, isEditingSurface: Boolean, isResizing: Boolean) {
    val currentIsEditingSurface: State<Boolean> = rememberUpdatedState(isEditingSurface)
    val currentIsResizing: State<Boolean> = rememberUpdatedState(isResizing)
    val isDragged: State<Boolean> = listState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(listState, isFloatingButtonOn) {
        if (!isFloatingButtonOn) {
            return@LaunchedEffect
        }
        val scope: CoroutineScope = this
        var phase: HoldPhase = HoldPhase.Idle
        var idleAtEnd: Boolean? = null
        snapshotFlow {
            val isEditing: Boolean = currentIsEditingSurface.value
            val isActive: Boolean = isEditing || phase != HoldPhase.Idle
            HoldSnapshot(
                isEditing = isEditing,
                anchor = if (isActive) listState.scrollAnchor() else emptyScrollAnchor,
                canScrollForward = listState.canScrollForward,
                isAtEnd = listState.isAtEnd(),
                isScrolling = isActive && (isDragged.value || (listState.isScrollInProgress && !currentIsResizing.value))
            )
        }.collect { snapshot ->
            val wasAtEndBeforeEditing: Boolean? = idleAtEnd
            phase = when (val current = phase) {
                HoldPhase.Idle -> if (snapshot.isEditing) {
                    snapshot.enterEditing(
                        isAtEndOnEntry = snapshot.entryAtEnd(wasAtEndBeforeEditing = wasAtEndBeforeEditing, hasScrolled = false)
                    )
                } else {
                    current
                }

                is HoldPhase.Editing -> current.observe(snapshot = snapshot, listState = listState, scope = scope)

                is HoldPhase.Holding -> current.observe(
                    snapshot = snapshot,
                    listState = listState,
                    wasAtEndBeforeEditing = wasAtEndBeforeEditing
                )
            }
            idleAtEnd = if (snapshot.isEditing) null else listState.isAtEnd()
        }
    }
}

private sealed interface HoldPhase {
    data object Idle : HoldPhase

    data class Editing(val isAtEndOnEntry: Boolean, val isScrolled: Boolean, val wasAtEnd: Boolean) : HoldPhase

    /** Holding until [expiry] completes. */
    data class Holding(val anchor: ScrollAnchor, val expiry: Job) : HoldPhase
}

private data class HoldSnapshot(
    val isEditing: Boolean,
    val anchor: ScrollAnchor,
    val canScrollForward: Boolean,
    val isAtEnd: Boolean,
    val isScrolling: Boolean
)

private data class ScrollAnchor(val key: Any?, val offset: Int)

private val emptyScrollAnchor: ScrollAnchor = ScrollAnchor(key = null, offset = 0)

private fun HoldSnapshot.enterEditing(isAtEndOnEntry: Boolean): HoldPhase.Editing = HoldPhase.Editing(
    isAtEndOnEntry = isAtEndOnEntry,
    isScrolled = isScrolling,
    wasAtEnd = isAtEnd
)

private suspend fun HoldPhase.Editing.observe(snapshot: HoldSnapshot, listState: LazyListState, scope: CoroutineScope): HoldPhase =
    if (snapshot.isEditing) {
        copy(isScrolled = isScrolled || snapshot.isScrolling, wasAtEnd = snapshot.isAtEnd)
    } else {
        finishEditing(snapshot = snapshot, listState = listState, scope = scope)
    }

private suspend fun HoldPhase.Editing.finishEditing(snapshot: HoldSnapshot, listState: LazyListState, scope: CoroutineScope): HoldPhase {
    val isAtEndOnLeave: Boolean = wasAtEnd || snapshot.isAtEnd
    val shouldHold: Boolean = isAtEndOnLeave || (isAtEndOnEntry && !isScrolled)
    if (!shouldHold) {
        return HoldPhase.Idle
    }
    val holding: HoldPhase.Holding = HoldPhase.Holding(
        anchor = snapshot.anchor,
        expiry = scope.launch { delay(HOME_SCROLL_HOLD_MILLIS) }
    )
    return if (snapshot.canScrollForward) listState.holdToEnd(holding = holding) else holding
}

private suspend fun HoldPhase.Holding.observe(
    snapshot: HoldSnapshot,
    listState: LazyListState,
    wasAtEndBeforeEditing: Boolean?
): HoldPhase = when {
    snapshot.isEditing -> snapshot.enterEditing(
        isAtEndOnEntry = snapshot.entryAtEnd(
            wasAtEndBeforeEditing = wasAtEndBeforeEditing,
            hasScrolled = snapshot.isScrolling || (snapshot.canScrollForward && snapshot.anchor != anchor)
        )
    )

    expiry.isCompleted || snapshot.isScrolling -> HoldPhase.Idle

    !snapshot.canScrollForward -> copy(anchor = snapshot.anchor)

    snapshot.anchor != anchor -> HoldPhase.Idle

    else -> listState.holdToEnd(holding = this)
}

private fun HoldSnapshot.entryAtEnd(wasAtEndBeforeEditing: Boolean?, hasScrolled: Boolean): Boolean =
    if (hasScrolled) isAtEnd else wasAtEndBeforeEditing ?: isAtEnd

private fun LazyListState.isAtEnd(): Boolean = canScrollBackward && !canScrollForward

private fun LazyListState.scrollAnchor(): ScrollAnchor {
    val firstItem: LazyListItemInfo? = layoutInfo.visibleItemsInfo.firstOrNull()
    return ScrollAnchor(key = firstItem?.key, offset = firstItem?.offset ?: 0)
}

private suspend fun LazyListState.holdToEnd(holding: HoldPhase.Holding): HoldPhase = try {
    scrollToItem(index = layoutInfo.totalItemsCount - 1)
    holding.copy(anchor = scrollAnchor())
} catch (exception: CancellationException) {
    currentCoroutineContext().ensureActive()
    HoldPhase.Idle
}
