package core.data.testing

import core.data.prefs.FloatingButtonActionSlot
import core.data.prefs.FloatingButtonCorner
import core.data.prefs.FloatingButtonSettings
import core.data.prefs.IFloatingButtonSettingsRepository
import core.data.prefs.withAction
import core.data.prefs.withoutActionTargets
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
    coEvery { mockFloatingButtonSettingsRepository.setAction(any(), any()) } answers {
        val slot: FloatingButtonActionSlot = firstArg()
        settingsFlow.update { settings -> settings.withAction(slot = slot, action = secondArg()) }
    }
    coEvery { mockFloatingButtonSettingsRepository.clearActionTargets(any()) } answers {
        val keys: Set<String> = firstArg()
        settingsFlow.update { settings -> settings.withoutActionTargets(keys = keys) }
    }
    coEvery { mockFloatingButtonSettingsRepository.setCorner(any()) } answers {
        val corner: FloatingButtonCorner = firstArg()
        settingsFlow.update { settings -> settings.copy(corner = corner) }
    }
    coEvery { mockFloatingButtonSettingsRepository.setVerticalOffset(any()) } answers {
        val offsetDp: Int = firstArg()
        settingsFlow.update { settings -> settings.copy(verticalOffsetDp = offsetDp) }
    }
    return mockFloatingButtonSettingsRepository
}
