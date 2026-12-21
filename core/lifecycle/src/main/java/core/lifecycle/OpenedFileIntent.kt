package core.lifecycle

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat
import core.ui.model.data.OpenedFileRequest
import timber.log.Timber

/**
 * The content URI this intent opens or shares a Rail file with, or null when it opens anything
 * else. Rail accepts no `file://` URI, only ACTION_VIEW's data and ACTION_SEND's single stream extra.
 */
fun Intent.openedFileRequest(): OpenedFileRequest? {
    val request: OpenedFileRequest = when (action) {
        Intent.ACTION_VIEW -> OpenedFileRequest(uri = data ?: return null, isShared = false)
        Intent.ACTION_SEND -> OpenedFileRequest(uri = streamUri() ?: return null, isShared = true)
        else -> return null
    }
    return request.takeIf { opened: OpenedFileRequest -> opened.uri.scheme == ContentResolver.SCHEME_CONTENT }
}

private fun Intent.streamUri(): Uri? = try {
    IntentCompat.getParcelableExtra(this, Intent.EXTRA_STREAM, Uri::class.java)
} catch (_: Exception) {
    Timber.w("Could not read the shared file's stream")
    null
}
