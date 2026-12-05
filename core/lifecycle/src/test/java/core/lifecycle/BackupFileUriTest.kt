package core.lifecycle

import android.content.Intent
import android.net.Uri
import core.data.testing.TEST_BACKUP_URI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackupFileUriTest {
    @Test
    fun `an ACTION_VIEW content URI is an opened Backup file`() {
        val inputIntent: Intent = Intent(Intent.ACTION_VIEW, TEST_BACKUP_URI)

        assertEquals(TEST_BACKUP_URI, inputIntent.backupFileUri())
    }

    @Test
    fun `an ACTION_VIEW rail-launcher URI is not an opened Backup file`() {
        val inputIntent: Intent = Intent(Intent.ACTION_VIEW, Uri.parse("rail-launcher://settings/main"))

        assertNull(inputIntent.backupFileUri())
    }

    @Test
    fun `an ACTION_VIEW web URI is not an opened Backup file`() {
        val inputIntent: Intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com/backup.rlb"))

        assertNull(inputIntent.backupFileUri())
    }

    @Test
    fun `a HOME intent with a content URI is not an opened Backup file`() {
        val inputIntent: Intent = Intent(Intent.ACTION_MAIN, TEST_BACKUP_URI).addCategory(Intent.CATEGORY_HOME)

        assertNull(inputIntent.backupFileUri())
    }

    @Test
    fun `an ACTION_VIEW without data is not an opened Backup file`() {
        val inputIntent: Intent = Intent(Intent.ACTION_VIEW)

        assertNull(inputIntent.backupFileUri())
    }
}
