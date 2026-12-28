package core.data.files

import java.time.Instant

/** How a Downloads entry Rail writes is named. */
data class DownloadsFileSpec(val fileNamePrefix: String, val fileExtension: String, val createdAt: Instant)
