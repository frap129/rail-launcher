package core.util

import java.util.concurrent.ConcurrentHashMap

/**
 * Runs a warning only the first time a key is seen, so a condition a caller re-checks on every pass
 * (a stored name Room re-reads, a pack drawable a resolution pass re-reads) logs once instead of flooding.
 */
class WarnOnce<Key> {
    private val warnedKeys: MutableSet<Key> = ConcurrentHashMap.newKeySet()

    /** Runs [warn] the first time [key] is seen, and never again for that key until it is forgotten. */
    fun warnOnce(key: Key, warn: () -> Unit) {
        if (warnedKeys.add(key)) {
            warn()
        }
    }

    /** Forgets [key], so the next [warnOnce] for it warns again, as after the condition resolves and later breaks. */
    fun forget(key: Key) {
        warnedKeys.remove(key)
    }
}
