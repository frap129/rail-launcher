package feature.settings

import core.data.calendar.ICalendarEventSource
import core.data.launchables.ILaunchableRepository
import core.data.media.IMediaSessionSource
import core.data.testing.TEST_CLOCK_READING_INSTANT
import core.data.testing.WidgetAreaRepositoryState
import core.data.testing.createAppWidgetHostMock
import core.data.testing.createCalendarEventSourceMock
import core.data.testing.createClockReading
import core.data.testing.createClockSourceMock
import core.data.testing.createDatePatternSourceMock
import core.data.testing.createHeaderSettingsActions
import core.data.testing.createLaunchableRepositoryMock
import core.data.testing.createMediaSessionSourceMock
import core.data.testing.createRemoveAppWidgetMock
import core.data.testing.createWidgetAreaRepositoryMock
import core.data.testing.createWidgetSettingsRepositoryMock
import core.data.testing.headerPlace
import core.data.time.IClockSource
import core.data.widgets.IAppWidgetHostSource
import core.data.widgets.IRemoveAppWidget
import core.data.widgets.IWidgetAreaRepository
import core.data.widgets.IWidgetSettingsRepository
import core.ui.layout.HomeHeightState
import core.ui.widgets.HeaderFormatter
import core.ui.widgets.IHeaderTapTargetResolverImpl
import kotlinx.coroutines.flow.MutableStateFlow

/** A [WidgetSettingsViewModel] over mocks, with the stored settings, Widget places and clock defaulted. */
fun createWidgetSettingsViewModel(
    mockSettingsRepository: IWidgetSettingsRepository = createWidgetSettingsRepositoryMock(),
    mockAreaRepository: IWidgetAreaRepository = createWidgetAreaRepositoryMock(
        WidgetAreaRepositoryState(initialPlacesByOwner = mapOf(null to listOf(headerPlace)))
    ),
    mockClockSource: IClockSource =
        createClockSourceMock(MutableStateFlow(createClockReading(instant = TEST_CLOCK_READING_INSTANT, isSystem24Hour = false))),
    mockLaunchableRepository: ILaunchableRepository = createLaunchableRepositoryMock(groups = emptyList()),
    mockCalendarEventSource: ICalendarEventSource = createCalendarEventSourceMock(),
    mockAppWidgetHost: IAppWidgetHostSource = createAppWidgetHostMock(),
    mockRemoveAppWidget: IRemoveAppWidget = createRemoveAppWidgetMock(),
    homeHeightState: HomeHeightState = HomeHeightState(),
    mockMediaSessionSource: IMediaSessionSource = createMediaSessionSourceMock()
): WidgetSettingsViewModel = WidgetSettingsViewModel(
    settingsRepository = mockSettingsRepository,
    areaRepository = mockAreaRepository,
    clockSource = mockClockSource,
    formatter = HeaderFormatter(createDatePatternSourceMock()),
    launchableRepository = mockLaunchableRepository,
    calendarEventSource = mockCalendarEventSource,
    appWidgetHost = mockAppWidgetHost,
    removeAppWidget = mockRemoveAppWidget,
    homeHeightState = homeHeightState,
    mediaSessionSource = mockMediaSessionSource,
    headerSettingsActions = createHeaderSettingsActions(
        settingsRepository = mockSettingsRepository,
        calendarEventSource = mockCalendarEventSource
    ),
    tapTargetResolver = IHeaderTapTargetResolverImpl()
)
