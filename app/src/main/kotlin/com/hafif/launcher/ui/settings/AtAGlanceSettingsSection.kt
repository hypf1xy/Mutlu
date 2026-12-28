package com.hafif.launcher.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import com.hafif.launcher.R
import com.hafif.launcher.bridge.AtAGlanceSlot

@Composable
private fun atAGlanceSlotLabel(slot: AtAGlanceSlot): String = when (slot) {
    AtAGlanceSlot.Date -> stringResource(R.string.glance_slot_date)
    AtAGlanceSlot.Battery -> stringResource(R.string.glance_slot_battery)
    AtAGlanceSlot.NextAlarm -> stringResource(R.string.glance_slot_next_alarm)
    AtAGlanceSlot.Flashlight -> stringResource(R.string.glance_slot_flashlight)
    AtAGlanceSlot.DigitalClock -> stringResource(R.string.glance_slot_digital_clock)
    AtAGlanceSlot.DayProgress -> stringResource(R.string.glance_slot_day_progress)
    AtAGlanceSlot.SearchShortcut -> stringResource(R.string.glance_slot_search_shortcut)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AtAGlanceSettingsSection(
    enabled: Boolean,
    slots: List<AtAGlanceSlot>,
    onUpdate: (enabled: Boolean, slots: List<AtAGlanceSlot>) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SwitchPref(
            label = stringResource(R.string.pref_at_a_glance),
            checked = enabled,
            onCheckedChange = { onUpdate(it, slots) },
        )
        if (enabled) {
            Text(
                text = stringResource(R.string.at_a_glance_slots_title),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = stringResource(R.string.at_a_glance_slots_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (slots.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    FlowRow(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        slots.forEach { slot ->
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            ) {
                                Text(
                                    text = atAGlanceSlotLabel(slot),
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
            }
            // Selected ordered slots with move arrows
            slots.forEachIndexed { idx, slot ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "${idx + 1}. ${atAGlanceSlotLabel(slot)}",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Row {
                            if (idx > 0) {
                                IconButton(
                                    onClick = {
                                        val next = slots.toMutableList()
                                        val tmp = next[idx - 1]
                                        next[idx - 1] = next[idx]
                                        next[idx] = tmp
                                        onUpdate(true, next)
                                    },
                                ) { Text("↑") }
                            }
                            if (idx < slots.lastIndex) {
                                IconButton(
                                    onClick = {
                                        val next = slots.toMutableList()
                                        val tmp = next[idx + 1]
                                        next[idx + 1] = next[idx]
                                        next[idx] = tmp
                                        onUpdate(true, next)
                                    },
                                ) { Text("↓") }
                            }
                            IconButton(
                                onClick = {
                                    onUpdate(true, slots.filterIndexed { i, _ -> i != idx })
                                },
                            ) { Text("×") }
                        }
                    }
                }
            }
            // Toggle chips for all 7 slots
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AtAGlanceSlot.entries.forEach { slot ->
                    val selected = slot in slots
                    FilterChip(
                        selected = selected,
                        enabled = selected || slots.size < 5,
                        onClick = {
                            val next = if (selected) {
                                slots.filter { it != slot }
                            } else {
                                (slots + slot).distinct().take(5)
                            }
                            onUpdate(true, next)
                        },
                        label = { Text(atAGlanceSlotLabel(slot)) },
                    )
                }
            }
        }
    }
}
