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
            assertSame(inputIcon, inputIcon.shapedFor(iconShape = IconShape.SYSTEM_DEFAULT))
        }
    }

    @Test
    fun `a chosen shape wraps an icon in that shape`() {
        val inputIcon: Icon = Icon.PackDrawableIcon(TEST_ICON_PACK_PACKAGE, TEST_CUSTOM_ICON_DRAWABLE_NAME)

        val actualIcon: Icon = inputIcon.shapedFor(iconShape = IconShape.CIRCLE)

        assertEquals(Icon.ShapedIcon(icon = inputIcon, shape = IconShape.CIRCLE), actualIcon)
    }

    @Test
    fun `a chosen shape wraps inside the Profile badge so the badge is not clipped`() {
        val inputIcon: Icon = Icon.ProfileIcon(
            icon = Icon.ActivityIcon(inputComponentName, UNKNOWN_APP_UPDATE_TIME),
            profile = inputProfile
        )

        val actualIcon: Icon = inputIcon.shapedFor(iconShape = IconShape.SQUIRCLE)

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
    fun `reshaping replaces the shape and the system default unwraps it`() {
        val inputIcon: Icon = Icon.ShapedIcon(
            icon = Icon.ImageIcon("gallery-icon.png"),
            shape = IconShape.CIRCLE
        )

        assertEquals(
            Icon.ShapedIcon(icon = Icon.ImageIcon("gallery-icon.png"), shape = IconShape.SQUARE),
            inputIcon.shapedFor(iconShape = IconShape.SQUARE)
        )
        assertEquals(
            Icon.ImageIcon("gallery-icon.png"),
            inputIcon.shapedFor(iconShape = IconShape.SYSTEM_DEFAULT)
        )
    }
}
