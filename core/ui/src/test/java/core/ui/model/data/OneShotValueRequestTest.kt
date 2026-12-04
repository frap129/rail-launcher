package core.ui.model.data

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import core.data.testing.TEST_BACKUP_URI
import core.data.testing.TEST_SDK
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val INPUT_REQUEST_KEY: String = "oneShotRequest"

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
class OneShotValueRequestTest {
    @Test
    fun `a requested value is delivered once and consumed`() = runTest {
        val savedStateHandle: SavedStateHandle = SavedStateHandle()
        val oneShotRequest: OneShotValueRequest<Uri> =
            OneShotValueRequest<Uri>(savedStateHandle = savedStateHandle, key = INPUT_REQUEST_KEY)
        val actualValues: MutableList<Uri> = mutableListOf()
        backgroundScope.launch { oneShotRequest.collectRequests { value: Uri -> actualValues += value } }
        runCurrent()

        oneShotRequest.request(value = TEST_BACKUP_URI)
        runCurrent()

        assertEquals(listOf(TEST_BACKUP_URI), actualValues)
        assertNull(savedStateHandle.get<Uri>(INPUT_REQUEST_KEY))
    }

    @Test
    fun `a request made before the collector runs is delivered when it attaches`() = runTest {
        val savedStateHandle: SavedStateHandle = SavedStateHandle()
        OneShotValueRequest<Uri>(savedStateHandle = savedStateHandle, key = INPUT_REQUEST_KEY).request(value = TEST_BACKUP_URI)
        val actualValues: MutableList<Uri> = mutableListOf()

        backgroundScope.launch {
            OneShotValueRequest<Uri>(savedStateHandle = savedStateHandle, key = INPUT_REQUEST_KEY)
                .collectRequests { value: Uri -> actualValues += value }
        }
        runCurrent()

        assertEquals(listOf(TEST_BACKUP_URI), actualValues)
    }

    @Test
    fun `no request delivers nothing`() = runTest {
        val savedStateHandle: SavedStateHandle = SavedStateHandle()
        val actualValues: MutableList<Uri> = mutableListOf()

        backgroundScope.launch {
            OneShotValueRequest<Uri>(savedStateHandle = savedStateHandle, key = INPUT_REQUEST_KEY)
                .collectRequests { value: Uri -> actualValues += value }
        }
        runCurrent()

        assertEquals(emptyList<Uri>(), actualValues)
    }
}
