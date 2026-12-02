package core.ui.notifications

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.ArrowUp
import core.ui.R as CoreUiR
import core.ui.composables.tracksTextFieldFocus

private const val NOTIFICATION_REPLY_MAX_LINES: Int = 3

/**
 * The inline reply field a Notification's RemoteInput opens, shared by a Pop-up's expanded row and
 * the Notification previews on Home and in the App List. [requestFocus] asks the field for focus
 * and shows the keyboard when it first appears, which a preview does when its reply affordance
 * opens it; a Pop-up leaves the field in the row it expands without taking focus.
 */
@Composable
internal fun NotificationReplyField(onSend: (String) -> Unit, modifier: Modifier = Modifier, requestFocus: Boolean = false) {
    var replyText: String by rememberSaveable { mutableStateOf("") }
    val sendLabel: String = stringResource(CoreUiR.string.notification_send)
    val focusRequester: FocusRequester = remember { FocusRequester() }
    val keyboardController: SoftwareKeyboardController? = LocalSoftwareKeyboardController.current
    LaunchedEffect(requestFocus) {
        if (requestFocus) {
            focusRequester.requestFocus()
            keyboardController?.show()
        }
    }
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            modifier = Modifier.weight(1f).focusRequester(focusRequester).tracksTextFieldFocus(),
            value = replyText,
            onValueChange = { value -> replyText = value },
            placeholder = { Text(text = stringResource(CoreUiR.string.notification_reply)) },
            maxLines = NOTIFICATION_REPLY_MAX_LINES
        )
        IconButton(
            onClick = {
                if (replyText.isNotBlank()) {
                    onSend(replyText)
                    replyText = ""
                }
            },
            enabled = replyText.isNotBlank()
        ) {
            Icon(
                imageVector = FontAwesomeIcons.Solid.ArrowUp,
                contentDescription = sendLabel
            )
        }
    }
}

/** The confirmation a surface shows in place of [NotificationReplyField] once its reply is delivered. */
@Composable
internal fun NotificationSentLabel(modifier: Modifier = Modifier) {
    Text(
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
        text = stringResource(CoreUiR.string.notification_sent),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
