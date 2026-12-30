package core.ui.widgets

import core.data.prefs.TapAction
import core.data.testing.TEST_SDK
import core.ui.R as CoreUiR
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class TapActionFixedChoicesTest {
    @Test
    fun `lists the Header fixed choices in picker order`() {
        val actualChoices: List<TapAction> = HEADER_FIXED_CHOICES

        assertEquals(listOf(TapAction.SystemDefault, TapAction.Nothing, TapAction.OpenAgenda), actualChoices)
    }

    @Test
    fun `lists the Floating button fixed choices in picker order with their labels`() {
        val actualChoices: List<FloatingButtonFixedChoice> = FloatingButtonFixedChoice.entries

        assertEquals(
            listOf(TapAction.OpenSearch, TapAction.OpenAppList, TapAction.OpenAgenda),
            actualChoices.map { choice -> choice.action }
        )
        assertEquals(
            listOf(CoreUiR.string.open_search, CoreUiR.string.open_app_list, CoreUiR.string.open_agenda),
            actualChoices.map { choice -> choice.label }
        )
    }

    @Test
    fun `labels fixed choices and falls back to the owner default`() {
        val inputDefaultLabel: Int = CoreUiR.string.cancel
        val inputNullAction: TapAction? = null

        assertEquals(CoreUiR.string.tap_action_nothing, TapAction.Nothing.fixedChoiceLabelResource())
        assertEquals(CoreUiR.string.open_search, TapAction.OpenSearch.fixedChoiceLabelResource())
        assertEquals(CoreUiR.string.open_app_list, TapAction.OpenAppList.fixedChoiceLabelResource())
        assertEquals(CoreUiR.string.open_agenda, TapAction.OpenAgenda.fixedChoiceLabelResource())
        assertEquals(CoreUiR.string.system_default, TapAction.SystemDefault.fixedChoiceLabelResource())
        assertEquals(inputDefaultLabel, TapAction.SystemDefault.fixedChoiceLabelResource(defaultResource = inputDefaultLabel))
        assertEquals(
            inputDefaultLabel,
            TapAction.Launchable(key = "key").fixedChoiceLabelResource(defaultResource = inputDefaultLabel)
        )
        assertEquals(inputDefaultLabel, inputNullAction.fixedChoiceLabelResource(defaultResource = inputDefaultLabel))
    }
}
