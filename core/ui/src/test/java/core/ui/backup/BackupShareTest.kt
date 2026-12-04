package core.ui.backup

import android.content.Intent
import android.net.Uri
import core.data.testing.TEST_SDK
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
private const val EXPECTED_BACKUP_MIME_TYPE: String = "application/zip"
private const val SHARE_HANDLER_PACKAGE: String = "com.example.share"
private const val SHARE_HANDLER_ACTIVITY: String = "com.example.share.ShareActivity"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
class BackupShareTest : IntentLaunchTestBase() {
    private val inputContentUri: Uri = Uri.parse(INPUT_CONTENT_URI)

    @Test
    fun `builds a chooser that sends the Backup file with read access`() {
        val actualIntent: Intent = backupShareIntent(contentUri = inputContentUri)

        assertEquals(Intent.ACTION_CHOOSER, actualIntent.action)
        val actualSendIntent: Intent = requireNotNull(actualIntent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java))
        assertEquals(Intent.ACTION_SEND, actualSendIntent.action)
        assertEquals(EXPECTED_BACKUP_MIME_TYPE, actualSendIntent.type)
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

        val actualOpened: Boolean = context.shareBackup(contentUri = inputContentUri)

        val actualIntent: Intent? = shadowActivity.nextStartedActivity
        assertTrue(actualOpened)
        assertEquals(Intent.ACTION_CHOOSER, actualIntent?.action)
    }

    @Test
    fun `reports a share sheet that cannot open`() {
        val actualOpened: Boolean = context.shareBackup(contentUri = inputContentUri)

        assertFalse(actualOpened)
        assertNull(shadowActivity.nextStartedActivity)
    }
}
