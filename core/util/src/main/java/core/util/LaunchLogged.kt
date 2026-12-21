package core.util

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import timber.log.Timber

/** Runs [action], logging any failure other than cancellation with [message]. */
suspend fun runLogged(message: String, action: suspend () -> Unit) {
    try {
        action()
    } catch (exception: CancellationException) {
        throw exception
    } catch (exception: Exception) {
        Timber.e(exception, message)
    }
}

/** Launches [action] in [this] scope, logging [message] with any failure. */
fun CoroutineScope.launchLogged(message: String, action: suspend () -> Unit): Job = launch {
    runLogged(message = message, action = action)
}
