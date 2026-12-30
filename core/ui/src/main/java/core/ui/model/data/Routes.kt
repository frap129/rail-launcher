package core.ui.model.data

/** Route of the Home (launcher) destination. */
const val LAUNCHER_ROUTE: String = "launcher"

/** Route of the first-run and replayable onboarding flow. */
const val ONBOARDING_ROUTE: String = "onboarding"

/** Route root of the Settings screens. */
const val SETTINGS_ROUTE: String = "settings"

/** The Rail Settings main screen key under [SETTINGS_ROUTE]. */
const val SETTINGS_MAIN_KEY: String = "main"

/** The Rail Settings main screen. */
const val SETTINGS_MAIN_ROUTE: String = "$SETTINGS_ROUTE/$SETTINGS_MAIN_KEY"

/** The route argument naming the Settings screen under [SETTINGS_ROUTE]. */
const val SETTINGS_SCREEN_ARGUMENT: String = "screen"

/** The route argument naming the Settings section under [SETTINGS_ROUTE]. */
const val SETTINGS_SECTION_ARGUMENT: String = "section"

/** The Settings destination route with its screen and optional section arguments. */
const val SETTINGS_ROUTE_PATTERN: String =
    "$SETTINGS_ROUTE/{$SETTINGS_SCREEN_ARGUMENT}?$SETTINGS_SECTION_ARGUMENT={$SETTINGS_SECTION_ARGUMENT}"

/** The Themes screen key under [SETTINGS_ROUTE]. */
const val THEMES_SETTINGS_KEY: String = "themes"

/** The Themes screen. */
const val THEMES_SETTINGS_ROUTE: String = "$SETTINGS_ROUTE/$THEMES_SETTINGS_KEY"

/** The Widgets settings screen. */
const val WIDGETS_SETTINGS_ROUTE: String = "$SETTINGS_ROUTE/widgets"

/** The Widgets settings section holding the Media Player rows. */
const val MEDIA_PLAYER_SETTINGS_SECTION: String = "media"

/** The Widgets settings screen scrolled to the Media Player section. */
const val WIDGETS_MEDIA_SETTINGS_ROUTE: String = "$WIDGETS_SETTINGS_ROUTE?$SETTINGS_SECTION_ARGUMENT=$MEDIA_PLAYER_SETTINGS_SECTION"

/** The Search screen key under [SETTINGS_ROUTE]. */
const val SEARCH_SETTINGS_KEY: String = "search"

/** The Search settings screen. */
const val SEARCH_SETTINGS_ROUTE: String = "$SETTINGS_ROUTE/$SEARCH_SETTINGS_KEY"

/** The Gestures and Pop-ups screen key under [SETTINGS_ROUTE]. */
const val POPUPS_SETTINGS_KEY: String = "popups"

/** The Gestures and Pop-ups settings screen. */
const val POPUPS_SETTINGS_ROUTE: String = "$SETTINGS_ROUTE/$POPUPS_SETTINGS_KEY"

/** The Gestures and Pop-ups settings section holding the Floating button's rows. */
const val FLOATING_BUTTON_SETTINGS_SECTION: String = "floating_button"

/** The Gestures and Pop-ups settings screen scrolled to the Floating button's rows. */
const val POPUPS_FLOATING_BUTTON_SETTINGS_ROUTE: String =
    "$POPUPS_SETTINGS_ROUTE?$SETTINGS_SECTION_ARGUMENT=$FLOATING_BUTTON_SETTINGS_SECTION"

/** The Theme editor screen. */
const val THEME_EDITOR_ROUTE: String = "theme_editor"

/** The route argument naming the saved Theme the Theme editor edits; [NO_THEME_ID] creates a new Theme. */
const val THEME_EDITOR_THEME_ID_ARGUMENT: String = "themeId"

/** The Theme editor route with its optional saved Theme id. */
const val THEME_EDITOR_ROUTE_PATTERN: String = "$THEME_EDITOR_ROUTE?$THEME_EDITOR_THEME_ID_ARGUMENT={$THEME_EDITOR_THEME_ID_ARGUMENT}"

/** The saved Theme id that opens the Theme editor for a new Theme. */
const val NO_THEME_ID: Long = -1L

/** The Theme editor route editing the saved Theme [themeId]. */
fun themeEditorRoute(themeId: Long): String = "$THEME_EDITOR_ROUTE?$THEME_EDITOR_THEME_ID_ARGUMENT=$themeId"
