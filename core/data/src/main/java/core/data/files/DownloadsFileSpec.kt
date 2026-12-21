package core.data.files

import java.time.Instant

/** How a Downloads entry Rail writes is named and typed. */
data class DownloadsFileSpec(val fileNamePrefix: String, val fileExtension: String, val mimeType: String, val createdAt: Instant)
