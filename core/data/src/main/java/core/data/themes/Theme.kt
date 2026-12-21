package core.data.themes

/** A saved Theme: a name, the look [snapshot] describes and whether that look matches the live look. */
data class Theme(val id: Long, val name: String, val snapshot: ThemeSnapshot, val isCurrent: Boolean)
