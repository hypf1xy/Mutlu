package com.hafif.launcher.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.hafif.launcher.R
import com.hafif.launcher.bridge.BuiltinWidgetKind
import com.hafif.launcher.bridge.BuiltinWidgetStyle
import com.hafif.launcher.platform.WidgetProviderOption

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WidgetPickerDialog(
    widgets: List<WidgetProviderOption>,
    onSelect: (WidgetProviderOption) -> Unit,
    onSelectBuiltin: ((BuiltinWidgetKind, BuiltinWidgetStyle) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    var builtinStyle by remember { mutableStateOf(BuiltinWidgetStyle.Tonal) }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp),
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.widget_picker_title),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.dismiss))
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (onSelectBuiltin != null) {
                        item(key = "builtin_header") {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = stringResource(R.string.widget_picker_builtin_section),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(
                                        BuiltinWidgetStyle.Minimal to R.string.builtin_style_minimal,
                                        BuiltinWidgetStyle.Tonal to R.string.builtin_style_tonal,
                                        BuiltinWidgetStyle.Glass to R.string.builtin_style_glass,
                                    ).forEach { (style, resId) ->
                                        FilterChip(
                                            selected = builtinStyle == style,
                                            onClick = { builtinStyle = style },
                                            label = { Text(stringResource(resId)) },
                                        )
                                    }
                                }
                            }
                        }
                        item(key = "builtin_grid") {
                            val items = listOf(
                                BuiltinWidgetKind.Clock to R.string.builtin_widget_clock,
                                BuiltinWidgetKind.Calendar to R.string.builtin_widget_calendar,
                                BuiltinWidgetKind.Battery to R.string.builtin_widget_battery,
                                BuiltinWidgetKind.Countdown to R.string.builtin_widget_countdown,
                                BuiltinWidgetKind.QuickNote to R.string.builtin_widget_quick_note,
                                BuiltinWidgetKind.FlashlightTile to R.string.builtin_widget_flashlight,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(vertical = 6.dp),
                            ) {
                                items.forEach { (kind, labelRes) ->
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.clickable { onSelectBuiltin(kind, builtinStyle) },
                                    ) {
                                        Text(
                                            text = stringResource(labelRes),
                                            style = MaterialTheme.typography.labelLarge,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        )
                                    }
                                }
                            }
                        }
                        item(key = "system_header") {
                            Column {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                                Text(
                                    text = stringResource(R.string.widget_picker_system_section),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(bottom = 4.dp),
                                )
                            }
                        }
                    }
                    if (widgets.isEmpty()) {
                        item(key = "empty_widgets") {
                            Text(
                                text = stringResource(R.string.widget_picker_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 16.dp),
                            )
                        }
                    } else {
                        items(
                            widgets,
                            key = { "${it.info.provider.packageName}/${it.info.provider.className}" },
                        ) { option ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 56.dp)
                                    .clickable { onSelect(option) }
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = option.widgetLabel,
                                        style = MaterialTheme.typography.bodyLarge,
                                    )
                                    Text(
                                        text = option.appLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                ) {
                                    Text(
                                        text = "${option.spanX}×${option.spanY}",
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
