package com.hafif.launcher.ui.home

import android.appwidget.AppWidgetHostView
import android.view.View
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import com.hafif.launcher.R
import com.hafif.launcher.bridge.AppCatalogEntry
import com.hafif.launcher.bridge.AppKey
import com.hafif.launcher.bridge.FolderItem
import com.hafif.launcher.bridge.GridPos
import com.hafif.launcher.bridge.HomeItem
import com.hafif.launcher.bridge.HomeItemKind
import com.hafif.launcher.bridge.ShortcutRef
import com.hafif.launcher.bridge.WidgetSlot
import com.hafif.launcher.cache.IconCache
import com.hafif.launcher.platform.LauncherAppsManager
import com.hafif.launcher.platform.LauncherWidgetHost
import com.hafif.launcher.platform.TorchController
import com.hafif.launcher.ui.AnchorRect
import com.hafif.launcher.ui.components.AppIconTile
import com.hafif.launcher.ui.components.LauncherIcons
import kotlin.math.floor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun WorkspacePageGrid(
    page: Int,
    cols: Int,
    rows: Int,
    showLabels: Boolean,
    showDots: Boolean,
    activeNotifPackages: Set<String>,
    items: List<HomeItem>,
    appsByKey: Map<String, AppCatalogEntry>,
    swipeUpMap: Map<String, AppKey>,
    dragging: HomeItem?,
    draggingDrawerApp: AppCatalogEntry? = null,
    externalDragRootPos: Offset? = null,
    directDragActive: Boolean,
    editingWidgetId: ULong?,
    onGridBoundsChanged: (AnchorRect) -> Unit = {},
    onRemoveWidget: (HomeItem) -> Unit,
    onReaddWidget: (HomeItem) -> Unit,
    onShortcutClick: (ShortcutRef) -> Unit,
    onShortcutLongClick: (HomeItem, ShortcutRef) -> Unit,
    iconCache: IconCache,
    appsManager: LauncherAppsManager,
    widgetHost: LauncherWidgetHost,
    torchController: TorchController? = null,
    onAppClick: (AppCatalogEntry, AnchorRect?, View) -> Unit,
    onAppLongClick: (HomeItem, AppCatalogEntry, AnchorRect?) -> Unit,
    onDirectDragStart: (HomeItem) -> Unit,
    onFolderClick: (FolderItem, AnchorRect?) -> Unit,
    onFolderLongClick: (HomeItem, FolderItem, AnchorRect?) -> Unit,
    onWidgetLongClick: (HomeItem) -> Unit,
    onBuiltinWidgetEdit: (HomeItem) -> Unit = {},
    onEditStack: (ULong) -> Unit,
    onUpdateStackSlots: (ULong, List<WidgetSlot>, List<WidgetSlot>, Int) -> Unit,
    onEdgePageTurn: (Int) -> Unit,
    onCellSizeMeasured: (Float, Float) -> Unit,
    onDropCell: (GridPos) -> Unit,
    onCancelDrag: () -> Unit,
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val hostView = LocalView.current
    val currentDragging by rememberUpdatedState(dragging)
    val currentAppsByKey by rememberUpdatedState(appsByKey)
    val currentItems by rememberUpdatedState(items)

    // Sıfır BoxWithConstraints, sıfır onGloballyPositioned recomposition döngüsü!
    var gridSize by remember { mutableStateOf(IntSize.Zero) }
    var gridBounds by remember { mutableStateOf<AnchorRect?>(null) }
    val anchorMap = remember { HashMap<ULong, AnchorRect>() }
    val dragPointerState = remember { mutableStateOf<Offset?>(null) }
    var hoveredCell by remember { mutableStateOf<Pair<Int, Int>?>(null) }

    val cellWidthPx = if (gridSize.width > 0) gridSize.width.toFloat() / cols else 1f
    val cellHeightPx = if (gridSize.height > 0) gridSize.height.toFloat() / rows else 1f
    val curCellW by rememberUpdatedState(cellWidthPx)
    val curCellH by rememberUpdatedState(cellHeightPx)
    val curCols by rememberUpdatedState(cols)
    val curRows by rememberUpdatedState(rows)
    val dragSlopPx = with(density) { 8.dp.toPx() }
    val edgeTurnPx = with(density) { 28.dp.toPx() }

    val isDraggingAny = dragging != null || draggingDrawerApp != null || externalDragRootPos != null
    LaunchedEffect(isDraggingAny) {
        if (!isDraggingAny) {
            dragPointerState.value = null
            hoveredCell = null
        }
    }

    LaunchedEffect(externalDragRootPos, gridBounds, cols, rows) {
        val rootPt = externalDragRootPos ?: return@LaunchedEffect
        val (cell, edgeDir) = hitTestExternalDragCell(rootPt, gridBounds, cols, rows, edgeTurnPx)
        hoveredCell = cell
        if (edgeDir != 0) onEdgePageTurn(edgeDir)
    }

    fun pointToCell(pos: Offset): Pair<Int, Int> {
        val c = floor(pos.x / curCellW).toInt().coerceIn(0, (curCols - 1).coerceAtLeast(0))
        val r = floor(pos.y / curCellH).toInt().coerceIn(0, (curRows - 1).coerceAtLeast(0))
        return c to r
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { gridSize = it }
            .onGloballyPositioned { coords ->
                val b = coords.boundsInRoot()
                val rect = AnchorRect(b.left, b.top, b.right, b.bottom)
                gridBounds = rect
                onGridBoundsChanged(rect)
            },
    ) {
        if (gridSize.width > 0 && gridSize.height > 0) {
            val cellWidthDp = with(density) { cellWidthPx.toDp() }
            val cellHeightDp = with(density) { cellHeightPx.toDp() }
            LaunchedEffect(cellWidthDp, cellHeightDp) {
                onCellSizeMeasured(cellWidthDp.value, cellHeightDp.value)
            }

            if (isDraggingAny) {
                for (r in 0 until rows) {
                    for (c in 0 until cols) {
                        val hovered = hoveredCell == (c to r)
                        val occupied = items.any {
                            it.id != dragging?.id &&
                                it.pos.col.toInt() == c &&
                                it.pos.row.toInt() == r &&
                                (it.kind is HomeItemKind.App || it.kind is HomeItemKind.Folder || it.kind is HomeItemKind.Shortcut)
                        }
                        Box(
                            modifier = Modifier
                                .offset(x = cellWidthDp * c, y = cellHeightDp * r)
                                .width(cellWidthDp)
                                .height(cellHeightDp),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (hovered && occupied) {
                                Box(
                                    modifier = Modifier
                                        .size(minOf(cellWidthDp, cellHeightDp) * 0.86f)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.18f))
                                        .border(2.5.dp, MaterialTheme.colorScheme.primary, CircleShape),
                                )
                            } else if (hovered) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(6.dp)
                                        .clip(RoundedCornerShape(22.dp))
                                        .background(Color.White.copy(alpha = 0.16f))
                                        .border(1.5.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(22.dp)),
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.22f)),
                                )
                            }
                        }
                    }
                }
            }

            items.forEach { item ->
                key(item.id) {
                    val isBeingDragged = dragging?.id == item.id
                    val curItem by rememberUpdatedState(item)
                    val isTileGestureOwned = item.kind !is HomeItemKind.Widget &&
                        item.kind !is HomeItemKind.WidgetStack &&
                        item.kind !is HomeItemKind.BuiltinWidget

                    Box(
                        modifier = Modifier
                            .offset(x = cellWidthDp * item.pos.col.toInt(), y = cellHeightDp * item.pos.row.toInt())
                            .width(cellWidthDp * item.pos.spanX.toInt())
                            .height(cellHeightDp * item.pos.spanY.toInt())
                            .onGloballyPositioned { coords ->
                                val b = coords.boundsInRoot()
                                anchorMap[item.id] = AnchorRect(b.left, b.top, b.right, b.bottom)
                            }
                            .then(
                                if (isTileGestureOwned) {
                                    Modifier
                                        .pointerInput(item.id) {
                                            detectTapGestures(
                                                onTap = {
                                                    if (currentDragging != null) return@detectTapGestures
                                                    when (val k = curItem.kind) {
                                                        is HomeItemKind.App -> currentAppsByKey[k.key.stableId]?.let { entry ->
                                                            onAppClick(entry, anchorMap[curItem.id], hostView)
                                                        }
                                                        is HomeItemKind.Folder -> onFolderClick(k.folder, anchorMap[curItem.id])
                                                        is HomeItemKind.Widget -> Unit
                                                        is HomeItemKind.Shortcut -> onShortcutClick(k.shortcut)
                                                        is HomeItemKind.WidgetStack -> Unit
                                                        is HomeItemKind.BuiltinWidget -> Unit
                                                    }
                                                },
                                            )
                                        }
                                        .pointerInput(item.id) {
                                            var moved = false
                                            var totalDrag = Offset.Zero
                                            var startLocal = Offset.Zero
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = { start ->
                                                    if (currentDragging != null) return@detectDragGesturesAfterLongPress
                                                    moved = false
                                                    totalDrag = Offset.Zero
                                                    startLocal = start
                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                },
                                                onDrag = { change, dragAmount ->
                                                    if (currentDragging != null && currentDragging?.id != curItem.id) {
                                                        return@detectDragGesturesAfterLongPress
                                                    }
                                                    change.consume()
                                                    totalDrag += dragAmount
                                                    val ox = curCellW * curItem.pos.col.toInt()
                                                    val oy = curCellH * curItem.pos.row.toInt()
                                                    val absPos = Offset(ox + startLocal.x + totalDrag.x, oy + startLocal.y + totalDrag.y)
                                                    if (!moved && totalDrag.getDistance() > dragSlopPx) {
                                                        moved = true
                                                        onDirectDragStart(curItem)
                                                    }
                                                    if (moved) {
                                                        dragPointerState.value = absPos
                                                        val cell = pointToCell(absPos)
                                                        if (hoveredCell != cell) hoveredCell = cell
                                                        val edgePx = 28.dp.toPx()
                                                        if (absPos.x < edgePx) onEdgePageTurn(-1)
                                                        else if (absPos.x > gridSize.width - edgePx) onEdgePageTurn(1)
                                                    }
                                                },
                                                onDragEnd = {
                                                    if (!moved) {
                                                        val active = currentItems.firstOrNull { it.id == curItem.id } ?: curItem
                                                        when (val k = active.kind) {
                                                            is HomeItemKind.App -> currentAppsByKey[k.key.stableId]?.let {
                                                                onAppLongClick(active, it, anchorMap[active.id])
                                                            }
                                                            is HomeItemKind.Folder -> onFolderLongClick(active, k.folder, anchorMap[active.id])
                                                            is HomeItemKind.Widget -> Unit
                                                            is HomeItemKind.Shortcut -> onShortcutLongClick(active, k.shortcut)
                                                            is HomeItemKind.WidgetStack -> Unit
                                                            is HomeItemKind.BuiltinWidget -> Unit
                                                        }
                                                    } else {
                                                        val endPt = dragPointerState.value
                                                        dragPointerState.value = null
                                                        hoveredCell = null
                                                        moved = false
                                                        if (endPt != null) {
                                                            val (c, r) = pointToCell(endPt)
                                                            onDropCell(GridPos(page.toUShort(), c.toUByte(), r.toUByte()))
                                                        }
                                                    }
                                                },
                                                onDragCancel = {
                                                    val wasDragging = moved
                                                    dragPointerState.value = null
                                                    hoveredCell = null
                                                    moved = false
                                                    if (wasDragging) onCancelDrag()
                                                },
                                            )
                                        }
                                } else {
                                    Modifier
                                },
                            )
                            .graphicsLayer {
                                alpha = if (isBeingDragged) 0.25f else 1f
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        when (val kind = item.kind) {
                            is HomeItemKind.App -> {
                                val entry = appsByKey[kind.key.stableId]
                                if (entry != null) {
                                    AppIconTile(
                                        entry = entry,
                                        iconCache = iconCache,
                                        appsManager = appsManager,
                                        showLabel = showLabels,
                                        hasNotificationDot = showDots && entry.key.packageName in activeNotifPackages,
                                        hasSwipeUpIndicator = entry.key.stableId in swipeUpMap,
                                        interactive = false,
                                        onClick = {},
                                        onLongClick = {},
                                    )
                                }
                            }
                            is HomeItemKind.Folder -> FolderIconTile(
                                folder = kind.folder,
                                appsByKey = appsByKey,
                                iconCache = iconCache,
                                appsManager = appsManager,
                                showLabel = showLabels,
                                interactive = false,
                                onClick = {},
                                onLongClick = {},
                            )
                            is HomeItemKind.Shortcut -> {
                                var shortcutBitmap by remember(kind.shortcut.packageName, kind.shortcut.shortcutId) {
                                    mutableStateOf<ImageBitmap?>(null)
                                }
                                LaunchedEffect(kind.shortcut.packageName, kind.shortcut.shortcutId) {
                                    val bmp = withContext(Dispatchers.IO) {
                                        appsManager.loadShortcutIconDrawable(kind.shortcut)
                                            ?.toBitmap(width = 128, height = 128)
                                            ?.asImageBitmap()
                                    }
                                    shortcutBitmap = bmp
                                }
                                Column(
                                    modifier = Modifier.fillMaxSize().padding(4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    val bmp = shortcutBitmap
                                    if (bmp != null) {
                                        Image(
                                            bitmap = bmp,
                                            contentDescription = kind.shortcut.label,
                                            modifier = Modifier.size(48.dp),
                                        )
                                    } else {
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = MaterialTheme.colorScheme.secondaryContainer,
                                            modifier = Modifier.size(48.dp),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_apps),
                                                    contentDescription = kind.shortcut.label,
                                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                )
                                            }
                                        }
                                    }
                                    if (showLabels) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = kind.shortcut.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                            is HomeItemKind.WidgetStack -> {
                                val isEditing = editingWidgetId == item.id
                                Box(modifier = Modifier.fillMaxSize()) {
                                    WidgetStackHost(
                                        item = item,
                                        stack = kind.stack,
                                        widgetHost = widgetHost,
                                        cellWidthDp = cellWidthDp.value.toInt(),
                                        cellHeightDp = cellHeightDp.value.toInt(),
                                        isEditing = isEditing,
                                        onRemoveMissingSlot = { missing ->
                                            val remaining = kind.stack.widgets.filterNot { it.widgetId == missing.widgetId }
                                            onUpdateStackSlots(item.id, kind.stack.widgets, remaining, 0)
                                        },
                                    )
                                    Surface(
                                        shape = CircleShape,
                                        color = Color.Black.copy(alpha = 0.45f),
                                        contentColor = Color.White,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp)
                                            .size(26.dp)
                                            .clickable { onEditStack(item.id) },
                                    ) {
                                        Icon(
                                            imageVector = LauncherIcons.MoreHoriz,
                                            contentDescription = stringResource(R.string.widget_stack_title),
                                            tint = Color.White,
                                            modifier = Modifier.padding(4.dp).size(16.dp),
                                        )
                                    }
                                }
                            }
                            is HomeItemKind.Widget -> {
                                val isEditing = editingWidgetId == item.id
                                Box(
                                    modifier = Modifier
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
                                    val widgetInfo = remember(kind.widgetId) {
                                        widgetHost.getWidgetInfo(kind.widgetId)
                                    }
                                    if (widgetInfo == null) {
                                        Surface(
                                            shape = RoundedCornerShape(18.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.88f),
                                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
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
                                                Text(
                                                    text = kind.providerComponent.substringBefore("/"),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    TextButton(
                                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                                        onClick = { onReaddWidget(item) },
                                                    ) {
                                                        Text(
                                                            text = stringResource(R.string.widget_readd),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            maxLines = 1,
                                                        )
                                                    }
                                                    TextButton(
                                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                                        onClick = { onRemoveWidget(item) },
                                                    ) {
                                                        Text(
                                                            text = stringResource(R.string.widget_remove),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.error,
                                                            maxLines = 1,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    } else {
                                        AndroidView(
                                            factory = { ctx ->
                                                widgetHost.createHostView(
                                                    hostContext = ctx,
                                                    widgetId = kind.widgetId,
                                                    spanX = item.pos.spanX.toInt(),
                                                    spanY = item.pos.spanY.toInt(),
                                                    cellWidthDp = cellWidthDp.value.toInt(),
                                                    cellHeightDp = cellHeightDp.value.toInt(),
                                                ) ?: android.widget.FrameLayout(ctx)
                                            },
                                            update = { view ->
                                                if (view is AppWidgetHostView) {
                                                    widgetHost.updateSizeOptions(
                                                        view,
                                                        item.pos.spanX.toInt(),
                                                        item.pos.spanY.toInt(),
                                                        cellWidthDp.value.toInt(),
                                                        cellHeightDp.value.toInt(),
                                                    )
                                                }
                                            },
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = Color.Black.copy(alpha = 0.45f),
                                        contentColor = Color.White,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .clickable { onWidgetLongClick(item) },
                                    ) {
                                        Icon(
                                            imageVector = LauncherIcons.MoreHoriz,
                                            contentDescription = stringResource(R.string.widget_edit),
                                            tint = Color.White,
                                            modifier = Modifier.padding(4.dp).size(16.dp),
                                        )
                                    }
                                }
                            }
                            is HomeItemKind.BuiltinWidget -> {
                                BuiltinWidgetTile(
                                    widget = kind.widget,
                                    torchController = torchController,
                                    onEdit = { onBuiltinWidgetEdit(item) },
                                )
                            }
                        }
                    }
                }
            }

            val overlayDragKey: Any? = dragging?.id ?: draggingDrawerApp?.key?.stableId
            if (isDraggingAny && !directDragActive && overlayDragKey != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(overlayDragKey, page) {
                            detectTapGestures { tapOffset ->
                                val (c, r) = pointToCell(tapOffset)
                                onDropCell(GridPos(page.toUShort(), c.toUByte(), r.toUByte()))
                            }
                        }
                        .pointerInput(overlayDragKey, page) {
                            detectDragGestures(
                                onDragStart = { start ->
                                    dragPointerState.value = start
                                    hoveredCell = pointToCell(start)
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    dragPointerState.value = change.position
                                    val cell = pointToCell(change.position)
                                    if (hoveredCell != cell) hoveredCell = cell
                                    val edgePx = 28.dp.toPx()
                                    if (change.position.x < edgePx) onEdgePageTurn(-1)
                                    else if (change.position.x > gridSize.width - edgePx) onEdgePageTurn(1)
                                },
                                onDragEnd = {
                                    val end = dragPointerState.value
                                    dragPointerState.value = null
                                    hoveredCell = null
                                    if (end != null) {
                                        val (c, r) = pointToCell(end)
                                        onDropCell(GridPos(page.toUShort(), c.toUByte(), r.toUByte()))
                                    }
                                },
                                onDragCancel = {
                                    dragPointerState.value = null
                                    hoveredCell = null
                                },
                            )
                        },
                )
            }

            if (dragging != null) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .graphicsLayer {
                            val pt = dragPointerState.value
                            if (pt == null) {
                                alpha = 0f
                            } else {
                                alpha = 1f
                                translationX = pt.x - size.width * 0.5f
                                translationY = pt.y - size.height * 0.5f
                                scaleX = 1.15f
                                scaleY = 1.15f
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    when (val k = dragging.kind) {
                        is HomeItemKind.App -> appsByKey[k.key.stableId]?.let { dragEntry ->
                            AppIconTile(
                                entry = dragEntry,
                                iconCache = iconCache,
                                appsManager = appsManager,
                                showLabel = false,
                                interactive = false,
                                onClick = {},
                                onLongClick = {},
                            )
                        }
                        is HomeItemKind.Folder -> FolderIconTile(
                            folder = k.folder,
                            appsByKey = appsByKey,
                            iconCache = iconCache,
                            appsManager = appsManager,
                            showLabel = false,
                            interactive = false,
                            onClick = {},
                            onLongClick = {},
                        )
                        is HomeItemKind.Shortcut -> Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_apps),
                                    contentDescription = k.shortcut.label,
                                )
                            }
                        }
                        is HomeItemKind.WidgetStack -> Box(
                            modifier = Modifier
                                .size(56.dp)
                                .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(14.dp)),
                        )
                        is HomeItemKind.Widget -> Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)),
                        )
                        is HomeItemKind.BuiltinWidget -> Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.90f)),
                        )
                    }
                }
            }
        }
    }
}
