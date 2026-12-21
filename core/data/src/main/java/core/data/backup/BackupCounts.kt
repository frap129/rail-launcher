package core.data.backup

/** How many Favorites, Folders, widgets and saved Themes a Backup file holds. */
data class BackupCounts(val favorites: Int, val folders: Int, val widgets: Int, val themes: Int)
