package core.data.files

import android.content.Context
import java.io.File

/** A private directory Rail keeps its own asset files in under [context]'s files directory. */
internal enum class PrivateAssetDirectory(val directoryName: String) {
    ICONS(directoryName = "icons"),
    FONTS(directoryName = "fonts");

    fun liveDirectory(context: Context): File = File(context.filesDir, directoryName)
}
