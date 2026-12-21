package core.ui.composables

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable

/** The bottom sheet Rail uses for its action, options and picker sheets: opens expanded with the invisible SheetDragHandle. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RailBottomSheet(onDismissRequest: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        dragHandle = { SheetDragHandle() },
        containerColor = sheetContainerColor,
        content = content
    )
}
