package com.hafif.launcher.ui.home

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hafif.launcher.R
import com.hafif.launcher.bridge.AppCatalogEntry
import com.hafif.launcher.cache.IconCache
import com.hafif.launcher.extended.LocalExtendedFeatureProvider
import com.hafif.launcher.platform.ALL_CONTROL_PANEL_TILES
import com.hafif.launcher.platform.DEFAULT_CONTROL_PANEL_TILES
import com.hafif.launcher.platform.GestureAction
import com.hafif.launcher.platform.LauncherAppsManager
import com.hafif.launcher.platform.TorchController
import com.hafif.launcher.ui.LauncherStateHolder
import com.hafif.launcher.ui.LauncherUiState
import com.hafif.launcher.ui.components.AppIconTile
import com.hafif.launcher.ui.components.LauncherIcons
import com.hafif.launcher.ui.theme.LocalLauncherDensity
import com.hafif.launcher.ui.theme.LocalMotionProfile

/** Reorders or toggles a tile id inside a control panel tile list. */
internal fun toggleControlPanelTile(current: List<String>, tileId: String): List<String> {
    if (tileId !in ALL_CONTROL_PANEL_TILES) return current
    return if (tileId in current) {
        val next = current.filterNot { it == tileId }
        if (next.isEmpty()) current else next
    } else {
        current + tileId
    }
}

internal fun moveControlPanelTile(current: List<String>, tileId: String, delta: Int): List<String> {
    val idx = current.indexOf(tileId)
    if (idx < 0) return current
    val target = (idx + delta).coerceIn(0, current.lastIndex)
    if (target == idx) return current
    val copy = current.toMutableList()
    val item = copy.removeAt(idx)
    copy.add(target, item)
    return copy
}

internal fun resolveControlPanelIntentActions(tileId: String): List<String> = when (tileId) {
    "wifi" -> listOf(Settings.ACTION_WIFI_SETTINGS, Settings.ACTION_SETTINGS)
    "bluetooth" -> listOf(Settings.ACTION_BLUETOOTH_SETTINGS, Settings.ACTION_SETTINGS)
    "sound" -> listOf(Settings.ACTION_SOUND_SETTINGS, Settings.ACTION_SETTINGS)
    "dnd" -> listOf(Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS, Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS, Settings.ACTION_SOUND_SETTINGS, Settings.ACTION_SETTINGS)
    "display" -> listOf(Settings.ACTION_DISPLAY_SETTINGS, Settings.ACTION_SETTINGS)
    "battery" -> listOf(Intent.ACTION_POWER_USAGE_SUMMARY, Settings.ACTION_SETTINGS)
    "settings" -> listOf(Settings.ACTION_SETTINGS)
    else -> emptyList()
}

