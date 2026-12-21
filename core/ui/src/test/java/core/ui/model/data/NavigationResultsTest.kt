package core.ui.model.data

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import core.data.testing.TEST_BACKUP_URI
import core.data.testing.TEST_SDK
import core.data.testing.TEST_THEME_URI
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
class NavigationResultsTest {
    @Test
    fun `a Home add widget request is stored under its key`() {
        val inputSavedStateHandle: SavedStateHandle = SavedStateHandle()

        createHomeAddWidgetRequest(savedStateHandle = inputSavedStateHandle).request(value = true)

        assertEquals(true, inputSavedStateHandle.get<Boolean>(HOME_ADD_WIDGET_REQUEST_KEY))
    }

    @Test
    fun `a Backup open request is stored under its key`() {
        val inputSavedStateHandle: SavedStateHandle = SavedStateHandle()

        createBackupOpenRequest(savedStateHandle = inputSavedStateHandle).request(value = TEST_BACKUP_URI)

        assertEquals(TEST_BACKUP_URI, inputSavedStateHandle.get<Uri>(BACKUP_OPEN_REQUEST_KEY))
    }

    @Test
    fun `a Theme import open request is stored under its key`() {
        val inputSavedStateHandle: SavedStateHandle = SavedStateHandle()

        createThemeImportOpenRequest(savedStateHandle = inputSavedStateHandle).request(value = TEST_THEME_URI)

        assertEquals(TEST_THEME_URI, inputSavedStateHandle.get<Uri>(THEME_IMPORT_OPEN_REQUEST_KEY))
    }
}
