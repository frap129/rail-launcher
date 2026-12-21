package core.data.files

import android.content.Context
import java.io.File

/** A private directory Rail keeps its own asset files in under [context]'s files directory. */
internal enum class PrivateAssetDirectory(val directoryName: String) {
    ICONS(directoryName = "icons"),
    FONTS(directoryName = "fonts"),
    WALLPAPERS(directoryName = "theme-wallpapers");

    fun liveDirectory(context: Context): File = File(context.filesDir, directoryName)
}

/** The suffix of a temporary file written before it is renamed into place. */
internal const val PRIVATE_FILE_TEMP_SUFFIX: String = ".tmp"
