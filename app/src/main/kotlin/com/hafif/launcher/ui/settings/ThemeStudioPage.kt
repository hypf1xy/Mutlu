package com.hafif.launcher.ui.settings

import android.os.Build
import androidx.compose.foundation.background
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.hafif.launcher.R
import com.hafif.launcher.bridge.LauncherSettings
import com.hafif.launcher.bridge.ThemeMode
import com.hafif.launcher.platform.AccentPalette
import com.hafif.launcher.platform.AnimationPreset
import com.hafif.launcher.platform.DockStyle
import com.hafif.launcher.platform.LocaleHelper
import com.hafif.launcher.platform.ThemedIconColor
import com.hafif.launcher.platform.UiDensityScale
import com.hafif.launcher.ui.LauncherStateHolder
import com.hafif.launcher.ui.LauncherUiState
import com.hafif.launcher.ui.theme.accentSwatchColor
import com.hafif.launcher.ui.theme.themedIconSwatchColor
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ThemeStudioPage(
    settings: LauncherSettings,
    uiState: LauncherUiState,
    stateHolder: LauncherStateHolder,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    SettingsPageScaffold(stringResource(R.string.settings_theme_studio), onBack) {
        HomeDockLivePreview(settings = settings, uiState = uiState)

        SettingsGroupCard {
            Text(
                text = stringResource(R.string.theme_studio_section_language),
                style = MaterialTheme.typography.titleSmall,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "" to R.string.lang_system,
                    "en" to R.string.lang_en,
                    "tr" to R.string.lang_tr,
                ).forEach { (tag, resId) ->
                    FilterChip(
                        selected = settings.appLocale == tag,
                        onClick = {
                            stateHolder.setAppLocale(tag) {
                                LocaleHelper.applyLocale(context, tag)
                            }
                        },
                        label = { Text(stringResource(resId)) },
                    )
                }
            }
        }

        SettingsGroupCard {
            Text(
                text = stringResource(R.string.theme_studio_section_appearance),
                style = MaterialTheme.typography.titleSmall,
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
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                SwitchPref(
                    label = stringResource(R.string.pref_dynamic_color),
                    checked = settings.useDynamicColor,
                    onCheckedChange = { checked -> stateHolder.updateSettings { it.copy(useDynamicColor = checked) } },
                )
            }
            Text(
                text = stringResource(R.string.pref_accent_palette),
                style = MaterialTheme.typography.labelLarge,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AccentPalette.entries.forEach { palette ->
                    FilterChip(
                        selected = uiState.accentPalette == palette,
                        onClick = { stateHolder.setAccentPalette(palette) },
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(accentSwatchColor(palette)),
                            )
                        },
                        label = { Text(palette.name) },
                    )
                }
            }
            Text(
                text = stringResource(R.string.pref_density_scale),
                style = MaterialTheme.typography.labelLarge,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    UiDensityScale.Compact to R.string.density_compact,
                    UiDensityScale.Balanced to R.string.density_balanced,
                    UiDensityScale.Default to R.string.density_default,
                ).forEach { (scale, resId) ->
                    FilterChip(
                        selected = uiState.uiDensityScale == scale,
                        onClick = { stateHolder.setUiDensityScale(scale) },
                        label = { Text(stringResource(resId)) },
                    )
                }
            }
            SliderPref(
                labelFor = { stringResource(R.string.pref_wallpaper_dim, it) },
                value = uiState.wallpaperDimPercent.toFloat(),
                range = 0f..60f,
                steps = 11,
                onCommitted = { v -> stateHolder.setWallpaperDimPercent(v.roundToInt()) },
            )
        }

        SettingsGroupCard {
            Text(
                text = stringResource(R.string.theme_studio_section_icons),
                style = MaterialTheme.typography.titleSmall,
            )
            SliderPref(
                labelFor = { stringResource(R.string.pref_icon_size, it) },
                value = settings.iconScalePercent.toFloat(),
                range = 75f..125f,
                steps = 9,
                onCommitted = { v -> stateHolder.updateSettings { it.copy(iconScalePercent = v.roundToInt().toUByte()) } },
            )
            SwitchPref(
                label = stringResource(R.string.pref_adaptive_normalize_icons),
                checked = uiState.adaptiveNormalizeIcons,
                onCheckedChange = stateHolder::setAdaptiveNormalizeIcons,
            )
            SwitchPref(
                label = stringResource(R.string.pref_themed_icons),
                checked = settings.themedIcons,
                onCheckedChange = { checked -> stateHolder.updateSettings { it.copy(themedIcons = checked) } },
            )
            SwitchPref(
                label = stringResource(R.string.pref_themed_over_pack),
                checked = uiState.themedOverPack,
                onCheckedChange = stateHolder::setThemedOverPack,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemedIconColor.entries.forEach { choice ->
                    FilterChip(
                        selected = uiState.themedIconColor == choice,
                        onClick = { stateHolder.setThemedIconColor(choice) },
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(themedIconSwatchColor(choice, uiState.accentPalette)),
                            )
                        },
                        label = { Text(choice.name) },
                    )
                }
            }
            SwitchPref(
                label = stringResource(R.string.pref_hide_all_labels),
                checked = uiState.hideAllLabels,
                onCheckedChange = stateHolder::setHideAllLabels,
            )
        }

        SettingsGroupCard {
            Text(
                text = stringResource(R.string.theme_studio_section_dock),
                style = MaterialTheme.typography.titleSmall,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    DockStyle.Glass to R.string.dock_glass,
                    DockStyle.Dark to R.string.dock_dark,
                    DockStyle.Transparent to R.string.dock_transparent,
                    DockStyle.Pill to R.string.dock_pill,
                    DockStyle.Hidden to R.string.dock_hidden,
                ).forEach { (style, resId) ->
                    FilterChip(
                        selected = uiState.dockStyle == style,
                        onClick = { stateHolder.setDockStyle(style) },
                        label = { Text(stringResource(resId)) },
                    )
                }
            }
            if (uiState.dockStyle != DockStyle.Hidden) {
                SliderPref(
                    labelFor = { stringResource(R.string.pref_dock_alpha, it) },
                    value = uiState.dockAlphaPercent.toFloat(),
                    range = 0f..100f,
                    steps = 19,
                    onCommitted = { v -> stateHolder.setDockAlphaPercent(v.roundToInt()) },
                )
                SliderPref(
                    labelFor = { stringResource(R.string.pref_dock_bottom_offset, it) },
                    value = uiState.dockBottomOffsetDp.toFloat(),
                    range = 0f..32f,
                    steps = 15,
                    onCommitted = { v -> stateHolder.setDockBottomOffsetDp(v.roundToInt()) },
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            SwitchPref(
                label = stringResource(R.string.pref_show_folder_chrome),
                checked = uiState.showFolderChromeInOpen,
                onCheckedChange = stateHolder::setShowFolderChromeInOpen,
            )
        }

        SettingsGroupCard {
            Text(
                text = stringResource(R.string.theme_studio_section_motion),
                style = MaterialTheme.typography.titleSmall,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    AnimationPreset.Snappy to R.string.anim_snappy,
                    AnimationPreset.Fluid to R.string.anim_fluid,
                    AnimationPreset.Minimal to R.string.anim_minimal,
                    AnimationPreset.Reduced to R.string.anim_reduced,
                ).forEach { (preset, resId) ->
                    FilterChip(
                        selected = uiState.animationPreset == preset,
                        onClick = { stateHolder.setAnimationPreset(preset) },
                        label = { Text(stringResource(resId)) },
                    )
                }
            }
            SliderPref(
                labelFor = { stringResource(R.string.pref_animation_speed, it) },
                value = uiState.animationSpeedPercent.toFloat(),
                range = 50f..150f,
                steps = 9,
                onCommitted = { v -> stateHolder.setAnimationSpeedPercent(v.roundToInt()) },
            )
            SwitchPref(
                label = stringResource(R.string.pref_split_swipe_down),
                checked = uiState.splitSwipeDownEnabled,
                onCheckedChange = stateHolder::setSplitSwipeDownEnabled,
            )
        }
    }
}
