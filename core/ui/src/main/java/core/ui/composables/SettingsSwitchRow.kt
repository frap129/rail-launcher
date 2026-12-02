package core.ui.composables

import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role

/** A condition a Settings switch needs before it can turn on, and the line shown while it is unmet. */
data class SettingsSwitchDependency(val isMet: Boolean, val supportingText: String)

/**
 * A row with a title, optional summary and an optional leading icon that toggles a switch. The
 * whole row toggles, unless [onClick] is set, in which case only the switch toggles and the row
 * opens [onClick]. An unmet [dependency] disables the switch and shows the dependency's summary.
 */
@Composable
fun SettingsSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    supportingText: String? = null,
    dependency: SettingsSwitchDependency? = null,
    leadingIcon: ImageVector? = null,
    containerColor: Color = settingsRowContainerColor,
    onClick: (() -> Unit)? = null
) {
    val isDependencyMet: Boolean = dependency?.isMet ?: true
    val isEnabled: Boolean = enabled && isDependencyMet
    val dependencySupportingText: String? = if (isDependencyMet) null else dependency?.supportingText
    val shownSupportingText: String? = supportingText ?: dependencySupportingText
    val rowSelectionModifier: Modifier = if (onClick == null) {
        Modifier.toggleable(value = checked, enabled = isEnabled, role = Role.Switch, onValueChange = onCheckedChange)
    } else {
        Modifier.clickable(role = Role.Button, onClick = onClick)
    }
    val switchOnCheckedChange: ((Boolean) -> Unit)? = if (onClick == null) null else onCheckedChange
    SheetRow(
        modifier = rowSelectionModifier,
        headlineContent = { Text(title) },
        supportingContent = if (shownSupportingText != null) {
            { Text(shownSupportingText) }
        } else {
            null
        },
        leadingContent = leadingIcon?.let { icon ->
            {
                RowLeadingIcon(imageVector = icon)
            }
        },
        trailingContent = { Switch(checked = checked, onCheckedChange = switchOnCheckedChange, enabled = isEnabled) },
        containerColor = containerColor
    )
}
