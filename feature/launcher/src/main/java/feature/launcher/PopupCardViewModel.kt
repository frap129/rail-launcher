package feature.launcher

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import core.data.apps.model.App
import core.data.folders.Folder
import core.data.launchables.ILaunchableRepository
import core.data.launchables.model.Launchable
import core.data.notifications.INotificationActionHandler
import core.data.notifications.INotificationSource
import core.data.notifications.NotificationIdentity
import core.data.notifications.NotificationSnapshot
import core.data.notifications.identity
import core.data.notifications.notificationsWhileEnabled
import core.data.popups.EMPTY_SHORTCUTS
import core.data.popups.HiddenShortcutIds
import core.data.popups.IPopupRepository
import core.data.popups.OwnerItems
import core.data.popups.PopupContent
import core.data.popups.PopupContentResolver
import core.data.popups.PopupItem
import core.data.popups.ShortcutTarget
import core.data.popups.addedItems
import core.data.popups.appOwner
import core.data.popups.collectShortcuts
import core.data.popups.findLaunchable
import core.data.popups.hiddenShortcutIds
import core.data.popups.ownerScoped
import core.data.popups.removeAddedItem
import core.data.popups.resolveLaunchables
import core.data.popups.targetFor
import core.data.shortcuts.IShortcutSource
import core.data.shortcuts.ShortcutsResult
import core.data.time.IClockSource
import core.data.widgets.IAppWidgetHostSource
import core.data.widgets.IRemoveAppWidget
import core.data.widgets.IWidgetAreaRepository
import core.data.widgets.IWidgetLifecycleReconciler
import core.data.widgets.IWidgetSettingsRepository
import core.data.widgets.InsertPosition
import core.data.widgets.PlacedWidget
import core.data.widgets.ResizeBounds
import core.data.widgets.WidgetPageSettler
import core.data.widgets.WidgetPlace
import core.data.widgets.WidgetProviderInfo
import core.data.widgets.canResizeStack
import core.data.widgets.projectedHeightDp
import core.data.widgets.providerInfoFor
import core.data.widgets.stackIndicatorVisible
import core.data.widgets.stackResizeBounds
import core.ui.R as CoreUiR
import core.ui.layout.HomeEditMode
import core.ui.layout.HomeEditState
import core.ui.notifications.SentNotifications
import core.ui.notifications.runNotificationAction
import core.ui.popups.IPopupCard
import core.ui.popups.IPopupCollaborators
import core.ui.popups.IPopupSession
import core.ui.popups.PopupButtonAnchor
import core.ui.popups.PopupPlacementAnchor
import core.ui.popups.PopupRowAnchor
import core.ui.popups.PopupWidgetPage
import core.ui.popups.PopupWidgetState
import core.ui.popups.contentKeys
import core.ui.popups.observeLockedContent
import core.ui.popups.observeTargetLoss
import core.ui.popups.popupWidgetMaxHeightDp
import core.ui.widgets.AddWidgetFlowState
import core.ui.widgets.AddWidgetOrigin
import core.ui.widgets.IWidgetAddController
import core.ui.widgets.IWidgetReconfigure
import core.ui.widgets.IWidgetResizeController
import core.ui.widgets.ResizeState
import core.ui.widgets.WidgetEvent
import core.ui.widgets.WidgetSizeReport
import core.ui.widgets.appWidgetMenuCapabilities
import core.ui.widgets.finishResizeAndReport
import core.ui.widgets.removeWidgetAndReport
import core.ui.widgets.startReconfigure
import core.ui.widgets.startWidgetWiring
import core.ui.widgets.toAppWidgetModel
import core.ui.widgets.toWidgetEvent
import core.util.EventChannel
import core.util.WHILE_SUBSCRIBED_TIMEOUT_MS
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber

private const val POPUP_REOPEN_OWNER_KEY: String = "popupReopenOwner"
private const val POPUP_REOPEN_FROM_BUTTON_KEY: String = "popupReopenFromButton"

private enum class PendingAnchor { Row, FloatingButton }

private data class OpenRequest(val target: ShortcutTarget, val anchor: PopupPlacementAnchor?, val pendingAnchor: PendingAnchor?)

private data class CardExtras(
    val items: OwnerItems,
    val widget: PopupWidgetState?,
    val notifications: OwnerNotifications,
    val nowMillis: Long
)

private data class OwnerNotifications(val ownerKey: String?, val notifications: List<NotificationSnapshot>)

private data class CardContentInputs(
    val target: ShortcutTarget?,
    val shortcuts: ShortcutsResult?,
    val hidden: HiddenShortcutIds,
    val items: OwnerItems,
    val notifications: OwnerNotifications
)

private data class CardClosability(val ownerKey: String?, val hasNotifications: Boolean, val keepsOpenWithoutNotifications: Boolean)

private data class PopupWidgetLayout(val ownerKey: String, val appWidgets: List<PlacedWidget.AppWidget>, val bounds: ResizeBounds)

