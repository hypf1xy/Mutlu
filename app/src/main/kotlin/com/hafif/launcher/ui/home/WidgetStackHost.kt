package com.hafif.launcher.ui.home

import android.appwidget.AppWidgetHostView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.hafif.launcher.R
import com.hafif.launcher.bridge.HomeItem
import com.hafif.launcher.bridge.WidgetSlot
import com.hafif.launcher.bridge.WidgetStackItem
import com.hafif.launcher.platform.LauncherWidgetHost

@Composable
fun WidgetStackHost(
    item: HomeItem,
    stack: WidgetStackItem,
    widgetHost: LauncherWidgetHost,
    cellWidthDp: Int,
    cellHeightDp: Int,
    isEditing: Boolean,
    onRemoveMissingSlot: (WidgetSlot) -> Unit,
    modifier: Modifier = Modifier,
) {
    val count = stack.widgets.size
    if (count == 0) {
        Box(modifier = modifier.fillMaxSize())
        return
    }
    val initial = stack.activeIndex.toInt().coerceIn(0, (count - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(initialPage = initial, pageCount = { count })

    LaunchedEffect(initial, count) {
        if (pagerState.currentPage >= count) {
            pagerState.scrollToPage((count - 1).coerceAtLeast(0))
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(4.dp)
            .then(
                if (isEditing) {
                    Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(18.dp))
                } else {
                    Modifier
                },
            ),
    ) {
        // beyondViewportPageCount = 0 -> gorunmeyen widgetlarda gereksiz redraw/compose yok.
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 0,
            modifier = Modifier.fillMaxSize(),
        ) { pageIdx ->
            val slot = stack.widgets.getOrNull(pageIdx) ?: return@HorizontalPager
            val slotInfo = remember(slot.widgetId) { widgetHost.getWidgetInfo(slot.widgetId) }
            if (slotInfo == null) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.88f),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.widget_missing_title),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        TextButton(
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            onClick = { onRemoveMissingSlot(slot) },
                        ) {
                            Text(
                                text = stringResource(R.string.widget_remove),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            } else {
                AndroidView(
                    factory = { ctx ->
                        widgetHost.createHostView(
                            hostContext = ctx,
                            widgetId = slot.widgetId,
                            spanX = item.pos.spanX.toInt(),
                            spanY = item.pos.spanY.toInt(),
                            cellWidthDp = cellWidthDp,
                            cellHeightDp = cellHeightDp,
                        ) ?: android.widget.FrameLayout(ctx)
                    },
                    update = { view ->
                        if (view is AppWidgetHostView) {
                            widgetHost.updateSizeOptions(
                                view = view,
                                spanX = item.pos.spanX.toInt(),
                                spanY = item.pos.spanY.toInt(),
                                cellWidthDp = cellWidthDp,
                                cellHeightDp = cellHeightDp,
                            )
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        if (count > 1) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 6.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.38f))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(count) { idx ->
                    val active = pagerState.currentPage == idx
                    Box(
                        modifier = Modifier
                            .size(if (active) 7.dp else 5.dp)
                            .clip(CircleShape)
                            .background(if (active) Color.White else Color.White.copy(alpha = 0.45f)),
                    )
                }
            }
        }
    }
}

internal fun moveWidgetSlot(
    widgets: List<WidgetSlot>,
    activeIndex: Int,
    fromIndex: Int,
    toIndex: Int,
): Pair<List<WidgetSlot>, Int> {
    if (fromIndex !in widgets.indices || toIndex !in widgets.indices || fromIndex == toIndex) {
        return widgets to activeIndex.coerceIn(0, (widgets.size - 1).coerceAtLeast(0))
    }
    val list = widgets.toMutableList()
    val tmp = list[toIndex]
    list[toIndex] = list[fromIndex]
    list[fromIndex] = tmp
    val nextActive = when (activeIndex) {
        fromIndex -> toIndex
        toIndex -> fromIndex
        else -> activeIndex
    }
    return list to nextActive
}

internal fun removeWidgetSlot(
    widgets: List<WidgetSlot>,
    activeIndex: Int,
    widgetId: Int,
): Pair<List<WidgetSlot>, Int> {
    val list = widgets.filterNot { it.widgetId == widgetId }
    val nextActive = activeIndex.coerceIn(0, (list.size - 1).coerceAtLeast(0))
    return list to nextActive
}

@Composable
fun WidgetStackEditorDialog(
    widgets: List<WidgetSlot>,
    activeIndex: Int,
    onAddWidget: () -> Unit,
    onSave: (List<WidgetSlot>, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val ordered = remember(widgets) { mutableStateOf(widgets) }
    val defaultIdx = remember(activeIndex, widgets) {
        mutableIntStateOf(activeIndex.coerceIn(0, (widgets.size - 1).coerceAtLeast(0)))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.widget_stack_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp)) {
                    itemsIndexed(ordered.value, key = { _, w -> "ws_${w.widgetId}" }) { idx, slot ->
                        val isDef = idx == defaultIdx.intValue
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(
                                contentPadding = PaddingValues(horizontal = 4.dp),
                                onClick = { defaultIdx.intValue = idx },
                            ) {
                                Text(if (isDef) "★" else "☆")
                            }
                            Text(
                                text = slot.providerComponent.substringAfterLast("/").ifBlank { slot.providerComponent },
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                contentPadding = PaddingValues(horizontal = 4.dp),
                                enabled = idx > 0,
                                onClick = {
                                    val (nextList, nextActive) = moveWidgetSlot(ordered.value, defaultIdx.intValue, idx, idx - 1)
                                    ordered.value = nextList
                                    defaultIdx.intValue = nextActive
                                },
                            ) { Text("▲") }
                            TextButton(
                                contentPadding = PaddingValues(horizontal = 4.dp),
                                enabled = idx < ordered.value.lastIndex,
                                onClick = {
                                    val (nextList, nextActive) = moveWidgetSlot(ordered.value, defaultIdx.intValue, idx, idx + 1)
                                    ordered.value = nextList
                                    defaultIdx.intValue = nextActive
                                },
                            ) { Text("▼") }
                            TextButton(
                                contentPadding = PaddingValues(horizontal = 4.dp),
                                onClick = {
                                    val (nextList, nextActive) = removeWidgetSlot(ordered.value, defaultIdx.intValue, slot.widgetId)
                                    ordered.value = nextList
                                    defaultIdx.intValue = nextActive
                                },
                            ) {
                                Text("×", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
                TextButton(onClick = onAddWidget) {
                    Text(stringResource(R.string.widget_stack_add))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(ordered.value, defaultIdx.intValue) }) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}
