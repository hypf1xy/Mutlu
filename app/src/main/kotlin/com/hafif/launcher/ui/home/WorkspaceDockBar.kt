package com.hafif.launcher.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hafif.launcher.R
import com.hafif.launcher.bridge.DockItem
import com.hafif.launcher.bridge.FolderPreviewStyle
import com.hafif.launcher.bridge.LauncherState
import com.hafif.launcher.cache.IconCache
import com.hafif.launcher.platform.DockStyle
import com.hafif.launcher.platform.LauncherAppsManager
import com.hafif.launcher.ui.AnchorRect
import com.hafif.launcher.ui.ContextMenuTarget
import com.hafif.launcher.ui.LauncherStateHolder
import com.hafif.launcher.ui.LauncherUiState
import com.hafif.launcher.ui.components.AppIconTile
import com.hafif.launcher.ui.components.LauncherIcons

@Composable
internal fun WorkspaceDockBar(
    launcherState: LauncherState,
    uiState: LauncherUiState,
    stateHolder: LauncherStateHolder,
    iconCache: IconCache,
    appsManager: LauncherAppsManager,
    showDots: Boolean,
    activeNotifPackages: Set<String>,
    dockAnchors: HashMap<Int, AnchorRect>,
) {
    val dockRows = launcherState.dockRows.toInt().coerceIn(1, 2)
    val dockSlots = launcherState.grid.dockSlots.toInt().coerceAtLeast(1)
    val dockCellHeight = if (dockRows == 2) 52.dp else 58.dp
    val dockIconSize = if (dockRows == 2) 46.dp else 52.dp
    val hostView = LocalView.current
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
                                            onClick = { stateHolder.launchApp(entry, dockAnchors[slot], hostView) },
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
                                    onSwipeUp = if (dockItem.folder.coverMode || dockItem.folder.previewStyle == FolderPreviewStyle.Cover) {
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
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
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
