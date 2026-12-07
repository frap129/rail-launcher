package core.ui.widgets

import core.data.widgets.PlacedWidget
import core.data.widgets.WidgetProviderInfo

/** Tracks the Widget whose configuration activity is open and clears its needs-configuration mark once it succeeds. */
interface IWidgetReconfigure {
    /**
     * Remembers [widget]'s configuration activity before it opens. Returns false when
     * [widget] cannot be reconfigured now.
     */
    fun start(widget: PlacedWidget.AppWidget, info: WidgetProviderInfo?): Boolean

    /**
     * Clears the marked Widget after its configuration activity succeeds, or returns the
     * failure message to show. Null when there is nothing to report.
     */
    suspend fun onResult(ok: Boolean): WidgetEvent?
}
