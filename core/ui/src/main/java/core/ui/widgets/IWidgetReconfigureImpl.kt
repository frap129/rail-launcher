package core.ui.widgets

import core.data.widgets.IWidgetAreaRepository
import core.data.widgets.PlacedWidget
import core.data.widgets.WidgetAvailability
import core.data.widgets.WidgetProviderInfo
import core.data.widgets.canReconfigure
import core.ui.R as CoreUiR

/** Tracks the one Widget configuration activity Rail opens and clears a restored Widget's mark once it succeeds. */
class IWidgetReconfigureImpl(private val repository: IWidgetAreaRepository) : IWidgetReconfigure {
    private data class PendingReconfigure(val widgetId: Long?)

    private var pending: PendingReconfigure? = null

    override fun start(widget: PlacedWidget.AppWidget, info: WidgetProviderInfo?): Boolean {
        if (!canReconfigure(widget = widget, info = info)) {
            return false
        }
        pending = PendingReconfigure(
            widgetId = widget.id.takeIf { widget.availability == WidgetAvailability.NeedsConfiguration }
        )
        return true
    }

    override suspend fun onResult(ok: Boolean): WidgetEvent? {
        val result: PendingReconfigure = pending ?: return null
        pending = null
        if (!ok) {
            return WidgetEvent.ShowMessage(message = CoreUiR.string.couldnt_open_widget_settings)
        }
        result.widgetId?.let { widgetId ->
            repository.setNeedsConfiguration(widgetId = widgetId, needsConfiguration = false)
        }
        return null
    }
}
