package core.ui.themes

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import core.data.appearance.FontId
import core.data.appearance.resolveAccentColorArgb
import core.data.battery.BatteryStatus
import core.data.fonts.IImportedFontStore
import core.data.launchables.model.Launchable
import core.data.prefs.EventSettings
import core.data.prefs.HeaderSettings
import core.data.prefs.RailSide
import core.data.themes.IThemePreviewSource
import core.data.themes.ThemePreviewContent
import core.data.themes.ThemeSnapshot
import core.data.themes.toAppearanceSettings
import core.data.themes.toHeaderSettings
import core.data.time.ClockReading
import core.data.time.isSystem24Hour
import core.ui.composables.HomeItem
import core.ui.composables.LauncherItemActions
import core.ui.composables.MenuSuggestion
import core.ui.composables.PrivateSpaceActions
import core.ui.composables.WallpaperScrim
import core.ui.layout.favoritesContentPadding
import core.ui.layout.homeContentPaddingValues
import core.ui.layout.homeEdgePadding
import core.ui.theme.AppTheme
import core.ui.theme.ProvideLauncherTextColor
import core.ui.theme.launcherTextColor
import core.ui.widgets.HeaderContent
import core.ui.widgets.HeaderFormatter
import core.ui.widgets.HeaderModel
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import org.koin.compose.koinInject

private const val THEME_PREVIEW_HEADER_ID: Long = 0L
private val themePreviewHeaderInstant: Instant = Instant.parse("2026-10-20T14:05:00Z")
private val themePreviewHeaderZone: ZoneId = ZoneId.of("UTC")
private val themePreviewRailSide: RailSide = RailSide.DEFAULT
private val themePreviewBattery: BatteryStatus = BatteryStatus(percent = 80, isCharging = true)
private val themePreviewItemActions: LauncherItemActions = LauncherItemActions(
    onItemTap = { _, _ -> },
    onItemLongPress = { _, _ -> },
    onToggleFavorite = {},
    onItemOpenPopup = { _, _ -> },
    onItemAnchorChanged = { _, _ -> },
    onOpenNotification = {},
    onDismissNotification = {},
    onReplyNotification = {},
    privateSpaceActions = PrivateSpaceActions(onUnlock = {}, onLock = {}, onSettings = null),
    railBounds = { null },
    railSide = RailSide.DEFAULT
)

/**
 * A Theme preview on a mock Home: the theme's wallpaper behind it, its dim level and Text colour,
 * colours, fonts, Text size and Icon size, Header layout and sample Launchables drawn with Home's
 * own composables under an [AppTheme] scoped to [snapshot], never from the live settings, below a
 * mock status bar unless [snapshot] hides it. It is
 * not interactive and TalkBack hears one described element.
 */
