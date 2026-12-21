package core.lifecycle

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import core.data.testing.TEST_BACKUP_URI
import core.data.testing.TEST_OPAQUE_CONTENT_URI
import core.data.testing.TEST_THEME_URI
import core.ui.model.data.LauncherSignal
import core.ui.model.data.OpenedFileRequest
import core.ui.model.data.SEARCH_ENTRY_URI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LauncherIntentHandlerTest {
    @Test
    fun `a Search entry on creation emits OpenSearch`() {
        val actualSignals: MutableList<LauncherSignal> = mutableListOf()
        val launcherIntentHandler: LauncherIntentHandler = createHandler(actualSignals)
        val actualHandled: Boolean = launcherIntentHandler.handle(
            intent = createSearchEntryIntent(),
            isNewIntent = false
        )
        assertTrue(actualHandled)
        assertEquals(listOf(LauncherSignal.OpenSearch), actualSignals)
    }

    @Test
    fun `a Search entry through a new intent emits OpenSearch`() {
        val actualSignals: MutableList<LauncherSignal> = mutableListOf()
        val launcherIntentHandler: LauncherIntentHandler = createHandler(actualSignals)
        val actualHandled: Boolean = launcherIntentHandler.handle(
            intent = createSearchEntryIntent(),
            isNewIntent = true
        )
        assertTrue(actualHandled)
        assertEquals(listOf(LauncherSignal.OpenSearch), actualSignals)
    }

    @Test
    fun `an already handled creation intent emits nothing after recreation`() {
        val inputIntent: Intent = createSearchEntryIntent()
        val firstSignals: MutableList<LauncherSignal> = mutableListOf()
        val firstHandler: LauncherIntentHandler = createHandler(firstSignals)
        firstHandler.handle(intent = inputIntent, isNewIntent = false)
        val savedState: Bundle = Bundle()
        firstHandler.save(outState = savedState)
        val actualSignals: MutableList<LauncherSignal> = mutableListOf()
        val recreatedHandler: LauncherIntentHandler = createHandler(actualSignals)
        recreatedHandler.restore(savedInstanceState = savedState)
        val actualHandled: Boolean = recreatedHandler.handle(
            intent = inputIntent,
            isNewIntent = false
        )
        assertFalse(actualHandled)
        assertTrue(actualSignals.isEmpty())
    }

    @Test
    fun `a Search entry on a restored instance is handled when it was not handled before`() {
        val savedState: Bundle = Bundle()
        createHandler(mutableListOf()).save(outState = savedState)
        val actualSignals: MutableList<LauncherSignal> = mutableListOf()
        val launcherIntentHandler: LauncherIntentHandler = createHandler(actualSignals)
        launcherIntentHandler.restore(savedInstanceState = savedState)
        val actualHandled: Boolean = launcherIntentHandler.handle(
            intent = createSearchEntryIntent(),
            isNewIntent = false
        )
        assertTrue(actualHandled)
        assertEquals(listOf(LauncherSignal.OpenSearch), actualSignals)
    }

    @Test
    fun `a HOME intent while shown without focus shows Home without Search focus`() {
        val inputHomePressState: HomePressState = HomePressState()
        inputHomePressState.onResume()
        val actualSignals: MutableList<LauncherSignal> = mutableListOf()
        val launcherIntentHandler: LauncherIntentHandler = createHandler(actualSignals, inputHomePressState)
        val actualHandled: Boolean = launcherIntentHandler.handle(
            intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            isNewIntent = true
        )
        assertTrue(actualHandled)
        assertEquals(listOf(LauncherSignal.Home(shouldShowHome = true, wasFocused = false)), actualSignals)
    }

    @Test
    fun `a focused HOME intent while shown keeps Search focus`() {
        val inputHomePressState: HomePressState = HomePressState()
        inputHomePressState.onResume()
        inputHomePressState.onWindowFocusChanged(hasFocus = true)
        inputHomePressState.onPause()
        val actualSignals: MutableList<LauncherSignal> = mutableListOf()
        val launcherIntentHandler: LauncherIntentHandler = createHandler(actualSignals, inputHomePressState)
        val actualHandled: Boolean = launcherIntentHandler.handle(
            intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            isNewIntent = true
        )
        assertTrue(actualHandled)
        assertEquals(listOf(LauncherSignal.Home(shouldShowHome = true, wasFocused = true)), actualSignals)
    }

    @Test
    fun `a HOME intent after another app stopped the launcher preserves the current screen`() {
        val inputHomePressState: HomePressState = HomePressState()
        inputHomePressState.onResume()
        inputHomePressState.onWindowFocusChanged(hasFocus = true)
        inputHomePressState.onPause()
        inputHomePressState.onStop()
        val actualSignals: MutableList<LauncherSignal> = mutableListOf()
        val launcherIntentHandler: LauncherIntentHandler = createHandler(actualSignals, inputHomePressState)
        val actualHandled: Boolean = launcherIntentHandler.handle(
            intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            isNewIntent = true
        )
        assertTrue(actualHandled)
        assertEquals(listOf(LauncherSignal.Home(shouldShowHome = false, wasFocused = false)), actualSignals)
    }

    @Test
    fun `an unrelated VIEW URI emits nothing`() {
        assertIntentNotHandled(inputIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")), isNewIntent = true)
    }

    @Test
    fun `an opened Backup file on creation requests its preview`() {
        assertFileRequested(
            inputIntent = createBackupIntent(),
            expectedRequest = OpenedFileRequest(uri = TEST_BACKUP_URI, isShared = false),
            isNewIntent = false
        )
    }

    @Test
    fun `an opened Backup file through a new intent requests its preview`() {
        assertFileRequested(
            inputIntent = createBackupIntent(),
            expectedRequest = OpenedFileRequest(uri = TEST_BACKUP_URI, isShared = false),
            isNewIntent = true
        )
    }

    @Test
    fun `an opened Backup file already handled on creation is not requested after recreation`() {
        assertDeliveredFileNotRequestedAfterRecreation(
            inputIntent = createBackupIntent(),
            expectedRequest = OpenedFileRequest(uri = TEST_BACKUP_URI, isShared = false),
            isNewIntent = false
        )
    }

    @Test
    fun `an opened Backup file handled through a new intent is not requested again after recreation`() {
        assertDeliveredFileNotRequestedAfterRecreation(
            inputIntent = createBackupIntent(),
            expectedRequest = OpenedFileRequest(uri = TEST_BACKUP_URI, isShared = false),
            isNewIntent = true
        )
    }

    @Test
    fun `an undelivered opened Theme file is requested again after recreation`() {
        assertUndeliveredFileRequestedAfterRecreation(
            inputIntent = Intent(Intent.ACTION_VIEW, TEST_THEME_URI),
            expectedRequest = OpenedFileRequest(uri = TEST_THEME_URI, isShared = false),
            isNewIntent = false
        )
    }

    @Test
    fun `an undelivered shared Theme file from a new intent is requested again after recreation`() {
        assertUndeliveredFileRequestedAfterRecreation(
            inputIntent = createSharedThemeIntent(),
            expectedRequest = OpenedFileRequest(uri = TEST_THEME_URI, isShared = true),
            isNewIntent = true
        )
    }

    @Test
    fun `an opened Theme file on creation requests its preview`() {
        assertFileRequested(
            inputIntent = Intent(Intent.ACTION_VIEW, TEST_THEME_URI),
            expectedRequest = OpenedFileRequest(uri = TEST_THEME_URI, isShared = false),
            isNewIntent = false
        )
    }

    @Test
    fun `an opened Theme file through a new intent requests its preview`() {
        assertFileRequested(
            inputIntent = Intent(Intent.ACTION_VIEW, TEST_THEME_URI),
            expectedRequest = OpenedFileRequest(uri = TEST_THEME_URI, isShared = false),
            isNewIntent = true
        )
    }

    @Test
    fun `an opened Theme file with the zip MIME type requests its preview`() {
        assertFileRequested(
            inputIntent = Intent(Intent.ACTION_VIEW).setDataAndType(TEST_THEME_URI, "application/zip"),
            expectedRequest = OpenedFileRequest(uri = TEST_THEME_URI, isShared = false)
        )
    }

    @Test
    fun `an opened Theme file with the generic MIME type requests its preview`() {
        assertFileRequested(
            inputIntent = Intent(Intent.ACTION_VIEW).setDataAndType(TEST_THEME_URI, "application/octet-stream"),
            expectedRequest = OpenedFileRequest(uri = TEST_THEME_URI, isShared = false)
        )
    }

    @Test
    fun `an opened opaque content URI requests the file`() {
        assertFileRequested(
            inputIntent = Intent(Intent.ACTION_VIEW, TEST_OPAQUE_CONTENT_URI),
            expectedRequest = OpenedFileRequest(uri = TEST_OPAQUE_CONTENT_URI, isShared = false)
        )
    }

    @Test
    fun `a shared Theme file requests its preview`() {
        assertFileRequested(
            inputIntent = createSharedThemeIntent(),
            expectedRequest = OpenedFileRequest(uri = TEST_THEME_URI, isShared = true)
        )
    }

    @Test
    fun `a shared Theme file with the generic MIME type requests its preview`() {
        val inputIntent: Intent = Intent(Intent.ACTION_SEND).setType("application/octet-stream").apply {
            putExtra(Intent.EXTRA_STREAM, TEST_THEME_URI)
        }
        assertFileRequested(
            inputIntent = inputIntent,
            expectedRequest = OpenedFileRequest(uri = TEST_THEME_URI, isShared = true)
        )
    }

    @Test
    fun `a shared opaque content URI requests the file`() {
        val inputIntent: Intent = Intent(Intent.ACTION_SEND).setType("application/octet-stream").apply {
            putExtra(Intent.EXTRA_STREAM, TEST_OPAQUE_CONTENT_URI)
        }
        assertFileRequested(
            inputIntent = inputIntent,
            expectedRequest = OpenedFileRequest(uri = TEST_OPAQUE_CONTENT_URI, isShared = true)
        )
    }

    @Test
    fun `a shared file without a stream emits nothing`() {
        assertIntentNotHandled(inputIntent = Intent(Intent.ACTION_SEND).setType("application/zip"))
    }

    @Test
    fun `a shared file whose stream is not a URI emits nothing`() {
        val inputIntent: Intent = Intent(Intent.ACTION_SEND).setType("application/zip").apply {
            putExtra(Intent.EXTRA_STREAM, "not a URI")
        }
        assertIntentNotHandled(inputIntent = inputIntent)
    }

    @Test
    fun `a shared file whose stream is a file URI emits nothing`() {
        val inputIntent: Intent = Intent(Intent.ACTION_SEND).setType("application/zip").apply {
            putExtra(Intent.EXTRA_STREAM, Uri.parse("file:///data/data/dev.maples.rail/files/theme.rlt"))
        }
        assertIntentNotHandled(inputIntent = inputIntent)
    }

    @Test
    fun `an opened file URI emits nothing`() {
        val inputIntent: Intent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("file:///data/data/dev.maples.rail/files/theme.rlt")
        )
        assertIntentNotHandled(inputIntent = inputIntent)
    }

    @Test
    fun `a shared multiple file intent emits nothing`() {
        val inputIntent: Intent = Intent(Intent.ACTION_SEND_MULTIPLE).setType("application/zip").apply {
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf<Uri>(TEST_THEME_URI, TEST_BACKUP_URI))
        }
        assertIntentNotHandled(inputIntent = inputIntent)
    }

    @Test
    fun `an opened Theme file already handled on creation is not requested after recreation`() {
        assertDeliveredFileNotRequestedAfterRecreation(
            inputIntent = Intent(Intent.ACTION_VIEW, TEST_THEME_URI),
            expectedRequest = OpenedFileRequest(uri = TEST_THEME_URI, isShared = false),
            isNewIntent = false
        )
    }

    @Test
    fun `a shared Theme file handled through a new intent is not requested again after recreation`() {
        assertDeliveredFileNotRequestedAfterRecreation(
            inputIntent = createSharedThemeIntent(),
            expectedRequest = OpenedFileRequest(uri = TEST_THEME_URI, isShared = true),
            isNewIntent = true
        )
    }

    @Test
    fun `opening the same Theme file again through a new intent requests it again`() {
        val inputIntent: Intent = Intent(Intent.ACTION_VIEW, TEST_THEME_URI)
        val actualOpenedFiles: MutableList<OpenedFileRequest> = mutableListOf()
        val launcherIntentHandler: LauncherIntentHandler = createHandler(mutableListOf(), actualOpenedFiles = actualOpenedFiles)
        assertTrue(launcherIntentHandler.handle(intent = inputIntent, isNewIntent = false))

        val actualHandled: Boolean = launcherIntentHandler.handle(intent = inputIntent, isNewIntent = true)

        assertTrue(actualHandled)
        assertEquals(
            listOf(
                OpenedFileRequest(uri = TEST_THEME_URI, isShared = false),
                OpenedFileRequest(uri = TEST_THEME_URI, isShared = false)
            ),
            actualOpenedFiles
        )
    }

    private fun assertFileRequested(inputIntent: Intent, expectedRequest: OpenedFileRequest, isNewIntent: Boolean = false) {
        val actualSignals: MutableList<LauncherSignal> = mutableListOf()
        val actualOpenedFiles: MutableList<OpenedFileRequest> = mutableListOf()
        val launcherIntentHandler: LauncherIntentHandler = createHandler(
            actualSignals = actualSignals,
            actualOpenedFiles = actualOpenedFiles
        )
        val actualHandled: Boolean = launcherIntentHandler.handle(intent = inputIntent, isNewIntent = isNewIntent)
        assertTrue(actualHandled)
        assertTrue(actualSignals.isEmpty())
        assertEquals(listOf(expectedRequest), actualOpenedFiles)
    }

    private fun assertIntentNotHandled(inputIntent: Intent, isNewIntent: Boolean = false) {
        val actualSignals: MutableList<LauncherSignal> = mutableListOf()
        val actualOpenedFiles: MutableList<OpenedFileRequest> = mutableListOf()
        val launcherIntentHandler: LauncherIntentHandler = createHandler(
            actualSignals = actualSignals,
            actualOpenedFiles = actualOpenedFiles
        )
        val actualHandled: Boolean = launcherIntentHandler.handle(intent = inputIntent, isNewIntent = isNewIntent)
        assertFalse(actualHandled)
        assertTrue(actualSignals.isEmpty())
        assertTrue(actualOpenedFiles.isEmpty())
    }

    private fun assertDeliveredFileNotRequestedAfterRecreation(
        inputIntent: Intent,
        expectedRequest: OpenedFileRequest,
        isNewIntent: Boolean
    ) {
        val firstHandler: LauncherIntentHandler = createHandler(mutableListOf())
        assertTrue(firstHandler.handle(intent = inputIntent, isNewIntent = isNewIntent))
        firstHandler.onFileOpenHandled(request = expectedRequest)
        val savedState: Bundle = Bundle()
        firstHandler.save(outState = savedState)
        val actualOpenedFiles: MutableList<OpenedFileRequest> = mutableListOf()
        val recreatedHandler: LauncherIntentHandler = createHandler(
            actualSignals = mutableListOf(),
            actualOpenedFiles = actualOpenedFiles
        )
        recreatedHandler.restore(savedInstanceState = savedState)
        assertTrue(actualOpenedFiles.isEmpty())
        val actualHandled: Boolean = recreatedHandler.handle(intent = inputIntent, isNewIntent = false)
        assertFalse(actualHandled)
        assertTrue(actualOpenedFiles.isEmpty())
    }

    private fun assertUndeliveredFileRequestedAfterRecreation(
        inputIntent: Intent,
        expectedRequest: OpenedFileRequest,
        isNewIntent: Boolean
    ) {
        val actualFirstFiles: MutableList<OpenedFileRequest> = mutableListOf()
        val firstHandler: LauncherIntentHandler = createHandler(
            actualSignals = mutableListOf(),
            actualOpenedFiles = actualFirstFiles
        )
        assertTrue(firstHandler.handle(intent = inputIntent, isNewIntent = isNewIntent))
        assertEquals(listOf(expectedRequest), actualFirstFiles)
        val savedState: Bundle = Bundle()
        firstHandler.save(outState = savedState)
        val actualRestoredFiles: MutableList<OpenedFileRequest> = mutableListOf()
        val recreatedHandler: LauncherIntentHandler = createHandler(
            actualSignals = mutableListOf(),
            actualOpenedFiles = actualRestoredFiles
        )
        recreatedHandler.restore(savedInstanceState = savedState)
        assertEquals(listOf(expectedRequest), actualRestoredFiles)
        assertFalse(recreatedHandler.handle(intent = inputIntent, isNewIntent = false))
        assertEquals(listOf(expectedRequest), actualRestoredFiles)
        recreatedHandler.onFileOpenHandled(request = expectedRequest)
        val deliveredState: Bundle = Bundle()
        recreatedHandler.save(outState = deliveredState)
        val actualAfterDeliveryFiles: MutableList<OpenedFileRequest> = mutableListOf()
        val afterDeliveryHandler: LauncherIntentHandler = createHandler(
            actualSignals = mutableListOf(),
            actualOpenedFiles = actualAfterDeliveryFiles
        )
        afterDeliveryHandler.restore(savedInstanceState = deliveredState)
        assertTrue(actualAfterDeliveryFiles.isEmpty())
        assertFalse(afterDeliveryHandler.handle(intent = inputIntent, isNewIntent = false))
        assertTrue(actualAfterDeliveryFiles.isEmpty())
    }

    private fun createHandler(
        actualSignals: MutableList<LauncherSignal>,
        inputHomePressState: HomePressState = HomePressState(),
        actualOpenedFiles: MutableList<OpenedFileRequest> = mutableListOf()
    ): LauncherIntentHandler = LauncherIntentHandler(
        onSignal = actualSignals::add,
        onOpenFile = actualOpenedFiles::add,
        homePressState = inputHomePressState
    )

    private fun createSearchEntryIntent(): Intent = Intent(Intent.ACTION_VIEW, Uri.parse(SEARCH_ENTRY_URI))

    private fun createBackupIntent(): Intent = Intent(Intent.ACTION_VIEW, TEST_BACKUP_URI)

    private fun createSharedThemeIntent(): Intent = Intent(Intent.ACTION_SEND).setType("application/zip").apply {
        putExtra(Intent.EXTRA_STREAM, TEST_THEME_URI)
    }
}
