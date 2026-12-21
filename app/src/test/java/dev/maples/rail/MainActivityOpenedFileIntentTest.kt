package dev.maples.rail

import android.app.Application
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.PatternMatcher
import core.data.backup.BackupFileFormat
import core.data.testing.TEST_BACKUP_URI
import core.data.testing.TEST_OPAQUE_CONTENT_URI
import core.data.testing.TEST_SDK
import core.data.testing.TEST_THEME_URI
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.NodeList

private const val FILE_INTENT_TAG: String = "MainActivityOpenedFileIntentTest"
private const val TEST_THEME_NESTED_PATH_URI_STRING: String = "content://rail.test/primary/Themes.2026/rail-theme-2026-12-21.rlt"
private const val ANDROID_NAMESPACE: String = "http://schemas.android.com/apk/res/android"
private const val MAIN_ACTIVITY_NAME: String = ".MainActivity"

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [TEST_SDK])
class MainActivityOpenedFileIntentTest {
    private val mainActivityIntentFilters: List<IntentFilter> by lazy(LazyThreadSafetyMode.NONE) {
        readMainActivityIntentFilters()
    }

    @Test
    fun `given a content URI ending in the Backup file extension, when opened, then MainActivity handles it`() {
        val inputIntent: Intent = Intent(Intent.ACTION_VIEW, TEST_BACKUP_URI)

        assertTrue(isHandledByMainActivity(inputIntent))
    }

    @Test
    fun `given a content URI in a dotted directory ending in the Backup file extension, when opened, then MainActivity handles it`() {
        val inputBackupUri: Uri = Uri.parse(
            "content://rail.test/primary/Backups.2026/rail-backup-2026-12-04.rlb"
        )
        val inputIntent: Intent = Intent(Intent.ACTION_VIEW, inputBackupUri)

        assertTrue(isHandledByMainActivity(inputIntent))
    }

    @Test
    fun `given a type-less content URI without the Backup file extension, when opened, then MainActivity does not handle it`() {
        val inputIntent: Intent = Intent(Intent.ACTION_VIEW, TEST_OPAQUE_CONTENT_URI)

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
        val inputFileUri: Uri = Uri.parse("file:///Download/rail-backup-2026-12-04.rlb")
        val inputIntent: Intent = Intent(Intent.ACTION_VIEW, inputFileUri)

        assertFalse(isHandledByMainActivity(inputIntent))
    }

    @Test
    fun `given a content URI ending in the Theme file extension, when opened, then MainActivity handles it`() {
        val inputIntent: Intent = Intent(Intent.ACTION_VIEW, TEST_THEME_URI)

        assertTrue(isHandledByMainActivity(inputIntent))
    }

    @Test
    fun `given a content URI in a dotted directory ending in the Theme file extension, when opened, then MainActivity handles it`() {
        val inputThemeUri: Uri = Uri.parse(TEST_THEME_NESTED_PATH_URI_STRING)
        val inputIntent: Intent = Intent(Intent.ACTION_VIEW, inputThemeUri)

        assertTrue(isHandledByMainActivity(inputIntent))
    }

