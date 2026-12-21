package core.data.themes

import core.data.appearance.FontId
import core.data.files.DownloadsFileSpec
import core.data.files.ExportedFile
import core.data.files.FileExportRunner
import core.data.files.FileShareRequest
import core.data.files.IDownloadsFileWriter
import core.data.fonts.IImportedFontStore
import core.data.time.IClockSource
import core.data.wallpapers.IThemeWallpaperStore
import java.io.File
import java.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

private const val THEME_FILE_NAME_PREFIX: String = "rail-theme-"

class IThemeExportRepositoryImpl(
    private val clockSource: IClockSource,
    private val importedFontStore: IImportedFontStore,
    private val themeFileWriter: IThemeFileWriter,
    private val wallpaperStore: IThemeWallpaperStore,
    private val downloadsFileWriter: IDownloadsFileWriter,
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
) : IThemeExportRepository {
    private val exportState: MutableStateFlow<ThemeExportState> = MutableStateFlow(ThemeExportState.Idle)
    private val exportRunner: FileExportRunner = FileExportRunner(
        scope = scope,
        dispatcher = dispatcher,
        description = "Theme file"
    )

    override val state: StateFlow<ThemeExportState> = exportState.asStateFlow()

    override val shareRequests: Flow<FileShareRequest> = exportRunner.shareRequests

    override fun saveThemeToFile(theme: Theme) = exportTheme(theme = theme, share = false)

    override fun shareTheme(theme: Theme) = exportTheme(theme = theme, share = true)

    override fun reportShareFailure() {
        exportState.update { current: ThemeExportState ->
            if (current is ThemeExportState.Written) {
                ThemeExportState.ShareFailed(
                    leftOutFontNames = current.leftOutFontNames,
                    isWallpaperLeftOut = current.isWallpaperLeftOut
                )
            } else {
                current
            }
        }
    }

    private fun exportTheme(theme: Theme, share: Boolean) {
        exportRunner.run(
            state = exportState,
            running = ThemeExportState.Running,
            failed = ThemeExportState.Failed,
            failureMessage = "Could not export the Theme"
        ) {
            writeThemeFile(theme = theme, share = share)
        }
    }

    private suspend fun writeThemeFile(theme: Theme, share: Boolean) {
        val createdAt: Instant = clockSource.now()
        val fontFiles: Map<FontId, File> = readUsedFontFiles(snapshot = theme.snapshot)
        val wallpaperInput: ThemeFileWallpaperInput? = theme.wallpaper?.let { wallpaper: ThemeWallpaper.Stored ->
            ThemeFileWallpaperInput(file = wallpaperStore.file(wallpaper = wallpaper))
        }
        val plan: ThemeFilePlan = themeFileWriter.prepare(
            name = theme.name,
            snapshot = theme.snapshot,
            createdAt = createdAt,
            fontFiles = fontFiles,
            wallpaper = wallpaperInput
        ) ?: run {
            exportState.value = ThemeExportState.Failed
            return
        }
        val written: ExportedFile? = downloadsFileWriter.write(spec = themeFileSpec(createdAt = createdAt)) { output ->
            themeFileWriter.write(output = output, plan = plan)
        }
        if (written == null) {
            exportState.value = ThemeExportState.Failed
            return
        }
        exportState.value = ThemeExportState.Written(
            displayName = written.displayName,
            leftOutFontNames = plan.leftOutFontNames,
            isWallpaperLeftOut = plan.isWallpaperLeftOut
        )
        if (share) exportRunner.publishShareRequest(contentUri = written.contentUri)
    }

    private suspend fun readUsedFontFiles(snapshot: ThemeSnapshot): Map<FontId, File> = snapshot.usedImportedFontIds()
        .mapNotNull { fontId -> importedFontStore.fontFile(fontId = fontId)?.let { file -> fontId to file } }
        .toMap()

    private fun themeFileSpec(createdAt: Instant): DownloadsFileSpec = DownloadsFileSpec(
        fileNamePrefix = THEME_FILE_NAME_PREFIX,
        fileExtension = ThemeFileFormat.FILE_EXTENSION,
        mimeType = ThemeFileFormat.MIME_TYPE,
        createdAt = createdAt
    )
}
