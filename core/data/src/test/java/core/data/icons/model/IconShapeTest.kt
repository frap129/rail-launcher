package core.data.icons.model

import android.content.ComponentName
import android.os.UserHandle
import core.data.testing.TEST_CUSTOM_ICON_DRAWABLE_NAME
import core.data.testing.TEST_ICON_PACK_PACKAGE
import core.data.testing.TEST_SDK
import core.data.testing.WORK_USER_ID
import core.data.testing.createUserHandle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val TEST_ACCENT_COLOR_ARGB: Int = 0xFF2196F3.toInt()
private const val APPLICATION_PACKAGE: String = "com.example.app"
private const val ACTIVITY_CLASS: String = "com.example.app.MainActivity"

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class IconShapeTest {
    private val inputComponentName: ComponentName = ComponentName(APPLICATION_PACKAGE, ACTIVITY_CLASS)
    private val inputProfile: UserHandle = createUserHandle(userId = WORK_USER_ID)

    @Test
    fun `the system default shape leaves every icon unchanged`() {
        val inputIcons: List<Icon> = listOf(
            Icon.ActivityIcon(inputComponentName, UNKNOWN_APP_UPDATE_TIME),
            Icon.PackDrawableIcon(TEST_ICON_PACK_PACKAGE, TEST_CUSTOM_ICON_DRAWABLE_NAME),
            Icon.ImageIcon("gallery-icon.png"),
            Icon.FolderIcon(shade = 1),
            Icon.ProfileIcon(icon = Icon.ActivityIcon(inputComponentName, UNKNOWN_APP_UPDATE_TIME), profile = inputProfile)
        )

        inputIcons.forEach { inputIcon ->
            assertSame(
                inputIcon,
                inputIcon.shapedFor(iconAppearance = IconAppearance.PLAIN)
            )
        }
    }

    @Test
    fun `a chosen shape wraps an icon in that shape`() {
        val inputIcon: Icon = Icon.PackDrawableIcon(TEST_ICON_PACK_PACKAGE, TEST_CUSTOM_ICON_DRAWABLE_NAME)

        val actualIcon: Icon = inputIcon.shapedFor(iconAppearance = IconAppearance(shape = IconShape.CIRCLE, reshapeOldIcons = false))

        assertEquals(Icon.ShapedIcon(icon = inputIcon, shape = IconShape.CIRCLE), actualIcon)
    }

    @Test
    fun `a chosen shape wraps inside the Profile badge so the badge is not clipped`() {
        val inputIcon: Icon = Icon.ProfileIcon(
            icon = Icon.ActivityIcon(inputComponentName, UNKNOWN_APP_UPDATE_TIME),
            profile = inputProfile
        )

        val actualIcon: Icon = inputIcon.shapedFor(iconAppearance = IconAppearance(shape = IconShape.SQUIRCLE, reshapeOldIcons = false))

        assertEquals(
            Icon.ProfileIcon(
                icon = Icon.ShapedIcon(
                    icon = Icon.ActivityIcon(inputComponentName, UNKNOWN_APP_UPDATE_TIME),
                    shape = IconShape.SQUIRCLE
                ),
                profile = inputProfile
            ),
            actualIcon
        )
    }

    @Test
    fun `reshaping old icons wraps an App icon even in the system default shape`() {
        val inputIcon: Icon = Icon.ActivityIcon(inputComponentName, UNKNOWN_APP_UPDATE_TIME)

        val actualIcon: Icon = inputIcon.shapedFor(
            iconAppearance = IconAppearance(shape = IconShape.SYSTEM_DEFAULT, reshapeOldIcons = true)
        )

        assertEquals(Icon.ReshapedIcon(icon = inputIcon, shape = IconShape.SYSTEM_DEFAULT), actualIcon)
    }

    @Test
    fun `reshaping old icons wraps a pack icon in the chosen shape instead of only clipping it`() {
        val inputIcon: Icon = Icon.PackDrawableIcon(TEST_ICON_PACK_PACKAGE, TEST_CUSTOM_ICON_DRAWABLE_NAME)

        val actualIcon: Icon = inputIcon.shapedFor(iconAppearance = IconAppearance(shape = IconShape.CIRCLE, reshapeOldIcons = true))

        assertEquals(Icon.ReshapedIcon(icon = inputIcon, shape = IconShape.CIRCLE), actualIcon)
    }

    @Test
    fun `not reshaping old icons keeps the previous shaping`() {
        val inputIcon: Icon = Icon.ActivityIcon(inputComponentName, UNKNOWN_APP_UPDATE_TIME)

        assertSame(
            inputIcon,
            inputIcon.shapedFor(iconAppearance = IconAppearance.PLAIN)
        )
        assertEquals(
            Icon.ShapedIcon(icon = inputIcon, shape = IconShape.CIRCLE),
            inputIcon.shapedFor(iconAppearance = IconAppearance(shape = IconShape.CIRCLE, reshapeOldIcons = false))
        )
    }

    @Test
    fun `reshaping old icons leaves a built-in Rail icon unchanged and a Folder icon and a gallery icon only clipped`() {
        val inputIcons: List<Icon> = listOf(
            Icon.RailIcon(resId = 1),
            Icon.FolderIcon(shade = 1),
            Icon.ImageIcon("gallery-icon.png")
        )

        inputIcons.forEach { inputIcon ->
            assertSame(
                inputIcon,
                inputIcon.shapedFor(iconAppearance = IconAppearance(shape = IconShape.SYSTEM_DEFAULT, reshapeOldIcons = true))
            )
        }
        val inputRailIcon: Icon = Icon.RailIcon(resId = 1)
        assertSame(
            inputRailIcon,
            inputRailIcon.shapedFor(iconAppearance = IconAppearance(shape = IconShape.CIRCLE, reshapeOldIcons = true))
        )
        assertEquals(
            Icon.ShapedIcon(icon = Icon.ImageIcon("gallery-icon.png"), shape = IconShape.CIRCLE),
            Icon.ImageIcon("gallery-icon.png").shapedFor(iconAppearance = IconAppearance(shape = IconShape.CIRCLE, reshapeOldIcons = true))
        )
        assertEquals(
            Icon.ShapedIcon(icon = Icon.FolderIcon(shade = 1), shape = IconShape.CIRCLE),
            Icon.FolderIcon(shade = 1).shapedFor(iconAppearance = IconAppearance(shape = IconShape.CIRCLE, reshapeOldIcons = true))
        )
    }

    @Test
    fun `reshaping old icons wraps inside the Profile badge so the badge is not plated`() {
        val inputIcon: Icon = Icon.ProfileIcon(
            icon = Icon.ActivityIcon(inputComponentName, UNKNOWN_APP_UPDATE_TIME),
            profile = inputProfile
        )

        val actualIcon: Icon = inputIcon.shapedFor(iconAppearance = IconAppearance(shape = IconShape.SQUIRCLE, reshapeOldIcons = true))

        assertEquals(
            Icon.ProfileIcon(
                icon = Icon.ReshapedIcon(
                    icon = Icon.ActivityIcon(inputComponentName, UNKNOWN_APP_UPDATE_TIME),
                    shape = IconShape.SQUIRCLE
                ),
                profile = inputProfile
            ),
            actualIcon
        )
    }

    @Test
    fun `a reshaped icon reshapes replace the shape and turning reshaping off unwraps to clipping`() {
        val inputIcon: Icon = Icon.ReshapedIcon(
            icon = Icon.PackDrawableIcon(TEST_ICON_PACK_PACKAGE, TEST_CUSTOM_ICON_DRAWABLE_NAME),
            shape = IconShape.CIRCLE
        )

        assertEquals(
            Icon.ReshapedIcon(
                icon = Icon.PackDrawableIcon(TEST_ICON_PACK_PACKAGE, TEST_CUSTOM_ICON_DRAWABLE_NAME),
                shape = IconShape.SQUARE
            ),
            inputIcon.shapedFor(iconAppearance = IconAppearance(shape = IconShape.SQUARE, reshapeOldIcons = true))
        )
        assertEquals(
            Icon.ShapedIcon(
                icon = Icon.PackDrawableIcon(TEST_ICON_PACK_PACKAGE, TEST_CUSTOM_ICON_DRAWABLE_NAME),
                shape = IconShape.SQUARE
            ),
            inputIcon.shapedFor(iconAppearance = IconAppearance(shape = IconShape.SQUARE, reshapeOldIcons = false))
        )
        assertEquals(
            Icon.PackDrawableIcon(TEST_ICON_PACK_PACKAGE, TEST_CUSTOM_ICON_DRAWABLE_NAME),
            inputIcon.shapedFor(iconAppearance = IconAppearance.PLAIN)
        )
    }

    @Test
    fun `the Dots style wraps every icon in a dominant colour dot`() {
        // Arrange
        val inputIcons: List<Icon> = listOf(
            Icon.ActivityIcon(inputComponentName, UNKNOWN_APP_UPDATE_TIME),
            Icon.ApplicationIcon(APPLICATION_PACKAGE),
            Icon.PackDrawableIcon(TEST_ICON_PACK_PACKAGE, TEST_CUSTOM_ICON_DRAWABLE_NAME),
            Icon.ImageIcon("gallery-icon.png"),
            Icon.FolderIcon(shade = 1),
            Icon.RailIcon(resId = 1)
        )
        val inputAppearance: IconAppearance = IconAppearance(
            shape = IconShape.SQUARE,
            reshapeOldIcons = true,
            style = IconStyle.DOTS,
            dotAppearance = DotAppearance.Dominant
        )

        // Act & Assert
        inputIcons.forEach { inputIcon ->
            assertEquals(
                Icon.DotIcon.DominantDotIcon(icon = inputIcon),
                inputIcon.shapedFor(iconAppearance = inputAppearance)
            )
        }
    }

    @Test
    fun `the Dots style in the Accent colour wraps an icon in an accent colour dot`() {
        // Arrange
        val inputIcon: Icon = Icon.ActivityIcon(inputComponentName, UNKNOWN_APP_UPDATE_TIME)
        val inputAppearance: IconAppearance = IconAppearance(
            shape = IconShape.SYSTEM_DEFAULT,
            reshapeOldIcons = false,
            style = IconStyle.DOTS,
            dotAppearance = DotAppearance.Accent(accentColorArgb = TEST_ACCENT_COLOR_ARGB)
        )

        // Act
        val actualIcon: Icon = inputIcon.shapedFor(iconAppearance = inputAppearance)

        // Assert
        assertEquals(
            Icon.DotIcon.AccentDotIcon(icon = inputIcon, accentColorArgb = TEST_ACCENT_COLOR_ARGB),
            actualIcon
        )
    }

    @Test
    fun `picker artwork keeps the shape and reshaping of a dotted appearance but is never dotted`() {
        // Arrange
        val inputAppearance: IconAppearance = IconAppearance(
            shape = IconShape.CIRCLE,
            reshapeOldIcons = true,
            style = IconStyle.DOTS,
            dotAppearance = DotAppearance.Accent(accentColorArgb = TEST_ACCENT_COLOR_ARGB)
        )
        val inputOtherAppearance: IconAppearance = IconAppearance(
            shape = IconShape.CIRCLE,
            reshapeOldIcons = true,
            style = IconStyle.DOTS,
            dotAppearance = DotAppearance.Accent(accentColorArgb = 0xFF4CAF50.toInt())
        )
        val expectedAppearance: IconAppearance = IconAppearance(
            shape = IconShape.CIRCLE,
            reshapeOldIcons = true,
            style = IconStyle.ICONS,
            dotAppearance = DotAppearance.Dominant
        )

        // Act & Assert
        assertEquals(expectedAppearance, inputAppearance.pickerArtwork)
        assertEquals(expectedAppearance, inputOtherAppearance.pickerArtwork)
    }

    @Test
    fun `the Dots style wraps inside the Profile badge so the badge is not dotted`() {
        // Arrange
        val inputIcon: Icon = Icon.ProfileIcon(
            icon = Icon.ActivityIcon(inputComponentName, UNKNOWN_APP_UPDATE_TIME),
            profile = inputProfile
        )
        val inputAppearance: IconAppearance = IconAppearance(
            shape = IconShape.CIRCLE,
            reshapeOldIcons = false,
            style = IconStyle.DOTS,
            dotAppearance = DotAppearance.Dominant
        )

        // Act
        val actualIcon: Icon = inputIcon.shapedFor(iconAppearance = inputAppearance)

        // Assert
        assertEquals(
            Icon.ProfileIcon(
                icon = Icon.DotIcon.DominantDotIcon(icon = Icon.ActivityIcon(inputComponentName, UNKNOWN_APP_UPDATE_TIME)),
                profile = inputProfile
            ),
            actualIcon
        )
    }

    @Test
    fun `switching from Dots back to Icons unwraps the dot and reshapes or clips as before`() {
        // Arrange
        val inputIcon: Icon = Icon.DotIcon.DominantDotIcon(
            icon = Icon.PackDrawableIcon(TEST_ICON_PACK_PACKAGE, TEST_CUSTOM_ICON_DRAWABLE_NAME)
        )

        // Act & Assert
        assertEquals(
            Icon.PackDrawableIcon(TEST_ICON_PACK_PACKAGE, TEST_CUSTOM_ICON_DRAWABLE_NAME),
            inputIcon.shapedFor(iconAppearance = IconAppearance.PLAIN)
        )
        assertEquals(
            Icon.ReshapedIcon(
                icon = Icon.PackDrawableIcon(TEST_ICON_PACK_PACKAGE, TEST_CUSTOM_ICON_DRAWABLE_NAME),
                shape = IconShape.CIRCLE
            ),
            inputIcon.shapedFor(iconAppearance = IconAppearance(shape = IconShape.CIRCLE, reshapeOldIcons = true))
        )
        assertEquals(
            Icon.DotIcon.AccentDotIcon(
                icon = Icon.PackDrawableIcon(TEST_ICON_PACK_PACKAGE, TEST_CUSTOM_ICON_DRAWABLE_NAME),
                accentColorArgb = TEST_ACCENT_COLOR_ARGB
            ),
            inputIcon.shapedFor(
                iconAppearance = IconAppearance(
                    shape = IconShape.CIRCLE,
                    reshapeOldIcons = true,
                    style = IconStyle.DOTS,
                    dotAppearance = DotAppearance.Accent(accentColorArgb = TEST_ACCENT_COLOR_ARGB)
                )
            )
        )
    }

    @Test
    fun `a dotted pack icon still reads as its pack drawable`() {
        // Arrange
        val inputIcon: Icon = Icon.DotIcon.DominantDotIcon(
            icon = Icon.PackDrawableIcon(TEST_ICON_PACK_PACKAGE, TEST_CUSTOM_ICON_DRAWABLE_NAME)
        )

        // Act & Assert
        assertEquals(TEST_CUSTOM_ICON_DRAWABLE_NAME, inputIcon.packDrawableNameOrNull)
    }

    @Test
    fun `a reshaped pack icon still reads as its pack drawable`() {
        val inputIcon: Icon = Icon.ReshapedIcon(
            icon = Icon.PackDrawableIcon(TEST_ICON_PACK_PACKAGE, TEST_CUSTOM_ICON_DRAWABLE_NAME),
            shape = IconShape.CIRCLE
        )

        assertEquals(TEST_CUSTOM_ICON_DRAWABLE_NAME, inputIcon.packDrawableNameOrNull)
    }

    @Test
    fun `reshaping replaces the shape and the system default unwraps it`() {
        val inputIcon: Icon = Icon.ShapedIcon(
            icon = Icon.ImageIcon("gallery-icon.png"),
            shape = IconShape.CIRCLE
        )

        assertEquals(
            Icon.ShapedIcon(icon = Icon.ImageIcon("gallery-icon.png"), shape = IconShape.SQUARE),
            inputIcon.shapedFor(iconAppearance = IconAppearance(shape = IconShape.SQUARE, reshapeOldIcons = false))
        )
        assertEquals(
            Icon.ImageIcon("gallery-icon.png"),
            inputIcon.shapedFor(iconAppearance = IconAppearance.PLAIN)
        )
    }
}
