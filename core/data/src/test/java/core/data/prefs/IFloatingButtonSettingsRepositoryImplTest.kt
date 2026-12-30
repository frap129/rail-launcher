package core.data.prefs

import core.data.testing.InMemoryDatabaseTest
import core.data.testing.TEST_FLOATING_BUTTON_FIXED_CHOICES
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Test

class IFloatingButtonSettingsRepositoryImplTest : InMemoryDatabaseTest() {
    @Test
    fun `returns defaults when the settings row is absent`() = databaseTest {
        val repository: IFloatingButtonSettingsRepository = createRepository()

        assertEquals(FloatingButtonSettings(), repository.settings.first())
    }

    @Test
    fun `persists the setting and Tap action through the stored row`() = databaseTest {
        val repository: IFloatingButtonSettingsRepository = createRepository()
        val inputAction: TapAction = TapAction.Launchable(key = "com.example.maps/.MainActivity_UserHandle{0}")

        repository.setEnabled(true)
        repository.setTapAction(inputAction)

        val actualSettings: FloatingButtonSettings = repository.settings.first()
        assertEquals(FloatingButtonSettings(enabled = true, tapAction = inputAction), actualSettings)
        assertEquals(actualSettings, database.getFloatingButtonSettingsDao().getRow())
    }

    @Test
    fun `persists every Floating button fixed choice through the stored row`() = databaseTest {
        val repository: IFloatingButtonSettingsRepository = createRepository()
        val inputActions: List<TapAction> = TEST_FLOATING_BUTTON_FIXED_CHOICES

        inputActions.forEach { inputAction ->
            repository.setTapAction(inputAction)

            val actualSettings: FloatingButtonSettings = repository.settings.first()
            assertEquals(FloatingButtonSettings(tapAction = inputAction), actualSettings)
            assertEquals(actualSettings, database.getFloatingButtonSettingsDao().getRow())
        }
    }

    @Test
    fun `turning the button off keeps its Tap action`() = databaseTest {
        val repository: IFloatingButtonSettingsRepository = createRepository()
        val inputAction: TapAction = TapAction.Launchable(key = "com.example.maps/.MainActivity_UserHandle{0}")
        repository.setTapAction(inputAction)

        repository.setEnabled(true)
        repository.setEnabled(false)

        val actualSettings: FloatingButtonSettings = repository.settings.first()
        assertEquals(inputAction, actualSettings.tapAction)
        assertEquals(false, actualSettings.enabled)
    }

    private fun createRepository(): IFloatingButtonSettingsRepository =
        IFloatingButtonSettingsRepositoryImpl(floatingButtonSettingsDao = database.getFloatingButtonSettingsDao())
}
