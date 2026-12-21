package core.data.files

import android.net.Uri

/** A file Rail wrote to Downloads, with the content URI a share request carries. */
data class ExportedFile(val displayName: String, val contentUri: Uri)
