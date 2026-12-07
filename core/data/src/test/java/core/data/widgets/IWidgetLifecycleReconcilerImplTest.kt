package core.data.widgets

import app.cash.turbine.test
import core.data.icons.model.Icon
import core.data.launchables.LaunchableReadiness
import core.data.launchables.LaunchableState
import core.data.room.dao.WidgetAreaDao
import core.data.testing.AppWidgetHostState
import core.data.testing.InMemoryDatabaseTest
import core.data.testing.ProfileSourceState
import core.data.testing.createAppWidgetHostMock
import core.data.testing.createLaunchableState
import core.data.testing.createProfileSourceMock
import io.mockk.every
import io.mockk.verify
import io.mockk.verifyOrder
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val HIDDEN_APP_KEY: String = "com.example.hidden"

@OptIn(ExperimentalCoroutinesApi::class)
class IWidgetLifecycleReconcilerImplTest : InMemoryDatabaseTest() {
    @Test
    fun `frees system ids with no stored row`() = databaseTest {
        val dao: WidgetAreaDao = widgetAreaDao()
        val boundIds: MutableSet<AppWidgetId> = mutableSetOf(AppWidgetId(7), AppWidgetId(8))
        val mockHost: IAppWidgetHostSource = createAppWidgetHostMock(boundIdsProvider = { boundIds })
        val reconciler: IWidgetLifecycleReconcilerImpl =
            createWidgetLifecycleReconciler(dao = dao, host = mockHost)

        reconciler.reconcileAtStartup(pendingIds = emptySet())

        verifyOrder {
            mockHost.deleteId(id = AppWidgetId(7))
            mockHost.deleteId(id = AppWidgetId(8))
        }
        verify(exactly = 2) { mockHost.deleteId(any()) }
        assertTrue(reconciler.isStartupReconciled.value)
    }

    @Test
    fun `keeps an id that belongs to a pending add flow`() = databaseTest {
        val dao: WidgetAreaDao = widgetAreaDao()
        val boundIds: MutableSet<AppWidgetId> = mutableSetOf(AppWidgetId(7))
        val mockHost: IAppWidgetHostSource = createAppWidgetHostMock(boundIdsProvider = { boundIds })
        val reconciler: IWidgetLifecycleReconcilerImpl =
            createWidgetLifecycleReconciler(dao = dao, host = mockHost)

        reconciler.reconcileAtStartup(pendingIds = setOf(AppWidgetId(7)))

        verify(exactly = 0) { mockHost.deleteId(any()) }
    }

