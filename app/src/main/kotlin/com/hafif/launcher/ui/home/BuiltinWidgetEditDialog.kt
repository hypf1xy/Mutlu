package com.hafif.launcher.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.hafif.launcher.R
import com.hafif.launcher.bridge.BuiltinWidgetItem
import com.hafif.launcher.bridge.BuiltinWidgetKind
import com.hafif.launcher.bridge.BuiltinWidgetStyle
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BuiltinWidgetEditDialog(
    widget: BuiltinWidgetItem,
    onSave: (style: BuiltinWidgetStyle, label: String, note: String, targetEpochMs: Long?) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
    onMove: (() -> Unit)? = null,
) {
    var style by remember(widget.id) { mutableStateOf(widget.style) }
    var label by remember(widget.id) { mutableStateOf(widget.label) }
    var note by remember(widget.id) { mutableStateOf(widget.note) }
    val initialDays = remember(widget.id, widget.targetEpochMs) {
        val t = widget.targetEpochMs ?: (System.currentTimeMillis() + 7L * 86_400_000L)
        ((t - System.currentTimeMillis()) / 86_400_000L).coerceIn(0L, 365L).toFloat()
    }
    var daysFromNow by remember(widget.id) { mutableFloatStateOf(initialDays) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.builtin_edit_title),
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = stringResource(R.string.builtin_edit_style),
                    style = MaterialTheme.typography.labelLarge,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        BuiltinWidgetStyle.Minimal to R.string.builtin_style_minimal,
                        BuiltinWidgetStyle.Tonal to R.string.builtin_style_tonal,
                        BuiltinWidgetStyle.Glass to R.string.builtin_style_glass,
                    ).forEach { (candidate, resId) ->
                        FilterChip(
                            selected = style == candidate,
                            onClick = { style = candidate },
                            label = { Text(stringResource(resId)) },
                        )
                    }
                }
                OutlinedTextField(
                    value = label,
                    onValueChange = { if (it.length <= 80) label = it },
                    label = { Text(stringResource(R.string.builtin_edit_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (widget.kind == BuiltinWidgetKind.QuickNote) {
                    OutlinedTextField(
                        value = note,
                        onValueChange = { if (it.length <= 512) note = it },
                        label = { Text(stringResource(R.string.builtin_edit_note)) },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (widget.kind == BuiltinWidgetKind.Countdown) {
                    Text(
                        text = "${stringResource(R.string.builtin_edit_target_days)}: ${daysFromNow.roundToInt()}",
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Slider(
                        value = daysFromNow,
                        onValueChange = { daysFromNow = it },
                        valueRange = 0f..365f,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        TextButton(onClick = onRemove) {
                            Text(
                                text = stringResource(R.string.builtin_action_remove),
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        if (onMove != null) {
                            TextButton(onClick = onMove) {
                                Text(text = stringResource(R.string.menu_move).substringBefore(" "))
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = onDismiss) {
                            Text(stringResource(R.string.cancel))
                        }
                        TextButton(
                            onClick = {
                                val nextTarget = if (widget.kind == BuiltinWidgetKind.Countdown) {
                                    System.currentTimeMillis() + daysFromNow.roundToInt().toLong() * 86_400_000L
                                } else {
                                    widget.targetEpochMs
                                }
                                onSave(style, label.trim(), note, nextTarget)
                            },
                        ) {
                            Text(stringResource(R.string.save))
                        }
                    }
                }
            }
        }
    }
}
