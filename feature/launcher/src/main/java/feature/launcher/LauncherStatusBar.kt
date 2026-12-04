package feature.launcher

/**
 * Whether Home or the App List is shown with no Pop-up covering it. Search, Loading and an open
 * Pop-up leave the status bar to the surface they show.
 */
internal fun isHomeOrAppListShown(uiState: LauncherUiState, isPopupOpen: Boolean): Boolean =
    !isPopupOpen && (uiState is LauncherUiState.Home || uiState is LauncherUiState.AppList)
