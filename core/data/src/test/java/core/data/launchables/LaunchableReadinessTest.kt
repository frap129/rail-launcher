package core.data.launchables

import core.data.testing.createLaunchableState
import org.junit.Assert.assertEquals
import org.junit.Test

class LaunchableReadinessTest {
    @Test
    fun `exposes the App List visibility on the Launchable State`() {
        val expectedByStage: Map<LaunchableReadiness, Boolean> = mapOf(
            LaunchableReadiness.Loading to false,
            LaunchableReadiness.LastKnownHomeReady to false,
            LaunchableReadiness.LastKnownAppListReady to true,
            LaunchableReadiness.HomeReady to false,
            LaunchableReadiness.AppListReady to true
        )

        assertEquals(LaunchableReadiness.entries.toSet(), expectedByStage.keys)

        expectedByStage.forEach { (inputReadiness, expectedCanShowAppList) ->
            val actualCanShowAppList: Boolean =
                createLaunchableState(groups = emptyList(), readiness = inputReadiness).canShowAppList

            assertEquals("at $inputReadiness", expectedCanShowAppList, actualCanShowAppList)
        }
    }
}
