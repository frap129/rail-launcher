package core.ui.model.data

import android.net.Uri

/** A content URI another App opened or shared with Rail, and whether it arrived through the share sheet. */
data class OpenedFileRequest(val uri: Uri, val isShared: Boolean)
