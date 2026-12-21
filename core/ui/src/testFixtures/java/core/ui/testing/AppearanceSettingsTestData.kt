package core.ui.testing

import core.data.appearance.IAppearanceSettingsRepository
import io.mockk.every
import io.mockk.mockk

/** An IAppearanceSettingsRepository whose reads throw, proving a scope never reads the live Appearance settings. */
fun createThrowingAppearanceSettingsRepository(): IAppearanceSettingsRepository {
    val mockRepository: IAppearanceSettingsRepository = mockk()
    every { mockRepository.appearanceSettings } throws AssertionError("Read the live Appearance settings")
    return mockRepository
}
