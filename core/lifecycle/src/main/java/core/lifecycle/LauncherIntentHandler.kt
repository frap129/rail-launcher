package core.lifecycle

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import core.ui.model.data.LauncherSignal

/** The saved-state key of the activity intent already handled by a previous instance. */
private const val HANDLED_INTENT_KEY: String = "handledIntent"

/**
 * Turns launcher activity intents into launcher signals or an opened Backup file request and
 * remembers which intent was handled, so a configuration change or recreation never handles the
 * same activity intent twice.
 */
class LauncherIntentHandler(
    private val onSignal: (LauncherSignal) -> Unit,
    private val onBackupOpen: (Uri) -> Unit,
    private val homePressState: HomePressState
) {
    private var handledIntentToken: String? = null

    /** Restores the activity intent already handled by the previous instance. */
    fun restore(savedInstanceState: Bundle?) {
        handledIntentToken = savedInstanceState?.getString(HANDLED_INTENT_KEY)
    }

    /** Saves the activity intent already handled for a recreated instance. */
    fun save(outState: Bundle) {
        outState.putString(HANDLED_INTENT_KEY, handledIntentToken)
    }

    /**
     * Signals the launcher intent [intent] carries or requests the Backup file it opens, and
     * returns whether it was handled. A creation intent only handles the Search entry and an opened
     * Backup file, while HOME intents arrive through [isNewIntent] with the re-selection and focus
     * facts captured in [homePressState].
     */
    fun handle(intent: Intent, isNewIntent: Boolean): Boolean {
        val token: String = intent.creationToken()
        if (!isNewIntent && token == handledIntentToken) {
            return false
        }
        val backupUri: Uri? = intent.backupFileUri()
        if (backupUri != null) {
            onBackupOpen(backupUri)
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

    private fun createHomeSignal(): LauncherSignal.Home = LauncherSignal.Home(
        shouldShowHome = homePressState.shouldShowHomeAtHomeIntent(),
        wasFocused = homePressState.wasFocusedAtHomeIntent()
    )
}

private fun Intent.creationToken(): String = "${action.orEmpty()}|${dataString.orEmpty()}"

private fun Intent.isHomeIntent(): Boolean = action == Intent.ACTION_MAIN && hasCategory(Intent.CATEGORY_HOME)
