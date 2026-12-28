package com.hafif.launcher.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.hafif.launcher.R
import com.hafif.launcher.bridge.LauncherState
import com.hafif.launcher.bridge.WorkspaceMode
import com.hafif.launcher.platform.AnimationPreset
import com.hafif.launcher.platform.DockStyle
import com.hafif.launcher.platform.PageTransitionEffect
import com.hafif.launcher.platform.UiDensityScale
import com.hafif.launcher.ui.LauncherStateHolder
import com.hafif.launcher.ui.LauncherUiState
import com.hafif.launcher.ui.home.PageManagerSheet
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HomeSettingsPage(
    launcherState: LauncherState,
    uiState: LauncherUiState,
    stateHolder: LauncherStateHolder,
    highlightedId: String?,
    highlightNonce: Int,
    onBack: () -> Unit,
) {
    val grid = launcherState.grid
    val settings = launcherState.settings
    val pageCount = maxOf(
        launcherState.pageCount.toInt(),
        (launcherState.homeItems.maxOfOrNull { it.pos.page.toInt() } ?: 0) + 1,
    ).coerceAtLeast(1)
    val defaultPage = launcherState.defaultPage.toInt().coerceIn(0, pageCount - 1)
    val occupiedPages = launcherState.homeItems.map { it.pos.page.toInt() }.toSet()
    val emptyPages = (0 until pageCount).filter { it !in occupiedPages }
    var showPageManager by remember { mutableStateOf(false) }

    SettingsPageScaffold(stringResource(R.string.settings_home), onBack) {
        HomeDockLivePreview(settings = settings, uiState = uiState)
        SettingsGroupCard {
            HighlightableTarget("home.workspace_mode", highlightedId, highlightNonce) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.workspace_mode_title),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            WorkspaceMode.Drawer to R.string.workspace_mode_drawer,
                            WorkspaceMode.HomeOnly to R.string.workspace_mode_home_only,
                        ).forEach { (mode, resId) ->
                            FilterChip(
                                selected = settings.workspaceMode == mode,
                                onClick = { stateHolder.setWorkspaceMode(mode) },
                                label = { Text(stringResource(resId)) },
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.workspace_mode_home_only_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Text(
                text = stringResource(R.string.pref_density_scale),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(bottom = 4.dp),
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
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            SwitchPref(
                label = stringResource(R.string.pref_hide_all_labels),
                checked = uiState.hideAllLabels,
                onCheckedChange = stateHolder::setHideAllLabels,
            )
        }
        SettingsGroupCard {
            HighlightableTarget("home.columns", highlightedId, highlightNonce) {
                SliderPref(
                    labelFor = { stringResource(R.string.pref_columns, it) },
                    value = grid.columns.toFloat(),
                    range = 3f..6f,
                    steps = 2,
                    onCommitted = { v ->
                        stateHolder.resizeGrid(v.roundToInt(), grid.rows.toInt(), grid.dockSlots.toInt())
                    },
                )
            }
            HighlightableTarget("home.rows", highlightedId, highlightNonce) {
                SliderPref(
                    labelFor = { stringResource(R.string.pref_rows, it) },
                    value = grid.rows.toFloat(),
                    range = 4f..7f,
                    steps = 2,
                    onCommitted = { v ->
                        stateHolder.resizeGrid(grid.columns.toInt(), v.roundToInt(), grid.dockSlots.toInt())
                    },
                )
            }
            HighlightableTarget("home.dock_slots", highlightedId, highlightNonce) {
                SliderPref(
                    labelFor = { stringResource(R.string.pref_dock_slots, it) },
                    value = grid.dockSlots.toFloat(),
                    range = 3f..5f,
                    steps = 1,
                    onCommitted = { v ->
                        stateHolder.resizeGrid(grid.columns.toInt(), grid.rows.toInt(), v.roundToInt())
                    },
                )
            }
            HighlightableTarget("home.dock_rows", highlightedId, highlightNonce) {
                Column {
                    Text(
                        text = stringResource(R.string.pref_dock_rows),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 2).forEach { rows ->
                            FilterChip(
                                selected = launcherState.dockRows.toInt() == rows,
                                onClick = { stateHolder.setDockRows(rows) },
                                label = { Text(rows.toString()) },
                            )
                        }
                    }
                }
            }
        }
        SettingsGroupCard {
            HighlightableTarget("home.pages", highlightedId, highlightNonce) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.pref_pages_section),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = stringResource(R.string.pref_pages_count, pageCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(R.string.pref_default_page),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (p in 0 until pageCount) {
                            FilterChip(
                                selected = defaultPage == p,
                                onClick = { stateHolder.setDefaultPage(p) },
                                label = { Text(stringResource(R.string.pref_page_number, p + 1)) },
                            )
                        }
                    }
                    OutlinedButton(onClick = { showPageManager = true }) {
                        Text(stringResource(R.string.menu_manage_pages))
                    }
                    OutlinedButton(onClick = stateHolder::addEmptyPage) {
                        Text(stringResource(R.string.pref_add_empty_page))
                    }
                    if (pageCount > 1 && emptyPages.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.pref_delete_empty_page),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            emptyPages.forEach { p ->
                                FilterChip(
                                    selected = false,
                                    onClick = { stateHolder.deleteEmptyPage(p) },
                                    label = { Text("${p + 1} ×") },
                                )
                            }
                        }
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            HighlightableTarget("home.folders", highlightedId, highlightNonce) {
                Column(
                    modifier = Modifier.padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_folders_title),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = stringResource(R.string.settings_folders_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    HighlightableTarget("home.folder_defaults", highlightedId, highlightNonce) {
                        FolderSettingsSection(settings = settings, stateHolder = stateHolder)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    HighlightableTarget("home.layout_lock", highlightedId, highlightNonce) {
                        SwitchPref(
                            label = stringResource(R.string.pref_layout_lock),
                            checked = settings.layoutLocked,
                            onCheckedChange = stateHolder::setLayoutLocked,
                        )
                    }
                }
            }
        }
        SettingsGroupCard {
            HighlightableTarget("home.page_transition", highlightedId, highlightNonce) {
                Column {
                    Text(
                        text = stringResource(R.string.pref_page_transition),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            PageTransitionEffect.Standard to R.string.transition_standard,
                            PageTransitionEffect.Depth to R.string.transition_depth,
                            PageTransitionEffect.Scale to R.string.transition_scale,
                        ).forEach { (effect, resId) ->
                            FilterChip(
                                selected = uiState.pageTransitionEffect == effect,
                                onClick = { stateHolder.setPageTransition(effect) },
                                label = { Text(stringResource(resId)) },
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            HighlightableTarget("home.dock_style", highlightedId, highlightNonce) {
                Column {
                    Text(
                        text = stringResource(R.string.pref_dock_style),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 4.dp, bottom = 4.dp),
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
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Text(
                text = stringResource(R.string.pref_mini_shells_title),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(top = 4.dp),
            )
            SwitchPref(
                label = stringResource(R.string.pref_in_launcher_island),
                checked = uiState.inLauncherIslandEnabled,
                onCheckedChange = stateHolder::setInLauncherIslandEnabled,
            )
            SwitchPref(
                label = stringResource(R.string.pref_in_launcher_assistive),
                checked = uiState.inLauncherAssistiveEnabled,
                onCheckedChange = stateHolder::setInLauncherAssistiveEnabled,
            )
            SwitchPref(
                label = stringResource(R.string.pref_in_launcher_bubble),
                checked = uiState.inLauncherBubbleEnabled,
                onCheckedChange = stateHolder::setInLauncherBubbleEnabled,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            HighlightableTarget("home.wallpaper_dim", highlightedId, highlightNonce) {
                SliderPref(
                    labelFor = { stringResource(R.string.pref_wallpaper_dim, it) },
                    value = uiState.wallpaperDimPercent.toFloat(),
                    range = 0f..60f,
                    steps = 11,
                    onCommitted = { v -> stateHolder.setWallpaperDimPercent(v.roundToInt()) },
                )
            }
        }
        SettingsGroupCard {
            HighlightableTarget("home.labels", highlightedId, highlightNonce) {
                SwitchPref(
                    label = stringResource(R.string.pref_home_labels),
                    checked = settings.showHomeLabels,
                    onCheckedChange = { c -> stateHolder.updateSettings { it.copy(showHomeLabels = c) } },
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            HighlightableTarget("home.at_a_glance", highlightedId, highlightNonce) {
                AtAGlanceSettingsSection(
                    enabled = uiState.showAtAGlance,
                    slots = uiState.atAGlanceSlots,
                    onUpdate = stateHolder::setAtAGlanceConfig,
                )
            }
        }
    }

    if (showPageManager) {
        PageManagerSheet(
            launcherState = launcherState,
            onAddPage = stateHolder::addEmptyPage,
            onSetDefault = stateHolder::setDefaultPage,
            onReorder = stateHolder::reorderPages,
            onDeleteEmpty = stateHolder::deleteEmptyPage,
            onDeleteWithRelocate = { page, target -> stateHolder.deletePageWithRelocate(page, target) },
            onDismiss = { showPageManager = false },
        )
    }
}