    @Test
    fun `given a Theme file through each zip MIME type, when opened, then MainActivity handles it`() {
        listOf("application/zip", "application/octet-stream").forEach { inputMimeType: String ->
            val inputIntent: Intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(TEST_THEME_URI, inputMimeType)
            }

            assertTrue(inputMimeType, isHandledByMainActivity(inputIntent))
        }
    }

    @Test
    fun `given a Theme file through each zip MIME type, when shared, then MainActivity handles it`() {
        listOf("application/zip", "application/octet-stream").forEach { inputMimeType: String ->
            val inputIntent: Intent = Intent(Intent.ACTION_SEND).setType(inputMimeType).apply {
                putExtra(Intent.EXTRA_STREAM, TEST_THEME_URI)
            }

            assertTrue(inputMimeType, isHandledByMainActivity(inputIntent))
        }
    }

    @Test
    fun `given a file URI ending in the Theme file extension, when opened, then MainActivity does not handle it`() {
        val inputFileUri: Uri = Uri.parse("file:///Download/rail-theme-2026-12-21.rlt")
        val inputIntent: Intent = Intent(Intent.ACTION_VIEW, inputFileUri)

        assertFalse(isHandledByMainActivity(inputIntent))
    }

    @Test
    fun `given a type-less content URI with an unrelated extension, when opened, then MainActivity does not handle it`() {
        val inputIntent: Intent = Intent(Intent.ACTION_VIEW, Uri.parse("content://rail.test/document/theme.txt"))

        assertFalse(isHandledByMainActivity(inputIntent))
    }

    @Test
    fun `given a Theme file with an unrelated MIME type, when opened, then MainActivity does not handle it`() {
        val inputIntent: Intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(TEST_THEME_URI, "text/plain")
        }

        assertFalse(isHandledByMainActivity(inputIntent))
    }

    @Test
    fun `given a web URI with the zip MIME type, when opened, then MainActivity does not handle it`() {
        val inputIntent: Intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse("https://example.com/theme.rlt"), "application/zip")
        }

        assertFalse(isHandledByMainActivity(inputIntent))
    }

    @Test
    fun `given an unrelated MIME type, when shared, then MainActivity does not handle it`() {
        listOf("image/png", "text/plain", "application/pdf").forEach { inputMimeType: String ->
            val inputIntent: Intent = Intent(Intent.ACTION_SEND).setType(inputMimeType).apply {
                putExtra(Intent.EXTRA_STREAM, TEST_THEME_URI)
            }

            assertFalse(inputMimeType, isHandledByMainActivity(inputIntent))
        }
    }

    @Test
    fun `given multiple Theme files, when shared, then MainActivity does not handle it`() {
        val inputIntent: Intent = Intent(Intent.ACTION_SEND_MULTIPLE).setType("application/zip").apply {
            putParcelableArrayListExtra(
                Intent.EXTRA_STREAM,
                arrayListOf(TEST_THEME_URI, Uri.parse(TEST_THEME_NESTED_PATH_URI_STRING))
            )
        }

        assertFalse(isHandledByMainActivity(inputIntent))
    }

    private fun isHandledByMainActivity(inputIntent: Intent): Boolean = mainActivityIntentFilters.any { intentFilter: IntentFilter ->
        intentFilter.match(
            inputIntent.action,
            inputIntent.type,
            inputIntent.scheme,
            inputIntent.data,
            inputIntent.categories,
            FILE_INTENT_TAG
        ) >= 0
    }

    /**
     * Robolectric 4.17's manifest parser drops `android:pathSuffix`, so this test reads
     * MainActivity's declared intent filters from the source AndroidManifest.xml and matches
     * intents against those, including pathSuffix.
     */
    private fun readMainActivityIntentFilters(): List<IntentFilter> {
        val manifestFile: File = File("src/main/AndroidManifest.xml")
        val document: Document = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder()
            .parse(manifestFile)
        val activities: NodeList = document.getElementsByTagName("activity")
        val mainActivity: Element = (0 until activities.length)
            .map { index: Int -> activities.item(index) as Element }
            .firstOrNull { element: Element -> element.getAttributeNS(ANDROID_NAMESPACE, "name") == MAIN_ACTIVITY_NAME }
            ?: error("MainActivity not found in ${manifestFile.path}")
        return (0 until mainActivity.childNodes.length)
            .map { index: Int -> mainActivity.childNodes.item(index) }
            .filterIsInstance<Element>()
            .filter { element: Element -> element.tagName == "intent-filter" }
            .map(::parseIntentFilter)
    }

    private fun parseIntentFilter(filter: Element): IntentFilter = IntentFilter().apply {
        (0 until filter.childNodes.length)
            .map { index: Int -> filter.childNodes.item(index) }
            .filterIsInstance<Element>()
            .forEach { child: Element -> addFilterElement(child = child) }
    }

    private fun IntentFilter.addFilterElement(child: Element) {
        when (child.tagName) {
            "action" -> child.androidAttribute(name = "name")?.let { name: String -> addAction(name) }
            "category" -> child.androidAttribute(name = "name")?.let { name: String -> addCategory(name) }
            "data" -> addDataElement(data = child)
        }
    }

    private fun IntentFilter.addDataElement(data: Element) {
        data.androidAttribute(name = "scheme")?.let(::addDataScheme)
        data.androidAttribute(name = "host")?.let { host: String -> addDataAuthority(host, null) }
        data.androidAttribute(name = "pathSuffix")?.let { suffix: String -> addDataPath(suffix, PatternMatcher.PATTERN_SUFFIX) }
        data.androidAttribute(name = "mimeType")?.let(::addDataType)
    }

    private fun Element.androidAttribute(name: String): String? =
        getAttributeNS(ANDROID_NAMESPACE, name).takeIf { value: String -> value.isNotEmpty() }
}
