package core.data.files

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.CancellationSignal
import android.os.OperationCanceledException
import core.data.backup.BackupFileFormat
import core.data.backup.BackupManifest
import core.data.themes.ThemeFileFormat
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import timber.log.Timber

private const val DEFAULT_RESOLVE_TIMEOUT_MILLIS: Long = 2_000L
private const val MANIFEST_READ_FAILED_MESSAGE: String = "Could not read the opened file's Manifest"

/**
 * Resolves an incoming file's kind from its path extension, provider display name, or else the
 * first zip entry when that entry is manifest.json.
 */
class IOpenedFileKindResolverImpl(
    private val context: Context,
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val timeoutMillis: Long = DEFAULT_RESOLVE_TIMEOUT_MILLIS
) : IOpenedFileKindResolver {
    override suspend fun resolveKind(uri: Uri): OpenedFileKind? {
        if (uri.scheme != ContentResolver.SCHEME_CONTENT) return null
        kindFromName(uri.lastPathSegment)?.let { kind: OpenedFileKind -> return kind }
        val cancellationSignal: CancellationSignal = CancellationSignal()
        return withTimeoutOrNull(timeoutMillis) {
            scope.readDetached(dispatcher = dispatcher, cancellationSignal = cancellationSignal) {
                readKind(uri = uri, cancellationSignal = cancellationSignal)
            }
        }
    }

    private fun readKind(uri: Uri, cancellationSignal: CancellationSignal): OpenedFileKind? = try {
        val displayName: String? = displayName(uri = uri, cancellationSignal = cancellationSignal)
        kindFromName(displayName) ?: manifestKind(uri = uri, cancellationSignal = cancellationSignal)
    } catch (_: OperationCanceledException) {
        null
    }

    private fun displayName(uri: Uri, cancellationSignal: CancellationSignal): String? =
        readProviderValue(message = "Could not read the opened file's name") {
            context.contentResolver.queryDisplayName(uri = uri, cancellationSignal = cancellationSignal)
        }

    private fun manifestKind(uri: Uri, cancellationSignal: CancellationSignal): OpenedFileKind? {
        if (cancellationSignal.isCanceled) return null
        return readProviderValue(message = MANIFEST_READ_FAILED_MESSAGE) {
            context.contentResolver.openInputStream(uri)?.use { input: InputStream ->
                readManifestKind(input = input)
            }
        }
    }

    private fun readManifestKind(input: InputStream): OpenedFileKind? = ZipInputStream(input).use { zip: ZipInputStream ->
        val entry: ZipEntry = zip.nextEntry ?: return null
        if (entry.isDirectory || entry.name != ZipFormat.MANIFEST_ENTRY) return null
        val manifestBytes: ByteArray = ByteArrayOutputStream().use { output: ByteArrayOutputStream ->
            zip.copyToLimited(output = output, limit = ZipFormat.MAX_MANIFEST_SIZE_BYTES) ?: return null
            output.toByteArray()
        }
        val manifest: JSONObject = parseManifest(json = String(manifestBytes, Charsets.UTF_8)) ?: return null
        when {
            manifest.has(ThemeFileFormat.KEY_THEME) -> OpenedFileKind.THEME
            manifest.has(BackupManifest.KEY_DATABASE_SCHEMA_VERSION) -> OpenedFileKind.BACKUP
            else -> null
        }
    }
}

/** Parses the untrusted [json], or returns null when it nests too deeply for the JSON parser's recursion. */
private fun parseManifest(json: String): JSONObject? = try {
    JSONObject(json)
} catch (_: StackOverflowError) {
    Timber.w(MANIFEST_READ_FAILED_MESSAGE)
    null
}

private fun <T> readProviderValue(message: String, block: () -> T?): T? = try {
    block()
} catch (exception: Exception) {
    if (exception is InterruptedException || exception is OperationCanceledException) {
        throw exception
    }
    Timber.w(message)
    null
}

private fun kindFromName(name: String?): OpenedFileKind? = when {
    name == null -> null
    name.endsWith(ThemeFileFormat.FILE_EXTENSION, ignoreCase = true) -> OpenedFileKind.THEME
    name.endsWith(BackupFileFormat.FILE_EXTENSION, ignoreCase = true) -> OpenedFileKind.BACKUP
    else -> null
}
