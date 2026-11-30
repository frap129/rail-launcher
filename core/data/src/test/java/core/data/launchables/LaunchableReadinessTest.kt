package core.data.launchables

import core.data.testing.createLaunchableState
import org.junit.Assert.assertEquals
import org.junit.Test

class LaunchableReadinessTest {
    @Test
    fun `shows the App List only at App List readiness`() {
        val expectedStages: List<LaunchableReadiness> = listOf(LaunchableReadiness.AppListReady)
        val actualStages: List<LaunchableReadiness> =
            LaunchableReadiness.entries.filter { readiness -> readiness.canShowAppList }

        assertEquals(expectedStages, actualStages)
    }

    @Test
    fun `exposes the App List visibility on the Launchable State`() {
        val expectedByStage: Map<LaunchableReadiness, Boolean> = mapOf(
            LaunchableReadiness.Loading to false,
            LaunchableReadiness.LastKnownHomeReady to false,
            LaunchableReadiness.HomeReady to false,
            LaunchableReadiness.AppListReady to true
        )

        expectedByStage.forEach { (inputReadiness, expectedCanShowAppList) ->
            val actualCanShowAppList: Boolean =
                createLaunchableState(groups = emptyList(), readiness = inputReadiness).canShowAppList

            assertEquals("at $inputReadiness", expectedCanShowAppList, actualCanShowAppList)
        }
    }
}
