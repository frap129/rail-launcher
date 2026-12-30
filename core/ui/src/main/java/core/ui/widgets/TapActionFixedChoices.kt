package core.ui.widgets

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Calendar
import compose.icons.fontawesomeicons.solid.Search
import compose.icons.fontawesomeicons.solid.Th
import core.data.prefs.TapAction
import core.ui.R as CoreUiR

/** The fixed choices the Header offers, in picker order. */
val HEADER_FIXED_CHOICES: List<TapAction> = listOf(
    TapAction.SystemDefault,
    TapAction.Nothing,
    TapAction.OpenAgenda
)

/** The label resource naming this fixed choice, or [defaultResource] for the system default and a Launchable. */
@StringRes
fun TapAction?.fixedChoiceLabelResource(@StringRes defaultResource: Int = CoreUiR.string.system_default): Int = when (this) {
    null, TapAction.SystemDefault, is TapAction.Launchable -> defaultResource
    TapAction.Nothing -> CoreUiR.string.tap_action_nothing
    TapAction.OpenSearch -> CoreUiR.string.open_search
    TapAction.OpenAppList -> CoreUiR.string.open_app_list
    TapAction.OpenAgenda -> CoreUiR.string.open_agenda
}

/** The fixed choices the Floating button offers, in picker order, with their button icons. */
enum class FloatingButtonFixedChoice(val action: TapAction, val icon: ImageVector) {
    OpenSearch(TapAction.OpenSearch, FontAwesomeIcons.Solid.Search),
    OpenAppList(TapAction.OpenAppList, FontAwesomeIcons.Solid.Th),
    OpenAgenda(TapAction.OpenAgenda, FontAwesomeIcons.Solid.Calendar);

    /** The label resource naming this fixed choice. */
    @get:StringRes
    val label: Int get() = action.fixedChoiceLabelResource()

    companion object {
        /** The Floating button fixed choice for [action], or null when [action] is not one. */
        fun from(action: TapAction?): FloatingButtonFixedChoice? = entries.firstOrNull { choice -> choice.action == action }
    }
}
