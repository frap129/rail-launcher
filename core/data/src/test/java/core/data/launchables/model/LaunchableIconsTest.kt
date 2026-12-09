package core.data.launchables.model

import core.data.icons.model.CustomIcon
import core.data.icons.model.Icon
import core.data.icons.model.SYSTEM_ICON_PACK_KEY
import core.data.profiles.ProfileInfo
import core.data.profiles.ProfileKind
import core.data.testing.SECOND_ICON_PACK_PACKAGE
import core.data.testing.TEST_GALLERY_ICON_FILE_NAME
import core.data.testing.TEST_ICON_PACK_PACKAGE
import core.data.testing.TEST_SDK
import core.data.testing.WORK_USER_ID
import core.data.testing.createProfileInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val LAUNCHABLE_KEY: String = "com.example/.Main"

private val PACK_CUSTOM_ICON: CustomIcon = CustomIcon.PackDrawable(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = "calendar")
private val GALLERY_CUSTOM_ICON: CustomIcon.Image = CustomIcon.Image(fileName = TEST_GALLERY_ICON_FILE_NAME)

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class LaunchableIconsTest {
    @Test
    fun `resolves the current pack's choice when it is available`() {
        val inputIcons: LaunchableIcons = createLaunchableIcons(availableCustomIcons = setOf(PACK_CUSTOM_ICON, GALLERY_CUSTOM_ICON))

        val actualIcon: Icon? = inputIcons.resolveCustomIcon(key = LAUNCHABLE_KEY)

        assertEquals(PACK_CUSTOM_ICON.toIcon(), actualIcon)
    }

    @Test
    fun `falls back to the gallery icon when the pack drawable is gone`() {
        val inputIcons: LaunchableIcons = createLaunchableIcons(availableCustomIcons = setOf(GALLERY_CUSTOM_ICON))

        val actualIcon: Icon? = inputIcons.resolveCustomIcon(key = LAUNCHABLE_KEY)

        assertEquals(GALLERY_CUSTOM_ICON.toIcon(), actualIcon)
    }

    @Test
    fun `resolves no Custom icon when every applicable one is gone`() {
        val inputIcons: LaunchableIcons = createLaunchableIcons(availableCustomIcons = emptySet())

        val actualIcon: Icon? = inputIcons.resolveCustomIcon(key = LAUNCHABLE_KEY)

        assertNull(actualIcon)
    }

    @Test
    fun `ignores another pack's available choice`() {
        val inputIcons: LaunchableIcons = createLaunchableIcons(
            currentIconPackKey = SECOND_ICON_PACK_PACKAGE,
            availableCustomIcons = setOf(PACK_CUSTOM_ICON)
        )

        val actualIcon: Icon? = inputIcons.resolveCustomIcon(key = LAUNCHABLE_KEY)

        assertNull(actualIcon)
    }

    @Test
    fun `badges the resolved Custom icon for a non-personal Profile`() {
        val inputProfile: ProfileInfo = createProfileInfo(userId = WORK_USER_ID, kind = ProfileKind.Work)
        val inputIcons: LaunchableIcons = createLaunchableIcons(availableCustomIcons = setOf(PACK_CUSTOM_ICON))

        val actualIcon: Icon? = inputIcons.resolveCustomIcon(key = LAUNCHABLE_KEY, profile = inputProfile)

        assertEquals(Icon.ProfileIcon(icon = PACK_CUSTOM_ICON.toIcon(), profile = inputProfile.user), actualIcon)
    }

    @Test
    fun `collects each key's current pack choice and gallery icon as the applicable Custom icons`() {
        // Arrange
        val inputChoices: CustomIconChoices = CustomIconChoices(
            iconsByKey = mapOf(
                LAUNCHABLE_KEY to LaunchableCustomIcons(
                    galleryIcon = GALLERY_CUSTOM_ICON,
                    packIconsByPack = mapOf(TEST_ICON_PACK_PACKAGE to PACK_CUSTOM_ICON)
                )
            ),
            currentIconPackKey = SYSTEM_ICON_PACK_KEY
        )

        // Act
        val actualApplicableCustomIcons: Set<CustomIcon> = inputChoices.applicableCustomIcons

        // Assert
        assertEquals(setOf<CustomIcon>(GALLERY_CUSTOM_ICON), actualApplicableCustomIcons)
    }

    private fun createLaunchableIcons(
        availableCustomIcons: Set<CustomIcon>,
        currentIconPackKey: String = TEST_ICON_PACK_PACKAGE
    ): LaunchableIcons = LaunchableIcons(
        iconsByKey = mapOf(
            LAUNCHABLE_KEY to LaunchableCustomIcons(
                galleryIcon = GALLERY_CUSTOM_ICON,
                packIconsByPack = mapOf(TEST_ICON_PACK_PACKAGE to PACK_CUSTOM_ICON)
            )
        ),
        currentIconPackKey = currentIconPackKey,
        availableCustomIcons = availableCustomIcons
    )
}
