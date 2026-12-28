package com.hafif.launcher.ui.components

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hafif.launcher.R
import com.hafif.launcher.bridge.AppCatalogEntry
import com.hafif.launcher.extended.LocalExtendedFeatureProvider
import com.hafif.launcher.platform.GestureAction
import com.hafif.launcher.platform.LocaleHelper
import com.hafif.launcher.platform.TorchController
import java.text.SimpleDateFormat
import java.util.Date
import kotlin.math.roundToInt

/** Zero-permission Layer 1 in-launcher Dynamic Island pill. */
@Composable
fun InLauncherDynamicIsland(
    torchController: TorchController,
    unreadCount: Int,
    onOpenControlPanel: () -> Unit,
    onOpenSearch: () -> Unit,
    onToggleTorch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val locale = remember(context) { LocaleHelper.activeLocale(context) }
    val torchOn by torchController.isOn.collectAsStateWithLifecycle()
    var expanded by remember { mutableStateOf(false) }
    var batteryPct by remember { mutableIntStateOf(readBatteryPercent(context)) }
    val dateLabel = remember(locale) {
        SimpleDateFormat("EEE, d MMM", locale).format(Date())
    }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
                val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
                if (level >= 0 && scale > 0) batteryPct = (level * 100) / scale
            }
        }
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        runCatching { context.registerReceiver(receiver, filter) }
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    Surface(
        shape = RoundedCornerShape(if (expanded) 22.dp else 28.dp),
        color = Color(0xFF0E1117).copy(alpha = 0.86f),
        contentColor = Color.White,
        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.16f)),
        modifier = modifier.clickable { expanded = !expanded },
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.92f),
                    maxLines = 1,
                )
                if (torchOn) {
                    Icon(
                        imageVector = LauncherIcons.Flashlight,
                        contentDescription = null,
                        tint = Color(0xFFFFD166),
                        modifier = Modifier.size(13.dp),
                    )
                }
                Text(
                    text = LocaleHelper.formatPercent(batteryPct, locale),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.80f),
                )
                if (unreadCount > 0) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .padding(horizontal = 6.dp, vertical = 1.dp),
                    ) {
                        Text(
                            text = if (unreadCount > 99) "99+" else unreadCount.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                }
            }
            LocalExtendedFeatureProvider.current.DynamicIslandMediaChip(Modifier.padding(top = 4.dp))
            AnimatedVisibility(visible = expanded) {
                Row(
                    modifier = Modifier.padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IslandQuickIcon(LauncherIcons.Flashlight, stringResource(R.string.cp_tile_torch)) {
                        onToggleTorch()
                    }
                    IslandQuickIcon(LauncherIcons.Search, stringResource(R.string.cp_tile_search)) {
                        expanded = false
                        onOpenSearch()
                    }
                    IslandQuickIcon(LauncherIcons.AppsGrid, stringResource(R.string.control_panel_title)) {
                        expanded = false
                        onOpenControlPanel()
                    }
                }
            }
        }
    }
}

@Composable
private fun IslandQuickIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    cd: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = icon, contentDescription = cd, tint = Color.White, modifier = Modifier.size(16.dp))
    }
}

private fun readBatteryPercent(context: Context): Int {
    val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager ?: return 0
    return bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
}

