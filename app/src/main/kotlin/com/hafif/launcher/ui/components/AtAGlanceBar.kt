package com.hafif.launcher.ui.components

import android.app.AlarmManager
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hafif.launcher.R
import com.hafif.launcher.bridge.AtAGlanceSlot
import com.hafif.launcher.bridge.DEFAULT_AT_A_GLANCE_SLOTS
import com.hafif.launcher.extended.LocalExtendedFeatureProvider
import com.hafif.launcher.platform.LocaleHelper
import com.hafif.launcher.platform.TorchController
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date

private data class GlanceSnapshot(
    val dateText: String,
    val timeText: String,
    val dayProgressPct: Int,
    val nextAlarm: String?,
    val batteryText: String,
    val isCharging: Boolean,
)

private fun readGlance(context: Context): GlanceSnapshot {
    val locale = LocaleHelper.activeLocale(context)
    val now = Date()
    val datePattern = DateFormat.getBestDateTimePattern(locale, "EEEEdMMM")
    val dateText = SimpleDateFormat(datePattern, locale).format(now)
    val timeText = DateFormat.getTimeFormat(context).format(now)

    val cal = Calendar.getInstance()
    val minutesOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    val dayProgressPct = ((minutesOfDay * 100) / 1440).coerceIn(0, 100)

    val alarmMgr = context.getSystemService(AlarmManager::class.java)
    val nextTrigger = alarmMgr?.nextAlarmClock?.triggerTime
    val nextAlarm = if (nextTrigger != null && nextTrigger > 0L) {
        DateFormat.getTimeFormat(context).format(Date(nextTrigger))
    } else {
        null
    }

    val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
    val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
    val pct = if (level >= 0 && scale > 0) (level * 100 / scale) else 0
    val batteryText = LocaleHelper.formatPercent(pct, locale)

    return GlanceSnapshot(dateText, timeText, dayProgressPct, nextAlarm, batteryText, charging)
}

private fun startSafely(context: Context, primary: Intent, fallback: Intent? = null) {
    val launch = { i: Intent ->
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(i)
    }
    try {
        launch(primary)
    } catch (_: ActivityNotFoundException) {
        if (fallback != null) {
            try {
                launch(fallback)
            } catch (_: ActivityNotFoundException) {
                // Hedef uygulama yüklü değilse sessizce geç.
            } catch (_: SecurityException) {
                // Bazı OEM ROM'lar özel sistem kısayollarını kısıtlayabilir.
            }
        }
    } catch (_: SecurityException) {
        // Bazı OEM ROM'lar özel sistem kısayollarını kısıtlayabilir.
    }
}

private fun openCalendar(context: Context) {
    val uri = CalendarContract.CONTENT_URI.buildUpon()
        .appendPath("time")
        .appendPath(System.currentTimeMillis().toString())
        .build()
    startSafely(
        context = context,
        primary = Intent(Intent.ACTION_VIEW, uri),
        fallback = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR),
    )
}

private fun openAlarms(context: Context) {
    startSafely(
        context = context,
        primary = Intent(AlarmClock.ACTION_SHOW_ALARMS),
        fallback = Intent(AlarmClock.ACTION_SET_ALARM),
    )
}

