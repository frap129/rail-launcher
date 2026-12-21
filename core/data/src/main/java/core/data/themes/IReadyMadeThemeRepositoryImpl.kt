package core.data.themes

import android.content.Context
import android.content.res.AssetManager
import core.data.fonts.IImportedFontStore
import core.data.fonts.ImportedFont
import core.data.icons.IIconRepository
import core.data.icons.model.IconPack
import core.data.room.dao.ThemeDao
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import timber.log.Timber

private data class ReadyMadeThemeManifest(val id: String, val snapshot: ThemeSnapshot)

class IReadyMadeThemeRepositoryImpl(
    private val context: Context,
    private val themeDao: ThemeDao,
    private val iconRepository: IIconRepository,
    private val importedFontStore: IImportedFontStore,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
) : IReadyMadeThemeRepository {
    override val themes: Flow<List<ReadyMadeTheme>> = flow {
        val manifests: List<ReadyMadeThemeManifest> = withContext(dispatcher) {
            readManifests(assets = context.assets)
        }
        emitAll(
            combine(
                themeDao.observeThemeAndLookChanges().map { themeDao.readLiveSnapshot() },
                iconRepository.iconPacks,
                importedFontStore.importedFonts
            ) { liveLook: ThemeSnapshot, _: Set<IconPack>, importedFonts: List<ImportedFont>? ->
                val availableLook: AvailableThemeLook? = availableThemeLook(
                    liveLook = liveLook,
                    iconRepository = iconRepository,
                    importedFonts = importedFonts
                )
                manifests.map { manifest: ReadyMadeThemeManifest ->
                    ReadyMadeTheme(
                        id = manifest.id,
                        snapshot = manifest.snapshot,
                        isCurrent = manifest.snapshot.matchesThemeLook(availableLook = availableLook)
                    )
                }
            }
        )
    }
}

private fun readManifests(assets: AssetManager): List<ReadyMadeThemeManifest> = try {
    readyMadeThemeIds(assets = assets)
        .mapNotNull { id: String -> readManifest(assets = assets, id = id) }
} catch (exception: IOException) {
    Timber.w(exception, "Could not read the ready-made Theme manifests")
    emptyList()
}

private fun readManifest(assets: AssetManager, id: String): ReadyMadeThemeManifest? {
    val json: String = try {
        readyMadeThemeManifestJson(assets = assets, id = id)
    } catch (exception: IOException) {
        Timber.w(exception, "Could not read the ready-made Theme manifest %s", id)
        return null
    }
    val snapshot: ThemeSnapshot? = parseBundledThemeSnapshot(json = json)
    if (snapshot == null) {
        Timber.w("Skipping unreadable ready-made Theme manifest %s", id)
        return null
    }
    return ReadyMadeThemeManifest(id = id, snapshot = snapshot)
}
