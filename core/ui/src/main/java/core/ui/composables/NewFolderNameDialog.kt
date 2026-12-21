package core.ui.composables

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import core.data.folders.Folder
import core.ui.R

/** Asks for a new Folder's name, prefilled with the Folder default name. */
@Composable
fun NewFolderNameDialog(onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    NameDialog(
        initialName = Folder.DEFAULT_NAME,
        title = stringResource(R.string.new_folder),
        confirmLabel = stringResource(R.string.create),
        onConfirm = onConfirm,
        onDismiss = onDismiss
    )
}
