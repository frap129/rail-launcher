package core.lifecycle

import core.data.appearance.AppearanceSettings
import core.data.appearance.IAppearanceSettingsRepository
import core.data.testing.createAppearanceSettingsRepositoryMock
import core.ui.model.data.LauncherSystemBars
import kotlinx.coroutines.flow.MutableStateFlow

/** The Appearance repository and launcher system bar state an activity-level collaborator test follows. */
internal class AppearanceFixture(
    val mockAppearanceSettingsRepository: IAppearanceSettingsRepository,
    val launcherSystemBars: LauncherSystemBars
)

/** Creates the Appearance repository mock and [LauncherSystemBars] a collaborator test follows. */
internal fun createAppearanceFixture(
    settings: AppearanceSettings = AppearanceSettings(),
    settingsFlow: MutableStateFlow<AppearanceSettings> = MutableStateFlow(settings)
): AppearanceFixture {
    val mockAppearanceSettingsRepository: IAppearanceSettingsRepository = createAppearanceSettingsRepositoryMock(
        settings = settings,
        settingsFlow = settingsFlow
    )
    return AppearanceFixture(
        mockAppearanceSettingsRepository = mockAppearanceSettingsRepository,
        launcherSystemBars = LauncherSystemBars()
    )
}
