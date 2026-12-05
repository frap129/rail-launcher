package core.ui.widgets

import core.data.widgets.IWidgetAreaRepository
import core.data.widgets.PlacedWidget
import core.data.widgets.WidgetAvailability
import core.data.widgets.WidgetProviderInfo
import core.data.widgets.canReconfigure
import core.ui.R as CoreUiR
import core.util.EventChannel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Tracks each Widget host's configuration activity and clears a restored Widget's mark once it succeeds. */
class IWidgetReconfigureImpl(private val repository: IWidgetAreaRepository) : IWidgetReconfigure {
    private val pendingWidgetIds: MutableMap<EventChannel<WidgetEvent>, Long?> = mutableMapOf()

    override fun start(widget: PlacedWidget.AppWidget, info: WidgetProviderInfo?, events: EventChannel<WidgetEvent>): Boolean {
        if (!canReconfigure(widget = widget, info = info)) {
            return false
        }
        pendingWidgetIds[events] = widget.id.takeIf { widget.availability == WidgetAvailability.NeedsConfiguration }
        return true
    }

    override fun onResult(ok: Boolean, scope: CoroutineScope, events: EventChannel<WidgetEvent>) {
        if (!pendingWidgetIds.containsKey(events)) {
            return
        }
        val widgetId: Long? = pendingWidgetIds.remove(events)
        if (!ok) {
            scope.launch {
                events.send(WidgetEvent.ShowMessage(message = CoreUiR.string.couldnt_open_widget_settings))
            }
            return
        }
        if (widgetId == null) {
            return
        }
        scope.launch {
            repository.setNeedsConfiguration(widgetId = widgetId, needsConfiguration = false)
        }
    }
}
