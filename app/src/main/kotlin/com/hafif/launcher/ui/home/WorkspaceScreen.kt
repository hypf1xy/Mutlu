package com.hafif.launcher.ui.home

import android.appwidget.AppWidgetHostView
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableLongStateOf
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import com.hafif.launcher.R
import com.hafif.launcher.bridge.AppCatalogEntry
import com.hafif.launcher.bridge.AppKey
import com.hafif.launcher.bridge.DockItem
import com.hafif.launcher.bridge.FolderItem
import com.hafif.launcher.bridge.GridPos
import com.hafif.launcher.bridge.HomeItem
import com.hafif.launcher.bridge.HomeItemKind
import com.hafif.launcher.bridge.ShortcutRef
import com.hafif.launcher.bridge.SettingsRouteId
import com.hafif.launcher.cache.IconCache
import com.hafif.launcher.platform.DockStyle
import com.hafif.launcher.platform.GestureAction
import com.hafif.launcher.platform.LauncherAppsManager
import com.hafif.launcher.platform.LauncherWidgetHost
import com.hafif.launcher.platform.PageTransitionEffect
import com.hafif.launcher.platform.TorchController
import com.hafif.launcher.ui.AnchorRect
import com.hafif.launcher.ui.ContextMenuTarget
import com.hafif.launcher.ui.LauncherStateHolder
import com.hafif.launcher.ui.LauncherUiState
import com.hafif.launcher.ui.components.AppIconTile
import com.hafif.launcher.ui.components.AtAGlanceBar

import com.hafif.launcher.ui.components.LauncherIcons
import kotlin.math.abs
import kotlin.math.floor

