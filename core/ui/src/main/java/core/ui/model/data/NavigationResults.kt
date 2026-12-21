package core.ui.model.data

import android.net.Uri
import androidx.lifecycle.SavedStateHandle

/** One-shot request from Settings to open the App Widget picker on Home. */
const val HOME_ADD_WIDGET_REQUEST_KEY: String = "homeAddWidgetRequested"

/** One-shot request from the launcher activity to preview the Backup file another app opened or shared. */
const val BACKUP_OPEN_REQUEST_KEY: String = "backupOpenRequested"

/** One-shot request from the launcher activity to preview the Theme file another app opened or shared. */
const val THEME_IMPORT_OPEN_REQUEST_KEY: String = "themeImportOpenRequested"

/** The one-shot request that carries the opened or shared Backup file's URI into Settings. */
fun createBackupOpenRequest(savedStateHandle: SavedStateHandle): OneShotValueRequest<Uri> =
    OneShotValueRequest(savedStateHandle = savedStateHandle, key = BACKUP_OPEN_REQUEST_KEY)

/** The one-shot request that carries the opened or shared Theme file's URI into Themes. */
fun createThemeImportOpenRequest(savedStateHandle: SavedStateHandle): OneShotValueRequest<Uri> =
    OneShotValueRequest(savedStateHandle = savedStateHandle, key = THEME_IMPORT_OPEN_REQUEST_KEY)

/** The one-shot request from Settings that asks Home to open the App Widget picker. */
fun createHomeAddWidgetRequest(savedStateHandle: SavedStateHandle): OneShotValueRequest<Boolean> =
    OneShotValueRequest(savedStateHandle = savedStateHandle, key = HOME_ADD_WIDGET_REQUEST_KEY)
