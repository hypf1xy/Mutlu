package com.hafif.launcher.extended.overlay

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hafif.launcher.R
import com.hafif.launcher.extended.media.ExtendedMediaController
import com.hafif.launcher.extended.ui.DynamicIslandMediaStrip
import com.hafif.launcher.platform.LocaleHelper
import com.hafif.launcher.platform.NotificationDotService
import com.hafif.launcher.platform.TorchController
import com.hafif.launcher.ui.components.LauncherIcons
import java.text.SimpleDateFormat
import java.util.Date
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

internal object DynamicIslandStateMapper {
    fun unreadCount(counts: Map<String, Int>, listenerGranted: Boolean): Int =
        if (!listenerGranted) 0 else counts.values.filter { it > 0 }.sum()

    fun mediaVisible(
        mediaEnabled: Boolean,
        listenerGranted: Boolean,
        hasActiveSession: Boolean,
    ): Boolean = mediaEnabled && listenerGranted && hasActiveSession

    fun batteryPercent(level: Int, scale: Int): Int =
        if (level < 0 || scale <= 0) 0 else ((level * 100) / scale).coerceIn(0, 100)

    fun badgeText(unreadCount: Int): String? = when {
        unreadCount <= 0 -> null
        unreadCount > 99 -> "99+"
        else -> unreadCount.toString()
    }
}

@Composable
internal fun SystemDynamicIslandOverlay(
    torchController: TorchController,
    mediaController: ExtendedMediaController,
    onOpenControlPanel: () -> Unit,
    onOpenSearch: () -> Unit,
    onToggleTorch: () -> Unit,
) {
    val context = LocalContext.current
    val locale = remember(context) { LocaleHelper.activeLocale(context) }
    val torchOn by torchController.isOn.collectAsStateWithLifecycle()
    val counts by NotificationDotService.activePackageCounts.collectAsStateWithLifecycle()
    val mediaState by mediaController.state.collectAsStateWithLifecycle()
    var expanded by remember { mutableStateOf(false) }
    var batteryPct by remember { mutableIntStateOf(readBatteryPercent(context)) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (isActive) {
            delay(15_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
                val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
                batteryPct = DynamicIslandStateMapper.batteryPercent(level, scale)
            }
        }
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        runCatching {
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        }
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    val listenerGranted = NotificationDotService.isPermissionGranted(context)
    val unreadCount = DynamicIslandStateMapper.unreadCount(counts, listenerGranted)
    val badge = DynamicIslandStateMapper.badgeText(unreadCount)
    val mediaVisible = DynamicIslandStateMapper.mediaVisible(
        mediaEnabled = mediaState.enabled,
        listenerGranted = listenerGranted && mediaState.hasNotificationPermission,
        hasActiveSession = mediaState.active != null,
    )
    val dateLabel = remember(nowMs, locale) {
        SimpleDateFormat("HH:mm · EEE, d MMM", locale).format(Date(nowMs))
    }
    val batteryText = LocaleHelper.formatPercent(batteryPct, locale)

    Surface(
        shape = RoundedCornerShape(if (expanded) 22.dp else 28.dp),
        color = Color(0xFF0E1117).copy(alpha = 0.86f),
        contentColor = Color.White,
        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.16f)),
        modifier = Modifier.clickable { expanded = !expanded },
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
                    text = batteryText,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.80f),
                )
                if (badge != null) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .padding(horizontal = 6.dp, vertical = 1.dp),
                    ) {
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                }
            }
            if (mediaVisible) {
                DynamicIslandMediaStrip(mediaController, Modifier.padding(top = 4.dp))
            }
            AnimatedVisibility(visible = expanded) {
                Row(
                    modifier = Modifier.padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SystemIslandQuickIcon(LauncherIcons.Flashlight, stringResource(R.string.cp_tile_torch)) {
                        onToggleTorch()
                    }
                    SystemIslandQuickIcon(LauncherIcons.Search, stringResource(R.string.cp_tile_search)) {
                        expanded = false
                        onOpenSearch()
                    }
                    SystemIslandQuickIcon(LauncherIcons.AppsGrid, stringResource(R.string.control_panel_title)) {
                        expanded = false
                        onOpenControlPanel()
                    }
                }
            }
        }
    }
}

@Composable
private fun SystemIslandQuickIcon(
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
