package dev.maples.rail

import android.app.Application
import android.content.ComponentName
import android.content.ContentResolver
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.PatternMatcher
import core.data.backup.BackupFileFormat
import core.data.testing.TEST_BACKUP_URI
import core.data.testing.TEST_SDK
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

private const val BACKUP_INTENT_TAG: String = "MainActivityBackupIntentTest"

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [TEST_SDK])
class MainActivityBackupIntentTest {
    @Test
    fun `given a content URI ending in the Backup file extension, when opened, then MainActivity handles it`() {
        val inputIntent: Intent = Intent(Intent.ACTION_VIEW, TEST_BACKUP_URI)

        assertTrue(isHandledByMainActivity(inputIntent))
    }

    @Test
    fun `given a content URI in a dotted directory ending in the Backup file extension, when opened, then MainActivity handles it`() {
        val inputBackupUri: Uri = Uri.parse(
            "content://rail.test/primary/Backups.2026/rail-backup-2026-12-04${BackupFileFormat.FILE_EXTENSION}"
        )
        val inputIntent: Intent = Intent(Intent.ACTION_VIEW, inputBackupUri)

        assertTrue(isHandledByMainActivity(inputIntent))
    }

    @Test
    fun `given a type-less content URI without the Backup file extension, when opened, then MainActivity does not handle it`() {
        val inputIntent: Intent = Intent(Intent.ACTION_VIEW, Uri.parse("content://rail.test/document/42"))

        assertFalse(isHandledByMainActivity(inputIntent))
    }

    @Test
    fun `given a Backup file MIME type, when opened, then MainActivity handles it`() {
        BackupFileFormat.MIME_TYPES.forEach { inputMimeType: String ->
            val inputIntent: Intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(TEST_BACKUP_URI, inputMimeType)
            }

            assertTrue(inputMimeType, isHandledByMainActivity(inputIntent))
        }
    }

    @Test
    fun `given a file URI ending in the Backup file extension, when opened, then MainActivity does not handle it`() {
        val inputFileUri: Uri = Uri.parse("file:///Download/rail-backup-2026-12-04${BackupFileFormat.FILE_EXTENSION}")
        val inputIntent: Intent = Intent(Intent.ACTION_VIEW, inputFileUri)

        assertFalse(isHandledByMainActivity(inputIntent))
    }

    /**
     * Robolectric 4.17's manifest parser drops `android:pathSuffix`, so a type-less content URI
     * is matched against the same suffix filter the manifest declares, built here from the
     * production extension. Typed files use the filters Robolectric read from the manifest.
     */
    private fun isHandledByMainActivity(inputIntent: Intent): Boolean {
        if (inputIntent.type == null && inputIntent.data?.scheme == ContentResolver.SCHEME_CONTENT) {
            return backupPathSuffixFilter().match(
                inputIntent.action,
                inputIntent.type,
                inputIntent.scheme,
                inputIntent.data,
                inputIntent.categories,
                BACKUP_INTENT_TAG
            ) >= 0
        }
        val mainActivity: ComponentName = ComponentName(RuntimeEnvironment.getApplication(), MainActivity::class.java)
        val intentFilters: List<IntentFilter> = shadowOf(RuntimeEnvironment.getApplication().packageManager)
            .getIntentFiltersForActivity(mainActivity)
        return intentFilters.any { intentFilter: IntentFilter ->
            intentFilter.match(
                inputIntent.action,
                inputIntent.type,
                inputIntent.scheme,
                inputIntent.data,
                inputIntent.categories,
                BACKUP_INTENT_TAG
            ) >= 0
        }
    }

    private fun backupPathSuffixFilter(): IntentFilter = IntentFilter(Intent.ACTION_VIEW).apply {
        addCategory(Intent.CATEGORY_DEFAULT)
        addDataScheme(ContentResolver.SCHEME_CONTENT)
        addDataAuthority("*", null)
        addDataPath(BackupFileFormat.FILE_EXTENSION, PatternMatcher.PATTERN_SUFFIX)
    }
}