private fun launchFirstResolvableIntent(context: Context, actions: List<String>): Boolean {
    for (action in actions) {
        val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val ok = try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
        if (ok) return true
    }
    return false
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ControlPanelSheet(
    uiState: LauncherUiState,
    stateHolder: LauncherStateHolder,
    iconCache: IconCache,
    appsManager: LauncherAppsManager,
    torchController: TorchController,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val motion = LocalMotionProfile.current
    val densitySpec = LocalLauncherDensity.current
    val torchOn by torchController.isOn.collectAsStateWithLifecycle()
    val tiles = uiState.controlPanelTiles.ifEmpty { DEFAULT_CONTROL_PANEL_TILES }
    val pinnedApps = remember(uiState.controlPanelApps, uiState.appsByKey) {
        uiState.controlPanelApps.mapNotNull { uiState.appsByKey[it] }
    }
    var editMode by remember { mutableStateOf(false) }

    val progress = remember { Animatable(if (motion.reduced) 1f else 0f) }
    LaunchedEffect(motion) {
        if (!motion.reduced) {
            progress.animateTo(1f, animationSpec = motion.springSpec(dampingMultiplier = 0.94f, stiffnessMultiplier = 1.05f))
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = progress.value }
                .background(Color.Black.copy(alpha = 0.36f))
                .clickable(onClick = onDismiss),
        )

        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 6.dp,
            shadowElevation = 14.dp,
            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .systemBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .graphicsLayer {
                    val p = progress.value
                    alpha = p.coerceIn(0f, 1f)
                    translationY = if (motion.reduced) 0f else (1f - p) * -42f
                    val sc = if (motion.reduced) 1f else (0.94f + 0.06f * p)
                    scaleX = sc
                    scaleY = sc
                },
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.control_panel_title),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { editMode = !editMode }) {
                            Text(stringResource(if (editMode) R.string.widget_done else R.string.widget_edit))
                        }
                        TextButton(onClick = onDismiss) {
                            Text(stringResource(R.string.dismiss))
                        }
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    maxItemsInEachRow = if (densitySpec.factor <= 0.88f) 4 else 3,
                ) {
                    tiles.forEach { tileId ->
                        val spec = tileMeta(tileId, torchOn)
                        ControlTileChip(
                            label = stringResource(spec.labelRes),
                            icon = spec.icon,
                            active = spec.active,
                            onClick = {
                                if (editMode) {
                                    stateHolder.setControlPanelTiles(moveControlPanelTile(tiles, tileId, -1))
                                } else {
                                    onDismiss()
                                    when (tileId) {
                                        "torch" -> stateHolder.executeControlPanelAction(GestureAction.Flashlight)
                                        "lock" -> stateHolder.executeControlPanelAction(GestureAction.LockScreen)
                                        "notifications" -> stateHolder.executeControlPanelAction(GestureAction.Notifications)
                                        "search" -> stateHolder.executeControlPanelAction(GestureAction.Search)
                                        "drawer" -> stateHolder.executeControlPanelAction(GestureAction.Drawer)
                                        "restart" -> stateHolder.triggerRestartLauncher()
                                        else -> launchFirstResolvableIntent(context, resolveControlPanelIntentActions(tileId))
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                if (!editMode) {
                    LocalExtendedFeatureProvider.current.ControlPanelExtendedSection(Modifier.fillMaxWidth())
                }

                if (pinnedApps.isNotEmpty() && !editMode) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        items(pinnedApps, key = { it.key.stableId }) { app ->
                            AppIconTile(
                                entry = app,
                                iconCache = iconCache,
                                appsManager = appsManager,
                                iconSize = 42.dp,
                                showLabel = false,
                                onWallpaper = false,
                                onClick = {
                                    onDismiss()
                                    stateHolder.launchApp(app)
                                },
                                onLongClick = {
                                    stateHolder.setControlPanelApps(uiState.controlPanelApps - app.key.stableId)
                                },
                            )
                        }
                    }
                }

                if (editMode) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    Text(
                        text = stringResource(R.string.control_panel_edit_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        ALL_CONTROL_PANEL_TILES.forEach { tileId ->
                            val spec = tileMeta(tileId, torchOn)
                            FilterChip(
                                selected = tileId in tiles,
                                onClick = { stateHolder.setControlPanelTiles(toggleControlPanelTile(tiles, tileId)) },
                                label = { Text(stringResource(spec.labelRes), maxLines = 1) },
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.control_panel_apps_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(uiState.drawerApps.take(24), key = { it.key.stableId }) { app: AppCatalogEntry ->
                            val pinned = app.key.stableId in uiState.controlPanelApps
                            FilterChip(
                                selected = pinned,
                                onClick = {
                                    val next = if (pinned) {
                                        uiState.controlPanelApps - app.key.stableId
                                    } else {
                                        (uiState.controlPanelApps + app.key.stableId).take(8)
                                    }
                                    stateHolder.setControlPanelApps(next)
                                },
                                label = { Text(app.displayLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class ControlTileMeta(val labelRes: Int, val icon: ImageVector, val active: Boolean = false)

@Composable
private fun tileMeta(tileId: String, torchOn: Boolean): ControlTileMeta = when (tileId) {
    "torch" -> ControlTileMeta(R.string.cp_tile_torch, LauncherIcons.Flashlight, active = torchOn)
    "wifi" -> ControlTileMeta(R.string.cp_tile_wifi, LauncherIcons.Info)
    "bluetooth" -> ControlTileMeta(R.string.cp_tile_bluetooth, LauncherIcons.SwapPos)
    "sound" -> ControlTileMeta(R.string.cp_tile_sound, LauncherIcons.Alarm)
    "dnd" -> ControlTileMeta(R.string.cp_tile_dnd, LauncherIcons.VisibilityOff)
    "display" -> ControlTileMeta(R.string.cp_tile_display, LauncherIcons.Wallpaper)
    "battery" -> ControlTileMeta(R.string.cp_tile_battery, LauncherIcons.Battery)
    "settings" -> ControlTileMeta(R.string.cp_tile_settings, LauncherIcons.Settings)
    "notifications" -> ControlTileMeta(R.string.cp_tile_notifications, LauncherIcons.Info)
    "lock" -> ControlTileMeta(R.string.cp_tile_lock, LauncherIcons.Visibility)
    "search" -> ControlTileMeta(R.string.cp_tile_search, LauncherIcons.Search)
    "drawer" -> ControlTileMeta(R.string.cp_tile_drawer, LauncherIcons.AppsGrid)
    "restart" -> ControlTileMeta(R.string.cp_tile_restart, LauncherIcons.Home)
    else -> ControlTileMeta(R.string.cp_tile_settings, LauncherIcons.Settings)
}

@Composable
private fun ControlTileChip(
    label: String,
    icon: ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (active) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f)
    }
    val fg = if (active) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bg,
        contentColor = fg,
        modifier = modifier
            .height(64.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = fg,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
