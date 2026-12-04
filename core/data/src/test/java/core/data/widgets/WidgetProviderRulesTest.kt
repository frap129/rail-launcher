package core.data.widgets

import core.data.icons.model.Icon
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetProviderRulesTest {
    @Test
    fun `own package providers are excluded`() {
        assertFalse(isPickerProvider(isOwnPackage = true, isHomeScreenCategory = true))
    }

    @Test
    fun `providers without the home screen category are excluded`() {
        assertFalse(isPickerProvider(isOwnPackage = false, isHomeScreenCategory = false))
    }

    @Test
    fun `home screen providers from other apps are offered`() {
        assertTrue(isPickerProvider(isOwnPackage = false, isHomeScreenCategory = true))
    }

    @Test
    fun `optional and reconfigurable configuration is not required`() {
        assertFalse(needsConfiguration(hasConfigureActivity = true, isConfigurationOptional = true, isReconfigurable = true))
    }

    @Test
    fun `configuration is required when only one of the optional features is set`() {
        assertTrue(needsConfiguration(hasConfigureActivity = true, isConfigurationOptional = true, isReconfigurable = false))
        assertTrue(needsConfiguration(hasConfigureActivity = true, isConfigurationOptional = false, isReconfigurable = true))
    }

    @Test
    fun `a provider without a configure activity never needs configuration`() {
        assertFalse(needsConfiguration(hasConfigureActivity = false, isConfigurationOptional = false, isReconfigurable = false))
    }

    @Test
    fun `an available widget offers reconfiguration only when its provider does`() {
        assertTrue(
            canReconfigure(widget = appWidget(availability = WidgetAvailability.Available), info = providerInfo(isReconfigurable = true))
        )
        assertFalse(
            canReconfigure(widget = appWidget(availability = WidgetAvailability.Available), info = providerInfo(isReconfigurable = false))
        )
    }

    @Test
    fun `a restored widget that needs configuring can always be reconfigured`() {
        assertTrue(
            canReconfigure(
                widget = appWidget(availability = WidgetAvailability.NeedsConfiguration),
                info = providerInfo(isReconfigurable = false)
            )
        )
    }

    @Test
    fun `an unavailable widget cannot be reconfigured`() {
        assertFalse(
            canReconfigure(
                widget = appWidget(availability = WidgetAvailability.ProfilePaused),
                info = providerInfo(isReconfigurable = true)
            )
        )
    }

    @Test
    fun `a provider without a configure activity cannot be reconfigured`() {
        assertFalse(
            canReconfigure(
                widget = appWidget(availability = WidgetAvailability.NeedsConfiguration),
                info = providerInfo(hasConfigureActivity = false)
            )
        )
        assertFalse(canReconfigure(widget = appWidget(availability = WidgetAvailability.NeedsConfiguration), info = null))
    }

    private fun appWidget(availability: WidgetAvailability): PlacedWidget.AppWidget = PlacedWidget.AppWidget(
        id = 1L,
        appWidgetId = 1,
        provider = WidgetProvider(packageName = "com.example", className = "ExampleWidget"),
        profileSerial = 0L,
        extendsUnderRail = false,
        availability = availability
    )

    private fun providerInfo(isReconfigurable: Boolean = false, hasConfigureActivity: Boolean = true): WidgetProviderInfo =
        WidgetProviderInfo(
            provider = WidgetProvider(packageName = "com.example", className = "ExampleWidget"),
            profileSerial = 0L,
            appPackageName = "com.example",
            appLabel = "Example",
            appIcon = Icon.ApplicationIcon(packageName = "com.example"),
            label = "Widget",
            description = null,
            defaultSize = WidgetSize(widthDp = 100, heightDp = 80),
            cellSize = null,
            minHeightDp = 80,
            minResizeHeightDp = 0,
            maxResizeHeightDp = null,
            needsConfiguration = false,
            isReconfigurable = isReconfigurable,
            hasConfigureActivity = hasConfigureActivity,
            isWorkProfile = false
        )
}
