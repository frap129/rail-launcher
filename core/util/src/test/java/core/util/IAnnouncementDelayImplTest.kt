package core.util

import android.view.accessibility.AccessibilityManager
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Test

class IAnnouncementDelayImplTest {
    private val mockAccessibilityManager: AccessibilityManager = mockk()

    @Test
    fun `skips the wait when no accessibility service is enabled`() {
        every { mockAccessibilityManager.isEnabled } returns false
        val inputDelay: IAnnouncementDelay = IAnnouncementDelayImpl(mockAccessibilityManager)

        val actualDelayMillis: Long = inputDelay.delayMillis

        assertEquals(0L, actualDelayMillis)
        verify(exactly = 0) { mockAccessibilityManager.getRecommendedTimeoutMillis(any(), any()) }
    }

    @Test
    fun `waits for the timeout the enabled accessibility service recommends`() {
        every { mockAccessibilityManager.isEnabled } returns true
        every {
            mockAccessibilityManager.getRecommendedTimeoutMillis(2_000, AccessibilityManager.FLAG_CONTENT_TEXT)
        } returns 4_000
        val inputDelay: IAnnouncementDelay = IAnnouncementDelayImpl(mockAccessibilityManager)

        val actualDelayMillis: Long = inputDelay.delayMillis

        assertEquals(4_000L, actualDelayMillis)
    }

    @Test
    fun `caps the wait when the accessibility service recommends a longer timeout`() {
        every { mockAccessibilityManager.isEnabled } returns true
        every {
            mockAccessibilityManager.getRecommendedTimeoutMillis(2_000, AccessibilityManager.FLAG_CONTENT_TEXT)
        } returns 60_000
        val inputDelay: IAnnouncementDelay = IAnnouncementDelayImpl(mockAccessibilityManager)

        val actualDelayMillis: Long = inputDelay.delayMillis

        assertEquals(5_000L, actualDelayMillis)
    }
}
