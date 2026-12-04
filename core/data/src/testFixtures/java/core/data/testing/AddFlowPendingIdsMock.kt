package core.data.testing

import core.data.widgets.AppWidgetId
import core.data.widgets.IAddFlowPendingIds
import io.mockk.coEvery
import io.mockk.mockk

/** The mutable pending ids and recorded writes behind a [createAddFlowPendingIdsMock]. */
class AddFlowPendingIdsState {
    var ids: Set<AppWidgetId> = emptySet()
        private set
    var rebindIds: Set<AppWidgetId> = emptySet()
        private set
    val updates: MutableList<Set<AppWidgetId>> = mutableListOf()

    suspend fun set(ids: Set<AppWidgetId>) {
        this.ids = ids
        updates.add(ids)
    }

    suspend fun addRebind(id: AppWidgetId) {
        rebindIds = rebindIds + id
    }

    suspend fun removeRebind(id: AppWidgetId) {
        rebindIds = rebindIds - id
    }
}

/** A MockK [IAddFlowPendingIds] over [state]. */
fun createAddFlowPendingIdsMock(state: AddFlowPendingIdsState = AddFlowPendingIdsState()): IAddFlowPendingIds {
    val mockAddFlowPendingIds: IAddFlowPendingIds = mockk()
    coEvery { mockAddFlowPendingIds.get() } answers { state.ids + state.rebindIds }
    coEvery { mockAddFlowPendingIds.set(any()) } coAnswers { state.set(ids = firstArg()) }
    coEvery { mockAddFlowPendingIds.getRebind() } answers { state.rebindIds }
    coEvery { mockAddFlowPendingIds.addRebind(any()) } coAnswers { state.addRebind(id = firstArg()) }
    coEvery { mockAddFlowPendingIds.removeRebind(any()) } coAnswers { state.removeRebind(id = firstArg()) }
    return mockAddFlowPendingIds
}
