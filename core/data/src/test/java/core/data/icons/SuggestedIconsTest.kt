package core.data.icons

import android.content.ComponentName
import core.data.apps.model.App
import core.data.icons.model.Icon
import core.data.testing.SECOND_ICON_PACK_PACKAGE
import core.data.testing.TEST_ICON_PACK_PACKAGE
import core.data.testing.TEST_SDK
import core.data.testing.createApp
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val MAPS_PACKAGE_NAME: String = "com.example.maps"

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class SuggestedIconsTest {
    @Test
    fun `orders exact component matches, then package matches, then name-similar drawables`() {
        // Arrange
        val inputApp: App = createApp(name = "Google Maps", packageName = MAPS_PACKAGE_NAME)
        val inputCandidates: List<SuggestedIconCandidate> = listOf(
            SuggestedIconCandidate(
                packPackageName = SECOND_ICON_PACK_PACKAGE,
                drawableName = "google_maps_go",
                componentName = null
            ),
            SuggestedIconCandidate(
                packPackageName = TEST_ICON_PACK_PACKAGE,
                drawableName = "calculator",
                componentName = ComponentName("com.example.other", "com.example.other.MainActivity")
            ),
            SuggestedIconCandidate(
                packPackageName = SECOND_ICON_PACK_PACKAGE,
                drawableName = "maps_alt",
                componentName = ComponentName(MAPS_PACKAGE_NAME, "$MAPS_PACKAGE_NAME.AltActivity")
            ),
            SuggestedIconCandidate(
                packPackageName = TEST_ICON_PACK_PACKAGE,
                drawableName = "maps",
                componentName = null
            ),
            SuggestedIconCandidate(
                packPackageName = TEST_ICON_PACK_PACKAGE,
                drawableName = "maps_exact",
                componentName = inputApp.componentName
            )
        )

        // Act
        val actualSuggestedIcons: List<Icon.PackDrawableIcon> = rankSuggestedIcons(app = inputApp, candidates = inputCandidates)

        // Assert
        assertEquals(
            listOf(
                Icon.PackDrawableIcon(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = "maps_exact"),
                Icon.PackDrawableIcon(packPackageName = SECOND_ICON_PACK_PACKAGE, drawableName = "maps_alt"),
                Icon.PackDrawableIcon(packPackageName = SECOND_ICON_PACK_PACKAGE, drawableName = "google_maps_go"),
                Icon.PackDrawableIcon(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = "maps")
            ),
            actualSuggestedIcons
        )
    }

    @Test
    fun `keeps a drawable offered at several tiers once, at its best tier`() {
        // Arrange
        val inputApp: App = createApp(name = "Google Maps", packageName = MAPS_PACKAGE_NAME)
        val inputCandidates: List<SuggestedIconCandidate> = listOf(
            SuggestedIconCandidate(
                packPackageName = TEST_ICON_PACK_PACKAGE,
                drawableName = "google_maps",
                componentName = null
            ),
            SuggestedIconCandidate(
                packPackageName = SECOND_ICON_PACK_PACKAGE,
                drawableName = "maps_alt",
                componentName = ComponentName(MAPS_PACKAGE_NAME, "$MAPS_PACKAGE_NAME.AltActivity")
            ),
            SuggestedIconCandidate(
                packPackageName = TEST_ICON_PACK_PACKAGE,
                drawableName = "google_maps",
                componentName = ComponentName(MAPS_PACKAGE_NAME, "$MAPS_PACKAGE_NAME.AltActivity")
            ),
            SuggestedIconCandidate(
                packPackageName = TEST_ICON_PACK_PACKAGE,
                drawableName = "google_maps",
                componentName = inputApp.componentName
            )
        )

        // Act
        val actualSuggestedIcons: List<Icon.PackDrawableIcon> = rankSuggestedIcons(app = inputApp, candidates = inputCandidates)

        // Assert
        assertEquals(
            listOf(
                Icon.PackDrawableIcon(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = "google_maps"),
                Icon.PackDrawableIcon(packPackageName = SECOND_ICON_PACK_PACKAGE, drawableName = "maps_alt")
            ),
            actualSuggestedIcons
        )
    }

    @Test
    fun `matches names ignoring case and accents with the Search normalization`() {
        // Arrange
        val inputApp: App = createApp(name = "CAFE", packageName = "com.example.cafe")
        val inputCandidates: List<SuggestedIconCandidate> = listOf(
            SuggestedIconCandidate(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = "cafe_mug", componentName = null),
            SuggestedIconCandidate(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = "tea", componentName = null),
            SuggestedIconCandidate(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = "café", componentName = null)
        )

        // Act
        val actualSuggestedIcons: List<Icon.PackDrawableIcon> = rankSuggestedIcons(app = inputApp, candidates = inputCandidates)

        // Assert
        assertEquals(
            listOf(
                Icon.PackDrawableIcon(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = "café"),
                Icon.PackDrawableIcon(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = "cafe_mug")
            ),
            actualSuggestedIcons
        )
    }

    @Test
    fun `leaves out drawables whose names only share a short prefix with the App name`() {
        // Arrange
        val inputApp: App = createApp(name = "Camera", packageName = "com.example.camera")
        val inputCandidates: List<SuggestedIconCandidate> = listOf(
            SuggestedIconCandidate(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = "car", componentName = null),
            SuggestedIconCandidate(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = "calculator", componentName = null),
            SuggestedIconCandidate(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = "my_camera", componentName = null)
        )

        // Act
        val actualSuggestedIcons: List<Icon.PackDrawableIcon> = rankSuggestedIcons(app = inputApp, candidates = inputCandidates)

        // Assert
        assertEquals(
            listOf(Icon.PackDrawableIcon(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = "my_camera")),
            actualSuggestedIcons
        )
    }

    @Test
    fun `matches an exact short App name but not a longer drawable name`() {
        // Arrange
        val inputApp: App = createApp(name = "TV", packageName = "com.example.tv")
        val inputCandidates: List<SuggestedIconCandidate> = listOf(
            SuggestedIconCandidate(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = "tv_channel", componentName = null),
            SuggestedIconCandidate(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = "tv", componentName = null)
        )

        // Act
        val actualSuggestedIcons: List<Icon.PackDrawableIcon> = rankSuggestedIcons(app = inputApp, candidates = inputCandidates)

        // Assert
        assertEquals(
            listOf(Icon.PackDrawableIcon(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = "tv")),
            actualSuggestedIcons
        )
    }

    @Test
    fun `matches an exact one-character App name`() {
        // Arrange
        val inputApp: App = createApp(name = "X", packageName = "com.example.x")
        val inputCandidates: List<SuggestedIconCandidate> = listOf(
            SuggestedIconCandidate(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = "x_app", componentName = null),
            SuggestedIconCandidate(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = "x", componentName = null)
        )

        // Act
        val actualSuggestedIcons: List<Icon.PackDrawableIcon> = rankSuggestedIcons(app = inputApp, candidates = inputCandidates)

        // Assert
        assertEquals(
            listOf(Icon.PackDrawableIcon(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = "x")),
            actualSuggestedIcons
        )
    }

    @Test
    fun `orders a typo-tolerant name match below a prefix match`() {
        // Arrange
        val inputApp: App = createApp(name = "Camera", packageName = "com.example.camera")
        val inputCandidates: List<SuggestedIconCandidate> = listOf(
            SuggestedIconCandidate(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = "camra", componentName = null),
            SuggestedIconCandidate(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = "cameras", componentName = null)
        )

        // Act
        val actualSuggestedIcons: List<Icon.PackDrawableIcon> = rankSuggestedIcons(app = inputApp, candidates = inputCandidates)

        // Assert
        assertEquals(
            listOf(
                Icon.PackDrawableIcon(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = "cameras"),
                Icon.PackDrawableIcon(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = "camra")
            ),
            actualSuggestedIcons
        )
    }

    @Test
    fun `orders a match with a typo below a prefix match that matches fewer words`() {
        // Arrange
        val inputApp: App = createApp(name = "Google Camera", packageName = "com.example.camera")
        val inputCandidates: List<SuggestedIconCandidate> = listOf(
            SuggestedIconCandidate(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = "google_camra", componentName = null),
            SuggestedIconCandidate(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = "camera_pro", componentName = null)
        )

        // Act
        val actualSuggestedIcons: List<Icon.PackDrawableIcon> = rankSuggestedIcons(app = inputApp, candidates = inputCandidates)

        // Assert
        assertEquals(
            listOf(
                Icon.PackDrawableIcon(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = "camera_pro"),
                Icon.PackDrawableIcon(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = "google_camra")
            ),
            actualSuggestedIcons
        )
    }

    @Test
    fun `ranks label suggestions across packs by name similarity, once each, capped`() {
        // Arrange
        val inputCandidates: List<SuggestedIconCandidate> =
            listOf(SuggestedIconCandidate(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = "musc")) +
                (1..12).map { index -> SuggestedIconCandidate(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = "music_$index") } +
                SuggestedIconCandidate(packPackageName = SECOND_ICON_PACK_PACKAGE, drawableName = "music") +
                SuggestedIconCandidate(packPackageName = SECOND_ICON_PACK_PACKAGE, drawableName = "music")

        // Act
        val actualSuggestedIcons: List<Icon.PackDrawableIcon> =
            rankLabelSuggestedIcons(labelWords = suggestionWordsFor(name = "Music"), candidates = inputCandidates)

        // Assert
        assertEquals(
            listOf(Icon.PackDrawableIcon(packPackageName = SECOND_ICON_PACK_PACKAGE, drawableName = "music")) +
                (1..11).map { index -> Icon.PackDrawableIcon(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = "music_$index") },
            actualSuggestedIcons
        )
    }

    @Test
    fun `caps name-similar suggestions at the name suggestion cap`() {
        // Arrange
        val inputApp: App = createApp(name = "Google", packageName = "com.example.google")
        val inputCandidates: List<SuggestedIconCandidate> =
            (1..13).map { index ->
                SuggestedIconCandidate(
                    packPackageName = TEST_ICON_PACK_PACKAGE,
                    drawableName = "google_$index",
                    componentName = null
                )
            } + SuggestedIconCandidate(
                packPackageName = TEST_ICON_PACK_PACKAGE,
                drawableName = "mapped",
                componentName = inputApp.componentName
            )

        // Act
        val actualSuggestedIcons: List<Icon.PackDrawableIcon> = rankSuggestedIcons(app = inputApp, candidates = inputCandidates)

        // Assert
        assertEquals(
            listOf(Icon.PackDrawableIcon(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = "mapped")) +
                (1..12).map { index ->
                    Icon.PackDrawableIcon(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = "google_$index")
                },
            actualSuggestedIcons
        )
    }

    @Test
    fun `orders a typo-tolerant name match after an exact name match`() {
        // Arrange
        val inputApp: App = createApp(name = "Firefox", packageName = "org.mozilla.firefox")
        val inputCandidates: List<SuggestedIconCandidate> = listOf(
            SuggestedIconCandidate(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = "fireox", componentName = null),
            SuggestedIconCandidate(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = "waterfox", componentName = null),
            SuggestedIconCandidate(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = "firefox", componentName = null)
        )

        // Act
        val actualSuggestedIcons: List<Icon.PackDrawableIcon> = rankSuggestedIcons(app = inputApp, candidates = inputCandidates)

        // Assert
        assertEquals(
            listOf(
                Icon.PackDrawableIcon(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = "firefox"),
                Icon.PackDrawableIcon(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = "fireox")
            ),
            actualSuggestedIcons
        )
    }

    @Test
    fun `keeps the given order within the exact component tier`() {
        // Arrange
        val inputApp: App = createApp(name = "Google Maps", packageName = MAPS_PACKAGE_NAME)
        val inputCandidates: List<SuggestedIconCandidate> = listOf(
            SuggestedIconCandidate(
                packPackageName = SECOND_ICON_PACK_PACKAGE,
                drawableName = "second_exact",
                componentName = inputApp.componentName
            ),
            SuggestedIconCandidate(
                packPackageName = TEST_ICON_PACK_PACKAGE,
                drawableName = "first_exact",
                componentName = inputApp.componentName
            )
        )

        // Act
        val actualSuggestedIcons: List<Icon.PackDrawableIcon> = rankSuggestedIcons(app = inputApp, candidates = inputCandidates)

        // Assert
        assertEquals(
            listOf(
                Icon.PackDrawableIcon(packPackageName = SECOND_ICON_PACK_PACKAGE, drawableName = "second_exact"),
                Icon.PackDrawableIcon(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = "first_exact")
            ),
            actualSuggestedIcons
        )
    }
}
