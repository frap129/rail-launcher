package core.ui.widgets

import core.data.widgets.AppWidgetId
import core.data.widgets.IAppWidgetHostSource
import core.data.widgets.IRemoveAppWidget
import core.data.widgets.IWidgetLifecycleReconciler
import core.data.widgets.PlacedWidget
import core.data.widgets.providerInfoFor
import core.ui.R as CoreUiR
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Starts the add flow's events, restore and provider wiring every Widget host needs. */
fun IWidgetAddController.startWidgetWiring(
    scope: CoroutineScope,
    appWidgetHost: IAppWidgetHostSource,
    lifecycleReconciler: IWidgetLifecycleReconciler,
    onEvent: suspend (WidgetEvent) -> Unit
) {
    scope.launch { events.collect(onEvent) }
    scope.launch { restore() }
    scope.launch { appWidgetHost.providers.collect { providers -> updateProviders(providers = providers) } }
    scope.launch {
        lifecycleReconciler.removedIds.collect { appWidgetId ->
            onEvent(WidgetEvent.RemoveHostView(appWidgetId = appWidgetId))
        }
    }
}

/** Starts [widget]'s configuration, clears its menu and reports its launch event. */
suspend fun IWidgetReconfigure.startReconfigure(
    widget: PlacedWidget.AppWidget,
    appWidgetHost: IAppWidgetHostSource,
    clearMenu: () -> Unit,
    onEvent: suspend (WidgetEvent) -> Unit
) {
    if (!start(widget = widget, info = appWidgetHost.providerInfoFor(widget = widget))) {
        return
    }
    clearMenu()
    onEvent(WidgetEvent.LaunchReconfigure(id = AppWidgetId(widget.appWidgetId)))
}

/** Leaves Resize, stores its height and reports the new size; false when no Resize was active. */
fun IWidgetResizeController.finishResizeAndReport(scope: CoroutineScope, onReport: suspend (WidgetSizeReport) -> Unit): Boolean {
    val finish: ResizeFinish = finishResize() ?: return false
    scope.launch { persistResize(finish = finish)?.let { report -> onReport(report) } }
    return true
}

/** Removes a placed Widget, frees its id and reports it to the host. */
suspend fun IRemoveAppWidget.removeWidgetAndReport(widgetId: Long, onEvent: suspend (WidgetEvent) -> Unit): AppWidgetId? {
    val appWidgetId: AppWidgetId = invoke(widgetId = widgetId) ?: return null
    onEvent(WidgetEvent.RemoveHostView(appWidgetId = appWidgetId))
    onEvent(WidgetEvent.ShowMessage(message = CoreUiR.string.widget_removed))
    return appWidgetId
}

/** The size report in the shared Widget event shape. */
fun WidgetSizeReport.toWidgetEvent(): WidgetEvent.ReportWidgetSize = WidgetEvent.ReportWidgetSize(
    appWidgetIds = appWidgetIds,
    widthDp = widthDp,
    heightDp = heightDp
)
