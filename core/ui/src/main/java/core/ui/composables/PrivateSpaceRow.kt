package core.ui.composables

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Lock
import compose.icons.fontawesomeicons.solid.LockOpen
import core.data.R as CoreDataR
import core.ui.R
import core.ui.theme.LaunchableIconMetrics
import core.ui.theme.launchableIconMetrics

/** The test tag on the Private Space container's glyph, used to measure its size. */
const val PRIVATE_SPACE_GLYPH_TEST_TAG: String = "privateSpaceGlyph"

/** The actions the Private Space group offers. */
@Immutable
data class PrivateSpaceActions(
    val onUnlock: () -> Unit,
    val onLock: () -> Unit,
    /** Opens the system Private Space settings, or null when the system offers none. */
    val onSettings: (() -> Unit)?
)

/** The Private Space container row: a lock indicator, its name and its Locked/Unlocked state. */
@Composable
internal fun PrivateSpaceRow(isLocked: Boolean, onUnlock: () -> Unit, modifier: Modifier = Modifier) {
    val label: String = stringResource(R.string.private_space)
    val state: String = stringResource(if (isLocked) R.string.private_space_locked else R.string.private_space_unlocked)
    val unlockLabel: String = stringResource(R.string.unlock_private_space)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .rowHoverAndFocusIndicator(isRowFocusEnabled = isLocked)
            .then(if (isLocked) Modifier.clickable(role = Role.Button, onClickLabel = unlockLabel, onClick = onUnlock) else Modifier)
            .semantics(mergeDescendants = true) {
                contentDescription = label
                stateDescription = state
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        PrivateSpaceRowContent(
            imageVector = if (isLocked) FontAwesomeIcons.Solid.Lock else FontAwesomeIcons.Solid.LockOpen,
            label = label
        )
    }
}

/** The Lock and Settings action rows under the Unlocked Private Space's Apps. */
@Composable
internal fun PrivateSpaceActionRows(actions: PrivateSpaceActions, modifier: Modifier = Modifier) {
    val lockLabel: String = stringResource(R.string.lock_private_space)
    val settingsLabel: String = stringResource(R.string.private_space_settings)
    Column(modifier = modifier.fillMaxWidth()) {
        LauncherActionRow(
            imageVector = FontAwesomeIcons.Solid.Lock,
            label = lockLabel,
            onClick = actions.onLock
        )
        actions.onSettings?.let { onSettings ->
            LauncherActionRow(
                imageVector = ImageVector.vectorResource(CoreDataR.drawable.settings_gear),
                label = settingsLabel,
                onClick = onSettings
            )
        }
    }
}

@Composable
private fun PrivateSpaceRowContent(imageVector: ImageVector, label: String) {
    val circleColor: Color = colorResource(CoreDataR.color.rail_icon_circle)
    val glyphColor: Color = colorResource(CoreDataR.color.rail_icon_glyph)
    val iconMetrics: LaunchableIconMetrics = launchableIconMetrics()
    Box(
        modifier = Modifier
            .size(iconMetrics.slot)
            .padding(iconMetrics.padding)
            .background(color = circleColor, shape = CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            modifier = Modifier
                .size(iconMetrics.badgeGlyph)
                .testTag(PRIVATE_SPACE_GLYPH_TEST_TAG),
            imageVector = imageVector,
            contentDescription = null,
            tint = glyphColor
        )
    }
    CompositionLocalProvider(LocalTextStyle provides MaterialTheme.typography.titleMedium) {
        OutlinedText(text = label)
    }
}
