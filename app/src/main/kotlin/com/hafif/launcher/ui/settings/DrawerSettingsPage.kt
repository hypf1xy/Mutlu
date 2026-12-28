package com.hafif.launcher.ui.settings

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.hafif.launcher.R
import com.hafif.launcher.bridge.LauncherSettings
import com.hafif.launcher.bridge.ThemeMode
import com.hafif.launcher.platform.AccentPalette
import com.hafif.launcher.platform.NotificationBadgeMode
import com.hafif.launcher.ui.LauncherStateHolder
import com.hafif.launcher.ui.LauncherUiState
import com.hafif.launcher.ui.theme.accentSwatchColor
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DrawerSettingsPage(
    settings: LauncherSettings,
    uiState: LauncherUiState,
    stateHolder: LauncherStateHolder,
    highlightedId: String?,
    highlightNonce: Int,
    onBack: () -> Unit,
) {
    val dynamicActive = settings.useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    SettingsPageScaffold(stringResource(R.string.settings_drawer), onBack) {
        DrawerLivePreviewCard(settings = settings, uiState = uiState)
        SettingsGroupCard {
            HighlightableTarget("drawer.labels", highlightedId, highlightNonce) {
                SwitchPref(
                    label = stringResource(R.string.pref_drawer_labels),
                    checked = settings.showDrawerLabels,
                    onCheckedChange = { c -> stateHolder.updateSettings { it.copy(showDrawerLabels = c) } },
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            HighlightableTarget("drawer.suggested", highlightedId, highlightNonce) {
                SwitchPref(
                    label = stringResource(R.string.pref_drawer_suggested),
                    checked = uiState.showDrawerSuggested,
                    onCheckedChange = stateHolder::setShowDrawerSuggested,
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            HighlightableTarget("drawer.recent", highlightedId, highlightNonce) {
                SwitchPref(
                    label = stringResource(R.string.pref_drawer_recent),
                    checked = uiState.showDrawerRecent,
                    onCheckedChange = stateHolder::setShowDrawerRecent,
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            HighlightableTarget("drawer.bottom_aligned", highlightedId, highlightNonce) {
                SwitchPref(
                    label = stringResource(R.string.pref_drawer_bottom_aligned),
                    checked = uiState.drawerBottomAligned,
                    onCheckedChange = stateHolder::setDrawerBottomAligned,
                )
            }
            HighlightableTarget("drawer.columns", highlightedId, highlightNonce) {
                Column {
                    Text(
                        text = stringResource(R.string.pref_drawer_columns),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0, 3, 4, 5, 6).forEach { cols ->
                            FilterChip(
                                selected = uiState.drawerColumns == cols,
                                onClick = { stateHolder.setDrawerColumns(cols) },
                                label = {
                                    Text(
                                        if (cols == 0) stringResource(R.string.cols_auto) else cols.toString(),
                                    )
                                },
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            HighlightableTarget("drawer.row_spacing", highlightedId, highlightNonce) {
                SliderPref(
                    labelFor = { stringResource(R.string.pref_drawer_row_spacing, it) },
                    value = uiState.drawerRowSpacingDp.toFloat(),
                    range = 8f..28f,
                    steps = 9,
                    onCommitted = { v -> stateHolder.setDrawerRowSpacingDp(v.roundToInt()) },
                )
            }
            HighlightableTarget("drawer.label_size", highlightedId, highlightNonce) {
                SliderPref(
                    labelFor = { stringResource(R.string.pref_drawer_label_size, it) },
                    value = uiState.drawerLabelSizeSp.toFloat(),
                    range = 10f..15f,
                    steps = 4,
                    onCommitted = { v -> stateHolder.setDrawerLabelSizeSp(v.roundToInt()) },
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            HighlightableTarget("drawer.notification_dots", highlightedId, highlightNonce) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.badge_mode_label),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            NotificationBadgeMode.Off to R.string.badge_mode_off,
                            NotificationBadgeMode.Dot to R.string.badge_mode_dot,
                            NotificationBadgeMode.Count to R.string.badge_mode_count,
                        ).forEach { (mode, lbl) ->
                            FilterChip(
                                selected = uiState.notificationBadgeMode == mode,
                                onClick = { stateHolder.setNotificationBadgeMode(mode) },
                                label = { Text(stringResource(lbl)) },
                            )
                        }
                    }
                    Text(
                        text = stringResource(
                            if (uiState.notificationAccessGranted) {
                                R.string.pref_notif_status_on
                            } else {
                                R.string.pref_notif_status_off
                            },
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(onClick = stateHolder::openNotificationListenerSettings) {
                        Text(stringResource(R.string.pref_open_notif_settings))
                    }
                }
            }
        }
        SettingsGroupCard {
            HighlightableTarget("drawer.theme_mode", highlightedId, highlightNonce) {
                Column {
                    Text(
                        text = stringResource(R.string.pref_theme_mode),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            ThemeMode.System to R.string.theme_system,
                            ThemeMode.Light to R.string.theme_light,
                            ThemeMode.Dark to R.string.theme_dark,
                            ThemeMode.Amoled to R.string.theme_amoled,
                        ).forEach { (mode, resId) ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { stateHolder.updateSettings { it.copy(themeMode = mode) } },
                                label = { Text(stringResource(resId)) },
                            )
                        }
                    }
                }
            }
        }
        SettingsGroupCard {
            HighlightableTarget("drawer.dynamic_color", highlightedId, highlightNonce) {
                SwitchPref(
                    label = stringResource(R.string.pref_dynamic_color),
                    checked = settings.useDynamicColor,
                    onCheckedChange = { c -> stateHolder.updateSettings { it.copy(useDynamicColor = c) } },
                )
            }
            HighlightableTarget("drawer.accent_palette", highlightedId, highlightNonce) {
                Column {
                    Text(
                        text = stringResource(R.string.pref_accent_palette),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                    )
                    Text(
                        text = stringResource(R.string.pref_accent_palette_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            AccentPalette.Blue to R.string.accent_blue,
                            AccentPalette.Teal to R.string.accent_teal,
                            AccentPalette.Emerald to R.string.accent_emerald,
                            AccentPalette.Amber to R.string.accent_amber,
                            AccentPalette.Rose to R.string.accent_rose,
                            AccentPalette.Violet to R.string.accent_violet,
                            AccentPalette.Slate to R.string.accent_slate,
                        ).forEach { (palette, resId) ->
                            FilterChip(
                                enabled = !dynamicActive,
                                selected = uiState.accentPalette == palette,
                                onClick = { stateHolder.setAccentPalette(palette) },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(accentSwatchColor(palette)),
                                    )
                                },
                                label = { Text(stringResource(resId)) },
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            HighlightableTarget("drawer.blur", highlightedId, highlightNonce) {
                Column {
                    SwitchPref(
                        label = stringResource(R.string.pref_blur),
                        checked = settings.blurEnabled,
                        onCheckedChange = { c -> stateHolder.updateSettings { it.copy(blurEnabled = c) } },
                    )
                    Text(
                        text = stringResource(R.string.pref_blur_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
