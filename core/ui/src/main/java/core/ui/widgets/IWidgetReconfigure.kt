package core.ui.widgets

import core.data.widgets.PlacedWidget
import core.data.widgets.WidgetProviderInfo
import core.util.EventChannel
import kotlinx.coroutines.CoroutineScope

/** Tracks the Widget whose configuration activity is open and clears its needs-configuration mark once it succeeds. */
interface IWidgetReconfigure {
    /**
     * Remembers [widget]'s configuration activity before it opens, for the host reporting to
     * [events]. Returns false when [widget] cannot be reconfigured now.
     */
    fun start(widget: PlacedWidget.AppWidget, info: WidgetProviderInfo?, events: EventChannel<WidgetEvent>): Boolean

    /** Clears the marked Widget after [events]' configuration activity succeeds, or reports its failure. */
    fun onResult(ok: Boolean, scope: CoroutineScope, events: EventChannel<WidgetEvent>)
}
