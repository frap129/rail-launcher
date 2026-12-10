package core.data.widgets

import androidx.room.RoomDatabase
import core.data.room.AppDatabase
import core.data.room.dao.WidgetAreaDao
import core.data.testing.InMemoryDatabaseTest
import core.data.testing.createAppWidgetHostMock
import core.data.testing.createLaunchableRepositoryMock
import core.data.testing.createWidgetSettingsRepositoryMock
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetAreaSeedCallbackTest : InMemoryDatabaseTest() {
    override fun configureDatabaseBuilder(builder: RoomDatabase.Builder<AppDatabase>): RoomDatabase.Builder<AppDatabase> =
        builder.addCallback(WidgetAreaSeedCallback())

    @Test
    fun `fresh database seeds one place with a Header`() = databaseTest {
        assertSingleSeededHeader(database)
    }

    private suspend fun assertSingleSeededHeader(database: AppDatabase) {
        val dao: WidgetAreaDao = database.getWidgetAreaDao()
        val mockHost: IAppWidgetHostSource = createAppWidgetHostMock()
        val reconciler: IWidgetLifecycleReconcilerImpl =
            createWidgetLifecycleReconciler(dao = dao, host = mockHost)
        reconciler.reconcileAtStartup(pendingIds = emptySet())
        val actualPlaces: List<WidgetPlace> = IWidgetAreaRepositoryImpl(
            widgetAreaDao = dao,
            appWidgetHost = mockHost,
            lifecycleReconciler = reconciler,
            settingsRepository = createWidgetSettingsRepositoryMock(),
            launchableRepository = createLaunchableRepositoryMock()
        ).places.first()
        assertEquals(1, actualPlaces.size)
        val actualWidgets: List<PlacedWidget> = actualPlaces.single().widgets
        assertEquals(1, actualWidgets.size)
        assertTrue(actualWidgets.single() is PlacedWidget.Header)
    }
}
