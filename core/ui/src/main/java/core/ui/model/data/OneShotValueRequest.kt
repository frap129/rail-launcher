package core.ui.model.data

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.flow.StateFlow

/**
 * A one-shot value stored on a destination's saved state. A requested value is removed before it
 * is delivered, so a recreation never delivers it twice.
 */
class OneShotValueRequest<T>(private val savedStateHandle: SavedStateHandle, private val key: String) {
    private val requestedValue: StateFlow<T?> = savedStateHandle.getStateFlow(key = key, initialValue = null)

    fun request(value: T) {
        savedStateHandle[key] = value
    }

    suspend fun collectRequests(onRequest: suspend (T) -> Unit) {
        requestedValue.collect { value: T? ->
            if (value != null) {
                savedStateHandle[key] = null
                onRequest(value)
            }
        }
    }
}

/** The one-shot Boolean flag the App Widget picker requests. */
typealias OneShotRequest = OneShotValueRequest<Boolean>
