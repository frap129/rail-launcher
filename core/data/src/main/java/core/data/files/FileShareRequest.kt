package core.data.files

import android.net.Uri

/** A written file Rail asks the UI to show in the system share sheet. */
data class FileShareRequest(val contentUri: Uri)
