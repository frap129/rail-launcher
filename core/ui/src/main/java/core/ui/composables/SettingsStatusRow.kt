package core.ui.composables

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val statusRowVerticalPadding: Dp = 8.dp
private val statusRowProgressTopPadding: Dp = 8.dp

/** The announced status line and optional progress bar a Settings action reports through. */
@Composable
fun SettingsStatusRow(text: String?, isFailed: Boolean = false, progressTestTag: String? = null) {
    text ?: return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = settingsContentPadding, vertical = statusRowVerticalPadding)
    ) {
        Text(
            text = text,
            color = if (isFailed) MaterialTheme.colorScheme.error else Color.Unspecified,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { liveRegion = LiveRegionMode.Polite }
        )
        progressTestTag?.let { tag: String ->
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = statusRowProgressTopPadding)
                    .testTag(tag)
            )
        }
    }
}
