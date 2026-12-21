package core.ui.testing

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.core.app.ActivityOptionsCompat

/** Records ActivityResult launches and lets a test fail or deliver a result for the last launch. */
class RecordingActivityResultRegistry : ActivityResultRegistry() {
    private var lastRequestCode: Int = 0
    val actualDispatchedIntents: MutableList<Intent> = mutableListOf()
    var actualLaunchedMimeTypes: List<String>? = null
        private set
    var inputLaunchFailure: ActivityNotFoundException? = null

    override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
        lastRequestCode = requestCode
        when (input) {
            is Intent -> actualDispatchedIntents += input
            is Array<*> -> actualLaunchedMimeTypes = input.map { value -> value as String }
        }
        inputLaunchFailure?.let { exception -> throw exception }
    }

    /** Delivers [uri] as the last launch's successful result. */
    fun deliverResult(uri: Uri) {
        dispatchResult(lastRequestCode, Activity.RESULT_OK, Intent().setData(uri))
    }
}

/** Composes [content] with [registry] handling its ActivityResult launches, or with the host's own registry when it is null. */
@Composable
fun ActivityResultRegistryContent(registry: ActivityResultRegistry?, content: @Composable () -> Unit) {
    if (registry == null) {
        content()
    } else {
        val mockRegistryOwner: ActivityResultRegistryOwner = remember(registry) {
            object : ActivityResultRegistryOwner {
                override val activityResultRegistry: ActivityResultRegistry = registry
            }
        }
        CompositionLocalProvider(LocalActivityResultRegistryOwner provides mockRegistryOwner, content = content)
    }
}
