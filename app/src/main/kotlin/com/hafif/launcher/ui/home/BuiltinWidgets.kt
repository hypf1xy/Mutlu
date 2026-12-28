package com.hafif.launcher.ui.home

import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.Settings
import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hafif.launcher.R
import com.hafif.launcher.bridge.BuiltinWidgetItem
import com.hafif.launcher.bridge.BuiltinWidgetKind
import com.hafif.launcher.bridge.BuiltinWidgetStyle
import com.hafif.launcher.platform.LocaleHelper
import com.hafif.launcher.platform.TorchController
import com.hafif.launcher.ui.components.LauncherIcons
import java.text.SimpleDateFormat
import java.util.Date

private data class BuiltinLiveTick(
    val nowMs: Long,
    val batteryPct: Int,
    val isCharging: Boolean,
)

private fun readBuiltinTick(context: Context): BuiltinLiveTick {
    val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
    val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
    val pct = if (level >= 0 && scale > 0) (level * 100 / scale) else 0
    return BuiltinLiveTick(System.currentTimeMillis(), pct, charging)
}

private fun launchIntentSafe(context: Context, primary: Intent, fallback: Intent? = null) {
    val run = { i: Intent ->
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(i)
    }
    try {
        run(primary)
    } catch (_: ActivityNotFoundException) {
        if (fallback != null) {
            runCatching { run(fallback) }
        }
    } catch (_: SecurityException) {
        Unit
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BuiltinWidgetTile(
    widget: BuiltinWidgetItem,
    torchController: TorchController?,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val locale = remember(context) { LocaleHelper.activeLocale(context) }
    var tick by remember { mutableStateOf(readBuiltinTick(context)) }
    val torchAvailable = torchController?.isAvailable?.collectAsStateWithLifecycle()?.value ?: false
    val torchOn = torchController?.isOn?.collectAsStateWithLifecycle()?.value ?: false

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                tick = readBuiltinTick(context)
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        context.registerReceiver(receiver, filter)
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    val (bg, fg, border) = when (widget.style) {
        BuiltinWidgetStyle.Minimal -> Triple(
            Color.Transparent,
            Color.White,
            BorderStroke(0.dp, Color.Transparent),
        )
        BuiltinWidgetStyle.Tonal -> Triple(
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.90f),
            MaterialTheme.colorScheme.onSecondaryContainer,
            BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        )
        BuiltinWidgetStyle.Glass -> Triple(
            Color.White.copy(alpha = 0.18f),
            Color.White,
            BorderStroke(0.85.dp, Color.White.copy(alpha = 0.28f)),
        )
    }

    val onClick: () -> Unit = {
        when (widget.kind) {
            BuiltinWidgetKind.Clock -> launchIntentSafe(
                context,
                Intent(AlarmClock.ACTION_SHOW_ALARMS),
                Intent(AlarmClock.ACTION_SET_ALARM),
            )
            BuiltinWidgetKind.Calendar -> launchIntentSafe(
                context,
                Intent(
                    Intent.ACTION_VIEW,
                    CalendarContract.CONTENT_URI.buildUpon()
                        .appendPath("time")
                        .appendPath(tick.nowMs.toString())
                        .build(),
                ),
                Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR),
            )
            BuiltinWidgetKind.Battery -> launchIntentSafe(
                context,
                Intent(Intent.ACTION_POWER_USAGE_SUMMARY),
                Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS),
            )
            BuiltinWidgetKind.FlashlightTile -> {
                if (torchAvailable) torchController?.toggle()
            }
            BuiltinWidgetKind.Countdown, BuiltinWidgetKind.QuickNote -> onEdit()
        }
    }

    val shape = RoundedCornerShape(22.dp)
    Surface(
        shape = shape,
        color = if (widget.kind == BuiltinWidgetKind.FlashlightTile && torchOn) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            bg
        },
        contentColor = if (widget.kind == BuiltinWidgetKind.FlashlightTile && torchOn) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            fg
        },
        border = border,
        modifier = modifier
            .fillMaxSize()
            .padding(3.dp)
            .clip(shape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onEdit,
            ),
    ) {
        val nowDate = remember(tick.nowMs) { Date(tick.nowMs) }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.Start,
        ) {
            when (widget.kind) {
                BuiltinWidgetKind.Clock -> {
                    val timeText = DateFormat.getTimeFormat(context).format(nowDate)
                    val dateText = SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, "EEEdMMM"), locale).format(nowDate)
                    Text(
                        text = timeText,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                    Text(
                        text = widget.label.ifBlank { dateText },
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BuiltinWidgetKind.Calendar -> {
                    val dayNum = SimpleDateFormat("d", locale).format(nowDate)
                    val monthDay = SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, "EEEEMMM"), locale).format(nowDate)
                    Text(
                        text = dayNum,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                    Text(
                        text = monthDay,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BuiltinWidgetKind.Battery -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = if (tick.isCharging) LauncherIcons.BatteryCharging else LauncherIcons.Battery,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = LocaleHelper.formatPercent(tick.batteryPct, locale),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    if (tick.isCharging) {
                        Text(
                            text = stringResource(R.string.builtin_battery_charging),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                        )
                    }
                }
                BuiltinWidgetKind.Countdown -> {
                    val target = widget.targetEpochMs ?: tick.nowMs
                    val diffMs = target - tick.nowMs
                    val valueText = when {
                        diffMs <= 0L -> stringResource(R.string.builtin_countdown_done)
                        diffMs >= 86_400_000L -> stringResource(R.string.builtin_countdown_days_left, (diffMs / 86_400_000L).toInt())
                        else -> stringResource(R.string.builtin_countdown_hours_left, (diffMs / 3_600_000L).coerceAtLeast(1L).toInt())
                    }
                    Text(
                        text = widget.label.ifBlank { stringResource(R.string.builtin_widget_countdown) },
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = valueText,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
                BuiltinWidgetKind.QuickNote -> {
                    if (widget.label.isNotBlank()) {
                        Text(
                            text = widget.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = widget.note.ifBlank { stringResource(R.string.builtin_quick_note_empty) },
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BuiltinWidgetKind.FlashlightTile -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = LauncherIcons.Flashlight,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = when {
                                !torchAvailable -> stringResource(R.string.builtin_flashlight_unavailable)
                                torchOn -> stringResource(R.string.builtin_flashlight_on)
                                else -> stringResource(R.string.builtin_flashlight_off)
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                    Text(
                        text = stringResource(R.string.builtin_widget_flashlight),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
