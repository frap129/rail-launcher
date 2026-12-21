package core.data.themes

import android.content.res.AssetManager

/** A read-only Theme Rail ships as a bundled manifest, with [id] naming its manifest and name string. */
data class ReadyMadeTheme(val id: String, val snapshot: ThemeSnapshot, val isCurrent: Boolean)

/** The assets directory holding the bundled ready-made Theme manifests. */
private const val READY_MADE_THEMES_ASSET_DIRECTORY: String = "ready_made_themes"

/** The file-name suffix of a bundled ready-made Theme manifest. */
private const val READY_MADE_THEME_MANIFEST_SUFFIX: String = ".json"

/** The ready-made Theme id of the bundled manifest file [fileName], or null when [fileName] is not a manifest. */
internal fun readyMadeThemeId(fileName: String): String? {
    if (!fileName.endsWith(READY_MADE_THEME_MANIFEST_SUFFIX)) return null
    return fileName.removeSuffix(READY_MADE_THEME_MANIFEST_SUFFIX).takeIf { id -> id.isNotEmpty() }
}

/** Every bundled ready-made Theme id in [assets], sorted. */
fun readyMadeThemeIds(assets: AssetManager): List<String> = assets.list(READY_MADE_THEMES_ASSET_DIRECTORY).orEmpty()
    .mapNotNull(::readyMadeThemeId)
    .sorted()

/** The asset path of the bundled manifest for the ready-made Theme [id]. */
internal fun readyMadeThemeManifestPath(id: String): String = "$READY_MADE_THEMES_ASSET_DIRECTORY/$id$READY_MADE_THEME_MANIFEST_SUFFIX"

/** The manifest JSON text of the bundled ready-made Theme [id], read from [assets]. */
fun readyMadeThemeManifestJson(assets: AssetManager, id: String): String = assets.open(readyMadeThemeManifestPath(id = id))
    .bufferedReader(Charsets.UTF_8)
    .use { reader -> reader.readText() }
