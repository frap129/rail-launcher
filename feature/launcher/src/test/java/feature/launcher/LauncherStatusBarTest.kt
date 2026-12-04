package feature.launcher

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherStatusBarTest {
    @Test
    fun `reports Home while no Pop-up is open`() {
        val inputUiState: LauncherUiState = createHomeState(favorites = emptyList())

        val actualIsHomeOrAppListShown: Boolean = isHomeOrAppListShown(uiState = inputUiState, isPopupOpen = false)

        assertTrue(actualIsHomeOrAppListShown)
    }

    @Test
    fun `reports the App List while no Pop-up is open`() {
        val inputUiState: LauncherUiState = createAppListBrowsingState()

        val actualIsHomeOrAppListShown: Boolean = isHomeOrAppListShown(uiState = inputUiState, isPopupOpen = false)

        assertTrue(actualIsHomeOrAppListShown)
    }

    @Test
    fun `reports neither while a Pop-up is open`() {
        val inputUiState: LauncherUiState = createAppListBrowsingState()

        val actualIsHomeOrAppListShown: Boolean = isHomeOrAppListShown(uiState = inputUiState, isPopupOpen = true)

        assertFalse(actualIsHomeOrAppListShown)
    }

    @Test
    fun `leaves Search out`() {
        val inputUiState: LauncherUiState = createSearchState()

        val actualIsHomeOrAppListShown: Boolean = isHomeOrAppListShown(uiState = inputUiState, isPopupOpen = false)

        assertFalse(actualIsHomeOrAppListShown)
    }

    @Test
    fun `leaves Loading out`() {
        val actualIsHomeOrAppListShown: Boolean = isHomeOrAppListShown(uiState = LauncherUiState.Loading, isPopupOpen = false)

        assertFalse(actualIsHomeOrAppListShown)
    }
}