@Composable
fun WorkspaceScreen(
    uiState: LauncherUiState,
    stateHolder: LauncherStateHolder,
    iconCache: IconCache,
    appsManager: LauncherAppsManager,
    widgetHost: LauncherWidgetHost,
    torchController: TorchController,
    activeNotifPackages: Set<String>,
    onRequestDefaultHome: () -> Unit,
    modifier: Modifier = Modifier,
    onDrawerPullDelta: (Float) -> Unit = {},
    onDrawerPullSettle: (Float) -> Unit = {},
) {
    val launcherState = uiState.state ?: return
    val grid = launcherState.grid
    val showDots = launcherState.settings.notificationDots && uiState.notificationAccessGranted
    val maxItemPage = launcherState.homeItems.maxOfOrNull { it.pos.page.toInt() } ?: 0
    val pageCount = maxOf(launcherState.pageCount.toInt(), maxItemPage + 1).coerceAtLeast(1)
    val defaultPage = launcherState.defaultPage.toInt().coerceIn(0, (pageCount - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(initialPage = defaultPage, pageCount = { pageCount })
    val haptics = LocalHapticFeedback.current
    val dragging = uiState.draggingHomeItem
    val editingWidget = uiState.editingWidgetId?.let { id -> launcherState.homeItems.firstOrNull { it.id == id } }
    var directDragActive by remember { mutableStateOf(false) }
    val edgeScope = rememberCoroutineScope()
    val lastEdgeTurnMs = remember { mutableLongStateOf(0L) }
    val dockAnchors = remember { HashMap<Int, AnchorRect>() }

    LaunchedEffect(dragging == null) {
        if (dragging == null) directDragActive = false
    }

    LaunchedEffect(pageCount) {
        if (pagerState.currentPage >= pageCount) {
            pagerState.scrollToPage((pageCount - 1).coerceAtLeast(0))
        }
    }

    LaunchedEffect(pagerState.currentPage) {
        stateHolder.setCurrentHomePage(pagerState.currentPage)
    }

    LaunchedEffect(uiState.homePressCounter) {
        if (uiState.homePressCounter > 0) {
            val target = defaultPage.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
            if (pagerState.currentPage != target) {
                pagerState.animateScrollToPage(target)
            }
        }
    }

    val currentSwipeUp by rememberUpdatedState(uiState.swipeUpAction)
    val currentSwipeDown by rememberUpdatedState(uiState.swipeDownAction)
    val currentDraggingGlobal by rememberUpdatedState(dragging)
    val pullMod = Modifier.pointerInput(Unit) {
        val velocityTracker = VelocityTracker()
        var totalDy = 0f
        var pullingDrawer = false
        var blockedByItemDrag = false
        detectVerticalDragGestures(
            onDragStart = {
                totalDy = 0f
                pullingDrawer = false
                blockedByItemDrag = currentDraggingGlobal != null
                velocityTracker.resetTracking()
            },
            onVerticalDrag = { change, dragAmount ->
                if (blockedByItemDrag || currentDraggingGlobal != null) {
                    blockedByItemDrag = true
                    return@detectVerticalDragGestures
                }
                totalDy += dragAmount
                velocityTracker.addPosition(change.uptimeMillis, change.position)
                if (!pullingDrawer && totalDy < -10f && currentSwipeUp == GestureAction.Drawer) {
                    pullingDrawer = true
                }
                if (pullingDrawer) {
                    change.consume()
                    onDrawerPullDelta(dragAmount)
                }
            },
            onDragEnd = {
                if (!blockedByItemDrag && currentDraggingGlobal == null) {
                    if (pullingDrawer) {
                        onDrawerPullSettle(velocityTracker.calculateVelocity().y)
                    } else if (totalDy < -48f && currentSwipeUp != GestureAction.Drawer) {
                        stateHolder.onWorkspaceSwipeUp()
                    } else if (totalDy > 48f && currentSwipeDown != GestureAction.None) {
                        stateHolder.onWorkspaceSwipeDown()
                    }
                }
                totalDy = 0f
                pullingDrawer = false
                blockedByItemDrag = false
            },
            onDragCancel = {
                if (pullingDrawer && currentDraggingGlobal == null) onDrawerPullSettle(0f)
                totalDy = 0f
                pullingDrawer = false
                blockedByItemDrag = false
            },
        )
    }

    val folderDefaults = FolderDefaultsState(
        previewStyle = launcherState.settings.defaultFolderPreview,
        shape = launcherState.settings.defaultFolderShape,
        openColumns = launcherState.settings.defaultFolderColumns.toInt().coerceIn(3, 5),
        iconShape = launcherState.settings.iconShape,
    )
    CompositionLocalProvider(LocalFolderDefaults provides folderDefaults) {
    Box(modifier = modifier.fillMaxSize()) {
        val baseDim = (uiState.wallpaperDimPercent.coerceIn(0, 60)) / 100f
        if (baseDim > 0.005f) {
            Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = baseDim)))
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = 0.14f),
                            0.22f to Color.Transparent,
                            0.78f to Color.Transparent,
                            1.0f to Color.Black.copy(alpha = 0.16f),
                        ),
                    ),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .then(pullMod)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            // Sabit üst alan — sürüklerken ızgara yüksekliği değişmez
            Box(modifier = Modifier.fillMaxWidth()) {
                if (uiState.showAtAGlance) {
                    AtAGlanceBar(
                        torchController = torchController,
                        modifier = Modifier.graphicsLayer {
                            alpha = if (dragging != null || editingWidget != null) 0f else 1f
                        },
                    )
                }

                if (editingWidget != null) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            TextButton(onClick = {
                                stateHolder.resizeWidget(editingWidget, editingWidget.pos.spanX.toInt() - 1, editingWidget.pos.spanY.toInt())
                            }) { Text("W−") }
                            TextButton(onClick = {
                                stateHolder.resizeWidget(editingWidget, editingWidget.pos.spanX.toInt() + 1, editingWidget.pos.spanY.toInt())
                            }) { Text("W+") }
                            TextButton(onClick = {
                                stateHolder.resizeWidget(editingWidget, editingWidget.pos.spanX.toInt(), editingWidget.pos.spanY.toInt() - 1)
                            }) { Text("H−") }
                            TextButton(onClick = {
                                stateHolder.resizeWidget(editingWidget, editingWidget.pos.spanX.toInt(), editingWidget.pos.spanY.toInt() + 1)
                            }) { Text("H+") }
                            TextButton(onClick = { stateHolder.openWidgetPickerForStack(editingWidget.id) }) {
                                Text(stringResource(R.string.widget_stack_btn))
                            }
                            TextButton(onClick = { stateHolder.startDraggingHomeItem(editingWidget) }) {
                                Text(stringResource(R.string.menu_move).substringBefore(" "))
                            }
                            TextButton(onClick = { stateHolder.removeWidgetItem(editingWidget) }) {
                                Text(stringResource(R.string.widget_remove), color = MaterialTheme.colorScheme.error)
                            }
                            TextButton(onClick = { stateHolder.setEditingWidgetId(null) }) {
                                Text(stringResource(R.string.widget_done))
                            }
                        }
                    }
                } else if (dragging != null) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.94f),
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.drag_hint),
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = {
                                directDragActive = false
                                stateHolder.cancelDragging()
                            }) {
                                Text(stringResource(R.string.cancel))
                            }
                        }
                    }
                } else if (!uiState.isDefaultHome && uiState.showDefaultBanner) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = Color.Black.copy(alpha = 0.44f),
                        contentColor = Color.White,
                        border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.18f)),
                        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 4.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Button(onClick = onRequestDefaultHome, modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.set_default_banner))
                            }
                            TextButton(onClick = stateHolder::dismissDefaultBanner) {
                                Text(stringResource(R.string.dismiss), color = Color.White)
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (currentDraggingGlobal == null) stateHolder.onWorkspaceDoubleTap()
                            },
                            onLongPress = {
                                if (currentDraggingGlobal == null) {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    stateHolder.setWorkspaceMenuOpen(true)
                                }
                            },
                        )
                    },
            ) {
                HorizontalPager(
                    state = pagerState,
                    userScrollEnabled = true,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                if (dragging != null) return@graphicsLayer
                                val effect = uiState.pageTransitionEffect
                                if (effect == PageTransitionEffect.Standard) return@graphicsLayer
                                val pageOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                                val absOffset = abs(pageOffset).coerceIn(0f, 1f)
                                when (effect) {
                                    PageTransitionEffect.Standard -> Unit
                                    PageTransitionEffect.Scale -> {
                                        val sc = 1f - 0.12f * absOffset
                                        scaleX = sc
                                        scaleY = sc
                                        alpha = 1f - 0.35f * absOffset
                                    }
                                    PageTransitionEffect.Depth -> {
                                        if (pageOffset >= 0f) {
                                            val sc = 1f - 0.16f * absOffset
                                            scaleX = sc
                                            scaleY = sc
                                            alpha = 1f - 0.55f * absOffset
                                            translationX = 0f
                                        } else {
                                            val sc = 0.88f + 0.12f * (1f - absOffset)
                                            scaleX = sc
                                            scaleY = sc
                                            alpha = 1f - 0.40f * absOffset
                                            translationX = pageOffset * size.width * 0.18f
                                        }
                                    }
                                }
                            },
                    ) {
                        WorkspacePageGrid(
                            page = page,
                            cols = grid.columns.toInt(),
                            rows = grid.rows.toInt(),
                            showLabels = launcherState.settings.showHomeLabels,
                            showDots = showDots,
                            activeNotifPackages = activeNotifPackages,
                            items = launcherState.homeItems.filter { it.pos.page.toInt() == page },
                            appsByKey = uiState.appsByKey,
                            swipeUpMap = uiState.swipeUpMap,
                            dragging = dragging,
                            directDragActive = directDragActive,
                            editingWidgetId = uiState.editingWidgetId,
                            onRemoveWidget = stateHolder::removeWidgetItem,
                            onReaddWidget = { stale ->
                                stateHolder.removeWidgetItem(stale)
                                stateHolder.openWidgetPicker()
                            },
                            onShortcutClick = stateHolder::launchPinnedShortcut,
                            onShortcutLongClick = stateHolder::requestRemoveShortcut,
                            iconCache = iconCache,
                            appsManager = appsManager,
                            widgetHost = widgetHost,
                            onAppClick = stateHolder::launchApp,
                            onAppLongClick = { item, entry, anchor ->
                                stateHolder.openContextMenu(ContextMenuTarget.AppFromHome(item, entry, anchor))
                            },
                            onDirectDragStart = { item ->
                                directDragActive = true
                                stateHolder.startDraggingHomeItem(item)
                            },
                            onFolderClick = { folder, anchor -> stateHolder.onFolderTap(folder, anchor) },
                            onFolderLongClick = { item, folder, anchor ->
                                stateHolder.openContextMenu(ContextMenuTarget.FolderFromHome(item, folder, anchor))
                            },
                            onWidgetLongClick = { item -> stateHolder.setEditingWidgetId(item.id) },
                            onEditStack = { id -> stateHolder.setEditingStackItemId(id) },
                            onUpdateStackSlots = { itemId, oldW, newW, active ->
                                stateHolder.updateWidgetStack(itemId, oldW, newW, active)
                            },
                            onEdgePageTurn = { dir ->
                                val now = System.currentTimeMillis()
                                if (now - lastEdgeTurnMs.longValue > 650L) {
                                    val next = (pagerState.currentPage + dir).coerceIn(0, (pageCount - 1).coerceAtLeast(0))
                                    if (next != pagerState.currentPage) {
                                        lastEdgeTurnMs.longValue = now
                                        edgeScope.launch { pagerState.animateScrollToPage(next) }
                                    }
                                }
                            },
                            onCellSizeMeasured = stateHolder::updateWorkspaceCellSizeDp,
                            onDropCell = { target ->
                                directDragActive = false
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                stateHolder.dropDraggingItemOnCell(target)
                            },
                            onCancelDrag = {
                                directDragActive = false
                                stateHolder.cancelDragging()
                            },
                        )
                    }
                }
            }

            if (pageCount > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(pageCount) { idx ->
                        val selected = idx == pagerState.currentPage
                        val isDefault = idx == defaultPage
                        val dotWidth by animateDpAsState(if (selected) 18.dp else 6.dp, label = "dotW")
                        val dotColor by animateColorAsState(
                            when {
                                selected -> Color.White
                                isDefault -> Color.White.copy(alpha = 0.72f)
                                else -> Color.White.copy(alpha = 0.36f)
                            },
                            label = "dotC",
                        )
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 3.dp)
                                .height(6.dp)
                                .width(dotWidth)
                                .clip(CircleShape)
                                .background(dotColor),
                        )
                    }
                }
            }

            val dockRows = launcherState.dockRows.toInt().coerceIn(1, 2)
            val dockSlots = grid.dockSlots.toInt().coerceAtLeast(1)
            val dockCellHeight = if (dockRows == 2) 52.dp else 58.dp
            val dockIconSize = if (dockRows == 2) 46.dp else 52.dp
            val dockBgColor = when (uiState.dockStyle) {
                DockStyle.Glass -> Color.White.copy(alpha = 0.16f)
                DockStyle.Dark -> Color(0xFF0E1117).copy(alpha = 0.62f)
                DockStyle.Hidden -> Color.Transparent
            }
            val dockBorder = when (uiState.dockStyle) {
                DockStyle.Glass -> BorderStroke(
                    0.9.dp,
                    Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.40f), Color.White.copy(alpha = 0.08f)),
                    ),
                )
                DockStyle.Dark -> BorderStroke(0.8.dp, Color.White.copy(alpha = 0.12f))
                DockStyle.Hidden -> null
            }

            Surface(
                shape = RoundedCornerShape(32.dp),
                color = dockBgColor,
                contentColor = Color.White,
                border = dockBorder,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    for (r in 0 until dockRows) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            for (c in 0 until dockSlots) {
                                val slot = r * dockSlots + c
                                val dockItem = launcherState.dockItems.getOrNull(slot)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(dockCellHeight)
                                        .onGloballyPositioned { coords ->
                                            val b = coords.boundsInRoot()
                                            dockAnchors[slot] = AnchorRect(b.left, b.top, b.right, b.bottom)
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    when (dockItem) {
                                        is DockItem.App -> {
                                            val entry = uiState.appsByKey[dockItem.key.stableId]
                                            if (entry != null) {
                                                val hasSwipe = entry.key.stableId in uiState.swipeUpMap
                                                AppIconTile(
                                                    entry = entry,
                                                    iconCache = iconCache,
                                                    appsManager = appsManager,
                                                    iconSize = dockIconSize,
                                                    showLabel = false,
                                                    hasNotificationDot = showDots && entry.key.packageName in activeNotifPackages,
                                                    hasSwipeUpIndicator = hasSwipe,
                                                    onSwipeUp = if (hasSwipe) ({ stateHolder.launchSwipeUpAction(entry) }) else null,
                                                    onClick = { stateHolder.launchApp(entry) },
                                                    onLongClick = {
                                                        stateHolder.openContextMenu(ContextMenuTarget.AppFromDock(slot, entry, dockAnchors[slot]))
                                                    },
                                                )
                                            }
                                        }
                                        is DockItem.Folder -> FolderIconTile(
                                            folder = dockItem.folder,
                                            appsByKey = uiState.appsByKey,
                                            iconCache = iconCache,
                                            appsManager = appsManager,
                                            iconSize = dockIconSize,
                                            showLabel = false,
                                            onSwipeUp = if (dockItem.folder.coverMode || dockItem.folder.previewStyle == com.hafif.launcher.bridge.FolderPreviewStyle.Cover) {
                                                { stateHolder.openFolder(dockItem.folder, dockAnchors[slot]) }
                                            } else {
                                                null
                                            },
                                            onClick = { stateHolder.onFolderTap(dockItem.folder, dockAnchors[slot]) },
                                            onLongClick = {
                                                stateHolder.openContextMenu(ContextMenuTarget.FolderFromDock(slot, dockItem.folder, dockAnchors[slot]))
                                            },
                                        )
                                        null -> Spacer(Modifier.size(48.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (uiState.showHomeSearchBar) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.White.copy(alpha = 0.16f),
                    contentColor = Color.White,
                    border = BorderStroke(
                        0.9.dp,
                        Brush.verticalGradient(
                            listOf(Color.White.copy(alpha = 0.36f), Color.White.copy(alpha = 0.08f)),
                        ),
                    ),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(start = 16.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clickable { stateHolder.setSearchOpen(true) },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = LauncherIcons.Search,
                                contentDescription = stringResource(R.string.search_button),
                                tint = Color.White.copy(alpha = 0.90f),
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = stringResource(R.string.search_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.84f),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.12f))
                                .clickable { stateHolder.setDrawerOpen(true) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = LauncherIcons.AppsGrid,
                                contentDescription = stringResource(R.string.open_drawer),
                                tint = Color.White,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (uiState.workspaceMenuOpen) {
        val currentPage = pagerState.currentPage.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
        val isCurrentEmpty = launcherState.homeItems.none { it.pos.page.toInt() == currentPage }
        val isCurrentDefault = currentPage == defaultPage
        Dialog(onDismissRequest = { stateHolder.setWorkspaceMenuOpen(false) }) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(vertical = 14.dp)) {
                    Text(
                        text = stringResource(R.string.workspace_menu_title),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                    )
                    WorkspaceMenuRow(stringResource(R.string.menu_add_widget)) {
                        stateHolder.openWidgetPicker()
                    }
                    WorkspaceMenuRow(stringResource(R.string.menu_wallpaper)) {
                        stateHolder.setSettingsOpen(true, SettingsRouteId.Wallpaper)
                    }
                    WorkspaceMenuRow(stringResource(R.string.menu_add_page)) {
                        stateHolder.addEmptyPage()
                    }
                    if (!isCurrentDefault) {
                        WorkspaceMenuRow(stringResource(R.string.menu_set_default_page)) {
                            stateHolder.setDefaultPage(currentPage)
                        }
                    } else {
                        Text(
                            text = stringResource(R.string.menu_default_page_badge),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                        )
                    }
                    if (pageCount > 1 && isCurrentEmpty) {
                        WorkspaceMenuRow(
                            label = stringResource(R.string.menu_delete_empty_page),
                            isDanger = true,
                        ) {
                            stateHolder.deleteEmptyPage(currentPage)
                        }
                    }
                    WorkspaceMenuRow(stringResource(R.string.menu_settings)) {
                        stateHolder.setSettingsOpen(true)
                    }
                }
            }
        }
    }

    val editingStackItem = uiState.editingStackItemId?.let { id ->
        launcherState.homeItems.firstOrNull { it.id == id && it.kind is HomeItemKind.WidgetStack }
    }
    val editingStack = (editingStackItem?.kind as? HomeItemKind.WidgetStack)?.stack
    if (editingStackItem != null && editingStack != null) {
        WidgetStackEditorDialog(
            widgets = editingStack.widgets,
            activeIndex = editingStack.activeIndex.toInt(),
            onAddWidget = { stateHolder.openWidgetPickerForStack(editingStackItem.id) },
            onSave = { updated, active ->
                stateHolder.updateWidgetStack(editingStackItem.id, editingStack.widgets, updated, active)
            },
            onDismiss = { stateHolder.setEditingStackItemId(null) },
        )
    }

    val openFolder = uiState.openFolder
    if (openFolder != null) {
        val usageByKey = remember(launcherState.usage) {
            launcherState.usage.associate { it.key.stableId to it.score }
        }
        FolderModalDialog(
            folder = openFolder,
            anchor = uiState.openFolderAnchor,
            allApps = launcherState.apps,
            appsByKey = uiState.appsByKey,
            usageByKey = usageByKey,
            iconCache = iconCache,
            appsManager = appsManager,
            onDismiss = { stateHolder.openFolder(null) },
            onRenameClick = { stateHolder.openRenameFolderDialog(openFolder) },
            onToggleCover = { stateHolder.toggleFolderCoverMode(openFolder) },
            onUpdateStyle = { preview, shape, bgColor, bgAlpha, cols, showLabels, sort ->
                stateHolder.updateFolderStyle(openFolder.id, preview, shape, bgColor, bgAlpha, cols, showLabels, sort)
            },
            onSetApps = { apps -> stateHolder.setFolderApps(openFolder.id, apps) },
            onExtractToHome = { entry -> stateHolder.extractAppFromFolderToHome(openFolder, entry) },
            onAppClick = stateHolder::launchApp,
            onAppLongClick = { entry ->
                stateHolder.openContextMenu(ContextMenuTarget.AppFromFolder(openFolder, entry))
            },
        )
    }
    }
}

@Composable
private fun WorkspaceMenuRow(
    label: String,
    isDanger: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (isDanger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun WorkspacePageGrid(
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
    directDragActive: Boolean,
    editingWidgetId: ULong?,
    onRemoveWidget: (HomeItem) -> Unit,
    onReaddWidget: (HomeItem) -> Unit,
    onShortcutClick: (ShortcutRef) -> Unit,
    onShortcutLongClick: (HomeItem, ShortcutRef) -> Unit,
    iconCache: IconCache,
    appsManager: LauncherAppsManager,
    widgetHost: LauncherWidgetHost,
    onAppClick: (AppCatalogEntry) -> Unit,
    onAppLongClick: (HomeItem, AppCatalogEntry, AnchorRect?) -> Unit,
    onDirectDragStart: (HomeItem) -> Unit,
    onFolderClick: (FolderItem, AnchorRect?) -> Unit,
    onFolderLongClick: (HomeItem, FolderItem, AnchorRect?) -> Unit,
    onWidgetLongClick: (HomeItem) -> Unit,
    onEditStack: (ULong) -> Unit,
    onUpdateStackSlots: (ULong, List<com.hafif.launcher.bridge.WidgetSlot>, List<com.hafif.launcher.bridge.WidgetSlot>, Int) -> Unit,
    onEdgePageTurn: (Int) -> Unit,
    onCellSizeMeasured: (Float, Float) -> Unit,
    onDropCell: (GridPos) -> Unit,
    onCancelDrag: () -> Unit,
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val currentDragging by rememberUpdatedState(dragging)
    val currentAppsByKey by rememberUpdatedState(appsByKey)
    val currentItems by rememberUpdatedState(items)

    // Sıfır BoxWithConstraints, sıfır onGloballyPositioned recomposition döngüsü!
    var gridSize by remember { mutableStateOf(IntSize.Zero) }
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

    LaunchedEffect(dragging == null) {
        if (dragging == null) {
            dragPointerState.value = null
            hoveredCell = null
        }
    }

    fun pointToCell(pos: Offset): Pair<Int, Int> {
        val c = floor(pos.x / curCellW).toInt().coerceIn(0, (curCols - 1).coerceAtLeast(0))
        val r = floor(pos.y / curCellH).toInt().coerceIn(0, (curRows - 1).coerceAtLeast(0))
        return c to r
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { gridSize = it },
    ) {
        if (gridSize.width > 0 && gridSize.height > 0) {
            val cellWidthDp = with(density) { cellWidthPx.toDp() }
            val cellHeightDp = with(density) { cellHeightPx.toDp() }
            LaunchedEffect(cellWidthDp, cellHeightDp) {
                onCellSizeMeasured(cellWidthDp.value, cellHeightDp.value)
            }

            if (dragging != null) {
                for (r in 0 until rows) {
                    for (c in 0 until cols) {
                        val hovered = hoveredCell == (c to r)
                        val occupied = items.any {
                            it.id != dragging.id &&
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
                    val isTileGestureOwned = item.kind !is HomeItemKind.Widget && item.kind !is HomeItemKind.WidgetStack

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
                                                        is HomeItemKind.App -> currentAppsByKey[k.key.stableId]?.let(onAppClick)
                                                        is HomeItemKind.Folder -> onFolderClick(k.folder, anchorMap[curItem.id])
                                                        is HomeItemKind.Widget -> Unit
                                                        is HomeItemKind.Shortcut -> onShortcutClick(k.shortcut)
                                                        is HomeItemKind.WidgetStack -> Unit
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
                                    val bmp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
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
                        }
                    }
                }
            }

            if (dragging != null && !directDragActive) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(dragging.id, page) {
                            detectTapGestures { tapOffset ->
                                val (c, r) = pointToCell(tapOffset)
                                onDropCell(GridPos(page.toUShort(), c.toUByte(), r.toUByte()))
                            }
                        }
                        .pointerInput(dragging.id, page) {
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
                    }
                }
            }
        }
    }
}
