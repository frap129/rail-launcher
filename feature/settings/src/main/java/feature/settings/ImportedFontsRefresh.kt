package feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import core.data.fonts.IImportedFontStore
import core.util.launchLogged

/** Loads the stored Imported fonts into [importedFontStore] for these Settings screens. */
internal fun ViewModel.loadImportedFonts(importedFontStore: IImportedFontStore) {
    viewModelScope.launchLogged(message = "Failed to load the Imported fonts") {
        importedFontStore.refresh()
    }
}
