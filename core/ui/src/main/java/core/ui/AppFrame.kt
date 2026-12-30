package core.ui

import android.annotation.SuppressLint
import android.net.Uri
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.lifecycle.SavedStateHandle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import core.data.appearance.TextColor
import core.data.files.IOpenedFileKindResolver
import core.data.files.OpenedFileKind
import core.data.icons.IHomeIconCache
import core.data.prefs.IPreferencesRepository
import core.data.prefs.Settings
import core.data.runContained
import core.ui.composables.LocalHomeIconCache
import core.ui.composables.LocalLauncherInputState
import core.ui.composables.synchronizeRowAccessibilityFocus
import core.ui.model.data.Destination
import core.ui.model.data.LauncherInputState
import core.ui.model.data.LauncherSignal
import core.ui.model.data.LauncherSignalRequest
import core.ui.model.data.OneShotValueRequest
import core.ui.model.data.OpenedFileRequest
import core.ui.model.data.POPUPS_FLOATING_BUTTON_SETTINGS_ROUTE
import core.ui.model.data.SETTINGS_MAIN_KEY
import core.ui.model.data.SETTINGS_MAIN_ROUTE
import core.ui.model.data.SETTINGS_ROUTE_PATTERN
import core.ui.model.data.SETTINGS_SCREEN_ARGUMENT
import core.ui.model.data.THEMES_SETTINGS_KEY
import core.ui.model.data.THEMES_SETTINGS_ROUTE
import core.ui.model.data.THEME_EDITOR_ROUTE_PATTERN
import core.ui.model.data.createBackupOpenRequest
import core.ui.model.data.createThemeImportOpenRequest
import core.ui.model.data.narrowSearchToHome
import core.ui.theme.AppTheme
import core.ui.theme.LocalResolvedAppearance
import core.ui.theme.isDarkSurface
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.koin.androidx.compose.KoinAndroidContext
import org.koin.compose.koinInject
import org.koin.core.annotation.KoinExperimentalAPI
import timber.log.Timber

/** Resolves Home or onboarding from the stored completion preference. */
internal fun resolveStartDestination(isOnboardingCompleted: Boolean, onboardingRoute: String, homeRoute: String): String =
    if (isOnboardingCompleted) homeRoute else onboardingRoute

/**
 * Returns to [route], navigating to it when it is not on the back stack. While [route] is already
 * shown nothing navigates, so its entry is never replaced, keeping its ViewModels and their state.
 * [popUpToRoute] removes the flow that is finishing when [route] is not already on the back stack.
 */
fun showDestination(navController: NavController, route: String, popUpToRoute: String? = null) {
    val currentRoute: String? = navController.currentBackStackEntry?.destination?.route
    if (currentRoute == route) {
        return
    }
    val routeOnBackStack: Boolean = navController.popBackStack(route, inclusive = false)
    if (!routeOnBackStack) {
        navController.navigate(route) {
            if (popUpToRoute != null) {
                popUpTo(popUpToRoute) { inclusive = true }
            }
            launchSingleTop = true
        }
    }
}

/** Opens the Gestures and Pop-ups settings screen scrolled to the Floating button's rows. */
fun NavController.openFloatingButtonSettings() {
    navigate(route = POPUPS_FLOATING_BUTTON_SETTINGS_ROUTE)
}

/*
 * This is the root composable for this application. It creates a NavHost
 * within an AppFrame, allowing any screen or flow that is in the
 * `destinations` list to be accessed.
 */
@SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
@OptIn(ExperimentalComposeUiApi::class, KoinExperimentalAPI::class)
@Composable
fun App(
    destinations: List<Destination>,
    homeRoute: String,
    onboardingRoute: String,
    launcherSignals: Flow<LauncherSignal>,
    openedFileRequests: Flow<OpenedFileRequest>,
    onOpenedFileHandled: (OpenedFileRequest) -> Unit,
    wallpaperColorHints: Int?,
    onDestinationChanged: (route: String?, isWallpaperBacked: Boolean, isSurfaceDark: Boolean, textColor: TextColor) -> Unit
) {
    val navController: NavHostController = rememberNavController()
    val currentBackStackEntry: NavBackStackEntry? by navController.currentBackStackEntryAsState()
    val latestBackStackEntry: State<NavBackStackEntry?> = rememberUpdatedState(currentBackStackEntry)
    val isWallpaperBacked: Boolean = currentBackStackEntry?.destination?.route
        ?.let { route -> destinations.find { destination -> destination.route == route } }
        ?.isWallpaperBacked ?: false
    val currentOnDestinationChanged by rememberUpdatedState(onDestinationChanged)
    AppTheme(wallpaperColorHints = wallpaperColorHints) {
        val isSurfaceDark: Boolean = MaterialTheme.colorScheme.surface.isDarkSurface()
        val textColor: TextColor = LocalResolvedAppearance.current.textColor
        val currentRoute: String? = currentBackStackEntry?.destination?.route
        LaunchedEffect(currentBackStackEntry, isSurfaceDark, textColor) {
            if (currentBackStackEntry != null) {
                currentOnDestinationChanged(currentRoute, isWallpaperBacked, isSurfaceDark, textColor)
            }
        }
        KoinAndroidContext {
            val preferencesRepository: IPreferencesRepository = koinInject()
            val graphStartDestination: String? by produceState<String?>(
                initialValue = null,
                preferencesRepository,
                homeRoute,
                onboardingRoute
            ) {
                value = resolveStartDestination(
                    isOnboardingCompleted = preferencesRepository.settings.first().onboardingCompleted,
                    onboardingRoute = onboardingRoute,
                    homeRoute = homeRoute
                )
            }
            val resolvedStartDestination: String? = graphStartDestination
            if (resolvedStartDestination == null) {
                Surface(modifier = Modifier.fillMaxSize()) {}
            } else {
                AppNavHost(
                    destinations = destinations,
                    navController = navController,
                    startDestination = resolvedStartDestination,
                    homeRoute = homeRoute,
                    onboardingRoute = onboardingRoute,
                    preferencesRepository = preferencesRepository,
                    latestBackStackEntry = latestBackStackEntry,
                    launcherSignals = launcherSignals,
                    openedFileRequests = openedFileRequests,
                    onOpenedFileHandled = onOpenedFileHandled
                )
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class, KoinExperimentalAPI::class)
@Composable
private fun AppNavHost(
    destinations: List<Destination>,
    navController: NavHostController,
    startDestination: String,
    homeRoute: String,
    onboardingRoute: String,
    preferencesRepository: IPreferencesRepository,
    latestBackStackEntry: State<NavBackStackEntry?>,
    launcherSignals: Flow<LauncherSignal>,
    openedFileRequests: Flow<OpenedFileRequest>,
    onOpenedFileHandled: (OpenedFileRequest) -> Unit
) {
    val homeIconCache: IHomeIconCache = koinInject()
    val openedFileKindResolver: IOpenedFileKindResolver = koinInject()
    val launcherInputState: LauncherInputState = koinInject()
    CompositionLocalProvider(
        LocalHomeIconCache provides homeIconCache,
        LocalLauncherInputState provides launcherInputState
    ) {
        synchronizeRowAccessibilityFocus {
            NavHost(
                modifier = Modifier.semantics { testTagsAsResourceId = true },
                navController = navController,
                startDestination = startDestination
            ) {
                destinations.forEach { destination: Destination ->
                    composable(
                        route = destination.route,
                        content = { navBackStackEntry ->
                            destination.content(navController, navBackStackEntry)
                        },
                        deepLinks = destination.deepLinks,
                        arguments = destination.arguments,
                        enterTransition = destination.enterTransition,
                        exitTransition = destination.exitTransition
                    )
                }
            }
            LauncherSignalEffect(
                navController = navController,
                homeRoute = homeRoute,
                onboardingRoute = onboardingRoute,
                preferencesRepository = preferencesRepository,
                latestBackStackEntry = latestBackStackEntry,
                launcherSignals = launcherSignals
            )
            SendOpenedFileRequestEffect(
                navController = navController,
                openedFileRequests = openedFileRequests,
                openedFileKindResolver = openedFileKindResolver,
                onFileOpenHandled = onOpenedFileHandled
            )
        }
    }
}

/** Incomplete onboarding stays ahead of launcher signals until Skip or Finish persists completion. */
internal fun shouldKeepOnboarding(currentRoute: String?, onboardingRoute: String, isOnboardingCompleted: Boolean?): Boolean =
    currentRoute == onboardingRoute && isOnboardingCompleted != true

/**
 * Shows the Backup preview or Theme import preview for each file another app opened or shared. The
 * file is read with the read grant the sending app attached to the activity's intent, so the preview
 * starts while that grant lasts and only the URI travels through the one-shot request. Provider reads
 * run off the main thread; an unresolved viewed file keeps the Backup preview and an unresolved
 * shared file goes to the Theme import preview, which reports that it is not a Rail theme. Each
 * opened preview reports its request handled, so recreation opens it only once.
 */
@Composable
internal fun SendOpenedFileRequestEffect(
    navController: NavHostController,
    openedFileRequests: Flow<OpenedFileRequest>,
    openedFileKindResolver: IOpenedFileKindResolver,
    onFileOpenHandled: (OpenedFileRequest) -> Unit
) {
    LaunchedEffect(navController, openedFileRequests, openedFileKindResolver) {
        openedFileRequests.collectLatest { request: OpenedFileRequest ->
            runContained(message = "Could not open the file from another app") {
                val resolvedKind: OpenedFileKind? = openedFileKindResolver.resolveKind(uri = request.uri)
                val opened: Boolean = when (resolvedKind ?: request.fallbackKind()) {
                    OpenedFileKind.BACKUP -> openBackupPreview(navController = navController, backupUri = request.uri)
                    OpenedFileKind.THEME -> openThemeImportPreview(navController = navController, themeUri = request.uri)
                }
                if (opened) onFileOpenHandled(request)
            }
        }
    }
}

private fun OpenedFileRequest.fallbackKind(): OpenedFileKind = if (isShared) OpenedFileKind.THEME else OpenedFileKind.BACKUP

/** Opens the Backup preview, above a Theme editor on the back stack so Back returns to its unsaved draft. */
private fun openBackupPreview(navController: NavHostController, backupUri: Uri): Boolean {
    if (navController.hasThemeEditorOnBackStack()) {
        navController.pushSettingsScreen(route = SETTINGS_MAIN_ROUTE, screenKey = SETTINGS_MAIN_KEY)
    } else {
        showDestination(navController = navController, route = SETTINGS_MAIN_ROUTE)
    }
    return requestPreview(
        entry = navController.currentBackStackEntry,
        uri = backupUri,
        warningMessage = "Could not open the Backup preview because Settings did not open",
        createRequest = ::createBackupOpenRequest
    )
}

private fun openThemeImportPreview(navController: NavHostController, themeUri: Uri): Boolean {
    navController.pushSettingsScreen(route = THEMES_SETTINGS_ROUTE, screenKey = THEMES_SETTINGS_KEY)
    return requestPreview(
        entry = navController.currentBackStackEntry?.takeIf { entry: NavBackStackEntry ->
            entry.isSettingsScreen(screenKey = THEMES_SETTINGS_KEY)
        },
        uri = themeUri,
        warningMessage = "Could not open the Theme import preview because Themes did not open",
        createRequest = ::createThemeImportOpenRequest
    )
}

private fun requestPreview(
    entry: NavBackStackEntry?,
    uri: Uri,
    warningMessage: String,
    createRequest: (SavedStateHandle) -> OneShotValueRequest<Uri>
): Boolean {
    if (entry == null) {
        Timber.w(warningMessage)
        return false
    }
    createRequest(entry.savedStateHandle).request(value = uri)
    return true
}

/** Navigates to [route] above the current entry, unless that entry already shows its [screenKey]. */
private fun NavHostController.pushSettingsScreen(route: String, screenKey: String) {
    if (currentBackStackEntry?.isSettingsScreen(screenKey = screenKey) != true) navigate(route = route)
}

private fun NavHostController.hasThemeEditorOnBackStack(): Boolean = runCatching { getBackStackEntry(THEME_EDITOR_ROUTE_PATTERN) }.isSuccess

private fun NavBackStackEntry.isSettingsScreen(screenKey: String): Boolean = destination.route == SETTINGS_ROUTE_PATTERN &&
    arguments?.getString(SETTINGS_SCREEN_ARGUMENT) == screenKey

@Composable
internal fun LauncherSignalEffect(
    navController: NavHostController,
    homeRoute: String,
    onboardingRoute: String,
    preferencesRepository: IPreferencesRepository,
    latestBackStackEntry: State<NavBackStackEntry?>,
    launcherSignals: Flow<LauncherSignal>
) {
    val onboardingCompletedFlow: Flow<Boolean> = remember(preferencesRepository) {
        preferencesRepository.settings.map { settings: Settings -> settings.onboardingCompleted }
    }
    val isOnboardingCompleted: Boolean? by onboardingCompletedFlow.collectAsState(initial = null)
    LaunchedEffect(navController, launcherSignals) {
        launcherSignals.collect { signal: LauncherSignal ->
            val currentRoute: String? = latestBackStackEntry.value?.destination?.route
            if (
                shouldKeepOnboarding(
                    currentRoute = currentRoute,
                    onboardingRoute = onboardingRoute,
                    isOnboardingCompleted = isOnboardingCompleted
                )
            ) {
                return@collect
            }
            val wasShowingHome: Boolean = currentRoute == homeRoute
            if (signal !is LauncherSignal.TypedCharacter) {
                showDestination(navController = navController, route = homeRoute)
            }
            val signalForLauncher: LauncherSignal = if (signal is LauncherSignal.Home) {
                signal.narrowSearchToHome(isShowingHome = wasShowingHome)
            } else {
                signal
            }
            LauncherSignalRequest(
                savedStateHandle = navController.getBackStackEntry(homeRoute).savedStateHandle
            ).request(signal = signalForLauncher)
        }
    }
}
