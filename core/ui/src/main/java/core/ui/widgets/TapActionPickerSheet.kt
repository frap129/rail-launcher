package core.ui.widgets

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import core.ui.composables.sheetContainerColor

/** The bottom sheet every owner's shared Tap action picker opens in. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TapActionPickerSheet(
    state: TapActionPickerState<*>,
    pickerUi: TapActionPickerUi,
    onQueryChange: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = sheetContainerColor) {
        TapActionPickerContent(
            state = state,
            pickerUi = pickerUi,
            onQueryChange = onQueryChange
        )
    }
}
