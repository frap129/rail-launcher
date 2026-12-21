package core.ui.themes

import core.data.appearance.FontId
import core.data.launchables.model.Launchable
import core.data.testing.createApp
import core.data.testing.createDatePatternSourceMock
import core.data.themes.IThemePreviewSource
import core.data.themes.ThemePreviewContent
import core.data.themes.ThemeSnapshot
import core.ui.widgets.HeaderFormatter
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** The Apps a Theme preview test shows as sample Launchables. */
fun createThemePreviewSampleApps(): List<Launchable> = listOf("Alpha", "Bravo", "Charlie", "Delta").map { name ->
    createApp(name = name, packageName = "com.example.${name.lowercase()}")
}

/** A Theme preview source serving [preview] for each requested snapshot. */
class FakeThemePreviewSource(private val preview: (ThemeSnapshot) -> ThemePreviewContent) : IThemePreviewSource {
    override fun preview(snapshot: ThemeSnapshot, accentColorArgb: Int, previewFontFiles: Map<FontId, File>): Flow<ThemePreviewContent> =
        flowOf(preview(snapshot))
}

/** A Header formatter for Theme preview tests, with the shared date-pattern fixtures. */
fun createThemePreviewHeaderFormatter(): HeaderFormatter = HeaderFormatter(datePatternSource = createDatePatternSourceMock())
