package com.hafif.launcher.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.hafif.launcher.R
import com.hafif.launcher.bridge.GridPos
import com.hafif.launcher.bridge.HomeItemKind
import com.hafif.launcher.bridge.WorkspaceMode
import com.hafif.launcher.cache.IconCache
import com.hafif.launcher.platform.GestureAction
import com.hafif.launcher.platform.LauncherAppsManager
import com.hafif.launcher.platform.LauncherWidgetHost
import com.hafif.launcher.platform.PageTransitionEffect
import com.hafif.launcher.platform.TorchController
import com.hafif.launcher.ui.AnchorRect
import com.hafif.launcher.ui.ContextMenuTarget
import com.hafif.launcher.ui.LauncherStateHolder
import com.hafif.launcher.ui.LauncherUiState
import com.hafif.launcher.ui.components.AtAGlanceBar
import com.hafif.launcher.ui.components.InLauncherAssistiveTouch
import com.hafif.launcher.ui.components.InLauncherDynamicIsland
import com.hafif.launcher.ui.components.InLauncherNotificationBubble
import com.hafif.launcher.ui.theme.LocalLauncherDensity
import com.hafif.launcher.ui.theme.LocalMotionProfile
import kotlin.math.abs
import kotlinx.coroutines.launch

/** Classifies whether a downward swipe occurred on the left half of the home screen. */
internal fun classifySplitSwipeDown(
    startX: Float,
    containerWidth: Float,
    totalDx: Float,
    totalDy: Float,
    thresholdPx: Float = 48f,
): Boolean? {
    if (containerWidth <= 0f) return null
    if (totalDy <= thresholdPx) return null
    if (abs(totalDy) <= abs(totalDx) * 1.15f) return null
    return startX < containerWidth * 0.5f
}

/** Pure helper mapping a root pointer position onto a grid cell + edge direction. */
internal fun hitTestExternalDragCell(
    rootPos: Offset,
    gridBounds: AnchorRect?,
    cols: Int,
    rows: Int,
    edgePx: Float,
): Pair<Pair<Int, Int>?, Int> {
    if (gridBounds == null || cols <= 0 || rows <= 0) return null to 0
    val w = (gridBounds.right - gridBounds.left).coerceAtLeast(1f)
    val h = (gridBounds.bottom - gridBounds.top).coerceAtLeast(1f)
    val localX = rootPos.x - gridBounds.left
    val localY = rootPos.y - gridBounds.top
    if (localX < -24f || localX > w + 24f || localY < -24f || localY > h + 24f) {
        return null to 0
    }
    val cellW = w / cols
    val cellH = h / rows
    val c = kotlin.math.floor(localX / cellW).toInt().coerceIn(0, cols - 1)
    val r = kotlin.math.floor(localY / cellH).toInt().coerceIn(0, rows - 1)
    val edgeDir = when {
        localX < edgePx -> -1
        localX > w - edgePx -> 1
        else -> 0
    }
    return (c to r) to edgeDir
}

