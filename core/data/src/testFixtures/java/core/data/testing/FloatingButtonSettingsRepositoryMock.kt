package core.data.testing

import core.data.prefs.FloatingButtonSettings
import core.data.prefs.IFloatingButtonSettingsRepository
import core.data.prefs.withoutTapTargets
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** A MockK [IFloatingButtonSettingsRepository] over [settings], storing later writes in the same flow. */
fun createFloatingButtonSettingsRepositoryMock(
    settings: FloatingButtonSettings = FloatingButtonSettings()
): IFloatingButtonSettingsRepository = createFloatingButtonSettingsRepositoryMock(settingsFlow = MutableStateFlow(settings))

/** A MockK [IFloatingButtonSettingsRepository] reading [settingsFlow] and storing writes into it. */
fun createFloatingButtonSettingsRepositoryMock(settingsFlow: MutableStateFlow<FloatingButtonSettings>): IFloatingButtonSettingsRepository {
    val mockFloatingButtonSettingsRepository: IFloatingButtonSettingsRepository = mockk()
    every { mockFloatingButtonSettingsRepository.settings } returns settingsFlow
    coEvery { mockFloatingButtonSettingsRepository.setEnabled(any()) } answers {
        settingsFlow.update { settings -> settings.copy(enabled = firstArg()) }
    }
    coEvery { mockFloatingButtonSettingsRepository.setTapAction(any()) } answers {
        settingsFlow.update { settings -> settings.copy(tapAction = firstArg()) }
    }
    coEvery { mockFloatingButtonSettingsRepository.clearTapTargets(any()) } answers {
        val keys: Set<String> = firstArg()
        settingsFlow.update { settings -> settings.withoutTapTargets(keys = keys) }
    }
    return mockFloatingButtonSettingsRepository
}
