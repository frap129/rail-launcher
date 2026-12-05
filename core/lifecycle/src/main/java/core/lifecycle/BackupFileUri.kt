package core.lifecycle

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri

/**
 * The content URI this intent opens a Backup file with, or null when it opens anything else.
 *
 * Rail accepts no `file://` URI, and a `rail-launcher://` intent is one of Rail's own deep links
 * rather than a file another app hands in.
 */
fun Intent.backupFileUri(): Uri? {
    if (action != Intent.ACTION_VIEW) return null
    val data: Uri = data ?: return null
    return data.takeIf { uri: Uri -> uri.scheme == ContentResolver.SCHEME_CONTENT }
}
