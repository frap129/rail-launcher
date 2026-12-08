package core.ui.widgets

import core.data.widgets.IWidgetAreaRepository
import core.data.widgets.PlacedWidget
import core.data.widgets.WidgetAvailability
import core.data.widgets.WidgetProviderInfo
import core.data.widgets.canReconfigure
import core.ui.R as CoreUiR
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Tracks the one Widget configuration activity Rail opens and clears a restored Widget's mark
 * once it succeeds. Koin binds it as a factory, so each Widget host has its own: the Pop-up card
 * and the Widget Area ViewModels never share a pending result.
 */
class IWidgetReconfigureImpl(private val repository: IWidgetAreaRepository, private val scope: CoroutineScope) : IWidgetReconfigure {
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

    override fun onResult(ok: Boolean): WidgetEvent? {
        val result: PendingReconfigure = pending ?: return null
        pending = null
        if (!ok) {
            return WidgetEvent.ShowMessage(message = CoreUiR.string.couldnt_open_widget_settings)
        }
        val widgetId: Long = result.widgetId ?: return null
        scope.launch { repository.setNeedsConfiguration(widgetId = widgetId, needsConfiguration = false) }
        return null
    }
}
