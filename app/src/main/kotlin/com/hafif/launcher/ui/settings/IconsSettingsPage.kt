package com.hafif.launcher.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.hafif.launcher.R
import com.hafif.launcher.bridge.IconShape
import com.hafif.launcher.bridge.LauncherSettings
import com.hafif.launcher.platform.ThemedIconColor
import com.hafif.launcher.ui.LauncherStateHolder
import com.hafif.launcher.ui.LauncherUiState
import com.hafif.launcher.ui.components.LauncherIcons
import com.hafif.launcher.ui.theme.themedIconSwatchColor
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun IconsSettingsPage(
    settings: LauncherSettings,
    uiState: LauncherUiState,
    stateHolder: LauncherStateHolder,
    highlightedId: String?,
    highlightNonce: Int,
    onBack: () -> Unit,
) {
    SettingsPageScaffold(stringResource(R.string.settings_icons), onBack) {
        IconsLivePreviewRow(settings = settings, uiState = uiState)
        SettingsGroupCard {
            SwitchPref(
                label = stringResource(R.string.pref_adaptive_normalize_icons),
                checked = uiState.adaptiveNormalizeIcons,
                onCheckedChange = stateHolder::setAdaptiveNormalizeIcons,
            )
        }
        SettingsGroupCard {
            HighlightableTarget("icons.shape", highlightedId, highlightNonce) {
                Column {
                    Text(
                        text = stringResource(R.string.pref_icon_shape),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            IconShape.System to R.string.shape_system,
                            IconShape.Circle to R.string.shape_circle,
                            IconShape.Squircle to R.string.shape_squircle,
                            IconShape.RoundedSquare to R.string.shape_rounded,
                            IconShape.Teardrop to R.string.shape_teardrop,
                            IconShape.Hexagon to R.string.shape_hexagon,
                            IconShape.Cookie to R.string.shape_cookie,
                            IconShape.Flower to R.string.shape_flower,
                            IconShape.Shield to R.string.shape_shield,
                            IconShape.PillSquare to R.string.shape_pill_square,
                        ).forEach { (shape, resId) ->
                            val selected = settings.iconShape == shape
                            FilterChip(
                                selected = selected,
                                onClick = { stateHolder.updateSettings { it.copy(iconShape = shape) } },
                                leadingIcon = {
                                    IconShapeSwatch(
                                        shape = shape,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        size = 16.dp,
                                    )
                                },
                                label = { Text(stringResource(resId)) },
                            )
                        }
                    }
                }
            }
            HighlightableTarget("icons.size", highlightedId, highlightNonce) {
                SliderPref(
                    labelFor = { stringResource(R.string.pref_icon_size, it) },
                    value = settings.iconScalePercent.toFloat(),
                    range = 75f..125f,
                    steps = 9,
                    onCommitted = { v ->
                        stateHolder.updateSettings { it.copy(iconScalePercent = v.roundToInt().toUByte()) }
                    },
                )
            }
        }
        SettingsGroupCard {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.pref_themed_preview),
                    style = MaterialTheme.typography.titleSmall,
                )
                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    IconShapeSwatch(
                        shape = settings.iconShape,
                        color = Color(uiState.themedBgColor),
                        size = 44.dp,
                    )
                    Icon(
                        imageVector = LauncherIcons.Home,
                        contentDescription = null,
                        tint = Color(uiState.themedFgColor),
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            HighlightableTarget("icons.themed", highlightedId, highlightNonce) {
                SwitchPref(
                    label = stringResource(R.string.pref_themed_icons),
                    checked = settings.themedIcons,
                    onCheckedChange = { c -> stateHolder.updateSettings { it.copy(themedIcons = c) } },
                )
            }
            HighlightableTarget("icons.themed_over_pack", highlightedId, highlightNonce) {
                SwitchPref(
                    label = stringResource(R.string.pref_themed_over_pack),
                    checked = uiState.themedOverPack,
                    onCheckedChange = stateHolder::setThemedOverPack,
                )
            }
            HighlightableTarget("icons.themed_color", highlightedId, highlightNonce) {
                Column {
                    Text(
                        text = stringResource(R.string.pref_themed_color),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 6.dp, bottom = 4.dp),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            ThemedIconColor.Auto to R.string.themed_color_auto,
                            ThemedIconColor.Blue to R.string.accent_blue,
                            ThemedIconColor.Emerald to R.string.accent_emerald,
                            ThemedIconColor.Amber to R.string.accent_amber,
                            ThemedIconColor.Rose to R.string.accent_rose,
                            ThemedIconColor.Violet to R.string.accent_violet,
                            ThemedIconColor.Mono to R.string.themed_color_mono,
                        ).forEach { (choice, resId) ->
                            val selected = uiState.themedIconColor == choice
                            FilterChip(
                                selected = selected,
                                onClick = { stateHolder.setThemedIconColor(choice) },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(themedIconSwatchColor(choice, uiState.accentPalette))
                                            .then(
                                                if (selected) {
                                                    Modifier.border(1.5.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                                } else {
                                                    Modifier
                                                },
                                            ),
                                    )
                                },
                                label = { Text(stringResource(resId)) },
                            )
                        }
                    }
                }
            }
        }
        SettingsGroupCard {
            HighlightableTarget("icons.pack", highlightedId, highlightNonce) {
                Column {
                    Text(
                        text = stringResource(R.string.pref_icon_pack),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                    uiState.activeIconPack?.let { pack ->
                        Text(
                            text = pluralStringResource(R.plurals.icon_pack_loaded, pack.mappedCount, pack.mappedCount),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }
                    RadioRow(
                        label = stringResource(R.string.icon_pack_none),
                        selected = settings.iconPackPackage == null,
                        onClick = { stateHolder.updateSettings { it.copy(iconPackPackage = null) } },
                    )
                    if (uiState.installedIconPacks.isEmpty()) {
                        Text(
                            text = stringResource(R.string.icon_pack_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    } else {
                        uiState.installedIconPacks.forEach { pack ->
                            RadioRow(
                                label = pack.label,
                                selected = settings.iconPackPackage == pack.packageName,
                                onClick = {
                                    stateHolder.updateSettings { it.copy(iconPackPackage = pack.packageName) }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
