package core.lifecycle

import android.content.Intent
import android.net.Uri
import android.os.BadParcelableException
import core.data.testing.TEST_BACKUP_URI
import core.data.testing.TEST_OPAQUE_CONTENT_URI
import core.data.testing.TEST_SDK
import core.data.testing.TEST_THEME_URI
import core.data.testing.TimberLogRecorder
import core.ui.model.data.OpenedFileRequest
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
class OpenedFileIntentTest {
    @Test
    fun `an ACTION_VIEW content URI is an opened file`() {
        val inputIntent: Intent = Intent(Intent.ACTION_VIEW, TEST_BACKUP_URI)

        assertEquals(OpenedFileRequest(uri = TEST_BACKUP_URI, isShared = false), inputIntent.openedFileRequest())
    }

    @Test
    fun `an ACTION_VIEW rail-launcher URI is not an opened file`() {
        val inputIntent: Intent = Intent(Intent.ACTION_VIEW, Uri.parse("rail-launcher://settings/main"))

        assertNull(inputIntent.openedFileRequest())
    }

    @Test
    fun `an ACTION_VIEW web URI is not an opened file`() {
        val inputIntent: Intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com/theme.rlt"))

        assertNull(inputIntent.openedFileRequest())
    }

    @Test
    fun `a HOME intent with a content URI is not an opened file`() {
        val inputIntent: Intent = Intent(Intent.ACTION_MAIN, TEST_BACKUP_URI).addCategory(Intent.CATEGORY_HOME)

        assertNull(inputIntent.openedFileRequest())
    }

    @Test
    fun `an ACTION_VIEW without data is not an opened file`() {
        val inputIntent: Intent = Intent(Intent.ACTION_VIEW)

        assertNull(inputIntent.openedFileRequest())
    }

    @Test
    fun `an ACTION_VIEW file URI is not an opened file`() {
        val inputIntent: Intent = Intent(Intent.ACTION_VIEW, Uri.parse("file:///Download/rail-theme.rlt"))

        assertNull(inputIntent.openedFileRequest())
    }

    @Test
    fun `an ACTION_VIEW opaque content URI is an opened file`() {
        val inputIntent: Intent = Intent(Intent.ACTION_VIEW, TEST_OPAQUE_CONTENT_URI)

        assertEquals(OpenedFileRequest(uri = TEST_OPAQUE_CONTENT_URI, isShared = false), inputIntent.openedFileRequest())
    }

    @Test
    fun `an ACTION_SEND content stream is a shared file`() {
        val inputIntent: Intent = Intent(Intent.ACTION_SEND).setType("application/zip").apply {
            putExtra(Intent.EXTRA_STREAM, TEST_THEME_URI)
        }

        assertEquals(OpenedFileRequest(uri = TEST_THEME_URI, isShared = true), inputIntent.openedFileRequest())
    }

    @Test
    fun `an ACTION_SEND opaque content stream is a shared file`() {
        val inputIntent: Intent = Intent(Intent.ACTION_SEND).setType("application/octet-stream").apply {
            putExtra(Intent.EXTRA_STREAM, TEST_OPAQUE_CONTENT_URI)
        }

        assertEquals(OpenedFileRequest(uri = TEST_OPAQUE_CONTENT_URI, isShared = true), inputIntent.openedFileRequest())
    }

    @Test
    fun `an ACTION_SEND without a stream is not an opened file`() {
        val inputIntent: Intent = Intent(Intent.ACTION_SEND).setType("application/zip")

        assertNull(inputIntent.openedFileRequest())
    }

    @Test
    fun `an ACTION_SEND stream that is not a URI is not an opened file`() {
        val inputIntent: Intent = Intent(Intent.ACTION_SEND).setType("application/zip").apply {
            putExtra(Intent.EXTRA_STREAM, "not a URI")
        }

        assertNull(inputIntent.openedFileRequest())
    }

    @Test
    fun `an ACTION_SEND stream list is not an opened file`() {
        val inputIntent: Intent = Intent(Intent.ACTION_SEND).setType("application/zip").apply {
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf<Uri>(TEST_THEME_URI))
        }

        assertNull(inputIntent.openedFileRequest())
    }

    @Test
    fun `an ACTION_SEND file URI stream is not an opened file`() {
        val inputIntent: Intent = Intent(Intent.ACTION_SEND).setType("application/zip").apply {
            putExtra(Intent.EXTRA_STREAM, Uri.parse("file:///Download/rail-theme.rlt"))
        }

        assertNull(inputIntent.openedFileRequest())
    }

    @Test
    fun `an ACTION_SEND web URI stream is not an opened file`() {
        val inputIntent: Intent = Intent(Intent.ACTION_SEND).setType("application/zip").apply {
            putExtra(Intent.EXTRA_STREAM, Uri.parse("https://example.com/theme.rlt"))
        }

        assertNull(inputIntent.openedFileRequest())
    }

    @Test
    fun `a malformed shared stream logs a generic message without crashing`() {
        val mockIntent: Intent = mockk()
        every { mockIntent.action } returns "android.intent.action.SEND"
        every { mockIntent.extras } throws BadParcelableException("private-stream")
        val recorder: TimberLogRecorder = TimberLogRecorder()
        var actualRequest: OpenedFileRequest? = null

        recorder.record { actualRequest = mockIntent.openedFileRequest() }

        assertNull(actualRequest)
        recorder.assertLogged("Could not read the shared file's stream")
        recorder.assertNotLogged("private-stream")
    }

    @Test
    fun `an ACTION_SEND_MULTIPLE stream list is not an opened file`() {
        val inputIntent: Intent = Intent(Intent.ACTION_SEND_MULTIPLE).setType("application/zip").apply {
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf<Uri>(TEST_THEME_URI))
        }

        assertNull(inputIntent.openedFileRequest())
    }
}
