package core.data.files

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import core.data.files.queryDisplayName
import java.io.IOException
import java.io.OutputStream
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CancellationException
import timber.log.Timber

private val DOWNLOADS_FILE_NAME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss", Locale.ROOT)

/**
 * Writes exported files to Downloads through MediaStore, deleting the entry when writing fails. Each
 * file is named in the [timeZone] the phone has when it is written.
 */
class IDownloadsFileWriterImpl(private val context: Context, private val timeZone: () -> ZoneId = ZoneId::systemDefault) :
    IDownloadsFileWriter {
    override fun write(spec: DownloadsFileSpec, writeContent: (OutputStream) -> Unit): ExportedFile? {
        val requestedName: String = downloadsFileName(spec = spec)
        val uri: Uri = insertPendingEntry(requestedName = requestedName, mimeType = spec.mimeType) ?: return null
        return try {
            writeCompletedEntry(
                uri = uri,
                requestedName = requestedName,
                writeContent = writeContent
            )
        } catch (exception: CancellationException) {
            deleteDownload(uri = uri)
            throw exception
        } catch (exception: Exception) {
            Timber.e(exception, "Could not write the exported file")
            deleteDownload(uri = uri)
            null
        }
    }

    /** Inserts the pending Downloads entry for [requestedName], or returns null when one cannot be created. */
    private fun insertPendingEntry(requestedName: String, mimeType: String): Uri? = try {
        context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, pendingDownloadValues(requestedName, mimeType))
    } catch (exception: Exception) {
        Timber.e(exception, "Could not create the exported file's Downloads entry")
        null
    }

    /** Writes [writeContent] into [uri] and marks the entry complete. */
    private fun writeCompletedEntry(uri: Uri, requestedName: String, writeContent: (OutputStream) -> Unit): ExportedFile {
        val output: OutputStream = context.contentResolver.openOutputStream(uri)
            ?: throw IOException("Downloads offered no output stream")
        output.use { stream -> writeContent(stream) }
        context.contentResolver.update(uri, completedDownloadValues(), null, null)
        return ExportedFile(
            displayName = storedDisplayName(uri = uri, requestedName = requestedName),
            contentUri = uri
        )
    }

    /** The name Downloads stored for [uri], which may differ from [requestedName] when it resolved a collision. */
    private fun storedDisplayName(uri: Uri, requestedName: String): String {
        val storedName: String? = try {
            context.contentResolver.queryDisplayName(uri = uri)
        } catch (exception: Exception) {
            Timber.w(exception, "Could not read the exported file's Downloads name")
            null
        }
        if (storedName.isNullOrBlank()) {
            Timber.w("Downloads did not return the exported file's name")
            return requestedName
        }
        return storedName
    }

    /** Removes a partial Downloads entry without letting its own failure hide the write failure. */
    private fun deleteDownload(uri: Uri) {
        try {
            context.contentResolver.delete(uri, null, null)
        } catch (exception: Exception) {
            Timber.w(exception, "Could not remove the incomplete exported file")
        }
    }

    private fun pendingDownloadValues(displayName: String, mimeType: String): ContentValues = ContentValues().apply {
        put(MediaStore.Downloads.DISPLAY_NAME, displayName)
        put(MediaStore.Downloads.MIME_TYPE, mimeType)
        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        put(MediaStore.Downloads.IS_PENDING, 1)
    }

    private fun completedDownloadValues(): ContentValues = ContentValues().apply {
        put(MediaStore.Downloads.IS_PENDING, 0)
    }

    private fun downloadsFileName(spec: DownloadsFileSpec): String =
        spec.fileNamePrefix + DOWNLOADS_FILE_NAME_FORMATTER.withZone(timeZone()).format(spec.createdAt) + spec.fileExtension
}
