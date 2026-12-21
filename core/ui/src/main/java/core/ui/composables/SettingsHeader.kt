package core.ui.composables

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import core.ui.R

/** The back or close button shared by Rail Settings' top app bar and full-screen dialog headers. */
@Composable
fun SettingsBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    imageVector: ImageVector = Icons.AutoMirrored.Filled.ArrowBack,
    contentDescription: String = stringResource(R.string.back)
) {
    IconButton(onClick = onClick, modifier = modifier) {
        Icon(imageVector = imageVector, contentDescription = contentDescription)
    }
}

/** The title text shared by Rail Settings' top app bar and full-screen dialog headers. */
@Composable
fun SettingsHeaderTitle(text: String, modifier: Modifier = Modifier) {
    Text(text = text, style = MaterialTheme.typography.titleLarge, modifier = modifier)
}

/** The plain header row shared by Rail Settings' full-screen dialogs. */
@Composable
fun SettingsDialogHeader(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    titleStartPadding: Dp = 0.dp,
    imageVector: ImageVector = Icons.AutoMirrored.Filled.ArrowBack,
    contentDescription: String = stringResource(R.string.back),
    trailingContent: @Composable RowScope.() -> Unit = {}
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        SettingsBackButton(onClick = onDismiss, imageVector = imageVector, contentDescription = contentDescription)
        SettingsHeaderTitle(
            text = title,
            modifier = Modifier.weight(1f).padding(start = titleStartPadding)
        )
        trailingContent()
    }
}