@Composable
fun ThemePreview(
    snapshot: ThemeSnapshot,
    contentDescription: String,
    modifier: Modifier = Modifier,
    wallpaperPreview: ThemeWallpaperPreview = ThemeWallpaperPreview.None,
    previewSource: IThemePreviewSource = koinInject(),
    headerFormatter: HeaderFormatter = koinInject(),
    importedFontStore: IImportedFontStore = koinInject(),
    previewFontFiles: Map<FontId, File> = emptyMap()
) {
    val context: Context = LocalContext.current
    val isSystemDark: Boolean = isSystemInDarkTheme()
    val isSystem24HourFormat: Boolean = isSystem24Hour(context = context)
    val accentColorArgb: Int = remember(snapshot.themeMode, snapshot.accentColor, isSystemDark, context) {
        snapshot.toAppearanceSettings().resolveAccentColorArgb(context = context, isSystemDark = isSystemDark)
    }
    val preview: ThemePreviewContent? by remember(previewSource, snapshot, accentColorArgb, previewFontFiles) {
        previewSource.preview(snapshot = snapshot, accentColorArgb = accentColorArgb, previewFontFiles = previewFontFiles)
    }.collectAsState(initial = null)
    Box(modifier = modifier.clipToBounds().clearAndSetSemantics { this.contentDescription = contentDescription }) {
        val currentPreview: ThemePreviewContent? = preview
        if (currentPreview != null) {
            val resolvedSnapshot: ThemeSnapshot = currentPreview.snapshot
            val locale: Locale = LocalConfiguration.current.locales[0]
            val reading: ClockReading = remember(locale, isSystem24HourFormat) {
                ClockReading(
                    instant = themePreviewHeaderInstant,
                    zoneId = themePreviewHeaderZone,
                    locale = locale,
                    isSystem24Hour = isSystem24HourFormat
                )
            }
            val headerModel: HeaderModel = remember(headerFormatter, resolvedSnapshot, reading) {
                headerFormatter.format(
                    id = THEME_PREVIEW_HEADER_ID,
                    reading = reading,
                    settings = resolvedSnapshot.toHeaderSettings(),
                    battery = themePreviewBattery,
                    events = emptyList(),
                    eventSettings = EventSettings(enabled = false)
                )
            }
            val readyWallpaper: ThemeWallpaperPreview.Ready? = wallpaperPreview as? ThemeWallpaperPreview.Ready
            AppTheme(
                appearanceSettings = resolvedSnapshot.toAppearanceSettings(),
                wallpaperColorHints = readyWallpaper?.wallpaperColorHints,
                importedFontStore = importedFontStore,
                previewFontFiles = previewFontFiles
            ) {
                val hasWallpaper: Boolean = readyWallpaper != null
                ProvideLauncherTextColor(isDimmed = hasWallpaper) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        if (readyWallpaper != null) {
                            val windowSize: IntSize = LocalWindowInfo.current.containerSize
                            Image(
                                bitmap = readyWallpaper.bitmap,
                                contentDescription = null,
                                modifier = Modifier.wallpaperSize(windowSize = windowSize),
                                contentScale = ContentScale.Crop
                            )
                            WallpaperScrim(alpha = resolvedSnapshot.dimLevel.fraction)
                        } else {
                            Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface))
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .wrapContentHeight(align = Alignment.Top, unbounded = true)
                                .padding(homeEdgePadding)
                        ) {
                            if (!resolvedSnapshot.hideStatusBar) {
                                ThemePreviewStatusBar(headerFormatter = headerFormatter, reading = reading)
                            }
                            HeaderContent(
                                model = headerModel,
                                menuEnabled = false,
                                onTapTarget = {},
                                onLongPress = {},
                                modifier = Modifier.padding(homeContentPaddingValues(railSide = themePreviewRailSide)),
                                interactive = false
                            )
                            currentPreview.launchables.forEach { launchable: Launchable ->
                                HomeItem(
                                    item = launchable,
                                    isFavorite = true,
                                    isEditingFavorites = false,
                                    isRowFocusEnabled = false,
                                    isPopupSwipeEnabled = false,
                                    itemActions = themePreviewItemActions,
                                    menuSuggestion = MenuSuggestion.None,
                                    modifier = Modifier.favoritesContentPadding(railSide = themePreviewRailSide),
                                    isInteractive = false
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Sizes the wallpaper to the full window, growing to fill a preview box larger than the window. */
private fun Modifier.wallpaperSize(windowSize: IntSize): Modifier = layout { measurable, constraints ->
    val boxWidth: Int = if (constraints.hasBoundedWidth) constraints.maxWidth else 0
    val boxHeight: Int = if (constraints.hasBoundedHeight) constraints.maxHeight else 0
    val width: Int = maxOf(windowSize.width, boxWidth)
    val height: Int = maxOf(windowSize.height, boxHeight)
    val placeable: Placeable = measurable.measure(Constraints.fixed(width = width, height = height))
    val visibleWidth: Int = constraints.constrainWidth(width)
    val visibleHeight: Int = constraints.constrainHeight(height)
    layout(width = visibleWidth, height = visibleHeight) {
        placeable.place(x = (visibleWidth - width) / 2, y = 0)
    }
}

/** A mock status bar showing [reading]'s time as the system formats it, whatever the Theme's Header settings. */
@Composable
private fun ThemePreviewStatusBar(headerFormatter: HeaderFormatter, reading: ClockReading) {
    val time: String = remember(headerFormatter, reading) {
        headerFormatter.format(id = THEME_PREVIEW_HEADER_ID, reading = reading, settings = HeaderSettings()).time?.text.orEmpty()
    }
    Text(text = time, color = launcherTextColor(), style = MaterialTheme.typography.labelMedium)
}
