package core.data.testing

import core.data.widgets.AppWidgetId
import core.data.widgets.IPendingAppWidgetIds
import io.mockk.coEvery
import io.mockk.mockk

/** The mutable pending ids and recorded writes behind a [createPendingAppWidgetIdsMock]. */
class PendingAppWidgetIdsState {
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

/** A MockK [IPendingAppWidgetIds] over [state]. */
fun createPendingAppWidgetIdsMock(state: PendingAppWidgetIdsState = PendingAppWidgetIdsState()): IPendingAppWidgetIds {
    val mockPendingAppWidgetIds: IPendingAppWidgetIds = mockk()
    coEvery { mockPendingAppWidgetIds.get() } answers { state.ids + state.rebindIds }
    coEvery { mockPendingAppWidgetIds.set(any()) } coAnswers { state.set(ids = firstArg()) }
    coEvery { mockPendingAppWidgetIds.getRebindIds() } answers { state.rebindIds }
    coEvery { mockPendingAppWidgetIds.addRebind(any()) } coAnswers { state.addRebind(id = firstArg()) }
    coEvery { mockPendingAppWidgetIds.removeRebind(any()) } coAnswers { state.removeRebind(id = firstArg()) }
    return mockPendingAppWidgetIds
}
