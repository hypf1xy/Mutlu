package com.hafif.launcher.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.hafif.launcher.R
import com.hafif.launcher.bridge.LauncherState
import com.hafif.launcher.ui.components.LauncherIcons

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PageManagerSheet(
    launcherState: LauncherState,
    onAddPage: () -> Unit,
    onSetDefault: (Int) -> Unit,
    onReorder: (List<Int>) -> Unit,
    onDeleteEmpty: (Int) -> Unit,
    onDeleteWithRelocate: (page: Int, targetPage: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val maxItemPage = launcherState.homeItems.maxOfOrNull { it.pos.page.toInt() } ?: 0
    val pageCount = maxOf(launcherState.pageCount.toInt(), maxItemPage + 1).coerceAtLeast(1)
    val defaultPage = launcherState.defaultPage.toInt().coerceIn(0, pageCount - 1)
    val counts = remember(launcherState.homeItems, pageCount) {
        IntArray(pageCount).also { arr ->
            launcherState.homeItems.forEach { item ->
                val p = item.pos.page.toInt()
                if (p in 0 until pageCount) arr[p]++
            }
        }
    }

    var relocatePage by remember { mutableStateOf<Int?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp),
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.page_manager_title),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.close))
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f, fill = false),
                ) {
                    itemsIndexed((0 until pageCount).toList(), key = { _, idx -> idx }) { _, pageIdx ->
                        val itemCount = counts[pageIdx]
                        val isDefault = pageIdx == defaultPage
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (isDefault) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.page_manager_target_page, pageIdx + 1),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                        )
                                        if (isDefault) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = MaterialTheme.colorScheme.primary,
                                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.page_manager_default_badge),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = if (itemCount == 0) {
                                            stringResource(R.string.page_manager_empty)
                                        } else {
                                            stringResource(R.string.page_manager_item_count, itemCount)
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (pageIdx > 0) {
                                    IconButton(
                                        onClick = {
                                            val order = (0 until pageCount).toMutableList()
                                            val tmp = order[pageIdx - 1]
                                            order[pageIdx - 1] = order[pageIdx]
                                            order[pageIdx] = tmp
                                            onReorder(order)
                                        },
                                    ) {
                                        Text("←", style = MaterialTheme.typography.titleMedium)
                                    }
                                }
                                if (pageIdx < pageCount - 1) {
                                    IconButton(
                                        onClick = {
                                            val order = (0 until pageCount).toMutableList()
                                            val tmp = order[pageIdx + 1]
                                            order[pageIdx + 1] = order[pageIdx]
                                            order[pageIdx] = tmp
                                            onReorder(order)
                                        },
                                    ) {
                                        Text("→", style = MaterialTheme.typography.titleMedium)
                                    }
                                }
                                if (!isDefault) {
                                    IconButton(onClick = { onSetDefault(pageIdx) }) {
                                        Icon(
                                            imageVector = LauncherIcons.Home,
                                            contentDescription = stringResource(R.string.page_manager_set_default),
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                                if (pageCount > 1) {
                                    IconButton(
                                        onClick = {
                                            if (itemCount == 0) {
                                                onDeleteEmpty(pageIdx)
                                            } else {
                                                relocatePage = pageIdx
                                            }
                                        },
                                    ) {
                                        Icon(
                                            imageVector = LauncherIcons.Delete,
                                            contentDescription = stringResource(R.string.menu_delete_empty_page),
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (pageCount < 12) {
                    OutlinedButton(
                        onClick = onAddPage,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                    ) {
                        Text(stringResource(R.string.pref_add_empty_page))
                    }
                }
            }
        }
    }

    val pendingDelete = relocatePage
    if (pendingDelete != null && pageCount > 1) {
        val candidates = (0 until pageCount).filter { it != pendingDelete }
        var targetPage by remember(pendingDelete) { mutableIntStateOf(candidates.first()) }
        AlertDialog(
            onDismissRequest = { relocatePage = null },
            title = { Text(stringResource(R.string.page_manager_relocate_title, pendingDelete + 1)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.page_manager_relocate_hint, counts[pendingDelete]),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        candidates.forEach { dest ->
                            FilterChip(
                                selected = targetPage == dest,
                                onClick = { targetPage = dest },
                                label = { Text(stringResource(R.string.page_manager_target_page, dest + 1)) },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        relocatePage = null
                        onDeleteWithRelocate(pendingDelete, targetPage)
                    },
                ) {
                    Text(
                        text = stringResource(R.string.page_manager_relocate_confirm),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { relocatePage = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}