@Composable
fun WorkspaceScreen(
    uiState: LauncherUiState,
    stateHolder: LauncherStateHolder,
    iconCache: IconCache,
    appsManager: LauncherAppsManager,
    widgetHost: LauncherWidgetHost,
    torchController: TorchController,
    activeNotifPackages: Set<String>,
    activeNotifCounts: Map<String, Int> = emptyMap(),
    externalDragRootPos: Offset? = null,
    externalDragActive: Boolean = false,
    onGridBoundsChanged: (AnchorRect) -> Unit = {},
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
    val draggingDrawerApp = uiState.draggingDrawerApp
    val isDraggingAny = dragging != null || draggingDrawerApp != null || externalDragActive
    val editingWidget = uiState.editingWidgetId?.let { id -> launcherState.homeItems.firstOrNull { it.id == id } }
    var directDragActive by remember { mutableStateOf(false) }
    val edgeScope = rememberCoroutineScope()
    val lastEdgeTurnMs = remember { mutableLongStateOf(0L) }
    val dockAnchors = remember { HashMap<Int, AnchorRect>() }
    var rootSize by remember { mutableStateOf(IntSize.Zero) }
    val densitySpec = LocalLauncherDensity.current
    val motion = LocalMotionProfile.current
    val currentSplitEnabled by rememberUpdatedState(uiState.splitSwipeDownEnabled)
    val currentSwipeDownLeft by rememberUpdatedState(uiState.swipeDownLeftAction)
    val currentSwipeDownRight by rememberUpdatedState(uiState.swipeDownRightAction)
    val currentRootWidth by rememberUpdatedState(rootSize.width.toFloat())

    LaunchedEffect(isDraggingAny) {
        if (!isDraggingAny) directDragActive = false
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
    val currentWorkspaceMode by rememberUpdatedState(launcherState.settings.workspaceMode)
    val currentDraggingGlobal by rememberUpdatedState(isDraggingAny)
    val pullMod = Modifier.pointerInput(Unit) {
        val velocityTracker = VelocityTracker()
        var totalDy = 0f
        var totalDx = 0f
        var startX = 0f
        var pullingDrawer = false
        var blockedByItemDrag = false
        detectVerticalDragGestures(
            onDragStart = { startOffset ->
                startX = startOffset.x
                totalDy = 0f
                totalDx = 0f
                pullingDrawer = false
                blockedByItemDrag = currentDraggingGlobal
                velocityTracker.resetTracking()
            },
            onVerticalDrag = { change, dragAmount ->
                if (blockedByItemDrag || currentDraggingGlobal) {
                    blockedByItemDrag = true
                    return@detectVerticalDragGestures
                }
                totalDy += dragAmount
                totalDx += (change.position.x - change.previousPosition.x)
                velocityTracker.addPosition(change.uptimeMillis, change.position)
                if (!pullingDrawer && totalDy < -10f && currentSwipeUp == GestureAction.Drawer && currentWorkspaceMode == WorkspaceMode.Drawer) {
                    pullingDrawer = true
                }
                if (pullingDrawer) {
                    change.consume()
                    onDrawerPullDelta(dragAmount)
                }
            },
            onDragEnd = {
                if (!blockedByItemDrag && !currentDraggingGlobal) {
                    if (pullingDrawer) {
                        onDrawerPullSettle(velocityTracker.calculateVelocity().y)
                    } else if (totalDy < -48f && currentSwipeUp != GestureAction.Drawer) {
                        stateHolder.onWorkspaceSwipeUp()
                    } else if (totalDy > 48f) {
                        val splitSide = classifySplitSwipeDown(startX, currentRootWidth, totalDx, totalDy, 48f)
                        if (currentSplitEnabled && splitSide != null) {
                            val chosen = if (splitSide) currentSwipeDownLeft else currentSwipeDownRight
                            if (chosen != GestureAction.None) stateHolder.onWorkspaceSwipeDownSplit(splitSide)
                        } else if (currentSwipeDown != GestureAction.None) {
                            stateHolder.onWorkspaceSwipeDown()
                        }
                    }
                }
                totalDy = 0f
                totalDx = 0f
                pullingDrawer = false
                blockedByItemDrag = false
            },
            onDragCancel = {
                if (pullingDrawer && !currentDraggingGlobal) onDrawerPullSettle(0f)
                totalDy = 0f
                totalDx = 0f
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
        Box(modifier = modifier.fillMaxSize().onSizeChanged { rootSize = it }) {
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
                // Sabit üst alan — banner ve AtAGlance ayrı satırlarda çakışmadan durur
                Column(modifier = Modifier.fillMaxWidth()) {
                    AnimatedVisibility(
                        visible = !uiState.isDefaultHome && uiState.showDefaultBanner && editingWidget == null && !isDraggingAny,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically(),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = Color.Black.copy(alpha = 0.56f),
                            contentColor = Color.White,
                            border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.22f)),
                            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Button(onClick = onRequestDefaultHome, modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.set_default_banner),
                                        maxLines = 1,
                                    )
                                }
                                TextButton(onClick = stateHolder::dismissDefaultBanner) {
                                    Text(stringResource(R.string.dismiss), color = Color.White, maxLines = 1)
                                }
                            }
                        }
                    }

                    Box(modifier = Modifier.fillMaxWidth()) {
                        if (uiState.inLauncherIslandEnabled && !isDraggingAny && editingWidget == null) {
                            InLauncherDynamicIsland(
                                torchController = torchController,
                                unreadCount = activeNotifCounts.values.sum(),
                                onOpenControlPanel = { stateHolder.setControlPanelOpen(true) },
                                onOpenSearch = { stateHolder.setSearchOpen(true) },
                                onToggleTorch = { torchController.toggle() },
                                modifier = Modifier.align(Alignment.Center).padding(bottom = 6.dp),
                            )
                        } else if (uiState.showAtAGlance) {
                            AtAGlanceBar(
                                torchController = torchController,
                                slots = uiState.atAGlanceSlots,
                                onOpenSearch = { stateHolder.setSearchOpen(true) },
                                modifier = Modifier.graphicsLayer {
                                    alpha = if (isDraggingAny || editingWidget != null) 0f else 1f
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
                        } else if (isDraggingAny) {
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
                                        text = if (draggingDrawerApp != null) {
                                            "${draggingDrawerApp.displayLabel} — ${stringResource(R.string.drag_hint)}"
                                        } else {
                                            stringResource(R.string.drag_hint)
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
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
                                    if (!currentDraggingGlobal) stateHolder.onWorkspaceDoubleTap()
                                },
                                onLongPress = {
                                    if (!currentDraggingGlobal) {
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
                                showLabels = launcherState.settings.showHomeLabels && !uiState.hideAllLabels,
                                showDots = showDots,
                                activeNotifPackages = activeNotifPackages,
                                items = launcherState.homeItems.filter { it.pos.page.toInt() == page },
                                appsByKey = uiState.appsByKey,
                                swipeUpMap = uiState.swipeUpMap,
                                dragging = dragging,
                                draggingDrawerApp = draggingDrawerApp,
                                externalDragRootPos = if (externalDragActive) externalDragRootPos else null,
                                directDragActive = directDragActive,
                                editingWidgetId = uiState.editingWidgetId,
                                onGridBoundsChanged = { bounds ->
                                    if (page == pagerState.currentPage) onGridBoundsChanged(bounds)
                                },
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
                                torchController = torchController,
                                onAppClick = { entry, anchor, view ->
                                    stateHolder.launchApp(entry, anchor, view)
                                },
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
                                onBuiltinWidgetEdit = { item -> stateHolder.setEditingBuiltinWidgetItemId(item.id) },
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
                                    if (draggingDrawerApp != null) {
                                        stateHolder.dropDraggingDrawerAppOnCell(target)
                                    } else {
                                        stateHolder.dropDraggingItemOnCell(target)
                                    }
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

                WorkspaceDockBar(
                    launcherState = launcherState,
                    uiState = uiState,
                    stateHolder = stateHolder,
                    iconCache = iconCache,
                    appsManager = appsManager,
                    showDots = showDots,
                    activeNotifPackages = activeNotifPackages,
                    dockAnchors = dockAnchors,
                )
            }

            if (uiState.inLauncherBubbleEnabled && uiState.notificationAccessGranted && activeNotifCounts.isNotEmpty() && !isDraggingAny) {
                InLauncherNotificationBubble(
                    countsByPackage = activeNotifCounts,
                    appsByKey = uiState.appsByKey,
                    onLaunchApp = { entry -> stateHolder.launchApp(entry) },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .systemBarsPadding()
                        .padding(top = 56.dp, end = 14.dp),
                )
            }

            if (uiState.inLauncherAssistiveEnabled && rootSize.width > 0 && rootSize.height > 0 && !isDraggingAny) {
                InLauncherAssistiveTouch(
                    edgeRight = uiState.assistiveTouchEdgeRight,
                    yFractionPercent = uiState.assistiveTouchYFractionPercent,
                    containerWidthPx = rootSize.width.toFloat(),
                    containerHeightPx = rootSize.height.toFloat(),
                    onPositionChanged = stateHolder::setAssistiveTouchPosition,
                    onAction = stateHolder::executeControlPanelAction,
                    onRestart = stateHolder::triggerRestartLauncher,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        if (uiState.controlPanelOpen) {
            ControlPanelSheet(
                uiState = uiState,
                stateHolder = stateHolder,
                iconCache = iconCache,
                appsManager = appsManager,
                torchController = torchController,
                onDismiss = { stateHolder.setControlPanelOpen(false) },
            )
        }

        if (uiState.workspaceMenuOpen) {
            val currentPage = pagerState.currentPage.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
            val isCurrentEmpty = launcherState.homeItems.none { it.pos.page.toInt() == currentPage }
            WorkspaceMenuDialog(
                currentPage = currentPage,
                pageCount = pageCount,
                isCurrentEmpty = isCurrentEmpty,
                isCurrentDefault = currentPage == defaultPage,
                stateHolder = stateHolder,
            )
        }

        if (uiState.pageManagerOpen) {
            PageManagerSheet(
                launcherState = launcherState,
                onAddPage = stateHolder::addEmptyPage,
                onSetDefault = stateHolder::setDefaultPage,
                onReorder = stateHolder::reorderPages,
                onDeleteEmpty = stateHolder::deleteEmptyPage,
                onDeleteWithRelocate = { page, target -> stateHolder.deletePageWithRelocate(page, target) },
                onDismiss = { stateHolder.setPageManagerOpen(false) },
            )
        }

        val editingBuiltinItem = uiState.editingBuiltinWidgetItemId?.let { id ->
            launcherState.homeItems.firstOrNull { it.id == id && it.kind is HomeItemKind.BuiltinWidget }
        }
        val editingBuiltin = (editingBuiltinItem?.kind as? HomeItemKind.BuiltinWidget)?.widget
        if (editingBuiltinItem != null && editingBuiltin != null) {
            BuiltinWidgetEditDialog(
                widget = editingBuiltin,
                onSave = { style, label, note, targetEpochMs ->
                    stateHolder.updateBuiltinWidget(
                        homeItemId = editingBuiltinItem.id,
                        kind = editingBuiltin.kind,
                        style = style,
                        label = label,
                        note = note,
                        targetEpochMs = targetEpochMs,
                    )
                },
                onRemove = {
                    stateHolder.setEditingBuiltinWidgetItemId(null)
                    stateHolder.removeWidgetItem(editingBuiltinItem)
                },
                onMove = {
                    stateHolder.setEditingBuiltinWidgetItemId(null)
                    stateHolder.startDraggingHomeItem(editingBuiltinItem)
                },
                onDismiss = { stateHolder.setEditingBuiltinWidgetItemId(null) },
            )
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
                showChromeInOpen = uiState.showFolderChromeInOpen,
                hideAllLabels = uiState.hideAllLabels,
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
