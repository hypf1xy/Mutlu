package com.hafif.launcher.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.hafif.launcher.R
import com.hafif.launcher.bridge.LauncherSettings
import com.hafif.launcher.platform.GestureAction
import com.hafif.launcher.ui.LauncherStateHolder
import com.hafif.launcher.ui.LauncherUiState

@Composable
internal fun SearchSettingsPage(
    settings: LauncherSettings,
    uiState: LauncherUiState,
    stateHolder: LauncherStateHolder,
    highlightedId: String?,
    highlightNonce: Int,
    onBack: () -> Unit,
) {
    SettingsPageScaffold(stringResource(R.string.settings_search), onBack) {
        SettingsGroupCard {
            HighlightableTarget("search.show_bar", highlightedId, highlightNonce) {
                Column {
                    SwitchPref(
                        label = stringResource(R.string.pref_show_home_search_bar),
                        checked = uiState.showHomeSearchBar,
                        onCheckedChange = stateHolder::setShowHomeSearchBar,
                    )
                    Text(
                        text = stringResource(R.string.pref_show_home_search_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            HighlightableTarget("search.position", highlightedId, highlightNonce) {
                SwitchPref(
                    label = stringResource(R.string.pref_search_bottom),
                    checked = settings.searchBarBottom,
                    onCheckedChange = { c -> stateHolder.updateSettings { it.copy(searchBarBottom = c) } },
                )
            }
        }
    }
}

@Composable
internal fun GesturesSettingsPage(
    uiState: LauncherUiState,
    stateHolder: LauncherStateHolder,
    highlightedId: String?,
    highlightNonce: Int,
    onBack: () -> Unit,
) {
    val drawerReachable = uiState.showHomeSearchBar ||
        uiState.doubleTapAction == GestureAction.Drawer ||
        uiState.swipeDownAction == GestureAction.Drawer ||
        uiState.swipeUpAction == GestureAction.Drawer ||
        uiState.doubleTapAction == GestureAction.Search ||
        uiState.swipeDownAction == GestureAction.Search ||
        uiState.swipeUpAction == GestureAction.Search

    SettingsPageScaffold(stringResource(R.string.settings_gestures), onBack) {
        SettingsGroupCard {
            HighlightableTarget("gestures.double_tap", highlightedId, highlightNonce) {
                GestureSelectorRow(
                    title = stringResource(R.string.pref_gesture_double_tap),
                    selected = uiState.doubleTapAction,
                    onSelect = stateHolder::setDoubleTapAction,
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            HighlightableTarget("gestures.swipe_down", highlightedId, highlightNonce) {
                GestureSelectorRow(
                    title = stringResource(R.string.pref_gesture_swipe_down),
                    selected = uiState.swipeDownAction,
                    onSelect = stateHolder::setSwipeDownAction,
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            HighlightableTarget("gestures.swipe_up", highlightedId, highlightNonce) {
                GestureSelectorRow(
                    title = stringResource(R.string.pref_gesture_swipe_up),
                    selected = uiState.swipeUpAction,
                    onSelect = stateHolder::setSwipeUpAction,
                )
            }
            if (!drawerReachable) {
                Text(
                    text = stringResource(R.string.gesture_drawer_unreachable_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
        SettingsGroupCard {
            HighlightableTarget("gestures.accessibility", highlightedId, highlightNonce) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(
                            if (uiState.accessibilityEnabled) {
                                R.string.pref_accessibility_status_on
                            } else {
                                R.string.pref_accessibility_status_off
                            },
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                    OutlinedButton(onClick = stateHolder::openAccessibilitySettings) {
                        Text(stringResource(R.string.pref_open_accessibility))
                    }
                }
            }
        }
    }
}
