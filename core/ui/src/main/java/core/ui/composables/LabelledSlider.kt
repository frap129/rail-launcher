package core.ui.composables

import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription

/**
 * A Slider that announces [valueLabel], and [label] when given, to accessibility services.
 * Each caller keeps its own surrounding layout, such as arrows or a visible label row.
 */
@Composable
fun LabelledSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    valueLabel: String,
    modifier: Modifier = Modifier,
    label: String? = null,
    steps: Int = 0,
    enabled: Boolean = true
) {
    Slider(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.semantics {
            if (label != null) {
                contentDescription = label
            }
            stateDescription = valueLabel
        },
        valueRange = valueRange,
        steps = steps,
        enabled = enabled
    )
}
