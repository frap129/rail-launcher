package core.ui.composables

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

/**
 * Scrolls [listState] to [itemIndex] once when [section] matches [targetSection] and [areRowsLoaded]
 * is true. [areRowsLoaded] reports that the list rows reflect the loaded state, so [itemIndex] is
 * final. The scroll is remembered across recompositions, settings changes and configuration changes,
 * so it never pulls the user back after they scroll away.
 */
@Composable
fun SettingsSectionScrollEffect(listState: LazyListState, section: String?, targetSection: String, areRowsLoaded: Boolean, itemIndex: Int) {
    var isScrolled: Boolean by rememberSaveable(targetSection) { mutableStateOf(false) }
    LaunchedEffect(section, targetSection, areRowsLoaded, itemIndex) {
        if (section == targetSection && areRowsLoaded && !isScrolled) {
            listState.scrollToItem(index = itemIndex)
            isScrolled = true
        }
    }
}
