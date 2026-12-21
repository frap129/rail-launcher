package core.ui.files

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import core.data.runContained
import core.ui.model.data.OneShotValueRequest

/** Delivers each one-shot [request] once, so a recreation never opens the same file preview again. */
@Composable
fun ReceiveOpenRequestEffect(request: OneShotValueRequest<Uri>, failureMessage: String, onRequest: (Uri) -> Unit) {
    LaunchedEffect(request) {
        request.collectRequests { uri: Uri ->
            runContained(message = failureMessage) { onRequest(uri) }
        }
    }
}
