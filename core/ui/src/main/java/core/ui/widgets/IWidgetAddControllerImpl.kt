package core.ui.widgets

import androidx.lifecycle.SavedStateHandle
import core.data.widgets.AddAppWidget
import core.data.widgets.AddedAppWidget
import core.data.widgets.AppWidgetId
import core.data.widgets.BindRequest
import core.data.widgets.IAppWidgetHostSource
import core.data.widgets.IPendingAppWidgetIds
import core.data.widgets.IWidgetAreaRepository
import core.data.widgets.InsertPosition
import core.data.widgets.PlacedWidget
import core.data.widgets.WidgetAvailability
import core.data.widgets.WidgetPlace
import core.data.widgets.WidgetProvider
import core.data.widgets.WidgetProviderInfo
import core.data.widgets.headerPlace
import core.data.widgets.placeOf
import core.ui.R as CoreUiR
import core.ui.layout.HomeEditMode
import core.ui.layout.HomeEditState
import core.util.EventChannel
import java.text.Collator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

private const val PENDING_PHASE_BINDING: String = "binding"
private const val PENDING_PHASE_CONFIGURING: String = "configuring"

/** Owns the App Widget add flow outside the ViewModel. */
class IWidgetAddControllerImpl(
    private val repository: IWidgetAreaRepository,
    private val appWidgetHost: IAppWidgetHostSource,
    private val homeEditState: HomeEditState,
    private val savedStateHandle: SavedStateHandle,
    private val pendingIds: IPendingAppWidgetIds
) : IWidgetAddController {
    private val addFlow: MutableStateFlow<AddWidgetFlowState> = MutableStateFlow(AddWidgetFlowState.Idle)
    override val state: StateFlow<AddWidgetFlowState> = addFlow.asStateFlow()

    private val eventChannel: EventChannel<WidgetEvent> = EventChannel()
    override val events: Flow<WidgetEvent> = eventChannel.flow

    private var providers: List<WidgetProviderInfo> = emptyList()

    override fun start(origin: AddWidgetOrigin): Boolean {
        if (homeEditState.mode.value != HomeEditMode.None) {
            return false
        }
        addFlow.value = AddWidgetFlowState.Picking(
            origin = origin,
            query = "",
            groups = pickerGroups(providers = providers, query = "", origin = origin)
        )
        return true
    }

    override suspend fun startFromMenu(target: AddWidgetTarget): Boolean {
        if (homeEditState.mode.value != HomeEditMode.None) {
            return false
        }
        val places: List<WidgetPlace> = repository.places.first()
        val place: WidgetPlace? = when (target) {
            is AddWidgetTarget.Header -> if (target.widgetId == null) {
                places.headerPlace()
            } else {
                places.placeOf(widgetId = target.widgetId)
            }

            is AddWidgetTarget.Widget -> places.placeOf(widgetId = target.widgetId)

            AddWidgetTarget.Empty -> null
        }
        if (place == null) {
            return start(origin = AddWidgetOrigin(insertAt = InsertPosition.End))
        }
        val origin: AddWidgetOrigin = AddWidgetOrigin(insertAt = InsertPosition.Below(placeId = place.id))
        if (repository.canGrowStack(placeId = place.id)) {
            addFlow.value = AddWidgetFlowState.ChoosingPlacement(origin = origin, canAddToStack = true)
            return false
        }
        return start(origin = origin)
    }

    override fun choosePlacement(placement: AddWidgetPlacement): Boolean {
        val choosing: AddWidgetFlowState.ChoosingPlacement =
            addFlow.value as? AddWidgetFlowState.ChoosingPlacement ?: return false
        val origin: AddWidgetOrigin = when (placement) {
            AddWidgetPlacement.Below -> choosing.origin

            AddWidgetPlacement.IntoStack -> {
                val placeId: Long? = (choosing.origin.insertAt as? InsertPosition.Below)?.placeId
                if (choosing.canAddToStack && placeId != null) {
                    choosing.origin.copy(insertAt = InsertPosition.IntoStack(placeId = placeId))
                } else {
                    choosing.origin
                }
            }
        }
        return start(origin = origin)
    }

    override fun setQuery(query: String) {
        val picking: AddWidgetFlowState.Picking = addFlow.value as? AddWidgetFlowState.Picking ?: return
        addFlow.value = picking.copy(
            query = query,
            groups = pickerGroups(providers = providers, query = query, origin = picking.origin)
        )
    }

    override fun updateProviders(providers: List<WidgetProviderInfo>) {
        this.providers = providers
        val picking: AddWidgetFlowState.Picking = addFlow.value as? AddWidgetFlowState.Picking ?: return
        addFlow.value = picking.copy(groups = pickerGroups(providers = providers, query = picking.query, origin = picking.origin))
    }

    override suspend fun pick(provider: WidgetProviderInfo): Long? {
        val picking: AddWidgetFlowState.Picking = addFlow.value as? AddWidgetFlowState.Picking ?: return null
        val isStillOffered: Boolean = providers.any { available ->
            available.provider == provider.provider && available.profileSerial == provider.profileSerial
        }
        if (!isStillOffered) {
            eventChannel.send(WidgetEvent.ShowMessage(message = CoreUiR.string.couldnt_add_widget))
            finishAdd(origin = picking.origin)
            return null
        }
        val pending: PendingAddWidget = PendingAddWidget(
            id = appWidgetHost.allocateId(),
            provider = provider.provider,
            profileSerial = provider.profileSerial,
            needsConfiguration = provider.needsConfiguration,
            defaultHeightDp = provider.minHeightDp,
            origin = picking.origin
        )
        val flow: PendingFlow = AddPendingFlow(widget = pending)
        val state: AddWidgetFlowState = flow.state()
        addFlow.value = state
        flow.persist(phase = PENDING_PHASE_BINDING)
        if (addFlow.value != state) {
            return null
        }
        if (bind(pending = pending)) {
            return flow.onBound()
        }
        return null
    }

    private fun canRebind(widget: PlacedWidget.AppWidget): Boolean = widget.availability == WidgetAvailability.NeedsBinding

    override suspend fun rebind(widget: PlacedWidget.AppWidget, onAccepted: () -> Unit): Boolean {
        if (!canRebind(widget = widget) || addFlow.value != AddWidgetFlowState.Idle) {
            return false
        }
        onAccepted()
        val pending: PendingRebindWidget = PendingRebindWidget(
            id = AppWidgetId(widget.appWidgetId),
            provider = widget.provider,
            profileSerial = widget.profileSerial,
            needsConfiguration = widget.needsConfiguration,
            widgetId = widget.id
        )
        val flow: PendingFlow = RebindPendingFlow(widget = pending)
        val state: AddWidgetFlowState = flow.state()
        addFlow.value = state
        flow.persist(phase = PENDING_PHASE_BINDING)
        if (addFlow.value != state) {
            return false
        }
        if (bind(pending = pending)) {
            flow.onBound()
        }
        return true
    }

    override suspend fun cancel() {
        val state: AddWidgetFlowState = addFlow.value
        when (state) {
            AddWidgetFlowState.Idle -> Unit
            is AddWidgetFlowState.ChoosingPlacement -> finishAdd(origin = state.origin)
            is AddWidgetFlowState.Picking -> finishAdd(origin = state.origin)
            else -> pendingFlow(state = state)?.cancel()
        }
    }

    override suspend fun onBindResult(granted: Boolean): Long? = pendingFlow(state = addFlow.value)?.onBindResult(granted = granted)

    override suspend fun onConfigureResult(ok: Boolean): Long? = pendingFlow(state = addFlow.value)?.onConfigureResult(ok = ok)

    override suspend fun restore() {
        if (savedStateHandle.get<Long>(PENDING_REBIND_WIDGET_ID_KEY) != null) {
            restoreRebind()
        } else {
            restoreAdd()
        }
    }

    /** The saved details both pending flow kinds read back after process recreation. */
    private data class SavedPendingWidget(
        val id: AppWidgetId,
        val provider: WidgetProvider?,
        val profileSerial: Long?,
        val needsConfiguration: Boolean,
        val isConfiguring: Boolean
    )

    private fun readSavedPendingWidget(): SavedPendingWidget? {
        val pendingId: Int = savedStateHandle.get<Int>(PENDING_APP_WIDGET_ID_KEY) ?: return null
        return SavedPendingWidget(
            id = AppWidgetId(pendingId),
            provider = savedStateHandle.get<String>(PENDING_PROVIDER_KEY)?.let(WidgetProvider::fromKey),
            profileSerial = savedStateHandle.get<Long>(PENDING_PROFILE_SERIAL_KEY),
            needsConfiguration = savedStateHandle.get<Boolean>(PENDING_NEEDS_CONFIGURATION_KEY) ?: false,
            isConfiguring = savedStateHandle.get<String>(PENDING_PHASE_KEY) == PENDING_PHASE_CONFIGURING
        )
    }

    /** Restores an interrupted add, placing its Widget once the system dialog answers. */
    private suspend fun restoreAdd() {
        val saved: SavedPendingWidget = readSavedPendingWidget() ?: return
        val provider: WidgetProvider? = saved.provider
        val profileSerial: Long? = saved.profileSerial
        if (provider == null || profileSerial == null) {
            failAdd(
                id = saved.id,
                returnToSettings = savedStateHandle.get<Boolean>(PENDING_RETURN_TO_SETTINGS_KEY) ?: false
            )
            return
        }
        val pending: PendingAddWidget = PendingAddWidget(
            id = saved.id,
            provider = provider,
            profileSerial = profileSerial,
            needsConfiguration = saved.needsConfiguration,
            defaultHeightDp = savedStateHandle.get<Int>(PENDING_DEFAULT_HEIGHT_KEY) ?: 0,
            origin = AddWidgetOrigin(
                insertAt = savedInsertAt(),
                returnToSettings = savedStateHandle.get<Boolean>(PENDING_RETURN_TO_SETTINGS_KEY) ?: false,
                ownerKey = savedStateHandle.get<String>(PENDING_OWNER_KEY)
            )
        )
        addFlow.value = AddPendingFlow(widget = pending, isConfiguring = saved.isConfiguring).state()
        pendingIds.set(setOf(pending.id))
    }

    /** Restores an interrupted rebind, keeping its reserved id until the row stores it. */
    private fun restoreRebind() {
        val saved: SavedPendingWidget = readSavedPendingWidget() ?: return
        val widgetId: Long = savedStateHandle.get<Long>(PENDING_REBIND_WIDGET_ID_KEY) ?: return
        val provider: WidgetProvider? = saved.provider
        val profileSerial: Long? = saved.profileSerial
        if (provider == null || profileSerial == null) {
            keepRebindPlaceholder()
            return
        }
        val pending: PendingRebindWidget = PendingRebindWidget(
            id = saved.id,
            provider = provider,
            profileSerial = profileSerial,
            needsConfiguration = saved.needsConfiguration,
            widgetId = widgetId
        )
        addFlow.value = RebindPendingFlow(widget = pending, isConfiguring = saved.isConfiguring).state()
    }

    private fun savedInsertAt(): InsertPosition {
        val stackPlaceId: Long? = savedStateHandle.get<Long>(PENDING_INSERT_STACK_PLACE_ID_KEY)
        val belowPlaceId: Long? = savedStateHandle.get<Long>(PENDING_INSERT_BELOW_PLACE_ID_KEY)
        return when {
            stackPlaceId != null -> InsertPosition.IntoStack(placeId = stackPlaceId)
            belowPlaceId != null -> InsertPosition.Below(placeId = belowPlaceId)
            else -> InsertPosition.End
        }
    }

    /**
     * Asks the system to bind [pending]'s id. Returns false after raising the consent dialog,
     * whose result comes back through [onBindResult].
     */
    private suspend fun bind(pending: PendingWidget): Boolean {
        val request: BindRequest = BindRequest(
            id = pending.id,
            provider = pending.provider,
            profileSerial = pending.profileSerial
        )
        if (appWidgetHost.bindIfAllowed(request = request)) {
            return true
        }
        eventChannel.send(WidgetEvent.LaunchBind(request = request))
        return false
    }

    /** Stores the id a restored Widget was rebound to and clears its needs-binding mark. */
    private suspend fun completeRebind(pending: PendingRebindWidget, needsConfiguration: Boolean) {
        repository.bindRestoredWidget(
            widgetId = pending.widgetId,
            appWidgetId = pending.id.value,
            needsConfiguration = needsConfiguration
        )
        keepRebindPlaceholder()
    }

    /** Leaves a restored Widget's allocated id and placeholder for the user to allow binding again. */
    private fun keepRebindPlaceholder() {
        addFlow.value = AddWidgetFlowState.Idle
        clearPending()
    }

    /** Places the Widget and returns the stack that grew, when it joined one. */
    private suspend fun placeWidget(pending: PendingAddWidget): Long? {
        val placed: Result<AddedAppWidget> = runCatching {
            repository.addAppWidget(
                request = AddAppWidget(
                    appWidgetId = pending.id,
                    provider = pending.provider,
                    profileSerial = pending.profileSerial,
                    insertAt = pending.origin.insertAt,
                    defaultHeightDp = pending.defaultHeightDp,
                    ownerKey = pending.origin.ownerKey
                )
            )
        }
        if (placed.isFailure) {
            failAdd(id = pending.id, returnToSettings = pending.origin.returnToSettings)
            return null
        }
        val added: AddedAppWidget = placed.getOrThrow()
        endAddFlow()
        if (!pending.origin.returnToSettings && pending.origin.ownerKey == null) {
            eventChannel.send(WidgetEvent.ScrollToPlace(placeId = added.placeId))
        }
        returnToSettingsIfRequested(origin = pending.origin)
        return (pending.origin.insertAt as? InsertPosition.IntoStack)?.placeId
    }

    private suspend fun cancelAdd(pending: PendingAddWidget) {
        appWidgetHost.deleteId(id = pending.id)
        endAddFlow()
        returnToSettingsIfRequested(origin = pending.origin)
    }

    private suspend fun failAdd(widget: PendingAddWidget) {
        failAdd(id = widget.id, returnToSettings = widget.origin.returnToSettings)
    }

    private suspend fun failAdd(id: AppWidgetId, returnToSettings: Boolean = false) {
        appWidgetHost.deleteId(id = id)
        endAddFlow()
        eventChannel.send(WidgetEvent.ShowMessage(message = CoreUiR.string.couldnt_add_widget))
        if (returnToSettings) {
            eventChannel.send(WidgetEvent.ReturnToSettings)
        }
    }

    /** Ends the add flow, freeing its pending id. */
    private suspend fun endAddFlow() {
        addFlow.value = AddWidgetFlowState.Idle
        clearPending()
        pendingIds.set(emptySet())
    }

    /** Ends a flow that only returns to Settings, such as one still choosing where to place. */
    private suspend fun finishAdd(origin: AddWidgetOrigin) {
        addFlow.value = AddWidgetFlowState.Idle
        returnToSettingsIfRequested(origin = origin)
    }

    private suspend fun returnToSettingsIfRequested(origin: AddWidgetOrigin) {
        if (origin.returnToSettings) {
            eventChannel.send(WidgetEvent.ReturnToSettings)
        }
    }

    private fun persistCommon(pending: PendingWidget, phase: String) {
        savedStateHandle[PENDING_APP_WIDGET_ID_KEY] = pending.id.value
        savedStateHandle[PENDING_PROVIDER_KEY] = pending.provider.key
        savedStateHandle[PENDING_PROFILE_SERIAL_KEY] = pending.profileSerial
        savedStateHandle[PENDING_NEEDS_CONFIGURATION_KEY] = pending.needsConfiguration
        savedStateHandle[PENDING_PHASE_KEY] = phase
    }

    private suspend fun persistAdd(pending: PendingAddWidget, phase: String) {
        persistCommon(pending = pending, phase = phase)
        savedStateHandle[PENDING_DEFAULT_HEIGHT_KEY] = pending.defaultHeightDp
        savedStateHandle[PENDING_INSERT_BELOW_PLACE_ID_KEY] = (pending.origin.insertAt as? InsertPosition.Below)?.placeId
        savedStateHandle[PENDING_INSERT_STACK_PLACE_ID_KEY] = (pending.origin.insertAt as? InsertPosition.IntoStack)?.placeId
        savedStateHandle[PENDING_RETURN_TO_SETTINGS_KEY] = pending.origin.returnToSettings
        savedStateHandle[PENDING_OWNER_KEY] = pending.origin.ownerKey
        pendingIds.set(setOf(pending.id))
    }

    private fun persistRebind(pending: PendingRebindWidget, phase: String) {
        persistCommon(pending = pending, phase = phase)
        savedStateHandle[PENDING_REBIND_WIDGET_ID_KEY] = pending.widgetId
    }

    /** Forgets every detail of the pending flow; the caller decides what to do with its id. */
    private fun clearPending() {
        savedStateHandle.remove<Int>(PENDING_APP_WIDGET_ID_KEY)
        savedStateHandle.remove<String>(PENDING_PROVIDER_KEY)
        savedStateHandle.remove<Long>(PENDING_PROFILE_SERIAL_KEY)
        savedStateHandle.remove<Boolean>(PENDING_NEEDS_CONFIGURATION_KEY)
        savedStateHandle.remove<Int>(PENDING_DEFAULT_HEIGHT_KEY)
        savedStateHandle.remove<Long>(PENDING_INSERT_BELOW_PLACE_ID_KEY)
        savedStateHandle.remove<Long>(PENDING_INSERT_STACK_PLACE_ID_KEY)
        savedStateHandle.remove<Boolean>(PENDING_RETURN_TO_SETTINGS_KEY)
        savedStateHandle.remove<String>(PENDING_OWNER_KEY)
        savedStateHandle.remove<Long>(PENDING_REBIND_WIDGET_ID_KEY)
        savedStateHandle.remove<String>(PENDING_PHASE_KEY)
    }

    /** One pending App Widget flow, owning what an add and a rebind do differently. */
    private abstract inner class PendingFlow(protected val isConfiguring: Boolean) {
        abstract val widget: PendingWidget

        abstract fun bindingState(): AddWidgetFlowState

        abstract fun configuringState(): AddWidgetFlowState

        abstract suspend fun persist(phase: String)

        abstract suspend fun cancel()

        abstract suspend fun onBindDenied()

        abstract suspend fun onBoundSilently(): Long?

        abstract suspend fun onConfigured(ok: Boolean): Long?

        fun state(): AddWidgetFlowState = if (isConfiguring) configuringState() else bindingState()

        /** Continues after the system binds the id, configuring it first when the provider needs it. */
        suspend fun onBound(): Long? {
            if (!widget.needsConfiguration) {
                return onBoundSilently()
            }
            val state: AddWidgetFlowState = configuringState()
            addFlow.value = state
            persist(phase = PENDING_PHASE_CONFIGURING)
            if (addFlow.value != state) {
                return null
            }
            eventChannel.send(WidgetEvent.LaunchConfigure(id = widget.id))
            return null
        }

        suspend fun onBindResult(granted: Boolean): Long? {
            if (isConfiguring) {
                return null
            }
            if (!granted) {
                onBindDenied()
                return null
            }
            return onBound()
        }

        suspend fun onConfigureResult(ok: Boolean): Long? {
            if (!isConfiguring) {
                return null
            }
            return onConfigured(ok = ok)
        }
    }

    private inner class AddPendingFlow(override val widget: PendingAddWidget, isConfiguring: Boolean = false) :
        PendingFlow(isConfiguring = isConfiguring) {
        override fun bindingState(): AddWidgetFlowState = AddWidgetFlowState.Binding(widget = widget)

        override fun configuringState(): AddWidgetFlowState = AddWidgetFlowState.Configuring(widget = widget)

        override suspend fun persist(phase: String) = persistAdd(pending = widget, phase = phase)

        override suspend fun cancel() = cancelAdd(pending = widget)

        override suspend fun onBindDenied() = failAdd(widget = widget)

        override suspend fun onBoundSilently(): Long? = placeWidget(pending = widget)

        override suspend fun onConfigured(ok: Boolean): Long? = if (ok) {
            placeWidget(pending = widget)
        } else {
            failAdd(widget = widget)
            null
        }
    }

    private inner class RebindPendingFlow(override val widget: PendingRebindWidget, isConfiguring: Boolean = false) :
        PendingFlow(isConfiguring = isConfiguring) {
        override fun bindingState(): AddWidgetFlowState = AddWidgetFlowState.Rebinding(widget = widget)

        override fun configuringState(): AddWidgetFlowState = AddWidgetFlowState.Reconfiguring(widget = widget)

        override suspend fun persist(phase: String) = persistRebind(pending = widget, phase = phase)

        override suspend fun cancel() {
            if (isConfiguring) {
                completeRebind(pending = widget, needsConfiguration = true)
            } else {
                keepRebindPlaceholder()
            }
        }

        override suspend fun onBindDenied() = keepRebindPlaceholder()

        override suspend fun onBoundSilently(): Long? {
            completeRebind(pending = widget, needsConfiguration = false)
            return null
        }

        override suspend fun onConfigured(ok: Boolean): Long? {
            completeRebind(pending = widget, needsConfiguration = !ok)
            return null
        }
    }

    private fun pendingFlow(state: AddWidgetFlowState): PendingFlow? = when (state) {
        is AddWidgetFlowState.Binding -> AddPendingFlow(widget = state.widget)
        is AddWidgetFlowState.Configuring -> AddPendingFlow(widget = state.widget, isConfiguring = true)
        is AddWidgetFlowState.Rebinding -> RebindPendingFlow(widget = state.widget)
        is AddWidgetFlowState.Reconfiguring -> RebindPendingFlow(widget = state.widget, isConfiguring = true)
        else -> null
    }

    private fun pickerGroups(providers: List<WidgetProviderInfo>, query: String, origin: AddWidgetOrigin): List<PickerGroup> {
        val filter: String = query.trim()
        val collator: Collator = Collator.getInstance()
        val groups: List<PickerGroup> = providers
            .filter { provider ->
                filter.isEmpty() ||
                    provider.appLabel.contains(filter, ignoreCase = true) ||
                    provider.label.contains(filter, ignoreCase = true)
            }
            .groupBy { provider -> provider.appPackageName to provider.profileSerial }
            .map { (_, widgets) ->
                val first: WidgetProviderInfo = widgets.first()
                PickerGroup(
                    appPackageName = first.appPackageName,
                    appLabel = first.appLabel,
                    appIcon = first.appIcon,
                    isWorkProfile = first.isWorkProfile,
                    widgets = widgets.sortedWith(compareBy(collator) { widget -> widget.label })
                )
            }
            .sortedWith(compareBy(collator) { group -> group.appLabel })
        val (suggested: List<PickerGroup>, others: List<PickerGroup>) = groups.partition { group ->
            group.appPackageName == origin.suggestedPackageName
        }
        return suggested.map { group -> group.copy(isSuggested = true) } + others
    }

    internal companion object {
        const val PENDING_APP_WIDGET_ID_KEY: String = "pendingAppWidgetId"
        const val PENDING_PROVIDER_KEY: String = "pendingAppWidgetProvider"
        const val PENDING_PROFILE_SERIAL_KEY: String = "pendingAppWidgetProfileSerial"
        const val PENDING_NEEDS_CONFIGURATION_KEY: String = "pendingAppWidgetNeedsConfiguration"
        const val PENDING_DEFAULT_HEIGHT_KEY: String = "pendingAppWidgetDefaultHeight"
        const val PENDING_INSERT_BELOW_PLACE_ID_KEY: String = "pendingAppWidgetInsertBelowPlaceId"
        const val PENDING_INSERT_STACK_PLACE_ID_KEY: String = "pendingAppWidgetInsertStackPlaceId"
        const val PENDING_RETURN_TO_SETTINGS_KEY: String = "pendingAppWidgetReturnToSettings"
        const val PENDING_PHASE_KEY: String = "pendingAppWidgetPhase"
        const val PENDING_OWNER_KEY: String = "pendingAppWidgetOwner"
        const val PENDING_REBIND_WIDGET_ID_KEY: String = "pendingAppWidgetRebindWidgetId"
    }
}