    @Test
    fun `deletes stored rows whose system id is gone and emits them`() = databaseTest {
        val dao: WidgetAreaDao = widgetAreaDao()
        seedWidgetArea(
            places = listOf(WidgetPlaceRecord(id = 1L, position = 0)),
            widgets = listOf(appWidget(appWidgetId = 42))
        )
        val mockHost: IAppWidgetHostSource = createAppWidgetHostMock()
        val reconciler: IWidgetLifecycleReconcilerImpl =
            createWidgetLifecycleReconciler(dao = dao, host = mockHost)

        reconciler.removedIds.test {
            reconciler.reconcileAtStartup(pendingIds = emptySet())
            assertEquals(AppWidgetId(42), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        assertTrue(dao.getAppWidgets().isEmpty())
        assertTrue(dao.observePlaces().first().isEmpty())
    }

    @Test
    fun `keeps a stored row whose id belongs to a pending add flow`() = databaseTest {
        val dao: WidgetAreaDao = widgetAreaDao()
        seedWidgetArea(
            places = listOf(WidgetPlaceRecord(id = 1L, position = 0)),
            widgets = listOf(appWidget(appWidgetId = 42))
        )
        val mockHost: IAppWidgetHostSource = createAppWidgetHostMock()
        val reconciler: IWidgetLifecycleReconcilerImpl =
            createWidgetLifecycleReconciler(dao = dao, host = mockHost)

        reconciler.reconcileAtStartup(pendingIds = setOf(AppWidgetId(42)))

        assertEquals(1, dao.getAppWidgets().size)
    }

    @Test
    fun `removes a widget whose provider package is gone`() = databaseTest {
        val dao: WidgetAreaDao = widgetAreaDao()
        seedWidgetArea(
            places = listOf(WidgetPlaceRecord(id = 1L, position = 0)),
            widgets = listOf(appWidget(appWidgetId = 42))
        )
        val mockHost: IAppWidgetHostSource = createAppWidgetHostMock(
            availabilityProvider = { WidgetAvailability.Gone }
        )
        val reconciler: IWidgetLifecycleReconcilerImpl =
            createWidgetLifecycleReconciler(dao = dao, host = mockHost)

        reconciler.removedIds.test {
            reconciler.removeGoneProviders()
            assertEquals(AppWidgetId(42), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        verify(exactly = 1) { mockHost.deleteId(id = AppWidgetId(42)) }
        assertTrue(dao.getAppWidgets().isEmpty())
        assertTrue(dao.observePlaces().first().isEmpty())
    }

    @Test
    fun `removes gone providers only once the live App List is ready`() = databaseTest {
        val dao: WidgetAreaDao = widgetAreaDao()
        seedWidgetArea(
            places = listOf(WidgetPlaceRecord(id = 1L, position = 0)),
            widgets = listOf(appWidget(appWidgetId = 42))
        )
        val mockHost: IAppWidgetHostSource = createAppWidgetHostMock(
            availabilityProvider = { WidgetAvailability.Gone }
        )
        val reconciler: IWidgetLifecycleReconcilerImpl =
            createWidgetLifecycleReconciler(dao = dao, host = mockHost)
        val inputNotReadyStages: List<LaunchableReadiness> = listOf(
            LaunchableReadiness.Loading,
            LaunchableReadiness.LastKnownHomeReady,
            LaunchableReadiness.LastKnownAppListReady,
            LaunchableReadiness.HomeReady
        )
        val inputLaunchableState: MutableStateFlow<LaunchableState> = MutableStateFlow(
            createLaunchableState(groups = emptyList(), readiness = inputNotReadyStages.first())
        )
        val collection = backgroundScope.launch {
            reconciler.removeGoneProvidersWhenAppListReady(
                launchableState = inputLaunchableState,
                providerChanges = MutableSharedFlow()
            )
        }
        try {
            inputNotReadyStages.forEachIndexed { inputIndex, inputReadiness ->
                if (inputIndex > 0) {
                    inputLaunchableState.value = createLaunchableState(groups = emptyList(), readiness = inputReadiness)
                }
                finishPendingWork()

                assertEquals("at $inputReadiness", 1, dao.getAppWidgets().size)
                verify(exactly = 0) { mockHost.deleteId(any()) }
            }

            inputLaunchableState.value =
                createLaunchableState(groups = emptyList(), readiness = LaunchableReadiness.AppListReady)
            finishPendingWork()

            assertTrue(dao.getAppWidgets().isEmpty())
            verify(exactly = 1) { mockHost.deleteId(id = AppWidgetId(42)) }
        } finally {
            collection.cancel()
        }
    }

    @Test
    fun `scans for gone providers on provider changes, not on every Launchable State update`() = databaseTest {
        seedWidgetArea(
            places = listOf(WidgetPlaceRecord(id = 1L, position = 0)),
            widgets = listOf(appWidget(appWidgetId = 42))
        )
        val mockHost: IAppWidgetHostSource = createAppWidgetHostMock()
        val reconciler: IWidgetLifecycleReconcilerImpl =
            createWidgetLifecycleReconciler(dao = widgetAreaDao(), host = mockHost)
        val inputLaunchableState: MutableStateFlow<LaunchableState> = MutableStateFlow(createLaunchableState(groups = emptyList()))
        val inputProviderChanges: MutableSharedFlow<Unit> = MutableSharedFlow()
        val collection = backgroundScope.launch {
            reconciler.removeGoneProvidersWhenAppListReady(
                launchableState = inputLaunchableState,
                providerChanges = inputProviderChanges
            )
        }
        try {
            finishPendingWork()
            verify(exactly = 1) { mockHost.availability(any(), any(), any()) }

            inputLaunchableState.value = createLaunchableState(groups = emptyList(), hiddenKeys = setOf(HIDDEN_APP_KEY))
            finishPendingWork()
            verify(exactly = 1) { mockHost.availability(any(), any(), any()) }

            inputProviderChanges.emit(Unit)
            finishPendingWork()
            verify(exactly = 2) { mockHost.availability(any(), any(), any()) }
        } finally {
            collection.cancel()
        }
    }

    @Test
    fun `keeps a widget that is only temporarily unavailable`() = databaseTest {
        val dao: WidgetAreaDao = widgetAreaDao()
        seedWidgetArea(
            places = listOf(WidgetPlaceRecord(id = 1L, position = 0)),
            widgets = listOf(appWidget(appWidgetId = 42))
        )
        val mockHost: IAppWidgetHostSource = createAppWidgetHostMock(
            availabilityProvider = { WidgetAvailability.Updating }
        )
        val reconciler: IWidgetLifecycleReconcilerImpl =
            createWidgetLifecycleReconciler(dao = dao, host = mockHost)

        reconciler.removeGoneProviders()

        assertEquals(1, dao.getAppWidgets().size)
        verify(exactly = 0) { mockHost.deleteId(any()) }
    }

    @Test
    fun `keeps a Pop-up widget at startup while its system id is bound`() = databaseTest {
        val dao: WidgetAreaDao = widgetAreaDao()
        seedWidgetArea(
            places = listOf(WidgetPlaceRecord(id = 1L, position = 0, ownerKey = "owner-key")),
            widgets = listOf(appWidget(appWidgetId = 42))
        )
        val boundIds: MutableSet<AppWidgetId> = mutableSetOf(AppWidgetId(42))
        val mockHost: IAppWidgetHostSource = createAppWidgetHostMock(boundIdsProvider = { boundIds })
        val reconciler: IWidgetLifecycleReconcilerImpl =
            createWidgetLifecycleReconciler(dao = dao, host = mockHost)

        reconciler.reconcileAtStartup(pendingIds = emptySet())

        assertEquals(1, dao.getAppWidgets().size)
        verify(exactly = 0) { mockHost.deleteId(any()) }
    }

    @Test
    fun `removes a Pop-up widget whose provider is gone`() = databaseTest {
        val dao: WidgetAreaDao = widgetAreaDao()
        seedWidgetArea(
            places = listOf(WidgetPlaceRecord(id = 1L, position = 0, ownerKey = "owner-key")),
            widgets = listOf(appWidget(appWidgetId = 42))
        )
        val mockHost: IAppWidgetHostSource = createAppWidgetHostMock(
            availabilityProvider = { WidgetAvailability.Gone }
        )
        val reconciler: IWidgetLifecycleReconcilerImpl =
            createWidgetLifecycleReconciler(dao = dao, host = mockHost)

        reconciler.removeGoneProviders()

        verify(exactly = 1) { mockHost.deleteId(id = AppWidgetId(42)) }
        assertTrue(dao.getAppWidgets().isEmpty())
        assertTrue(dao.observePlaces().first().isEmpty())
    }

    @Test
    fun `waits for the Profiles before reconciling the stored layout`() = databaseTest {
        val dao: WidgetAreaDao = widgetAreaDao()
        seedWidgetArea(
            places = listOf(WidgetPlaceRecord(id = 1L, position = 0, heightDp = 20)),
            widgets = listOf(appWidget(appWidgetId = 42), appWidget(appWidgetId = 43))
        )
        val inputProfileState: ProfileSourceState = ProfileSourceState(isLoaded = false)
        val inputHostState: AppWidgetHostState = AppWidgetHostState().apply {
            providerInfoById[AppWidgetId(43)] = providerInfo(minHeightDp = 300)
        }
        val mockHost: IAppWidgetHostSource = createAppWidgetHostMock(
            state = inputHostState,
            boundIdsProvider = { setOf(AppWidgetId(43)) }
        )
        val reconciler: IWidgetLifecycleReconcilerImpl = createWidgetLifecycleReconciler(
            dao = dao,
            host = mockHost,
            profileSource = createProfileSourceMock(state = inputProfileState)
        )
        val startupReconciliation: Deferred<Unit> = async { reconciler.reconcileAtStartup(pendingIds = emptySet()) }
        runCurrent()

        assertFalse(reconciler.isStartupReconciled.value)
        assertEquals(20, dao.getPlace(placeId = 1L)?.heightDp)
        assertEquals(2, dao.getAppWidgets().size)
        verify(exactly = 0) { mockHost.providerInfo(AppWidgetId(43)) }

        inputProfileState.isLoaded.value = true
        runCurrent()
        startupReconciliation.await()

        assertTrue(reconciler.isStartupReconciled.value)
        assertEquals(300, dao.getPlace(placeId = 1L)?.heightDp)
        assertEquals(1, dao.getAppWidgets().size)
    }

    @Test
    fun `rebinds a restored widget to a fresh system id`() = databaseTest {
        val dao: WidgetAreaDao = widgetAreaDao()
        seedWidgetArea(
            places = listOf(WidgetPlaceRecord(id = 1L, position = 0)),
            widgets = listOf(restoredAppWidget())
        )
        val state: AppWidgetHostState = AppWidgetHostState(providers = listOf(providerInfo()))
        val mockHost: IAppWidgetHostSource = createAppWidgetHostMock(
            state = state,
            boundIdsProvider = { state.allocatedIds.toSet() }
        )
        val reconciler: IWidgetLifecycleReconcilerImpl =
            createWidgetLifecycleReconciler(dao = dao, host = mockHost)

        reconciler.reconcileAtStartup(pendingIds = emptySet())

        assertEquals(listOf(AppWidgetId(1)), state.allocatedIds)
        verify(exactly = 1) {
            mockHost.bindIfAllowed(
                BindRequest(id = AppWidgetId(1), provider = TEST_PROVIDER, profileSerial = 0L)
            )
        }
        val actualWidget: WidgetRecord = dao.getAppWidgets().single()
        assertEquals(1, actualWidget.appWidgetId)
        assertFalse(actualWidget.needsBinding)
        assertFalse(actualWidget.needsConfiguration)
        assertTrue(database.getPendingAppWidgetDao().getRebindIds().isEmpty())
        assertTrue(reconciler.isStartupReconciled.value)
    }

    @Test
    fun `keeps a refused bind as a needs-binding placeholder with its id`() = databaseTest {
        val dao: WidgetAreaDao = widgetAreaDao()
        seedWidgetArea(
            places = listOf(WidgetPlaceRecord(id = 1L, position = 0)),
            widgets = listOf(restoredAppWidget())
        )
        val state: AppWidgetHostState = AppWidgetHostState(
            providers = listOf(providerInfo()),
            bindResults = listOf(false)
        )
        val mockHost: IAppWidgetHostSource = createAppWidgetHostMock(
            state = state,
            boundIdsProvider = { state.allocatedIds.toSet() }
        )
        val reconciler: IWidgetLifecycleReconcilerImpl =
            createWidgetLifecycleReconciler(dao = dao, host = mockHost)

        reconciler.reconcileAtStartup(pendingIds = emptySet())

        val actualWidget: WidgetRecord = dao.getAppWidgets().single()
        assertEquals(1, actualWidget.appWidgetId)
        assertTrue(actualWidget.needsBinding)
        assertEquals(WidgetAvailability.NeedsBinding, actualWidget.availability(host = mockHost))
        assertTrue(state.deletedIds.isEmpty())
        assertTrue(database.getPendingAppWidgetDao().getRebindIds().isEmpty())
    }

    @Test
    fun `marks a rebound widget that needs configuring`() = databaseTest {
        val dao: WidgetAreaDao = widgetAreaDao()
        seedWidgetArea(
            places = listOf(WidgetPlaceRecord(id = 1L, position = 0)),
            widgets = listOf(restoredAppWidget())
        )
        val state: AppWidgetHostState = AppWidgetHostState(
            providers = listOf(providerInfo(needsConfiguration = true))
        )
        val mockHost: IAppWidgetHostSource = createAppWidgetHostMock(
            state = state,
            boundIdsProvider = { state.allocatedIds.toSet() }
        )
        val reconciler: IWidgetLifecycleReconcilerImpl =
            createWidgetLifecycleReconciler(dao = dao, host = mockHost)

        reconciler.reconcileAtStartup(pendingIds = emptySet())

        val actualWidget: WidgetRecord = dao.getAppWidgets().single()
        assertEquals(1, actualWidget.appWidgetId)
        assertTrue(actualWidget.needsConfiguration)
        assertEquals(WidgetAvailability.NeedsConfiguration, actualWidget.availability(host = mockHost))
    }

    @Test
    fun `treats a restored widget with no provider info as needing configuring`() = databaseTest {
        val dao: WidgetAreaDao = widgetAreaDao()
        seedWidgetArea(
            places = listOf(WidgetPlaceRecord(id = 1L, position = 0)),
            widgets = listOf(restoredAppWidget())
        )
        val state: AppWidgetHostState = AppWidgetHostState(providers = emptyList())
        val mockHost: IAppWidgetHostSource = createAppWidgetHostMock(
            state = state,
            boundIdsProvider = { state.allocatedIds.toSet() }
        )
        val reconciler: IWidgetLifecycleReconcilerImpl =
            createWidgetLifecycleReconciler(dao = dao, host = mockHost)

        reconciler.reconcileAtStartup(pendingIds = emptySet())

        val actualWidget: WidgetRecord = dao.getAppWidgets().single()
        assertEquals(1, actualWidget.appWidgetId)
        assertTrue(actualWidget.needsConfiguration)
    }

    @Test
    fun `leaves a restored widget whose provider is gone to the existing cleanup`() = databaseTest {
        val dao: WidgetAreaDao = widgetAreaDao()
        seedWidgetArea(
            places = listOf(WidgetPlaceRecord(id = 1L, position = 0)),
            widgets = listOf(restoredAppWidget())
        )
        val state: AppWidgetHostState = AppWidgetHostState().apply {
            providerAvailability = { _, _ -> WidgetAvailability.Gone }
        }
        val mockHost: IAppWidgetHostSource = createAppWidgetHostMock(state = state)
        val reconciler: IWidgetLifecycleReconcilerImpl =
            createWidgetLifecycleReconciler(dao = dao, host = mockHost)

        reconciler.reconcileAtStartup(pendingIds = emptySet())

        assertTrue(state.allocatedIds.isEmpty())
        assertEquals(1, dao.getAppWidgets().size)

        reconciler.removeGoneProviders()

        assertTrue(dao.getAppWidgets().isEmpty())
        assertTrue(dao.observePlaces().first().isEmpty())
    }

    @Test
    fun `leaves a restored widget until its provider is available`() = databaseTest {
        val dao: WidgetAreaDao = widgetAreaDao()
        seedWidgetArea(
            places = listOf(WidgetPlaceRecord(id = 1L, position = 0)),
            widgets = listOf(restoredAppWidget())
        )
        val state: AppWidgetHostState = AppWidgetHostState(providers = listOf(providerInfo())).apply {
            providerAvailability = { _, _ -> WidgetAvailability.Updating }
        }
        val mockHost: IAppWidgetHostSource = createAppWidgetHostMock(state = state)
        val reconciler: IWidgetLifecycleReconcilerImpl =
            createWidgetLifecycleReconciler(dao = dao, host = mockHost)

        reconciler.reconcileAtStartup(pendingIds = emptySet())

        assertTrue(state.allocatedIds.isEmpty())
        assertNull(dao.getAppWidgets().single().appWidgetId)
        assertTrue(reconciler.isStartupReconciled.value)
    }

    @Test
    fun `finishes reconciliation when one restored widget throws`() = databaseTest {
        val dao: WidgetAreaDao = widgetAreaDao()
        seedWidgetArea(
            places = listOf(WidgetPlaceRecord(id = 1L, position = 0)),
            widgets = listOf(
                restoredAppWidget(widgetId = 1L),
                restoredAppWidget(widgetId = 2L)
            )
        )
        val state: AppWidgetHostState = AppWidgetHostState(providers = listOf(providerInfo()))
        val mockHost: IAppWidgetHostSource = createAppWidgetHostMock(
            state = state,
            boundIdsProvider = { setOf(AppWidgetId(1)) }
        )
        every { mockHost.allocateId() } throws IllegalStateException("The host is unavailable") andThen AppWidgetId(1)
        val reconciler: IWidgetLifecycleReconcilerImpl =
            createWidgetLifecycleReconciler(dao = dao, host = mockHost)

        reconciler.reconcileAtStartup(pendingIds = emptySet())

        val actualWidgets: List<WidgetRecord> = dao.getAppWidgets()
        assertNull(actualWidgets.first().appWidgetId)
        assertEquals(1, actualWidgets.last().appWidgetId)
        assertTrue(reconciler.isStartupReconciled.value)
    }

    @Test
    fun `rebinds every page of a restored stack`() = databaseTest {
        val dao: WidgetAreaDao = widgetAreaDao()
        seedWidgetArea(
            places = listOf(WidgetPlaceRecord(id = 1L, position = 0)),
            widgets = listOf(
                restoredAppWidget(widgetId = 1L, pagePosition = 0),
                restoredAppWidget(widgetId = 2L, pagePosition = 1)
            )
        )
        val state: AppWidgetHostState = AppWidgetHostState(providers = listOf(providerInfo()))
        val mockHost: IAppWidgetHostSource = createAppWidgetHostMock(
            state = state,
            boundIdsProvider = { state.allocatedIds.toSet() }
        )
        val reconciler: IWidgetLifecycleReconcilerImpl =
            createWidgetLifecycleReconciler(dao = dao, host = mockHost)

        reconciler.reconcileAtStartup(pendingIds = emptySet())

        assertEquals(listOf(1, 2), dao.getAppWidgets().map { widget -> widget.appWidgetId })
        assertEquals(listOf(AppWidgetId(1), AppWidgetId(2)), state.allocatedIds)
    }

    @Test
    fun `leaves a stored widget with an id alone`() = databaseTest {
        val dao: WidgetAreaDao = widgetAreaDao()
        seedWidgetArea(
            places = listOf(WidgetPlaceRecord(id = 1L, position = 0)),
            widgets = listOf(appWidget(appWidgetId = 42))
        )
        val state: AppWidgetHostState = AppWidgetHostState(providers = listOf(providerInfo()))
        val mockHost: IAppWidgetHostSource = createAppWidgetHostMock(
            state = state,
            boundIdsProvider = { setOf(AppWidgetId(42)) }
        )
        val reconciler: IWidgetLifecycleReconcilerImpl =
            createWidgetLifecycleReconciler(dao = dao, host = mockHost)

        reconciler.reconcileAtStartup(pendingIds = emptySet())

        assertTrue(state.allocatedIds.isEmpty())
        assertEquals(42, dao.getAppWidgets().single().appWidgetId)
    }

    @Test
    fun `frees a rebind id that was never stored on its row`() = databaseTest {
        val dao: WidgetAreaDao = widgetAreaDao()
        val pendingId: IPendingAppWidgetIds = IPendingAppWidgetIdsImpl(database.getPendingAppWidgetDao())
        pendingId.addRebind(AppWidgetId(7))
        val state: AppWidgetHostState = AppWidgetHostState()
        val mockHost: IAppWidgetHostSource = createAppWidgetHostMock(
            state = state,
            boundIdsProvider = { setOf(AppWidgetId(7)) }
        )
        val reconciler: IWidgetLifecycleReconcilerImpl =
            createWidgetLifecycleReconciler(dao = dao, host = mockHost, pendingIdStore = pendingId)

        reconciler.reconcileAtStartup(pendingIds = emptySet())

        verify(exactly = 1) { mockHost.deleteId(id = AppWidgetId(7)) }
        assertTrue(pendingId.getRebindIds().isEmpty())
    }

    @Test
    fun `keeps a rebind id that is stored on its row`() = databaseTest {
        val dao: WidgetAreaDao = widgetAreaDao()
        seedWidgetArea(
            places = listOf(WidgetPlaceRecord(id = 1L, position = 0)),
            widgets = listOf(restoredAppWidget().copy(appWidgetId = 7, needsBinding = true))
        )
        val pendingId: IPendingAppWidgetIds = IPendingAppWidgetIdsImpl(database.getPendingAppWidgetDao())
        pendingId.addRebind(AppWidgetId(7))
        val mockHost: IAppWidgetHostSource = createAppWidgetHostMock()
        val reconciler: IWidgetLifecycleReconcilerImpl =
            createWidgetLifecycleReconciler(dao = dao, host = mockHost, pendingIdStore = pendingId)

        reconciler.reconcileAtStartup(pendingIds = emptySet())

        verify(exactly = 0) { mockHost.deleteId(any()) }
        assertEquals(7, dao.getAppWidgets().single().appWidgetId)
        assertTrue(pendingId.getRebindIds().isEmpty())
    }

    @Test
    fun `reconciles at startup only once`() = databaseTest {
        val dao: WidgetAreaDao = widgetAreaDao()
        val boundIds: MutableSet<AppWidgetId> = mutableSetOf()
        val mockHost: IAppWidgetHostSource = createAppWidgetHostMock(boundIdsProvider = { boundIds })
        val reconciler: IWidgetLifecycleReconcilerImpl =
            createWidgetLifecycleReconciler(dao = dao, host = mockHost)

        reconciler.reconcileAtStartup(pendingIds = emptySet())
        boundIds += AppWidgetId(9)
        reconciler.reconcileAtStartup(pendingIds = emptySet())

        verify(exactly = 0) { mockHost.deleteId(any()) }
        assertTrue(reconciler.isStartupReconciled.value)
    }

    private fun appWidget(appWidgetId: Int): WidgetRecord = WidgetRecord(
        placeId = 1L,
        pagePosition = 0,
        kind = WidgetKind.APP_WIDGET,
        appWidgetId = appWidgetId,
        provider = "com.example/ExampleWidget",
        profileSerial = 0L
    )

    private fun restoredAppWidget(widgetId: Long = 0L, pagePosition: Int = 0): WidgetRecord = WidgetRecord(
        id = widgetId,
        placeId = 1L,
        pagePosition = pagePosition,
        kind = WidgetKind.APP_WIDGET,
        provider = TEST_PROVIDER.key,
        profileSerial = 0L
    )

    private fun providerInfo(minHeightDp: Int = 80, needsConfiguration: Boolean = false): WidgetProviderInfo = WidgetProviderInfo(
        provider = TEST_PROVIDER,
        profileSerial = 0L,
        appPackageName = "com.example",
        appLabel = "Example",
        appIcon = Icon.RailIcon(resId = 1),
        label = "Widget",
        description = null,
        defaultSize = WidgetSize(widthDp = 100, heightDp = 80),
        cellSize = null,
        minHeightDp = minHeightDp,
        minResizeHeightDp = 0,
        maxResizeHeightDp = null,
        needsConfiguration = needsConfiguration,
        isReconfigurable = false,
        hasConfigureActivity = needsConfiguration,
        isWorkProfile = false
    )

    private companion object {
        val TEST_PROVIDER: WidgetProvider = WidgetProvider(packageName = "com.example", className = "ExampleWidget")
    }
}
