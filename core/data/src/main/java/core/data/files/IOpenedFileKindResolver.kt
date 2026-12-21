package core.data.files

import android.net.Uri

/** What kind of Rail file a content URI another App opened or shared holds. */
enum class OpenedFileKind {
    BACKUP,
    THEME
}

/**
 * Tells a Backup file from a Theme file for a content URI another App opened or shared: the path
 * extension settles it, while the provider display-name and Manifest reads run off the main thread.
 */
interface IOpenedFileKindResolver {
    /**
     * The kind [uri]'s path, provider name or Manifest tells, or null for a non-content URI or
     * when nothing tells them apart.
     */
    suspend fun resolveKind(uri: Uri): OpenedFileKind?
}
