package feature.settings

import android.content.res.Resources
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import core.ui.R as CoreUiR
import core.ui.composables.SettingsSectionTitle
import core.ui.composables.settingsContentPadding
import core.ui.theme.BundledFont
import core.ui.theme.bundledFonts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The Settings screen listing every Bundled font with its copyright and its SIL Open Font License 1.1 text. */
@Composable
fun LicencesScreen() {
    val resources: Resources = LocalResources.current
    val licenceText: String by produceState(initialValue = "", resources) {
        value = withContext(Dispatchers.IO) {
            resources.openRawResource(CoreUiR.raw.open_font_licence).bufferedReader().use { reader -> reader.readText() }
        }
    }
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item { SettingsSectionTitle(R.string.bundled_fonts) }
        items(items = bundledFonts, key = { font -> font.fontId.value }) { font ->
            BundledFontRow(font = font)
        }
        item { SettingsSectionTitle(R.string.sil_open_font_licence) }
        item {
            Text(
                text = licenceText,
                modifier = Modifier.padding(settingsContentPadding),
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun BundledFontRow(font: BundledFont) {
    ListItem(
        headlineContent = { Text(text = stringResource(font.name)) },
        supportingContent = {
            Text(
                text = stringResource(
                    id = R.string.bundled_font_licence,
                    stringResource(font.copyright),
                    stringResource(R.string.sil_open_font_licence)
                )
            )
        }
    )
}
