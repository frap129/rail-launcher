package core.data.testing

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.database.MatrixCursor
import android.net.Uri
import android.provider.MediaStore
import io.mockk.every
import java.io.OutputStream
import org.robolectric.RuntimeEnvironment

/** The Downloads content URI test content resolvers return. */
val TEST_DOWNLOADS_URI: Uri = Uri.parse("content://media/external/downloads/1")

/** A context whose content resolver is [contentResolver]. */
fun createDownloadsContext(contentResolver: ContentResolver): Context = object : ContextWrapper(RuntimeEnvironment.getApplication()) {
    override fun getContentResolver(): ContentResolver = contentResolver
}

/** Stubs [this] content resolver's Downloads entry at [uri], writing to [output]. */
fun ContentResolver.stubDownloadsEntry(uri: Uri = TEST_DOWNLOADS_URI, output: OutputStream) {
    every { insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, any()) } returns uri
    every { openOutputStream(uri) } returns output
    every { update(uri, any(), any(), any()) } returns 1
}

/** Stubs [this] content resolver to report [name] as the display name of [uri]. */
fun ContentResolver.stubStoredDisplayName(uri: Uri = TEST_DOWNLOADS_URI, name: String) {
    val createCursor: () -> MatrixCursor = {
        MatrixCursor(arrayOf(MediaStore.Downloads.DISPLAY_NAME)).apply { addRow(arrayOf(name)) }
    }
    every { query(uri, any(), any(), any(), any()) } answers { createCursor() }
    every { query(uri, any(), any(), any(), any(), any()) } answers { createCursor() }
}

/** Runs [export] in Los Angeles, then in Tokyo, and returns the name each Downloads entry was requested with. */
inline fun ContentResolver.recordDownloadNamesAcrossZones(export: () -> Unit): List<String> {
    val requestedNames: MutableList<String> = mutableListOf()
    every { insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, any()) } answers {
        requestedNames += secondArg<ContentValues>().getAsString(MediaStore.Downloads.DISPLAY_NAME)
        TEST_DOWNLOADS_URI
    }
    withDefaultTimeZone(zoneId = "America/Los_Angeles") { export() }
    withDefaultTimeZone(zoneId = "Asia/Tokyo") { export() }
    return requestedNames
}
