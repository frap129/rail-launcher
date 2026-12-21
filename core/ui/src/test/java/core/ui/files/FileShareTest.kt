package core.ui.files

import android.content.Intent
import android.net.Uri
import core.data.backup.BackupFileFormat
import core.data.testing.TEST_SDK
import core.data.themes.ThemeFileFormat
import core.ui.testing.IntentLaunchTestBase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val INPUT_CONTENT_URI: String = "content://media/external/downloads/1"
private const val EXPECTED_MIME_TYPE: String = "application/zip"
private const val SHARE_HANDLER_PACKAGE: String = "com.example.share"
private const val SHARE_HANDLER_ACTIVITY: String = "com.example.share.ShareActivity"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
class FileShareTest : IntentLaunchTestBase() {
    private val inputContentUri: Uri = Uri.parse(INPUT_CONTENT_URI)

    @Test
    fun `builds a chooser that sends the Backup file with read access`() {
        val actualIntent: Intent = fileShareIntent(contentUri = inputContentUri, mimeType = BackupFileFormat.MIME_TYPE)

        assertEquals(Intent.ACTION_CHOOSER, actualIntent.action)
        val actualSendIntent: Intent = requireNotNull(actualIntent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java))
        assertEquals(Intent.ACTION_SEND, actualSendIntent.action)
        assertEquals(EXPECTED_MIME_TYPE, actualSendIntent.type)
        assertEquals(inputContentUri, actualSendIntent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java))
        assertEquals(inputContentUri, actualSendIntent.clipData?.getItemAt(0)?.uri)
        assertTrue(actualSendIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }

    @Test
    fun `opens the system share sheet for the Backup file`() {
        registerIntentHandler(
            packageName = SHARE_HANDLER_PACKAGE,
            className = SHARE_HANDLER_ACTIVITY,
            action = Intent.ACTION_CHOOSER
        )

        val actualOpened: Boolean = context.shareFile(contentUri = inputContentUri, mimeType = BackupFileFormat.MIME_TYPE)

        val actualIntent: Intent? = shadowActivity.nextStartedActivity
        assertTrue(actualOpened)
        assertEquals(Intent.ACTION_CHOOSER, actualIntent?.action)
    }

    @Test
    fun `reports a share sheet that cannot open`() {
        val actualOpened: Boolean = context.shareFile(contentUri = inputContentUri, mimeType = BackupFileFormat.MIME_TYPE)

        assertFalse(actualOpened)
        assertNull(shadowActivity.nextStartedActivity)
    }

    @Test
    fun `sends a theme file with the zip MIME type and its content URI`() {
        val inputThemeUri: Uri = Uri.parse("content://media/external/downloads/rail-theme-2026-12-21-101530.rlt")

        val actualIntent: Intent = fileShareIntent(contentUri = inputThemeUri, mimeType = ThemeFileFormat.MIME_TYPE)

        val actualSendIntent: Intent = requireNotNull(actualIntent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java))
        assertEquals(EXPECTED_MIME_TYPE, actualSendIntent.type)
        val actualStream: Uri? = actualSendIntent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        assertEquals(inputThemeUri, actualStream)
    }
}
