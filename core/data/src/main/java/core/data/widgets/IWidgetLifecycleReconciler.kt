package core.data.widgets

import core.data.launchables.LaunchableState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** Keeps Rail's App Widget database in step with the ids and providers the system knows. */
interface IWidgetLifecycleReconciler {
    /** True once [reconcileAtStartup] has completed, so App Widgets can be rendered. */
    val isStartupReconciled: StateFlow<Boolean>

    /** App Widget ids whose database row was removed by reconciliation. */
    val removedIds: Flow<AppWidgetId>

    /**
     * Rebinds restored App Widgets that have no system id, frees system ids Rail has no
     * row for and drops rows whose system id is gone. Waits for the Profiles, so provider
     * lookups see every Profile. Ids in [pendingIds] belong to an add flow that is still
     * completing and are kept.
     */
    suspend fun reconcileAtStartup(pendingIds: Set<AppWidgetId>)

    /** Removes rows whose provider is no longer installed for its Profile, including restored rows with no id yet. */
    suspend fun removeGoneProviders()

    /**
     * Removes gone providers whenever [launchableState] reports the live App List ready and
     * [providerChanges] emits; a Last-known state never triggers it.
     */
    suspend fun removeGoneProvidersWhenAppListReady(launchableState: Flow<LaunchableState>, providerChanges: Flow<Unit>)
}
