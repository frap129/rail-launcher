package core.lifecycle

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import core.ui.model.data.LauncherSignal
import core.ui.model.data.OpenedFileRequest

/** The saved-state key of the activity intent already handled by a previous instance. */
private const val HANDLED_INTENT_KEY: String = "handledIntent"

/** The saved-state key of the file URI a handled intent requested but whose preview did not open yet. */
private const val PENDING_FILE_URI_KEY: String = "pendingFileUri"

/** The saved-state key telling whether the pending file request arrived through the share sheet. */
private const val PENDING_FILE_SHARED_KEY: String = "pendingFileShared"

/**
 * Turns launcher activity intents into launcher signals or an opened or shared file request and
 * remembers which intent was handled, so a configuration change or recreation never handles the
 * same activity intent twice. A file request survives recreation until its preview is delivered.
 */
class LauncherIntentHandler(
    private val onSignal: (LauncherSignal) -> Unit,
    private val onOpenFile: (OpenedFileRequest) -> Unit,
    private val homePressState: HomePressState
) {
    private var handledIntentToken: String? = null
    private var pendingFileRequest: OpenedFileRequest? = null

    /** Restores the handled intent and re-requests any file whose preview was not delivered yet. */
    fun restore(savedInstanceState: Bundle?) {
        handledIntentToken = savedInstanceState?.getString(HANDLED_INTENT_KEY)
        pendingFileRequest = savedInstanceState?.restorePendingFileRequest()
        pendingFileRequest?.let(onOpenFile)
    }

    /** Saves the handled intent and any undelivered file request for a recreated instance. */
    fun save(outState: Bundle) {
        outState.putString(HANDLED_INTENT_KEY, handledIntentToken)
        pendingFileRequest?.let { pending: OpenedFileRequest ->
            outState.putString(PENDING_FILE_URI_KEY, pending.uri.toString())
            outState.putBoolean(PENDING_FILE_SHARED_KEY, pending.isShared)
        }
    }

    /**
     * Signals the launcher intent [intent] carries or requests the file it opens or shares, and
     * returns whether it was handled. A creation intent only handles the Search entry and an opened
     * or shared file, while HOME intents arrive through [isNewIntent] with the re-selection and focus
     * facts captured in [homePressState].
     */
    fun handle(intent: Intent, isNewIntent: Boolean): Boolean {
        val openedFile: OpenedFileRequest? = intent.openedFileRequest()
        val token: String = intent.creationToken(openedFile = openedFile)
        if (!isNewIntent && token == handledIntentToken) {
            return false
        }
        if (openedFile != null) {
            pendingFileRequest = openedFile
            onOpenFile(openedFile)
        } else {
            val signal: LauncherSignal = when {
                intent.isSearchEntry() -> LauncherSignal.OpenSearch
                isNewIntent && intent.isHomeIntent() -> createHomeSignal()
                else -> return false
            }
            onSignal(signal)
        }
        // A new intent replaces the activity's intent, so recreation must not handle it again.
        handledIntentToken = token
        return true
    }

    /** Marks [request]'s preview as delivered, so recreation does not open it again. */
    fun onFileOpenHandled(request: OpenedFileRequest) {
        if (pendingFileRequest == request) {
            pendingFileRequest = null
        }
    }

    private fun createHomeSignal(): LauncherSignal.Home = LauncherSignal.Home(
        shouldShowHome = homePressState.shouldShowHomeAtHomeIntent(),
        wasFocused = homePressState.wasFocusedAtHomeIntent()
    )
}

private fun Intent.creationToken(openedFile: OpenedFileRequest?): String {
    val fileReference: String = openedFile?.uri?.toString() ?: dataString.orEmpty()
    return "${action.orEmpty()}|$fileReference"
}

private fun Bundle.restorePendingFileRequest(): OpenedFileRequest? {
    val uri: Uri = getString(PENDING_FILE_URI_KEY)?.let(Uri::parse) ?: return null
    return OpenedFileRequest(uri = uri, isShared = getBoolean(PENDING_FILE_SHARED_KEY))
}

private fun Intent.isHomeIntent(): Boolean = action == Intent.ACTION_MAIN && hasCategory(Intent.CATEGORY_HOME)
