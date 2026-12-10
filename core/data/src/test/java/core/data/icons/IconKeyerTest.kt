package core.data.icons

import android.content.ComponentName
import android.os.UserHandle
import coil3.request.Options
import coil3.size.Size
import core.data.icons.model.Icon
import core.data.icons.model.IconShape
import core.data.icons.model.UNKNOWN_APP_UPDATE_TIME
import core.data.testing.SECOND_ICON_PACK_PACKAGE
import core.data.testing.TEST_APP_UPDATE_TIME
import core.data.testing.TEST_CUSTOM_ICON_DRAWABLE_NAME
import core.data.testing.TEST_GALLERY_ICON_FILE_NAME
import core.data.testing.TEST_ICON_PACK_PACKAGE
import core.data.testing.TEST_ICON_SIZE_PX
import core.data.testing.TEST_RAIL_ICON_RES_ID
import core.data.testing.TEST_SDK
import core.data.testing.WORK_USER_ID
import core.data.testing.createUserHandle
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private const val SECOND_RAIL_ICON_RES_ID: Int = 2
private const val APPLICATION_PACKAGE: String = "com.example.app"
private const val SECOND_APPLICATION_PACKAGE: String = "com.example.other"
private const val ACTIVITY_CLASS: String = "com.example.app.MainActivity"
private const val SECOND_ACTIVITY_CLASS: String = "com.example.app.OtherActivity"
private const val PACK_ICON_RES_ID: Int = 10
private const val SECOND_PACK_ICON_RES_ID: Int = 11
private const val SHARED_IDENTITY: Int = 42
private const val TEST_ACCENT_COLOR_ARGB: Int = 0xFF2196F3.toInt()
private const val SECOND_ACCENT_COLOR_ARGB: Int = 0xFFF44336.toInt()
private const val SHORTCUT_PACKAGE: String = "com.example.app"
private const val SHORTCUT_ID: String = "shortcut-id"
private const val SECOND_SHORTCUT_ID: String = "second-shortcut-id"

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class IconKeyerTest {
    private val mockHomeIconCache: IHomeIconCache = mockk {
        every { generation(any()) } returns 0L
        every { configurationGeneration } returns 0L
    }
    private val keyer: IconKeyer = IconKeyer(homeIconCache = mockHomeIconCache)
    private val options: Options = Options(RuntimeEnvironment.getApplication())
    private val componentName: ComponentName = ComponentName(APPLICATION_PACKAGE, ACTIVITY_CLASS)
    private val profile: UserHandle = UserHandle.getUserHandleForUid(0)

    @Test
    fun `equal rail icons produce equal cache keys`() {
        assertEqualKeys(Icon.RailIcon(TEST_RAIL_ICON_RES_ID), Icon.RailIcon(TEST_RAIL_ICON_RES_ID))
    }

    @Test
    fun `equal application icons produce equal cache keys`() {
        assertEqualKeys(Icon.ApplicationIcon(APPLICATION_PACKAGE), Icon.ApplicationIcon(APPLICATION_PACKAGE))
    }

    @Test
    fun `equal activity icons produce equal cache keys`() {
        assertEqualKeys(
            Icon.ActivityIcon(componentName, UNKNOWN_APP_UPDATE_TIME),
            Icon.ActivityIcon(componentName, UNKNOWN_APP_UPDATE_TIME)
        )
    }

    @Test
    fun `equal icon pack icons produce equal cache keys`() {
        assertEqualKeys(
            Icon.PackIcon(componentName, TEST_ICON_PACK_PACKAGE, PACK_ICON_RES_ID),
            Icon.PackIcon(componentName, TEST_ICON_PACK_PACKAGE, PACK_ICON_RES_ID)
        )
    }

    @Test
    fun `equal pack drawable icons produce equal cache keys`() {
        assertEqualKeys(
            Icon.PackDrawableIcon(TEST_ICON_PACK_PACKAGE, TEST_CUSTOM_ICON_DRAWABLE_NAME),
            Icon.PackDrawableIcon(TEST_ICON_PACK_PACKAGE, TEST_CUSTOM_ICON_DRAWABLE_NAME)
        )
    }

    @Test
    fun `equal image icons produce equal cache keys`() {
        assertEqualKeys(Icon.ImageIcon(TEST_GALLERY_ICON_FILE_NAME), Icon.ImageIcon(TEST_GALLERY_ICON_FILE_NAME))
    }

    @Test
    fun `image icons with different files produce different cache keys`() {
        assertDifferentKeys(Icon.ImageIcon(TEST_GALLERY_ICON_FILE_NAME), Icon.ImageIcon("other-icon.png"))
    }

    @Test
    fun `an image icon and a pack drawable icon produce different cache keys`() {
        assertDifferentKeys(
            Icon.ImageIcon(TEST_CUSTOM_ICON_DRAWABLE_NAME),
            Icon.PackDrawableIcon(TEST_ICON_PACK_PACKAGE, TEST_CUSTOM_ICON_DRAWABLE_NAME)
        )
    }

    @Test
    fun `custom icon cache keys are their stored forms`() {
        assertEquals(
            "pack-drawable:com.example.iconpack:calendar",
            keyer.key(Icon.PackDrawableIcon(TEST_ICON_PACK_PACKAGE, TEST_CUSTOM_ICON_DRAWABLE_NAME), options)
        )
        assertEquals("image:gallery-icon.png", keyer.key(Icon.ImageIcon(TEST_GALLERY_ICON_FILE_NAME), options))
    }

    @Test
    fun `pack drawable icons with different packs or drawables produce different cache keys`() {
        assertDifferentKeys(
            Icon.PackDrawableIcon(TEST_ICON_PACK_PACKAGE, TEST_CUSTOM_ICON_DRAWABLE_NAME),
            Icon.PackDrawableIcon(SECOND_ICON_PACK_PACKAGE, TEST_CUSTOM_ICON_DRAWABLE_NAME)
        )
        assertDifferentKeys(
            Icon.PackDrawableIcon(TEST_ICON_PACK_PACKAGE, TEST_CUSTOM_ICON_DRAWABLE_NAME),
            Icon.PackDrawableIcon(TEST_ICON_PACK_PACKAGE, "mail")
        )
    }

    @Test
    fun `a pack drawable icon and a pack icon produce different cache keys`() {
        assertDifferentKeys(
            Icon.PackDrawableIcon(TEST_ICON_PACK_PACKAGE, TEST_CUSTOM_ICON_DRAWABLE_NAME),
            Icon.PackIcon(componentName, TEST_ICON_PACK_PACKAGE, PACK_ICON_RES_ID)
        )
    }

    @Test
    fun `equal shortcut icons produce equal cache keys`() {
        assertEqualKeys(
            Icon.ShortcutIcon(SHORTCUT_PACKAGE, SHORTCUT_ID, profile),
            Icon.ShortcutIcon(SHORTCUT_PACKAGE, SHORTCUT_ID, profile)
        )
    }

    @Test
    fun `shortcut icons with different ids produce different cache keys`() {
        assertDifferentKeys(
            Icon.ShortcutIcon(SHORTCUT_PACKAGE, SHORTCUT_ID, profile),
            Icon.ShortcutIcon(SHORTCUT_PACKAGE, SECOND_SHORTCUT_ID, profile)
        )
    }

    @Test
    fun `equal Profile icons produce equal cache keys`() {
        assertEqualKeys(
            Icon.ProfileIcon(icon = Icon.ActivityIcon(componentName, UNKNOWN_APP_UPDATE_TIME), profile = profile),
            Icon.ProfileIcon(icon = Icon.ActivityIcon(componentName, UNKNOWN_APP_UPDATE_TIME), profile = profile)
        )
    }

    @Test
    fun `Profile icons with different Profiles produce different cache keys`() {
        val otherProfile: UserHandle = createUserHandle(userId = WORK_USER_ID)

        assertDifferentKeys(
            Icon.ProfileIcon(icon = Icon.ActivityIcon(componentName, UNKNOWN_APP_UPDATE_TIME), profile = profile),
            Icon.ProfileIcon(icon = Icon.ActivityIcon(componentName, UNKNOWN_APP_UPDATE_TIME), profile = otherProfile)
        )
    }

    @Test
    fun `Profile icons with different base icons produce different cache keys`() {
        assertDifferentKeys(
            Icon.ProfileIcon(icon = Icon.ActivityIcon(componentName, UNKNOWN_APP_UPDATE_TIME), profile = profile),
            Icon.ProfileIcon(icon = Icon.ApplicationIcon(APPLICATION_PACKAGE), profile = profile)
        )
    }

    @Test
    fun `different rail icons produce different cache keys`() {
        assertDifferentKeys(Icon.RailIcon(TEST_RAIL_ICON_RES_ID), Icon.RailIcon(SECOND_RAIL_ICON_RES_ID))
    }

    @Test
    fun `different application icons produce different cache keys`() {
        assertDifferentKeys(Icon.ApplicationIcon(APPLICATION_PACKAGE), Icon.ApplicationIcon(SECOND_APPLICATION_PACKAGE))
    }

    @Test
    fun `different activity icons produce different cache keys`() {
        assertDifferentKeys(
            Icon.ActivityIcon(componentName, UNKNOWN_APP_UPDATE_TIME),
            Icon.ActivityIcon(ComponentName(APPLICATION_PACKAGE, SECOND_ACTIVITY_CLASS), UNKNOWN_APP_UPDATE_TIME)
        )
    }

    @Test
    fun `activity icons of different update times produce different cache keys`() {
        assertDifferentKeys(
            Icon.ActivityIcon(componentName = componentName, lastUpdateTime = TEST_APP_UPDATE_TIME),
            Icon.ActivityIcon(componentName = componentName, lastUpdateTime = TEST_APP_UPDATE_TIME + 1L)
        )
    }

    @Test
    fun `icon pack icons with different packs produce different cache keys`() {
        assertDifferentKeys(
            Icon.PackIcon(componentName, TEST_ICON_PACK_PACKAGE, PACK_ICON_RES_ID),
            Icon.PackIcon(componentName, SECOND_ICON_PACK_PACKAGE, PACK_ICON_RES_ID)
        )
    }

    @Test
    fun `icon pack icons with different resources produce different cache keys`() {
        assertDifferentKeys(
            Icon.PackIcon(componentName, TEST_ICON_PACK_PACKAGE, PACK_ICON_RES_ID),
            Icon.PackIcon(componentName, TEST_ICON_PACK_PACKAGE, SECOND_PACK_ICON_RES_ID)
        )
    }

    @Test
    fun `a revalidated icon produces a new cache key`() {
        val mockRevalidatingCache: IHomeIconCache = mockk()
        every { mockRevalidatingCache.generation(any()) } returns 0L
        every { mockRevalidatingCache.configurationGeneration } returns 0L
        val inputKeyer: IconKeyer = IconKeyer(homeIconCache = mockRevalidatingCache)
        val inputIcon: Icon = Icon.ActivityIcon(componentName, TEST_APP_UPDATE_TIME)
        val inputOptions: Options =
            Options(context = RuntimeEnvironment.getApplication(), size = Size(TEST_ICON_SIZE_PX, TEST_ICON_SIZE_PX))
        val expectedKey: String = inputKeyer.key(inputIcon, inputOptions)
        every { mockRevalidatingCache.generation(any()) } returns 1L
        assertNotEquals(expectedKey, inputKeyer.key(inputIcon, inputOptions))
    }

    @Test
    fun `a configuration change that can alter system icons produces a new cache key`() {
        val mockConfiguredCache: IHomeIconCache = mockk()
        every { mockConfiguredCache.generation(any()) } returns 0L
        every { mockConfiguredCache.configurationGeneration } returns 0L
        val inputKeyer: IconKeyer = IconKeyer(homeIconCache = mockConfiguredCache)
        val inputIcon: Icon = Icon.ActivityIcon(componentName, TEST_APP_UPDATE_TIME)
        val inputOptions: Options =
            Options(context = RuntimeEnvironment.getApplication(), size = Size(TEST_ICON_SIZE_PX, TEST_ICON_SIZE_PX))
        val expectedKey: String = inputKeyer.key(inputIcon, inputOptions)
        every { mockConfiguredCache.configurationGeneration } returns 1L
        assertNotEquals(expectedKey, inputKeyer.key(inputIcon, inputOptions))
    }

    @Test
    fun `an icon requested at a different size produces a new cache key`() {
        val inputIcon: Icon = Icon.ActivityIcon(componentName, TEST_APP_UPDATE_TIME)
        val inputSmallOptions: Options =
            Options(context = RuntimeEnvironment.getApplication(), size = Size(TEST_ICON_SIZE_PX, TEST_ICON_SIZE_PX))
        val inputLargeOptions: Options = Options(
            context = RuntimeEnvironment.getApplication(),
            size = Size(TEST_ICON_SIZE_PX * 2, TEST_ICON_SIZE_PX * 2)
        )

        assertNotEquals(keyer.key(inputIcon, inputSmallOptions), keyer.key(inputIcon, inputLargeOptions))
    }

    @Test
    fun `icons of different types produce different cache keys`() {
        assertDifferentKeys(Icon.RailIcon(SHARED_IDENTITY), Icon.ApplicationIcon(SHARED_IDENTITY.toString()))
    }

    @Test
    fun `equal shaped icons produce equal cache keys`() {
        assertEqualKeys(
            Icon.ShapedIcon(icon = Icon.ImageIcon(TEST_GALLERY_ICON_FILE_NAME), shape = IconShape.CIRCLE),
            Icon.ShapedIcon(icon = Icon.ImageIcon(TEST_GALLERY_ICON_FILE_NAME), shape = IconShape.CIRCLE)
        )
    }

    @Test
    fun `a shaped icon and its unshaped form produce different cache keys`() {
        assertDifferentKeys(
            Icon.ShapedIcon(icon = Icon.ImageIcon(TEST_GALLERY_ICON_FILE_NAME), shape = IconShape.CIRCLE),
            Icon.ImageIcon(TEST_GALLERY_ICON_FILE_NAME)
        )
        assertDifferentKeys(
            Icon.ShapedIcon(
                icon = Icon.PackDrawableIcon(TEST_ICON_PACK_PACKAGE, TEST_CUSTOM_ICON_DRAWABLE_NAME),
                shape = IconShape.SQUARE
            ),
            Icon.PackDrawableIcon(TEST_ICON_PACK_PACKAGE, TEST_CUSTOM_ICON_DRAWABLE_NAME)
        )
    }

    @Test
    fun `icons shaped differently produce different cache keys`() {
        assertDifferentKeys(
            Icon.ShapedIcon(icon = Icon.ImageIcon(TEST_GALLERY_ICON_FILE_NAME), shape = IconShape.CIRCLE),
            Icon.ShapedIcon(icon = Icon.ImageIcon(TEST_GALLERY_ICON_FILE_NAME), shape = IconShape.SQUARE)
        )
    }

    @Test
    fun `shaped activity icons in the Home icon cache produce different cache keys per shape`() {
        val inputOptions: Options =
            Options(context = RuntimeEnvironment.getApplication(), size = Size(TEST_ICON_SIZE_PX, TEST_ICON_SIZE_PX))
        val inputIcon: Icon = Icon.ActivityIcon(componentName, TEST_APP_UPDATE_TIME)

        assertNotEquals(
            keyer.key(Icon.ShapedIcon(icon = inputIcon, shape = IconShape.CIRCLE), inputOptions),
            keyer.key(Icon.ShapedIcon(icon = inputIcon, shape = IconShape.SQUIRCLE), inputOptions)
        )
        assertNotEquals(
            keyer.key(Icon.ShapedIcon(icon = inputIcon, shape = IconShape.CIRCLE), inputOptions),
            keyer.key(inputIcon, inputOptions)
        )
        assertEquals(
            keyer.key(Icon.ShapedIcon(icon = inputIcon, shape = IconShape.CIRCLE), inputOptions),
            keyer.key(Icon.ShapedIcon(icon = inputIcon, shape = IconShape.CIRCLE), inputOptions)
        )
    }

    @Test
    fun `shaped activity icons Home cache keys differ only by identity which carries the shape`() {
        // Arrange
        val inputOptions: Options =
            Options(context = RuntimeEnvironment.getApplication(), size = Size(TEST_ICON_SIZE_PX, TEST_ICON_SIZE_PX))
        val inputIcon: Icon = Icon.ActivityIcon(componentName, TEST_APP_UPDATE_TIME)
        val actualCircleKey: HomeIconCacheKey? =
            Icon.ShapedIcon(icon = inputIcon, shape = IconShape.CIRCLE).toHomeIconCacheKey(options = inputOptions)
        val actualSquircleKey: HomeIconCacheKey? =
            Icon.ShapedIcon(icon = inputIcon, shape = IconShape.SQUIRCLE).toHomeIconCacheKey(options = inputOptions)

        // Act & Assert
        assertHomeKeysDifferOnlyByIdentity(firstKey = actualCircleKey, secondKey = actualSquircleKey)
    }

    @Test
    fun `equal reshaped icons produce equal cache keys`() {
        assertEqualKeys(
            Icon.ReshapedIcon(
                icon = Icon.PackDrawableIcon(TEST_ICON_PACK_PACKAGE, TEST_CUSTOM_ICON_DRAWABLE_NAME),
                shape = IconShape.CIRCLE
            ),
            Icon.ReshapedIcon(
                icon = Icon.PackDrawableIcon(TEST_ICON_PACK_PACKAGE, TEST_CUSTOM_ICON_DRAWABLE_NAME),
                shape = IconShape.CIRCLE
            )
        )
    }

    @Test
    fun `a reshaped icon and its unreshaped and clipped forms produce different cache keys`() {
        val inputIcon: Icon = Icon.PackDrawableIcon(TEST_ICON_PACK_PACKAGE, TEST_CUSTOM_ICON_DRAWABLE_NAME)

        assertDifferentKeys(Icon.ReshapedIcon(icon = inputIcon, shape = IconShape.CIRCLE), inputIcon)
        assertDifferentKeys(
            Icon.ReshapedIcon(icon = inputIcon, shape = IconShape.CIRCLE),
            Icon.ShapedIcon(icon = inputIcon, shape = IconShape.CIRCLE)
        )
        assertDifferentKeys(
            Icon.ReshapedIcon(icon = inputIcon, shape = IconShape.CIRCLE),
            Icon.ReshapedIcon(icon = inputIcon, shape = IconShape.SQUARE)
        )
        assertDifferentKeys(
            Icon.ReshapedIcon(icon = inputIcon, shape = IconShape.SYSTEM_DEFAULT),
            Icon.ReshapedIcon(icon = inputIcon, shape = IconShape.CIRCLE)
        )
    }

    @Test
    fun `reshaped activity icons in the Home icon cache produce different cache keys per reshaping`() {
        // Arrange
        val inputOptions: Options =
            Options(context = RuntimeEnvironment.getApplication(), size = Size(TEST_ICON_SIZE_PX, TEST_ICON_SIZE_PX))
        val inputIcon: Icon = Icon.ActivityIcon(componentName, TEST_APP_UPDATE_TIME)

        // Act & Assert
        assertNotEquals(
            keyer.key(Icon.ReshapedIcon(icon = inputIcon, shape = IconShape.CIRCLE), inputOptions),
            keyer.key(Icon.ShapedIcon(icon = inputIcon, shape = IconShape.CIRCLE), inputOptions)
        )
        assertNotEquals(
            keyer.key(Icon.ReshapedIcon(icon = inputIcon, shape = IconShape.SYSTEM_DEFAULT), inputOptions),
            keyer.key(inputIcon, inputOptions)
        )
        assertEquals(
            keyer.key(Icon.ReshapedIcon(icon = inputIcon, shape = IconShape.CIRCLE), inputOptions),
            keyer.key(Icon.ReshapedIcon(icon = inputIcon, shape = IconShape.CIRCLE), inputOptions)
        )
        assertNotEquals(
            keyer.key(
                Icon.ProfileIcon(
                    icon = Icon.ReshapedIcon(icon = inputIcon, shape = IconShape.CIRCLE),
                    profile = profile
                ),
                inputOptions
            ),
            keyer.key(Icon.ProfileIcon(icon = inputIcon, profile = profile), inputOptions)
        )
    }

    @Test
    fun `equal dotted icons produce equal cache keys`() {
        assertEqualKeys(
            Icon.DotIcon.DominantDotIcon(icon = Icon.PackDrawableIcon(TEST_ICON_PACK_PACKAGE, TEST_CUSTOM_ICON_DRAWABLE_NAME)),
            Icon.DotIcon.DominantDotIcon(icon = Icon.PackDrawableIcon(TEST_ICON_PACK_PACKAGE, TEST_CUSTOM_ICON_DRAWABLE_NAME))
        )
        assertEqualKeys(
            Icon.DotIcon.AccentDotIcon(icon = Icon.ImageIcon(TEST_GALLERY_ICON_FILE_NAME), accentColorArgb = TEST_ACCENT_COLOR_ARGB),
            Icon.DotIcon.AccentDotIcon(icon = Icon.ImageIcon(TEST_GALLERY_ICON_FILE_NAME), accentColorArgb = TEST_ACCENT_COLOR_ARGB)
        )
    }

    @Test
    fun `a dotted icon and its plain and shaped and reshaped forms produce different cache keys`() {
        val inputIcon: Icon = Icon.PackDrawableIcon(TEST_ICON_PACK_PACKAGE, TEST_CUSTOM_ICON_DRAWABLE_NAME)
        val inputDotIcon: Icon = Icon.DotIcon.DominantDotIcon(icon = inputIcon)

        assertDifferentKeys(inputDotIcon, inputIcon)
        assertDifferentKeys(inputDotIcon, Icon.ShapedIcon(icon = inputIcon, shape = IconShape.CIRCLE))
        assertDifferentKeys(inputDotIcon, Icon.ReshapedIcon(icon = inputIcon, shape = IconShape.CIRCLE))
    }

    @Test
    fun `dotted icons with different Dot colours produce different cache keys`() {
        val inputIcon: Icon = Icon.ImageIcon(TEST_GALLERY_ICON_FILE_NAME)

        assertDifferentKeys(
            Icon.DotIcon.DominantDotIcon(icon = inputIcon),
            Icon.DotIcon.AccentDotIcon(icon = inputIcon, accentColorArgb = TEST_ACCENT_COLOR_ARGB)
        )
        assertDifferentKeys(
            Icon.DotIcon.AccentDotIcon(icon = inputIcon, accentColorArgb = TEST_ACCENT_COLOR_ARGB),
            Icon.DotIcon.AccentDotIcon(icon = inputIcon, accentColorArgb = SECOND_ACCENT_COLOR_ARGB)
        )
    }

    @Test
    fun `dotted activity icons in the Home icon cache produce different cache keys per Dot colour`() {
        // Arrange
        val inputOptions: Options =
            Options(context = RuntimeEnvironment.getApplication(), size = Size(TEST_ICON_SIZE_PX, TEST_ICON_SIZE_PX))
        val inputIcon: Icon = Icon.ActivityIcon(componentName, TEST_APP_UPDATE_TIME)
        val inputDominantDotIcon: Icon = Icon.DotIcon.DominantDotIcon(icon = inputIcon)
        val inputAccentDotIcon: Icon =
            Icon.DotIcon.AccentDotIcon(icon = inputIcon, accentColorArgb = TEST_ACCENT_COLOR_ARGB)

        // Act & Assert
        assertNotEquals(keyer.key(inputDominantDotIcon, inputOptions), keyer.key(inputAccentDotIcon, inputOptions))
        assertNotEquals(keyer.key(inputDominantDotIcon, inputOptions), keyer.key(inputIcon, inputOptions))
        assertEquals(keyer.key(inputAccentDotIcon, inputOptions), keyer.key(inputAccentDotIcon, inputOptions))
        assertNotEquals(
            keyer.key(Icon.ProfileIcon(icon = inputDominantDotIcon, profile = profile), inputOptions),
            keyer.key(Icon.ProfileIcon(icon = inputIcon, profile = profile), inputOptions)
        )
        assertNotEquals(
            keyer.key(
                inputAccentDotIcon,
                inputOptions
            ),
            keyer.key(
                Icon.DotIcon.AccentDotIcon(icon = inputIcon, accentColorArgb = SECOND_ACCENT_COLOR_ARGB),
                inputOptions
            )
        )
    }

    @Test
    fun `dotted activity icons Home cache keys differ only by identity which carries the Dot colour`() {
        // Arrange
        val inputOptions: Options =
            Options(context = RuntimeEnvironment.getApplication(), size = Size(TEST_ICON_SIZE_PX, TEST_ICON_SIZE_PX))
        val inputIcon: Icon = Icon.ActivityIcon(componentName, TEST_APP_UPDATE_TIME)
        val actualDominantDotKey: HomeIconCacheKey? =
            Icon.DotIcon.DominantDotIcon(icon = inputIcon).toHomeIconCacheKey(options = inputOptions)
        val actualAccentDotKey: HomeIconCacheKey? =
            Icon.DotIcon.AccentDotIcon(
                icon = inputIcon,
                accentColorArgb = TEST_ACCENT_COLOR_ARGB
            ).toHomeIconCacheKey(options = inputOptions)

        // Act & Assert
        assertHomeKeysDifferOnlyByIdentity(firstKey = actualDominantDotKey, secondKey = actualAccentDotKey)
    }

    @Test
    fun `reshaped activity icons Home cache keys differ only by identity which carries the reshaping`() {
        // Arrange
        val inputOptions: Options =
            Options(context = RuntimeEnvironment.getApplication(), size = Size(TEST_ICON_SIZE_PX, TEST_ICON_SIZE_PX))
        val inputIcon: Icon = Icon.ActivityIcon(componentName, TEST_APP_UPDATE_TIME)
        val actualReshapedKey: HomeIconCacheKey? =
            Icon.ReshapedIcon(icon = inputIcon, shape = IconShape.CIRCLE).toHomeIconCacheKey(options = inputOptions)
        val actualShapedKey: HomeIconCacheKey? =
            Icon.ShapedIcon(icon = inputIcon, shape = IconShape.CIRCLE).toHomeIconCacheKey(options = inputOptions)

        // Act & Assert
        assertHomeKeysDifferOnlyByIdentity(firstKey = actualReshapedKey, secondKey = actualShapedKey)
    }

    /** [firstKey] with [secondKey]'s identity replaced by its own equals [secondKey]: the keys differ only by identity. */
    private fun assertHomeKeysDifferOnlyByIdentity(firstKey: HomeIconCacheKey?, secondKey: HomeIconCacheKey?) {
        val actualSecondKeyWithFirstIdentity: HomeIconCacheKey? =
            secondKey?.copy(identity = firstKey?.identity.orEmpty())
        assertEquals(firstKey, actualSecondKeyWithFirstIdentity)
    }

    @Test
    fun `an auto-filled icon and the system icon it fills produce different cache keys`() {
        // Arrange
        val inputOptions: Options =
            Options(context = RuntimeEnvironment.getApplication(), size = Size(TEST_ICON_SIZE_PX, TEST_ICON_SIZE_PX))
        val inputSystemIcon: Icon = Icon.ActivityIcon(componentName, TEST_APP_UPDATE_TIME)
        val inputAutoFilledIcon: Icon = Icon.PackDrawableIcon(SECOND_ICON_PACK_PACKAGE, "mail")

        // Act & Assert
        assertNotEquals(keyer.key(inputSystemIcon, inputOptions), keyer.key(inputAutoFilledIcon, inputOptions))
        assertNotEquals(
            keyer.key(
                Icon.ProfileIcon(icon = Icon.ShapedIcon(icon = inputSystemIcon, shape = IconShape.CIRCLE), profile = profile),
                inputOptions
            ),
            keyer.key(
                Icon.ProfileIcon(icon = Icon.ShapedIcon(icon = inputAutoFilledIcon, shape = IconShape.CIRCLE), profile = profile),
                inputOptions
            )
        )
    }

    private fun assertEqualKeys(icon: Icon, sameIcon: Icon) {
        assertEquals(keyer.key(icon, options), keyer.key(sameIcon, options))
    }

    private fun assertDifferentKeys(icon: Icon, otherIcon: Icon) {
        assertNotEquals(keyer.key(icon, options), keyer.key(otherIcon, options))
    }
}
