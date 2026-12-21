package core.ui.settings

import android.net.Uri
import core.data.fonts.IImportedFontImporter
import kotlinx.coroutines.flow.MutableStateFlow

/** Imports [uri] and records why it failed, clearing any earlier failure first. */
suspend fun MutableStateFlow<FontImportFailure?>.importFont(importer: IImportedFontImporter, uri: Uri) {
    value = null
    value = importer.importFont(uri = uri).toFailure()
}
