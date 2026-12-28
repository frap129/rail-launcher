package core.data.files

/**
 * The MIME type Rail writes a Downloads entry for an exported file with. MediaStore appends `.zip`
 * to a display name whose extension does not match `application/zip`, so the generic type keeps
 * `.rlt` and `.rlb` intact.
 */
internal const val DOWNLOADS_ENTRY_MIME_TYPE: String = "application/octet-stream"

/**
 * The MIME type Rail shares an exported file with. Apps such as Bluetooth accept zips but not
 * [DOWNLOADS_ENTRY_MIME_TYPE], so sharing uses the zip type while the Downloads entry keeps the
 * `.rlt` or `.rlb` name.
 */
internal const val ZIP_MIME_TYPE: String = "application/zip"

/** The MIME types the document pickers offer for exported files, whichever type a provider reports. */
internal val ZIP_DOCUMENT_MIME_TYPES: List<String> = listOf(ZIP_MIME_TYPE, DOWNLOADS_ENTRY_MIME_TYPE)
