package core.ui.composables

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import core.data.prefs.SearchEngine
import core.ui.R
import core.ui.search.SearchContactsUiEvent
import kotlinx.coroutines.flow.Flow

/** The Live web suggestions row, unavailable while the Search engine offers no suggestions. */
@Composable
fun SearchWebSuggestionsSwitchRow(
    checked: Boolean,
    searchEngine: SearchEngine,
    onCheckedChange: (Boolean) -> Unit,
    leadingIcon: ImageVector? = null,
    containerColor: Color = settingsRowContainerColor
) {
    val hasSuggestionEngine: Boolean = searchEngine.offersSuggestions
    SettingsSwitchRow(
        title = stringResource(R.string.search_web_suggestions),
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = hasSuggestionEngine,
        supportingText = stringResource(
            if (hasSuggestionEngine) {
                R.string.search_web_suggestions_summary
            } else {
                R.string.search_web_suggestions_unavailable
            }
        ),
        leadingIcon = leadingIcon,
        containerColor = containerColor
    )
}

/**
 * The Contact results row, asking for the Contacts permission when it turns on and explaining a
 * permanent denial, like the Search settings screen.
 */
@Composable
fun SearchContactsSwitchRow(
    checked: Boolean,
    events: Flow<SearchContactsUiEvent>,
    onCheckedChange: (Boolean) -> Unit,
    onPermissionResult: (granted: Boolean, canAskAgain: Boolean) -> Unit,
    onRefreshPermission: () -> Unit,
    leadingIcon: ImageVector? = null,
    containerColor: Color = settingsRowContainerColor
) {
    val permissionState: PermissionRequestState =
        rememberPermissionRequestState(RuntimePermission.Contacts) { granted: Boolean, canAskAgain: Boolean ->
            onPermissionResult(granted, canAskAgain)
        }
    LaunchedEffect(events) {
        events.collect { event: SearchContactsUiEvent ->
            when (event) {
                SearchContactsUiEvent.RequestContactsPermission -> permissionState.launch()
                SearchContactsUiEvent.ShowContactsPermissionDenied -> permissionState.showDenied()
            }
        }
    }
    OnResume {
        onRefreshPermission()
    }
    SettingsSwitchRow(
        title = stringResource(R.string.search_contacts),
        checked = checked,
        onCheckedChange = onCheckedChange,
        supportingText = stringResource(R.string.search_contacts_summary),
        leadingIcon = leadingIcon,
        containerColor = containerColor
    )
    PermissionDeniedDialog(permissionState)
}
