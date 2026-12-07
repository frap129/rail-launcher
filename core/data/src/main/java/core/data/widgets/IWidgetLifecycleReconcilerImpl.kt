package core.data.widgets

import core.data.launchables.LaunchableState
import core.data.profiles.IProfileSource
import core.data.profiles.awaitLoaded
import core.data.room.dao.WidgetAreaDao
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber

/** Keeps Rail's App Widget database in step with the ids and providers the system knows. */
class IWidgetLifecycleReconcilerImpl(
    private val dao: WidgetAreaDao,
    private val host: IAppWidgetHostSource,
    private val profileSource: IProfileSource,
    private val pendingIdStore: IPendingAppWidgetIds
) : IWidgetLifecycleReconciler {
    private val mutex: Mutex = Mutex()
    private val startupReconciled: MutableStateFlow<Boolean> = MutableStateFlow(false)
    private val removed: MutableSharedFlow<AppWidgetId> = MutableSharedFlow(
        extraBufferCapacity = 32,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    override val isStartupReconciled: StateFlow<Boolean> = startupReconciled.asStateFlow()

    override val removedIds: Flow<AppWidgetId> = removed.asSharedFlow()

    override suspend fun reconcileAtStartup(pendingIds: Set<AppWidgetId>) {
        profileSource.awaitLoaded()
        mutex.withLock {
            if (startupReconciled.value) {
                return
            }
            val interruptedRebindIds: Set<Int> = cleanUpInterruptedRebinds()
            rebindRestoredWidgets()
            val stored: List<WidgetRecord> = dao.getAppWidgets()
            val storedIds: Set<Int> = stored.mapNotNull { widget -> widget.appWidgetId }.toSet()
            val protectedIds: Set<Int> = pendingIds.mapTo(mutableSetOf()) { id -> id.value }
            val systemIds: Set<Int> = host.boundIds().mapTo(mutableSetOf()) { id -> id.value }

            (systemIds - storedIds - protectedIds - interruptedRebindIds).forEach { id -> host.deleteId(AppWidgetId(id)) }

            val dead: List<WidgetRecord> = stored.filter { widget ->
                if (widget.needsBinding) return@filter false
                val appWidgetId: Int = widget.appWidgetId ?: return@filter false
                appWidgetId !in systemIds && appWidgetId !in protectedIds
            }
            if (dead.isNotEmpty()) {
                dao.inTransaction {
                    val placeIds: List<Long> = dead.map { widget -> widget.placeId }.distinct()
                    dao.deleteWidgetsByAppWidgetIds(dead.mapNotNull { widget -> widget.appWidgetId })
                    placeIds.forEach { placeId -> applyPlaceLayout(dao = dao, host = host, placeId = placeId) }
                }
                dead.forEach { widget ->
                    widget.appWidgetId?.let { id -> removed.tryEmit(AppWidgetId(id)) }
                }
            }
            startupReconciled.value = true
        }
    }

    /**
     * Frees the ids a previous process reserved for a restored Widget rebind but never stored
     * on its row, so an interrupted rebind cannot leak a system id. Returns the freed ids.
     */
    private suspend fun cleanUpInterruptedRebinds(): Set<Int> {
        val storedIds: Set<Int> = dao.getAppWidgets().mapNotNull { widget -> widget.appWidgetId }.toSet()
        val freedIds: MutableSet<Int> = mutableSetOf()
        pendingIdStore.getRebindIds().forEach { id ->
            if (id.value !in storedIds) {
                host.deleteId(id)
                freedIds.add(id.value)
            }
            pendingIdStore.removeRebind(id)
        }
        return freedIds
    }

    /** Rebinds every restored App Widget, one row at a time so one failure cannot stop the rest. */
    private suspend fun rebindRestoredWidgets() {
        dao.getAppWidgets().filter { widget -> widget.appWidgetId == null }.forEach { widget ->
            runCatching { rebindRestoredWidget(widget = widget) }
                .onFailure { exception -> Timber.e(exception, "Could not rebind a restored App Widget") }
        }
    }

    /**
     * Binds a restored App Widget, whose App Widget id from the Backup file is gone, to a
     * fresh system id. A Widget whose provider is missing is left to [removeGoneProviders],
     * and a refused bind keeps its id and a Needs binding placeholder.
     */
    private suspend fun rebindRestoredWidget(widget: WidgetRecord) {
        val provider: WidgetProvider = widget.provider?.let(WidgetProvider::fromKey) ?: run {
            Timber.w("A restored App Widget has no provider to bind")
            return
        }
        val profileSerial: Long = widget.profileSerial ?: run {
            Timber.w("A restored App Widget has no Profile to bind")
            return
        }
        if (host.providerAvailability(provider = provider, profileSerial = profileSerial) != WidgetAvailability.Available) {
            return
        }
        val info: WidgetProviderInfo? = host.providerInfo(provider = provider, profileSerial = profileSerial)
        if (info == null) {
            Timber.w("Could not read the restored %s App Widget provider", provider.key)
        }
        val needsConfiguration: Boolean = info?.needsConfiguration ?: true
        val id: AppWidgetId = host.allocateId()
        try {
            pendingIdStore.addRebind(id)
            val isBound: Boolean = host.bindIfAllowed(
                request = BindRequest(id = id, provider = provider, profileSerial = profileSerial)
            )
            dao.setAppWidgetId(
                widgetId = widget.id,
                appWidgetId = id.value,
                needsBinding = !isBound,
                needsConfiguration = needsConfiguration
            )
        } catch (exception: Exception) {
            host.deleteId(id)
            throw exception
        } finally {
            pendingIdStore.removeRebind(id)
        }
    }

    override suspend fun removeGoneProviders() {
        profileSource.awaitLoaded()
        mutex.withLock {
            val gone: List<WidgetRecord> = dao.getAppWidgets().filter { widget ->
                widget.availability(host = host) == WidgetAvailability.Gone
            }
            if (gone.isEmpty()) {
                return
            }
            dao.inTransaction {
                gone.forEach { widget ->
                    dao.deleteWidgets(listOf(widget.id))
                    applyPlaceLayout(dao = dao, host = host, placeId = widget.placeId)
                }
            }
            gone.forEach { widget ->
                widget.appWidgetId?.let { id ->
                    host.deleteId(AppWidgetId(id))
                    removed.tryEmit(AppWidgetId(id))
                }
            }
        }
    }

    // Package and Profile changes reach providerChanges, so other Launchable State updates (names,
    // icons, Launch counts) never need a scan of the stored App Widgets.
    @OptIn(ExperimentalCoroutinesApi::class)
    override suspend fun removeGoneProvidersWhenAppListReady(launchableState: Flow<LaunchableState>, providerChanges: Flow<Unit>) {
        launchableState
            .map { state -> state.isAppListReady }
            .distinctUntilChanged()
            .flatMapLatest { isAppListReady -> if (isAppListReady) providerChanges.onStart { emit(Unit) } else emptyFlow() }
            .collect { removeGoneProviders() }
    }
}

/** Resolves a stored App Widget's availability, defaulting malformed rows to Available. */
internal fun WidgetRecord.availability(host: IAppWidgetHostSource): WidgetAvailability {
    val provider: WidgetProvider = provider?.let(WidgetProvider::fromKey) ?: return WidgetAvailability.Available
    val profileSerial: Long = profileSerial ?: return WidgetAvailability.Available
    val appWidgetId: Int? = appWidgetId
    val availability: WidgetAvailability = if (appWidgetId == null || needsBinding) {
        val providerAvailability: WidgetAvailability = host.providerAvailability(provider = provider, profileSerial = profileSerial)
        if (needsBinding && providerAvailability == WidgetAvailability.Available) {
            WidgetAvailability.NeedsBinding
        } else {
            providerAvailability
        }
    } else {
        host.availability(id = AppWidgetId(appWidgetId), provider = provider, profileSerial = profileSerial)
    }
    return if (availability == WidgetAvailability.Available && needsConfiguration) {
        WidgetAvailability.NeedsConfiguration
    } else {
        availability
    }
}
