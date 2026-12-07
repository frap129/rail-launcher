package core.ui.backup

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import core.data.backup.BackupFileFormat
import core.util.tryStartActivity

/** The chooser that sends the Backup file at [contentUri], granting its receiver read access. */
internal fun backupShareIntent(contentUri: Uri): Intent = Intent.createChooser(
    Intent(Intent.ACTION_SEND).apply {
        type = BackupFileFormat.MIME_TYPE
        putExtra(Intent.EXTRA_STREAM, contentUri)
        clipData = ClipData.newRawUri("", contentUri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    },
    null
)

/** Opens the system share sheet for the Backup file at [contentUri], returning whether an app accepted it. */
fun Context.shareBackup(contentUri: Uri): Boolean = tryStartActivity(intent = backupShareIntent(contentUri = contentUri))