private data class NotificationExpansion(val snapshot: NotificationSnapshot, val isExpandedByDefault: Boolean) {
    /** Whether this row is expanded, honouring an explicit toggle over its default. */
    fun isExpanded(overrides: Map<String, Boolean>): Boolean = overrides[snapshot.key] ?: isExpandedByDefault
}

private data class MenuTarget(val ownerKey: String, val itemKey: String?, val widgetId: Long? = null)

/** Owns the one open Pop-up, its menu, its Widget, its Notifications and the editor, pickers and Folder actions that host it. */
class PopupCardViewModel(
    private val launchableRepository: ILaunchableRepository,
    private val shortcutSource: IShortcutSource,
    private val popupRepository: IPopupRepository,
    private val notificationSource: INotificationSource,
    private val notificationActionHandler: INotificationActionHandler,
    private val clockSource: IClockSource,
    private val homeEditState: HomeEditState,
    private val widgetRepository: IWidgetAreaRepository,
    private val addFlowController: IWidgetAddController,
    private val widgetReconfigure: IWidgetReconfigure,
    private val resizeController: IWidgetResizeController,
    private val appWidgetHost: IAppWidgetHostSource,
    private val removeAppWidget: IRemoveAppWidget,
    private val widgetLifecycleReconciler: IWidgetLifecycleReconciler,
    private val widgetSettingsRepository: IWidgetSettingsRepository,
    private val savedStateHandle: SavedStateHandle,
    private val session: IPopupSession,
    val collaborators: IPopupCollaborators
) : ViewModel(),
    IPopupCard {
    private val openRequest: MutableStateFlow<OpenRequest?> = MutableStateFlow(null)
    private var latestFloatingButtonAnchor: PopupButtonAnchor? = null
    private val menuTarget: MutableStateFlow<MenuTarget?> = MutableStateFlow(null)
    private val cardShortcuts: MutableStateFlow<ShortcutsResult?> = MutableStateFlow(EMPTY_SHORTCUTS)
    private val windowHeightDp: MutableStateFlow<Int?> = MutableStateFlow(null)
    private val widgetEvents: EventChannel<WidgetEvent> = EventChannel()
    private val pageSettler: WidgetPageSettler = WidgetPageSettler(scope = viewModelScope, repository = widgetRepository)
    private var hasPendingAdd: Boolean = false

    /** Whether a Pop-up card is open. */
    val isCardOpen: StateFlow<Boolean> = openRequest
        .map { request -> request != null }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = false
        )

    /** Events the Pop-up asks the Activity to run. */
    val events: Flow<WidgetEvent> = widgetEvents.flow

    private val notificationEventChannel: EventChannel<WidgetEvent> = EventChannel()

    /** The failure messages the Pop-up's Notifications raise, such as a reply that could not be sent. */
    val notificationEvents: Flow<WidgetEvent> = notificationEventChannel.flow

    /** The App Widget picker and result callbacks the open Pop-up drives. */
    val widgetFlow: PopupWidgetFlow = PopupWidgetFlow()

    internal val resizeState: StateFlow<ResizeState?> = resizeController.resizeState

    private val openTarget: Flow<ShortcutTarget?> = openRequest.map { request -> request?.target }

    private val openOwnerKey: Flow<String?> = openTarget.map { target -> target?.ownerKey }

    private val widgetPlace: StateFlow<WidgetPlace?> = openOwnerKey
        .distinctUntilChanged()
        .flatMapLatest { ownerKey ->
            if (ownerKey == null) flowOf(null) else widgetRepository.popupPlace(ownerKey = ownerKey)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(WHILE_SUBSCRIBED_TIMEOUT_MS),
            initialValue = null
        )

    /** The widget place shown at the top of the open Pop-up. */
    internal val widgetState: StateFlow<PopupWidgetState?> = combine(
        widgetPlace,
        windowHeightDp,
        widgetSettingsRepository.widgetAreaSettings
    ) { place, windowHeight, settings ->
        if (place == null) {
            null
        } else {
            place.toPopupWidgetState(
                windowHeightDp = windowHeight,
                indicatorVisible = settings.stackIndicatorVisible,
                canAddPage = widgetRepository.canGrowStack(pageCount = place.widgets.size)
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(WHILE_SUBSCRIBED_TIMEOUT_MS),
        initialValue = null
    )

    private val cardHiddenShortcuts: StateFlow<HiddenShortcutIds> = hiddenShortcutIds(
        scope = viewModelScope,
        targets = openTarget,
        popupRepository = popupRepository
    )

    private val cardItems: StateFlow<OwnerItems> = addedItems(
        scope = viewModelScope,
        targets = openTarget,
        popupRepository = popupRepository
    )

    private val cardNotifications: StateFlow<OwnerNotifications> = ownerNotifications(openTarget)

    private val cardContentInputs: Flow<CardContentInputs> = combine(
        openRequest,
        cardShortcuts,
        cardHiddenShortcuts,
        cardItems,
        cardNotifications
    ) { request, shortcuts, hidden, items, notifications ->
        CardContentInputs(
            target = request?.target,
            shortcuts = shortcuts,
            hidden = hidden,
            items = items,
            notifications = notifications
        )
    }

    private val cardClosability: Flow<CardClosability> = combine(
        cardContentInputs,
        launchableRepository.launchableState,
        widgetPlace
    ) { inputs, launchableState, place ->
        val target: ShortcutTarget? = inputs.target
        val owner: Launchable? = target?.ownerKey?.let { ownerKey ->
            launchableState.launchables.findLaunchable(key = ownerKey)
        }
        if (target == null || owner == null) {
            CardClosability(ownerKey = null, hasNotifications = false, keepsOpenWithoutNotifications = false)
        } else {
            val content: PopupContent = resolveCardContent(
                owner = owner,
                target = target,
                launchables = launchableState.launchables,
                shortcuts = inputs.shortcuts,
                hidden = inputs.hidden,
                items = inputs.items,
                notifications = inputs.notifications
            )
            val hasWidget: Boolean = place?.popupWidgetLayout()?.ownerKey == owner.key
            CardClosability(
                ownerKey = owner.key,
                hasNotifications = content.notificationRows().isNotEmpty(),
                keepsOpenWithoutNotifications = content.keepsOpenWithoutNotifications || hasWidget
            )
        }
    }.distinctUntilChanged()

    private val notificationExpansion: MutableStateFlow<Map<String, Boolean>> = MutableStateFlow(emptyMap())

    private val sentNotifications: SentNotifications = SentNotifications()

    internal val popupState: StateFlow<PopupUiState> = combine(
        openRequest,
        launchableRepository.launchableState,
        cardShortcuts,
        cardHiddenShortcuts,
        combine(cardItems, widgetState, cardNotifications, clockSource.readings) { items, widget, notifications, reading ->
            CardExtras(
                items = items,
                widget = widget,
                notifications = notifications,
                nowMillis = reading.instant.toEpochMilli()
            )
        }
    ) { request, launchableState, shortcutResult, hidden, extras ->
        val owner: Launchable? = request?.target?.ownerKey?.let { ownerKey ->
            launchableState.launchables.findLaunchable(key = ownerKey)
        }
        if (request == null || owner == null) {
            PopupUiState.Closed
        } else {
            val widget: PopupWidgetState? = extras.widget?.takeIf { state -> state.ownerKey == request.target.ownerKey }
            PopupUiState.Open(
                owner = owner,
                anchor = request.anchor,
                content = resolveCardContent(
                    owner = owner,
                    target = request.target,
                    launchables = launchableState.launchables,
                    shortcuts = shortcutResult,
                    hidden = hidden,
                    items = extras.items,
                    notifications = extras.notifications
                ),
                widget = widget,
                nowMillis = extras.nowMillis
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(WHILE_SUBSCRIBED_TIMEOUT_MS),
        initialValue = PopupUiState.Closed
    )

    /** The Notification identities shown expanded: the owner's rows start open, member rows start collapsed. */
    internal val expandedNotificationIdentities: StateFlow<Set<NotificationIdentity>> =
        combine(popupState, notificationExpansion) { state, expansion ->
            val open: PopupUiState.Open = state as? PopupUiState.Open ?: return@combine emptySet()
            open.content.notificationRows()
                .filter { expansionItem -> expansionItem.snapshot.isExpandable && expansionItem.isExpanded(expansion) }
                .mapTo(mutableSetOf()) { expansionItem -> expansionItem.snapshot.identity }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(WHILE_SUBSCRIBED_TIMEOUT_MS),
            initialValue = emptySet()
        )

    /** The Notification posts whose inline reply was delivered, shown as Sent. */
    internal val sentNotificationIdentities: StateFlow<Set<NotificationIdentity>> = sentNotifications.sentIdentities

    internal val menuState: StateFlow<PopupMenuState> = combine(
        popupState,
        menuTarget
    ) { cardState, target ->
        val open: PopupUiState.Open? = cardState as? PopupUiState.Open
        val resolvedTarget: Launchable? = when {
            open == null || target == null -> null
            target.itemKey == null -> open.owner
            else -> open.content.items.firstOrNull { item -> item.launchable.key == target.itemKey }?.launchable
        }
        val widget: PopupWidgetState? = open?.widget?.takeIf { state -> state.ownerKey == resolvedTarget?.key }
        val widgetPage: PopupWidgetPage? = target?.widgetId?.let { widgetId -> widget?.pageOf(widgetId) }
        val isWidgetMenu: Boolean = target?.widgetId != null
        if (resolvedTarget == null || (isWidgetMenu && widgetPage == null)) {
            PopupMenuState.Closed
        } else {
            PopupMenuState.Open(
                target = resolvedTarget,
                items = menuItems(
                    target = resolvedTarget,
                    isItem = target?.itemKey != null,
                    widget = widget,
                    widgetPage = widgetPage,
                    isWidgetMenu = isWidgetMenu
                ),
                widgetPage = widgetPage
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(WHILE_SUBSCRIBED_TIMEOUT_MS),
        initialValue = PopupMenuState.Closed
    )

    /** The App Widget picker and result callbacks the launcher screen drives for the open Pop-up. */
    inner class PopupWidgetFlow internal constructor() {
        val state: StateFlow<AddWidgetFlowState> = addFlowController.state

        fun onBindResult(granted: Boolean) = this@PopupCardViewModel.onBindResult(granted = granted)

        fun onConfigureResult(ok: Boolean) = this@PopupCardViewModel.onConfigureResult(ok = ok)

        fun onReconfigureResult(ok: Boolean) = this@PopupCardViewModel.onReconfigureResult(ok = ok)

        fun setQuery(query: String) = this@PopupCardViewModel.setPickerQuery(query = query)

        fun pickProvider(provider: WidgetProviderInfo) = this@PopupCardViewModel.pickProvider(provider = provider)

        fun cancel() = this@PopupCardViewModel.cancelAdd()
    }

    init {
        collaborators.attachCard(card = this)
        addFlowController.startWidgetWiring(
            scope = viewModelScope,
            appWidgetHost = appWidgetHost,
            lifecycleReconciler = widgetLifecycleReconciler,
            onEvent = { event -> widgetEvents.send(event) }
        )
        observeNotificationEmptying()
        viewModelScope.launch {
            popupRepository.removedWidgetIds.collect { appWidgetId ->
                widgetEvents.send(WidgetEvent.RemoveHostView(appWidgetId = appWidgetId))
            }
        }
        viewModelScope.launch {
            addFlowController.state.collect { state ->
                if (state != AddWidgetFlowState.Idle) {
                    hasPendingAdd = true
                } else if (hasPendingAdd) {
                    hasPendingAdd = false
                    clearReopenKeys()
                }
            }
        }
        viewModelScope.launch {
            widgetPlace.collect { place ->
                resizeController.onPlacesChanged(
                    places = listOfNotNull(place),
                    ownerKey = openRequest.value?.target?.ownerKey
                )
            }
        }
        restoreOpenAfterAdd()
        collectShortcuts(
            scope = viewModelScope,
            targets = openTarget,
            reloads = session.shortcutReloads,
            shortcutSource = shortcutSource,
            into = cardShortcuts
        )
        observeTargetLoss(
            scope = viewModelScope,
            targetKeys = openOwnerKey,
            launchableRepository = launchableRepository,
            homeEditState = homeEditState,
            isClosedByMode = { mode ->
                mode != HomeEditMode.None &&
                    (mode !is HomeEditMode.Resizing || mode.placeId != widgetState.value?.placeId)
            },
            onTargetLost = ::close
        )
        observeLockedContent(
            scope = viewModelScope,
            contentKeys = combine(openOwnerKey, cardItems) { ownerKey, items -> items.contentKeys(ownerKey = ownerKey) },
            launchableRepository = launchableRepository,
            onContentLocked = ::close
        )
    }

    /** Opens the card for [owner] at [anchor], or waits for its first row when null; returns whether it opened. */
    fun open(owner: Launchable, anchor: PopupPlacementAnchor?): Boolean =
        requestOpen(owner = owner, anchor = anchor, pendingAnchor = PendingAnchor.Row.takeIf { anchor == null })

    private fun requestOpen(owner: Launchable, anchor: PopupPlacementAnchor?, pendingAnchor: PendingAnchor?): Boolean {
        if (homeEditState.mode.value != HomeEditMode.None) {
            return false
        }
        val target: ShortcutTarget = targetFor(owner) ?: return false
        menuTarget.value = null
        session.onCardOpened()
        notificationExpansion.value = emptyMap()
        sentNotifications.clearSent()
        cardShortcuts.value = EMPTY_SHORTCUTS
        openRequest.value = OpenRequest(target = target, anchor = anchor, pendingAnchor = pendingAnchor)
        return true
    }

    override fun close() {
        closeCard()
        session.onCardClosed()
    }

    /** Closes the card on leaving the app, unless an add flow has to reopen it afterwards. */
    fun onStopped() {
        if (addFlowController.state.value != AddWidgetFlowState.Idle) {
            return
        }
        closeCard()
        session.onHostStopped()
    }

    private fun closeCard() {
        finishResize()
        menuTarget.value = null
        notificationExpansion.value = emptyMap()
        sentNotifications.clearSent()
        openRequest.value = null
        if (addFlowController.state.value == AddWidgetFlowState.Idle) {
            clearReopenKeys()
        }
    }

    /**
     * Moves an open Pop-up to the latest position of the row that opened it, ignoring the owner's other
     * rows. A Pop-up opened without an anchor takes the first row the owner reports and follows only
     * that; a Pop-up opened from or waiting on the Floating button ignores every row.
     */
    fun onAnchorChanged(ownerKey: String, anchor: PopupRowAnchor) {
        openRequest.update { request ->
            if (request == null || request.target.ownerKey != ownerKey) {
                return@update request
            }
            val followsRow: Boolean = when (val currentAnchor = request.anchor) {
                null -> request.pendingAnchor == PendingAnchor.Row
                is PopupRowAnchor -> currentAnchor.row == anchor.row
                is PopupButtonAnchor -> false
            }
            if (followsRow) request.copy(anchor = anchor, pendingAnchor = null) else request
        }
    }

    /** Follows the Floating button's latest position, including for a card waiting on its button anchor. */
    fun updateFloatingButtonAnchor(anchor: PopupButtonAnchor) {
        latestFloatingButtonAnchor = anchor
        openRequest.update { request ->
            when {
                request == null -> null

                request.anchor is PopupButtonAnchor || request.pendingAnchor == PendingAnchor.FloatingButton ->
                    request.copy(anchor = anchor, pendingAnchor = null)

                else -> request
            }
        }
    }

    internal fun openMenu() {
        val open: PopupUiState.Open = popupState.value as? PopupUiState.Open ?: return
        menuTarget.value = MenuTarget(ownerKey = open.owner.key, itemKey = null)
    }

    /** Sends the notification's content intent and closes the card. */
    internal fun onOpenNotification(key: String) {
        val target: ShortcutTarget = openShortcutTarget() ?: return
        viewModelScope.launch {
            notificationActionHandler.open(key)
            if (openRequest.value?.target == target) {
                close()
            }
        }
    }

    /** Dismisses a clearable notification; a notifications-only card then closes itself. */
    internal fun onDismissNotification(key: String) {
        openShortcutTarget() ?: return
        viewModelScope.launch {
            notificationActionHandler.dismiss(key)
        }
    }

    /** Expands or collapses the notification [key]'s row. */
    internal fun toggleNotificationExpanded(key: String) {
        val open: PopupUiState.Open = popupState.value as? PopupUiState.Open ?: return
        val expansionItem: NotificationExpansion =
            open.content.notificationRows().firstOrNull { item -> item.snapshot.key == key } ?: return
        if (!expansionItem.snapshot.isExpandable) {
            return
        }
        val isExpanded: Boolean = expansionItem.isExpanded(notificationExpansion.value)
        notificationExpansion.update { current -> current + (key to !isExpanded) }
    }

    /** Runs [identity]'s action [index], filling [replyText] into its RemoteInput when the action takes one. */
    internal fun runNotificationAction(identity: NotificationIdentity, index: Int, replyText: String? = null) {
        if (openShortcutTarget() == null) {
            Timber.w("Ignoring a notification action without an open Pop-up")
            return
        }
        viewModelScope.launch {
            notificationActionHandler.runNotificationAction(
                identity = identity,
                index = index,
                replyText = replyText,
                onSent = sentNotifications::markSent,
                onEvent = { event -> notificationEventChannel.send(event) }
            )
        }
    }

    override fun closeMenu() {
        menuTarget.value = null
    }

    /** Opens the menu of the widget [widgetId] at the top of the card. */
    internal fun openWidgetMenu(widgetId: Long) {
        val open: PopupUiState.Open = popupState.value as? PopupUiState.Open ?: return
        val widget: PopupWidgetState = open.widget ?: return
        if (widget.pageOf(widgetId) == null || homeEditState.mode.value != HomeEditMode.None) {
            return
        }
        menuTarget.value = MenuTarget(ownerKey = open.owner.key, itemKey = null, widgetId = widgetId)
    }

    /** Supplies the window height so the widget stays within the Pop-up's share of it. */
    internal fun setWindowHeight(heightDp: Int) {
        if (heightDp <= 0) {
            return
        }
        windowHeightDp.value = heightDp
        resizeController.setHomeHeight(heightDp = popupWidgetMaxHeightDp(windowHeightDp = heightDp))
    }

    /** Stores the stack page the pager settled on. */
    internal fun onPageChanged(page: Int) {
        val widget: PopupWidgetState = widgetState.value ?: return
        if (page !in widget.pages.indices) {
            return
        }
        pageSettler.onPageSettled(placeId = widget.placeId, page = page)
    }

    /** Supplies the widget width for the size report sent after a Resize. */
    internal fun setCardWidth(widthDp: Int) = resizeController.setWidgetAreaWidth(widthDp = widthDp)

    /** Opens the picker for the owner's widget, remembering the card so it reopens after a system dialog. */
    internal fun startAddWidget() {
        val open: PopupUiState.Open = popupState.value as? PopupUiState.Open ?: return
        val owner: Launchable = open.owner
        val widget: PopupWidgetState? = open.widget
        viewModelScope.launch {
            if (widget != null && !widget.canAddPage) {
                widgetEvents.send(WidgetEvent.ShowMessage(message = CoreUiR.string.stack_full))
                return@launch
            }
            val started: Boolean = addFlowController.start(
                origin = AddWidgetOrigin(
                    insertAt = widget?.let { state -> InsertPosition.IntoStack(placeId = state.placeId) } ?: InsertPosition.End,
                    ownerKey = owner.key,
                    suggestedPackageName = (owner as? App)?.packageName
                )
            )
            if (started) {
                savedStateHandle[POPUP_REOPEN_OWNER_KEY] = owner.key
                if (open.anchor is PopupButtonAnchor) {
                    savedStateHandle[POPUP_REOPEN_FROM_BUTTON_KEY] = true
                } else {
                    savedStateHandle.remove<Boolean>(POPUP_REOPEN_FROM_BUTTON_KEY)
                }
                menuTarget.value = null
            }
        }
    }

    private fun onBindResult(granted: Boolean) {
        viewModelScope.launch {
            handleStackGrown(placeId = addFlowController.onBindResult(granted = granted))
        }
    }

    private fun onConfigureResult(ok: Boolean) {
        viewModelScope.launch {
            handleStackGrown(placeId = addFlowController.onConfigureResult(ok = ok))
        }
    }

    private fun setPickerQuery(query: String) = addFlowController.setQuery(query = query)

    private fun pickProvider(provider: WidgetProviderInfo) {
        viewModelScope.launch {
            handleStackGrown(placeId = addFlowController.pick(provider = provider))
        }
    }

    private fun cancelAdd() {
        viewModelScope.launch {
            addFlowController.cancel()
        }
    }

    /** Enters Resize for the card's widget place. */
    internal fun resizeWidget() {
        val widget: PopupWidgetState = widgetState.value ?: return
        menuTarget.value = null
        viewModelScope.launch {
            resizeController.startResize(placeId = widget.placeId, ownerKey = widget.ownerKey)
        }
    }

    /** Leaves Resize, storing the height and reporting the new page size. */
    override fun finishResize() {
        resizeController.finishResizeAndReport(scope = viewModelScope) { report ->
            widgetEvents.send(report.toWidgetEvent())
        }
    }

    /** Removes the Stack page whose menu is open, or the current page, and keeps the card open. */
    internal fun removeWidget() {
        val page: PopupWidgetPage = widgetPageForMenu() ?: return
        menuTarget.value = null
        viewModelScope.launch {
            removeAppWidget.removeWidgetAndReport(widgetId = page.widgetId) { event -> widgetEvents.send(event) }
        }
    }

    /** Opens the menu page's provider configuration activity. */
    internal fun reconfigureWidget() {
        val page: PopupWidgetPage = widgetPageForMenu() ?: return
        val widget: PlacedWidget.AppWidget = findAppWidget(widgetId = page.widgetId) ?: return
        viewModelScope.launch {
            widgetReconfigure.startReconfigure(
                widget = widget,
                appWidgetHost = appWidgetHost,
                clearMenu = { menuTarget.value = null },
                onEvent = { event -> widgetEvents.send(event) }
            )
        }
    }

    private fun onReconfigureResult(ok: Boolean) {
        val event: WidgetEvent = widgetReconfigure.onResult(ok = ok) ?: return
        viewModelScope.launch { widgetEvents.send(event) }
    }

    /** Starts allowing bind consent for a restored Widget that could not bind at startup. */
    internal fun bindRestoredWidget(widgetId: Long) {
        val widget: PlacedWidget.AppWidget = findAppWidget(widgetId = widgetId) ?: return
        viewModelScope.launch {
            addFlowController.rebind(widget = widget, onAccepted = { menuTarget.value = null })
        }
    }

    private fun findAppWidget(widgetId: Long): PlacedWidget.AppWidget? = widgetPlace.value
        ?.widgets
        ?.filterIsInstance<PlacedWidget.AppWidget>()
        ?.firstOrNull { widget -> widget.id == widgetId }

    /** Asks the system to leave quiet mode for the widget page's work profile. */
    internal fun unpauseWorkProfile(widgetId: Long) {
        val page: PopupWidgetPage = widgetState.value?.pageOf(widgetId) ?: return
        requestQuietModeOff(profileSerial = page.profileSerial)
    }

    internal fun openItemMenu(item: PopupItem) {
        val open: PopupUiState.Open = popupState.value as? PopupUiState.Open ?: return
        if (open.content.items.none { popupItem -> popupItem.launchable.key == item.launchable.key }) {
            return
        }
        menuTarget.value = MenuTarget(ownerKey = open.owner.key, itemKey = item.launchable.key)
    }

    /** Removes the added item whose item menu is open from that menu's owner. */
    internal fun removeMenuItem() {
        val target: MenuTarget = menuTarget.value ?: return
        val itemKey: String = target.itemKey ?: return
        menuTarget.value = null
        viewModelScope.removeAddedItem(popupRepository = popupRepository, ownerKey = target.ownerKey, itemKey = itemKey)
    }

    internal fun dragResize(deltaDp: Float) = resizeController.dragResize(deltaDp = deltaDp)

    internal fun resetResize() = resizeController.resetResize()

    fun onBack(): Boolean = session.onBack()

    fun onHomeIntent() {
        close()
    }

    fun onLaunched() {
        if (resizeState.value != null) {
            finishResize()
        } else {
            close()
        }
    }

    override fun isOpen(): Boolean = openRequest.value != null

    override fun currentOpenOwnerKey(): String? = openRequest.value?.target?.ownerKey

    override fun isResizing(): Boolean = resizeState.value != null

    override fun isItemMenuOpen(): Boolean = menuTarget.value?.itemKey != null

    override fun isMenuOpen(): Boolean = menuTarget.value != null

    /** Closes the card and its menu when [ownerKey]'s Folder is deleted. */
    override fun onOwnerDeleted(ownerKey: String) {
        menuTarget.value = null
        if (openRequest.value?.target?.ownerKey == ownerKey) {
            close()
        }
    }

    /**
     * Asks the system to leave quiet mode for [owner]'s profile and reloads its Shortcuts.
     * Defaults to the open card's owner.
     */
    internal fun unpauseOwnerProfile(owner: Launchable? = (popupState.value as? PopupUiState.Open)?.owner) {
        val app: App = owner?.appOwner ?: run {
            Timber.w("Ignoring quiet mode off without an open App Pop-up")
            return
        }
        val profileSerial: Long = appWidgetHost.profileSerial(profile = app.profile) ?: run {
            Timber.w("Could not find the profile for %s", app.profile)
            return
        }
        requestQuietModeOff(profileSerial = profileSerial)
        reloadShortcuts()
    }

    /** Asks the system to leave quiet mode for the profile with [profileSerial]. */
    private fun requestQuietModeOff(profileSerial: Long) {
        viewModelScope.launch {
            widgetEvents.send(WidgetEvent.RequestQuietModeOff(profileSerial = profileSerial))
        }
    }

    /** Queries the owner's shortcuts again, for example after a work profile is resumed. */
    internal fun reloadShortcuts() {
        session.reloadShortcuts()
    }

    private fun ownerNotifications(targets: Flow<ShortcutTarget?>): StateFlow<OwnerNotifications> = ownerScoped(
        scope = viewModelScope,
        targets = targets.map { target -> target?.ownerKey },
        emptyValue = { ownerKey -> OwnerNotifications(ownerKey = ownerKey, notifications = emptyList()) },
        source = { ownerKey ->
            notificationSource.notifications.notificationsWhileEnabled(isEnabled = popupRepository.notificationsEnabled)
                .map { notifications -> OwnerNotifications(ownerKey = ownerKey, notifications = notifications) }
        }
    )

    private fun resolveCardContent(
        owner: Launchable,
        target: ShortcutTarget,
        launchables: List<Launchable>,
        shortcuts: ShortcutsResult?,
        hidden: HiddenShortcutIds,
        items: OwnerItems,
        notifications: OwnerNotifications
    ): PopupContent = PopupContentResolver.resolve(
        owner = owner,
        shortcuts = (shortcuts ?: EMPTY_SHORTCUTS).resolveLaunchables(launchables = launchables),
        hiddenShortcutIds = if (hidden.ownerKey == target.ownerKey) hidden.ids else emptySet(),
        items = if (items.ownerKey == target.ownerKey) items.items else emptyList(),
        notifications = if (notifications.ownerKey == target.ownerKey) notifications.notifications else emptyList()
    )

    /** Closes a card whose only content was notifications once the last one it shows is gone. */
    private fun observeNotificationEmptying() {
        viewModelScope.launch {
            var previousOwnerKey: String? = null
            var hadNotifications: Boolean = false
            cardClosability.collect { closability ->
                try {
                    if (closability.ownerKey == previousOwnerKey && hadNotifications && !closability.hasNotifications) {
                        closeNotificationOnlyCard(closability = closability)
                    }
                    previousOwnerKey = closability.ownerKey
                    hadNotifications = closability.hasNotifications
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    Timber.e(exception, "Popup notification emptying failed")
                }
            }
        }
    }

    /**
     * Closes the card when notifications were its only content. A Folder's member rows are its
     * own content, not added items, so they do not keep its card open.
     */
    private fun closeNotificationOnlyCard(closability: CardClosability) {
        if (closability.keepsOpenWithoutNotifications) {
            return
        }
        close()
    }

    private fun openShortcutTarget(): ShortcutTarget? = openRequest.value?.target

    private fun menuItems(
        target: Launchable,
        isItem: Boolean,
        widget: PopupWidgetState?,
        widgetPage: PopupWidgetPage?,
        isWidgetMenu: Boolean
    ): List<PopupMenuItem> = buildList {
        if (isItem) {
            add(PopupMenuItem.RemoveFromPopup)
        } else if (isWidgetMenu) {
            if (widget == null || widgetPage == null) {
                return@buildList
            }
            addWidgetActions(widget = widget, page = widgetPage)
        } else {
            when (target) {
                is App -> add(PopupMenuItem.EditPopup)
                is Folder -> add(PopupMenuItem.EditFolder)
                else -> Unit
            }
            if (widget == null) {
                add(PopupMenuItem.AddWidget)
            } else {
                if (widget.canAddPage) {
                    add(PopupMenuItem.AddToStack)
                }
                widget.currentPageOrNull()?.let { page -> addWidgetActions(widget = widget, page = page) }
            }
            if (target is Folder) {
                add(PopupMenuItem.DeleteFolder)
            }
        }
        val isAppInfoAvailable: Boolean = appInfoFor(target = target, widgetPage = widgetPage) != null
        if (isAppInfoAvailable) {
            add(PopupMenuItem.AppInfo)
        }
    }

    private fun MutableList<PopupMenuItem>.addWidgetActions(widget: PopupWidgetState, page: PopupWidgetPage) {
        if (widget.isResizable) {
            add(PopupMenuItem.ResizeWidget)
        }
        if (page.isReconfigurable) {
            add(PopupMenuItem.ReconfigureWidget)
        }
        add(if (widget.isStack) PopupMenuItem.RemoveFromStack else PopupMenuItem.RemoveWidget)
    }

    private fun widgetPageForMenu(): PopupWidgetPage? {
        val widget: PopupWidgetState = widgetState.value ?: return null
        val widgetId: Long = menuTarget.value?.widgetId ?: return widget.currentPageOrNull()
        return widget.pageOf(widgetId)
    }

    private suspend fun handleStackGrown(placeId: Long?) {
        if (placeId == null) {
            return
        }
        val report: WidgetSizeReport = resizeController.onStackGrown(
            placeId = placeId,
            headerHeightDp = null,
            ownerKey = openRequest.value?.target?.ownerKey
        ) ?: return
        widgetEvents.send(report.toWidgetEvent())
    }

    private fun WidgetPlace.popupWidgetLayout(): PopupWidgetLayout? {
        val ownerKey: String = ownerKey ?: return null
        val appWidgets: List<PlacedWidget.AppWidget> = widgets.filterIsInstance<PlacedWidget.AppWidget>()
        if (appWidgets.isEmpty()) {
            return null
        }
        val bounds: ResizeBounds = widgets.stackResizeBounds(
            providerInfo = { widget -> appWidgetHost.providerInfoFor(widget) }
        ) ?: return null
        return PopupWidgetLayout(ownerKey = ownerKey, appWidgets = appWidgets, bounds = bounds)
    }

    private fun WidgetPlace.toPopupWidgetState(windowHeightDp: Int?, indicatorVisible: Boolean, canAddPage: Boolean): PopupWidgetState? {
        val layout: PopupWidgetLayout = popupWidgetLayout() ?: return null
        val pages: List<PopupWidgetPage> = layout.appWidgets.map { widget -> widget.toPopupWidgetPage() }
        val resolvedHeightDp: Int = projectedHeightDp(
            place = this,
            headerHeightDp = null,
            homeHeightDp = windowHeightDp?.let(::popupWidgetMaxHeightDp) ?: Int.MAX_VALUE,
            providerInfo = { widget -> appWidgetHost.providerInfoFor(widget) }
        ) ?: layout.bounds.minDp
        return PopupWidgetState(
            placeId = id,
            ownerKey = layout.ownerKey,
            pages = pages,
            currentPage = currentPage.coerceIn(0, pages.lastIndex),
            heightDp = resolvedHeightDp,
            bounds = layout.bounds,
            isResizable = widgets.canResizeStack(bounds = layout.bounds),
            indicatorVisible = widgets.stackIndicatorVisible(settingVisible = indicatorVisible),
            canAddPage = canAddPage
        )
    }

    private fun PlacedWidget.AppWidget.toPopupWidgetPage(): PopupWidgetPage {
        val info: WidgetProviderInfo? = appWidgetHost.providerInfoFor(this)
        return PopupWidgetPage(
            widgetId = id,
            appWidgetId = appWidgetId,
            provider = provider,
            profileSerial = profileSerial,
            model = toAppWidgetModel(info = info),
            isReconfigurable = appWidgetMenuCapabilities(widget = this, info = info).isReconfigurable
        )
    }

    private fun clearReopenKeys() {
        savedStateHandle.remove<String>(POPUP_REOPEN_OWNER_KEY)
        savedStateHandle.remove<Boolean>(POPUP_REOPEN_FROM_BUTTON_KEY)
    }

    private fun restoreOpenAfterAdd() {
        val ownerKey: String = savedStateHandle.get<String>(POPUP_REOPEN_OWNER_KEY) ?: return
        viewModelScope.launch {
            val launchables: List<Launchable> = launchableRepository.launchableState
                .filter { state -> state.isAppListReady }
                .first()
                .launchables
            val owner: Launchable = launchables.findLaunchable(key = ownerKey) ?: run {
                clearReopenKeys()
                return@launch
            }
            if (savedStateHandle.get<Boolean>(POPUP_REOPEN_FROM_BUTTON_KEY) == true) {
                val buttonAnchor: PopupButtonAnchor? = latestFloatingButtonAnchor
                requestOpen(
                    owner = owner,
                    anchor = buttonAnchor,
                    pendingAnchor = PendingAnchor.FloatingButton.takeIf { buttonAnchor == null }
                )
            } else {
                open(owner = owner, anchor = null)
            }
        }
    }

    override fun onCleared() {
        collaborators.release()
    }
}

/** Every notification in the card, with whether it starts expanded. */
private fun PopupContent.notificationRows(): List<NotificationExpansion> =
    ownerNotifications.map { snapshot -> NotificationExpansion(snapshot = snapshot, isExpandedByDefault = true) } +
        itemNotifications.values.flatten()
            .map { snapshot -> NotificationExpansion(snapshot = snapshot, isExpandedByDefault = false) }
