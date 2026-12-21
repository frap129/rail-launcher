package feature.settings

import android.content.Context
import core.data.testing.TEST_SDK
import core.data.testing.TimberLogRecorder
import core.data.themes.ThemeSnapshot
import core.data.themes.parseBundledThemeSnapshot
import core.data.themes.readyMadeThemeIds
import core.data.themes.readyMadeThemeManifestJson
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class ReadyMadeThemeManifestsTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Test
    fun `logs and returns no name when a ready-made Theme has no name string`() {
        val logRecorder: TimberLogRecorder = TimberLogRecorder()
        var actualName: String? = "unset"

        logRecorder.record {
            actualName = readyMadeThemeName(context = context, id = TEST_MISSING_READY_MADE_THEME_ID)
        }

        assertNull(actualName)
        logRecorder.assertLogged(TEST_MISSING_READY_MADE_THEME_ID)
    }

    @Test
    fun `every bundled manifest parses strictly and has a name string`() {
        val manifestIds: List<String> = readyMadeThemeIds(assets = context.assets)
        assertTrue("Expected at least one bundled ready-made Theme manifest", manifestIds.isNotEmpty())
        manifestIds.forEach { id: String ->
            val json: String = readyMadeThemeManifestJson(assets = context.assets, id = id)
            val actualSnapshot: ThemeSnapshot? = parseBundledThemeSnapshot(json = json)
            assertNotNull("Ready-made Theme manifest $id did not parse strictly", actualSnapshot)
            val actualName: String? = readyMadeThemeName(context = context, id = id)
            assertNotNull("Missing name string for ready-made Theme $id", actualName)
            assertTrue("Blank name string for ready-made Theme $id", (actualName ?: "").isNotBlank())
        }
    }
}
