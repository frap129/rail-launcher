package core.ui.popups

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import core.ui.composables.RailBottomSheet

/** The full-height bottom sheet shared by the Pop-up editor and pickers. */
@Composable
fun PopupFullHeightSheet(onDismissRequest: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    RailBottomSheet(onDismissRequest = onDismissRequest) {
        Column(modifier = Modifier.fillMaxHeight(), content = content)
    }
}
