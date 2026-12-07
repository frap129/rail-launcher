package core.data.widgets

import core.data.room.dao.PendingAppWidgetDao

/** The system ids allocated by an App Widget add flow or a restored Widget rebind that has not completed yet. */
interface IPendingAppWidgetIds {
    /** Every id reserved by a flow that has not finished. */
    suspend fun get(): Set<AppWidgetId>

    /** Replaces the ids reserved by the add flow, keeping the restored Widget rebind ids. */
    suspend fun set(ids: Set<AppWidgetId>)

    /** The ids reserved by a restored Widget rebind that are not stored on their row yet. */
    suspend fun getRebindIds(): Set<AppWidgetId>

    /** Reserves [id] before it is bound to a restored Widget. */
    suspend fun addRebind(id: AppWidgetId)

    /** Forgets a reserved rebind id once it is stored on its row or freed. */
    suspend fun removeRebind(id: AppWidgetId)
}

/**
 * Stores the pending ids in Room so startup reconciliation does not free an id
 * whose configuration activity is returning after process recreation.
 */
class IPendingAppWidgetIdsImpl(private val dao: PendingAppWidgetDao) : IPendingAppWidgetIds {
    override suspend fun get(): Set<AppWidgetId> = dao.getIds()
        .mapTo(mutableSetOf(), ::AppWidgetId)

    override suspend fun set(ids: Set<AppWidgetId>) {
        dao.replace(ids.map { id -> id.value })
    }

    override suspend fun getRebindIds(): Set<AppWidgetId> = dao.getRebindIds()
        .mapTo(mutableSetOf(), ::AppWidgetId)

    override suspend fun addRebind(id: AppWidgetId) {
        dao.insertAll(listOf(PendingAppWidgetRecord(appWidgetId = id.value, isRebind = true)))
    }

    override suspend fun removeRebind(id: AppWidgetId) {
        dao.delete(appWidgetId = id.value)
    }
}
