package core.ui.files

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import core.util.tryStartActivity

/** The chooser that sends the file at [contentUri] with [mimeType], granting its receiver read access. */
internal fun fileShareIntent(contentUri: Uri, mimeType: String): Intent = Intent.createChooser(
    Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, contentUri)
        clipData = ClipData.newRawUri("", contentUri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    },
    null
)

/** Opens the system share sheet for the file at [contentUri] with [mimeType], returning whether an app accepted it. */
fun Context.shareFile(contentUri: Uri, mimeType: String): Boolean = tryStartActivity(intent = fileShareIntent(contentUri, mimeType))
