package core.data.themes

/** A saved Theme: a name, the look [snapshot] describes, whether that look matches the live look and its stored [wallpaper]. */
data class Theme(
    val id: Long,
    val name: String,
    val snapshot: ThemeSnapshot,
    val isCurrent: Boolean,
    val wallpaper: ThemeWallpaper.Stored? = null
)