private fun openBatterySettings(context: Context) {
    startSafely(
        context = context,
        primary = Intent(Intent.ACTION_POWER_USAGE_SUMMARY),
        fallback = Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AtAGlanceBar(
    torchController: TorchController,
    slots: List<AtAGlanceSlot> = DEFAULT_AT_A_GLANCE_SLOTS,
    onOpenSearch: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = LocalHapticFeedback.current
    var snapshot by remember { mutableStateOf(readGlance(context)) }
    val torchAvailable by torchController.isAvailable.collectAsStateWithLifecycle()
    val torchOn by torchController.isOn.collectAsStateWithLifecycle()
    val locale = remember(context) { LocaleHelper.activeLocale(context) }

    DisposableEffect(context, lifecycleOwner) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                snapshot = readGlance(context)
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED)
        }
        context.registerReceiver(receiver, filter)

        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                snapshot = readGlance(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            try {
                context.unregisterReceiver(receiver)
            } catch (_: IllegalArgumentException) {
                // Zaten kaldırılmış olabilir.
            }
        }
    }

    val calendarCd = stringResource(R.string.glance_calendar_cd)
    val alarmCd = stringResource(R.string.glance_alarm_cd)
    val batteryCd = stringResource(R.string.glance_battery_cd)
    val torchCd = stringResource(R.string.glance_torch_cd)
    val searchCd = stringResource(R.string.search_button)
    val shadow = Shadow(color = Color.Black.copy(alpha = 0.55f), offset = Offset(0f, 1.5f), blurRadius = 6f)
    val showDateHeadline = AtAGlanceSlot.Date in slots
    val pillSlots = slots.filter { it != AtAGlanceSlot.Date }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (showDateHeadline) {
            Text(
                text = snapshot.dateText,
                style = MaterialTheme.typography.headlineMedium.copy(
                    color = Color.White,
                    fontWeight = FontWeight.Medium,
                    shadow = shadow,
                ),
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { openCalendar(context) }
                    .semantics { contentDescription = calendarCd }
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }
        val extendedFeatures = LocalExtendedFeatureProvider.current
        if (pillSlots.isNotEmpty() || extendedFeatures.isExtended) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                pillSlots.forEach { slot ->
                    when (slot) {
                        AtAGlanceSlot.Date -> Unit
                        AtAGlanceSlot.Battery -> GlancePill(
                            icon = if (snapshot.isCharging) LauncherIcons.BatteryCharging else LauncherIcons.Battery,
                            text = snapshot.batteryText,
                            contentDesc = batteryCd,
                            onClick = { openBatterySettings(context) },
                        )
                        AtAGlanceSlot.NextAlarm -> snapshot.nextAlarm?.let { alarm ->
                            GlancePill(
                                icon = LauncherIcons.Alarm,
                                text = alarm,
                                contentDesc = alarmCd,
                                onClick = { openAlarms(context) },
                            )
                        }
                        AtAGlanceSlot.Flashlight -> if (torchAvailable) {
                            val bg = if (torchOn) MaterialTheme.colorScheme.primaryContainer else Color.Black.copy(alpha = 0.28f)
                            val fg = if (torchOn) MaterialTheme.colorScheme.onPrimaryContainer else Color.White
                            val border = if (torchOn) {
                                BorderStroke(0.9.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f))
                            } else {
                                BorderStroke(0.75.dp, Color.White.copy(alpha = 0.22f))
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = bg,
                                contentColor = fg,
                                border = border,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        torchController.toggle()
                                    },
                            ) {
                                Icon(
                                    imageVector = LauncherIcons.Flashlight,
                                    contentDescription = torchCd,
                                    tint = fg,
                                    modifier = Modifier
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                        .size(16.dp),
                                )
                            }
                        }
                        AtAGlanceSlot.DigitalClock -> GlancePill(
                            icon = LauncherIcons.Alarm,
                            text = snapshot.timeText,
                            contentDesc = alarmCd,
                            onClick = { openAlarms(context) },
                        )
                        AtAGlanceSlot.DayProgress -> GlancePill(
                            icon = LauncherIcons.Info,
                            text = LocaleHelper.formatPercent(snapshot.dayProgressPct, locale),
                            contentDesc = stringResource(R.string.glance_slot_day_progress),
                            onClick = { openCalendar(context) },
                        )
                        AtAGlanceSlot.SearchShortcut -> GlancePill(
                            icon = LauncherIcons.Search,
                            text = stringResource(R.string.glance_slot_search_shortcut),
                            contentDesc = searchCd,
                            onClick = onOpenSearch,
                        )
                    }
                }
                extendedFeatures.AtAGlanceWeatherSlot(Modifier)
            }
        }
    }
}

@Composable
private fun GlancePill(
    icon: ImageVector,
    text: String,
    contentDesc: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = Color.White.copy(alpha = 0.14f),
        contentColor = Color.White,
        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.26f)),
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .semantics { contentDescription = contentDesc },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.92f),
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
            )
        }
    }
}
