package core.data.widgets

import core.data.testing.InMemoryDatabaseTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IPendingAppWidgetIdsImplTest : InMemoryDatabaseTest() {
    @Test
    fun `replaces the stored add-flow ids atomically`() = databaseTest {
        val actualPendingIds: IPendingAppWidgetIds = IPendingAppWidgetIdsImpl(database.getPendingAppWidgetDao())

        actualPendingIds.set(setOf(AppWidgetId(1), AppWidgetId(2)))
        assertEquals(setOf(AppWidgetId(1), AppWidgetId(2)), actualPendingIds.get())

        actualPendingIds.set(setOf(AppWidgetId(2)))
        assertEquals(setOf(AppWidgetId(2)), actualPendingIds.get())

        actualPendingIds.set(emptySet())
        assertTrue(actualPendingIds.get().isEmpty())
    }

    @Test
    fun `keeps rebind ids when the add flow replaces its ids`() = databaseTest {
        val actualPendingIds: IPendingAppWidgetIds = IPendingAppWidgetIdsImpl(database.getPendingAppWidgetDao())
        actualPendingIds.addRebind(AppWidgetId(7))

        actualPendingIds.set(setOf(AppWidgetId(1)))

        assertEquals(setOf(AppWidgetId(1), AppWidgetId(7)), actualPendingIds.get())
        assertEquals(setOf(AppWidgetId(7)), actualPendingIds.getRebindIds())

        actualPendingIds.removeRebind(AppWidgetId(7))

        assertEquals(setOf(AppWidgetId(1)), actualPendingIds.get())
        assertTrue(actualPendingIds.getRebindIds().isEmpty())
    }
}
