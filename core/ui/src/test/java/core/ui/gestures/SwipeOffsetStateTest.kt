package core.ui.gestures

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class SwipeOffsetStateTest {
    @Test
    fun `follows a drag and resets at once`() = runTest {
        val offsetState: SwipeOffsetState = SwipeOffsetState(coroutineScope = backgroundScope)

        offsetState.dragTo(px = 24f)
        assertEquals(24f, offsetState.offsetPx, 0.001f)

        offsetState.reset()
        assertEquals(0f, offsetState.offsetPx, 0.001f)
    }
}
