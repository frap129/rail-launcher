package core.util

import android.view.accessibility.AccessibilityManager

/** The bounded wait for announcing a short result, before the accessibility service's timeout extends it. */
private const val ANNOUNCEMENT_TIMEOUT_MS: Int = 2_000

/** The longest Rail waits for an announcement, however long the accessibility service asks for. */
private const val MAX_ANNOUNCEMENT_TIMEOUT_MS: Int = 5_000

/**
 * Waits only while an accessibility service is enabled, because Android reports no event when an
 * announcement finishes: [AccessibilityManager] exposes just whether a service listens and the
 * timeout it recommends, so the wait is bounded and the platform may extend it up to the cap.
 */
class IAnnouncementDelayImpl(private val accessibilityManager: AccessibilityManager) : IAnnouncementDelay {
    override val delayMillis: Long
        get() = if (accessibilityManager.isEnabled) {
            accessibilityManager
                .getRecommendedTimeoutMillis(ANNOUNCEMENT_TIMEOUT_MS, AccessibilityManager.FLAG_CONTENT_TEXT)
                .coerceAtMost(MAX_ANNOUNCEMENT_TIMEOUT_MS)
                .toLong()
        } else {
            0L
        }
}
