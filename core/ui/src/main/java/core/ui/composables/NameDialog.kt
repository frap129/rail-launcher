package core.ui.composables

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import core.ui.R
import core.util.MAX_LAUNCHABLE_NAME_LENGTH

/**
 * Asks for a name, prefilled and selected, capped at the Launchable name limit. While
 * [isNameRequired] is set, the confirm action stays disabled until the field holds a non-blank name.
 * The typed name and its selection survive Activity recreation.
 */
@Composable
fun NameDialog(
    initialName: String = "",
    title: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    isNameRequired: Boolean = false
) {
    var name: TextFieldValue by rememberSaveable(initialName, stateSaver = TextFieldValue.Saver) {
        mutableStateOf(
            TextFieldValue(
                text = initialName,
                selection = TextRange(0, initialName.length)
            )
        )
    }
    val focusRequester: FocusRequester = remember { FocusRequester() }
    val isConfirmEnabled: Boolean = !isNameRequired || name.text.isNotBlank()
    val confirm: () -> Unit = { if (isConfirmEnabled) onConfirm(name.text) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            RequestKeyboardFocus(focusRequester = focusRequester)
            OutlinedTextField(
                modifier = Modifier.focusRequester(focusRequester),
                value = name,
                onValueChange = { value ->
                    val text: String = value.text.take(MAX_LAUNCHABLE_NAME_LENGTH)
                    name = if (text == value.text) value else text.toTextFieldValueAtEnd()
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { confirm() })
            )
        },
        confirmButton = {
            TextButton(onClick = confirm, enabled = isConfirmEnabled) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
