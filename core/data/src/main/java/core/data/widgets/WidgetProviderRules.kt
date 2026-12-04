package core.data.widgets

/** Whether a provider is offered by Rail's picker. */
fun isPickerProvider(isOwnPackage: Boolean, isHomeScreenCategory: Boolean): Boolean = !isOwnPackage && isHomeScreenCategory

/** Whether placing a provider first requires its configuration activity. */
fun needsConfiguration(hasConfigureActivity: Boolean, isConfigurationOptional: Boolean, isReconfigurable: Boolean): Boolean =
    hasConfigureActivity && !(isConfigurationOptional && isReconfigurable)

/**
 * Whether a placed App Widget can run its provider's configuration activity now: when it
 * still has to be configured after a rebind, or when its provider offers reconfiguration.
 */
fun canReconfigure(widget: PlacedWidget.AppWidget, info: WidgetProviderInfo?): Boolean = info != null &&
    info.hasConfigureActivity &&
    (
        widget.availability == WidgetAvailability.NeedsConfiguration ||
            (widget.availability == WidgetAvailability.Available && info.isReconfigurable)
        )
