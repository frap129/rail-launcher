package core.ui.testing

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import core.data.appearance.TextColor
import core.ui.theme.LaunchableIconMetrics
import core.ui.theme.ResolvedAppearance
import core.ui.theme.defaultLaunchableIconMetrics

/** Creates the resolved appearance a test composes under, overriding only the values it exercises. */
fun createResolvedAppearance(
    colorScheme: ColorScheme = lightColorScheme(),
    typography: Typography = Typography(),
    decorativeTypography: Typography = typography,
    textColor: TextColor = TextColor.AUTOMATIC,
    launcherTextColor: Color = Color.White,
    dimmedLauncherTextColor: Color = launcherTextColor,
    iconMetrics: LaunchableIconMetrics = defaultLaunchableIconMetrics,
    wallpaperScrimAlpha: Float = 0f,
    hideStatusBar: Boolean = false
): ResolvedAppearance = ResolvedAppearance(
    colorScheme = colorScheme,
    typography = typography,
    decorativeTypography = decorativeTypography,
    textColor = textColor,
    launcherTextColor = launcherTextColor,
    dimmedLauncherTextColor = dimmedLauncherTextColor,
    iconMetrics = iconMetrics,
    wallpaperScrimAlpha = wallpaperScrimAlpha,
    hideStatusBar = hideStatusBar
)