/** Zero-permission Layer 1 edge-snapping draggable Assistive Touch quick button inside the launcher. */
@Composable
fun InLauncherAssistiveTouch(
    edgeRight: Boolean,
    yFractionPercent: Int,
    containerWidthPx: Float,
    containerHeightPx: Float,
    onPositionChanged: (Boolean, Int) -> Unit,
    onAction: (GestureAction) -> Unit,
    onRestart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val buttonPx = with(density) { 44.dp.toPx() }
    val marginPx = with(density) { 10.dp.toPx() }
    var expanded by remember { mutableStateOf(false) }
    var dragOffsetX by remember(edgeRight, containerWidthPx) {
        mutableFloatStateOf(
            if (edgeRight) (containerWidthPx - buttonPx - marginPx).coerceAtLeast(marginPx) else marginPx,
        )
    }
    var dragOffsetY by remember(yFractionPercent, containerHeightPx) {
        mutableFloatStateOf(
            ((containerHeightPx * yFractionPercent / 100f) - buttonPx * 0.5f)
                .coerceIn(marginPx * 3f, (containerHeightPx - buttonPx - marginPx * 4f).coerceAtLeast(marginPx * 3f)),
        )
    }

    Box(modifier = modifier) {
        Surface(
            shape = CircleShape,
            color = Color(0xFF141820).copy(alpha = 0.72f),
            contentColor = Color.White,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.32f)),
            shadowElevation = 8.dp,
            modifier = Modifier
                .offset { IntOffset(dragOffsetX.roundToInt(), dragOffsetY.roundToInt()) }
                .size(44.dp)
                .pointerInput(containerWidthPx, containerHeightPx) {
                    detectDragGestures(
                        onDrag = { change, dragAmount ->
                            change.consume()
                            dragOffsetX = (dragOffsetX + dragAmount.x).coerceIn(marginPx, (containerWidthPx - buttonPx - marginPx).coerceAtLeast(marginPx))
                            dragOffsetY = (dragOffsetY + dragAmount.y).coerceIn(marginPx * 3f, (containerHeightPx - buttonPx - marginPx * 4f).coerceAtLeast(marginPx * 3f))
                        },
                        onDragEnd = {
                            val snapRight = dragOffsetX + buttonPx * 0.5f >= containerWidthPx * 0.5f
                            dragOffsetX = if (snapRight) (containerWidthPx - buttonPx - marginPx).coerceAtLeast(marginPx) else marginPx
                            val yPct = ((dragOffsetY + buttonPx * 0.5f) / containerHeightPx.coerceAtLeast(1f) * 100f)
                                .roundToInt()
                                .coerceIn(12, 85)
                            onPositionChanged(snapRight, yPct)
                        },
                    )
                }
                .clickable { expanded = !expanded },
        ) {
            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.85f)),
                )
            }
        }

        if (expanded) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                contentColor = MaterialTheme.colorScheme.onSurface,
                shadowElevation = 12.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssistiveChipBtn(stringResource(R.string.cp_tile_search), LauncherIcons.Search) {
                            expanded = false; onAction(GestureAction.Search)
                        }
                        AssistiveChipBtn(stringResource(R.string.control_panel_title), LauncherIcons.AppsGrid) {
                            expanded = false; onAction(GestureAction.ControlPanel)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssistiveChipBtn(stringResource(R.string.cp_tile_notifications), LauncherIcons.Info) {
                            expanded = false; onAction(GestureAction.Notifications)
                        }
                        AssistiveChipBtn(stringResource(R.string.cp_tile_torch), LauncherIcons.Flashlight) {
                            expanded = false; onAction(GestureAction.Flashlight)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssistiveChipBtn(stringResource(R.string.cp_tile_lock), LauncherIcons.Visibility) {
                            expanded = false; onAction(GestureAction.LockScreen)
                        }
                        AssistiveChipBtn(stringResource(R.string.cp_tile_restart), LauncherIcons.Home) {
                            expanded = false; onRestart()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AssistiveChipBtn(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(text = label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Zero-permission Layer 1 unread-count bubble chip using NotificationDotService package counts only. */
@Composable
fun InLauncherNotificationBubble(
    countsByPackage: Map<String, Int>,
    appsByKey: Map<String, AppCatalogEntry>,
    onLaunchApp: (AppCatalogEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val topEntry = remember(countsByPackage, appsByKey) {
        countsByPackage.entries
            .filter { it.value > 0 }
            .sortedByDescending { it.value }
            .firstNotNullOfOrNull { (pkg, count) ->
                appsByKey.values.firstOrNull { it.key.packageName == pkg }?.let { it to count }
            }
    } ?: return
    val (app, count) = topEntry
    val totalCount = countsByPackage.values.sum()

    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.94f),
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shadowElevation = 6.dp,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .clickable { onLaunchApp(app) },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (totalCount > 99) "99+" else totalCount.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
            Text(
                text = "${app.displayLabel} ($count)",
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(0.55f),
            )
        }
    }
}
