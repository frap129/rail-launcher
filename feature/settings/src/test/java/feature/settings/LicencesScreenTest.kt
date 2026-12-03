package feature.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import core.data.testing.TEST_SDK
import core.ui.theme.bundledFonts
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val LICENCE_NAME: String = "SIL Open Font License 1.1"
private const val OPEN_FONT_LICENCE_HEADING: String = "SIL OPEN FONT LICENSE Version 1.1"

private data class ExpectedBundledFont(val name: String, val copyright: String)

private val expectedBundledFonts: List<ExpectedBundledFont> = listOf(
    ExpectedBundledFont(
        name = "Space Grotesk",
        copyright = "Copyright 2020 The Space Grotesk Project Authors (https://github.com/floriankarsten/space-grotesk)"
    ),
    ExpectedBundledFont(
        name = "Fraunces",
        copyright = "Copyright 2018 The Fraunces Project Authors (https://github.com/undercasetype/Fraunces)"
    ),
    ExpectedBundledFont(
        name = "Atkinson Hyperlegible",
        copyright = "Copyright 2020 Braille Institute of America, Inc."
    )
)

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
class LicencesScreenTest {
    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    @Test
    fun `given Licences, when it loads, then every Bundled font is listed with its copyright and licence`() {
        composeRule.setContent { LicencesScreen() }

        assertEquals(expectedBundledFonts.size, bundledFonts.size)
        expectedBundledFonts.forEach { font: ExpectedBundledFont ->
            composeRule.showSettingsLabel(font.name)
            composeRule.onNodeWithText("${font.copyright}\nLicensed under the $LICENCE_NAME.").assertIsDisplayed()
        }
    }

    @Test
    fun `given Licences, when it loads, then the SIL Open Font License text is shown`() {
        composeRule.setContent { LicencesScreen() }

        composeRule.showSettingsLabel(LICENCE_NAME)
        composeRule.onNode(hasScrollToNodeAction())
            .performScrollToNode(hasText(OPEN_FONT_LICENCE_HEADING, substring = true))

        composeRule.onNodeWithText(OPEN_FONT_LICENCE_HEADING, substring = true).assertIsDisplayed()
    }
}
