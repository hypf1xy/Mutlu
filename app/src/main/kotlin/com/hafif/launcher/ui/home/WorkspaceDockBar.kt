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
import androidx.compose.foundation.layout.offset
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
import com.hafif.launcher.ui.theme.LocalLauncherDensity
import com.hafif.launcher.ui.theme.clampDockAlphaPercent
import com.hafif.launcher.ui.theme.clampDockBottomOffsetDp

internal fun shouldRenderDockRow(dockStyle: DockStyle): Boolean = dockStyle != DockStyle.Hidden

internal fun resolveDockSurfaceAlpha(dockStyle: DockStyle, alphaPercent: Int): Float {
    val clamped = clampDockAlphaPercent(alphaPercent) / 100f
    return when (dockStyle) {
        DockStyle.Glass -> (clamped * 0.34f).coerceIn(0.06f, 0.36f)
        DockStyle.Dark -> (clamped * 0.85f).coerceIn(0.18f, 0.88f)
        DockStyle.Transparent -> clamped
        DockStyle.Pill -> (clamped * 0.72f).coerceIn(0.18f, 0.82f)
        DockStyle.Hidden -> 0f
    }
}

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
    val densitySpec = LocalLauncherDensity.current
    val dockRows = launcherState.dockRows.toInt().coerceIn(1, 2)
    val dockSlots = launcherState.grid.dockSlots.toInt().coerceAtLeast(1)
    val dockCellHeight = (if (dockRows == 2) 48f else 54f) * densitySpec.factor.coerceAtLeast(0.86f)
    val dockIconSize = ((if (dockRows == 2) 44f else 50f) * densitySpec.factor.coerceAtLeast(0.88f)).dp
    val bottomOffsetDp = clampDockBottomOffsetDp(uiState.dockBottomOffsetDp)
    val hostView = LocalView.current
    val effectiveAlpha = resolveDockSurfaceAlpha(uiState.dockStyle, uiState.dockAlphaPercent)
    val dockBgColor = when (uiState.dockStyle) {
        DockStyle.Glass -> Color.White.copy(alpha = effectiveAlpha)
        DockStyle.Dark -> Color(0xFF0E1117).copy(alpha = effectiveAlpha)
        DockStyle.Transparent -> if (effectiveAlpha <= 0.005f) Color.Transparent else Color(0xFF0E1117).copy(alpha = effectiveAlpha * 0.72f)
        DockStyle.Pill -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = effectiveAlpha)
        DockStyle.Hidden -> Color.Transparent
    }
    val dockBorder = when (uiState.dockStyle) {
        DockStyle.Glass -> BorderStroke(
            0.8.dp,
            Brush.verticalGradient(
                listOf(Color.White.copy(alpha = (effectiveAlpha * 2.2f).coerceIn(0.08f, 0.36f)), Color.White.copy(alpha = 0.06f)),
            ),
        )
        DockStyle.Dark -> BorderStroke(0.8.dp, Color.White.copy(alpha = (effectiveAlpha * 0.22f).coerceIn(0.06f, 0.18f)))
        DockStyle.Transparent -> if (effectiveAlpha > 0.05f) {
            BorderStroke(0.6.dp, Color.White.copy(alpha = (effectiveAlpha * 0.30f).coerceIn(0.04f, 0.24f)))
        } else {
            null
        }
        DockStyle.Pill -> BorderStroke(0.8.dp, Color.White.copy(alpha = 0.16f))
        DockStyle.Hidden -> null
    }
    val dockShape = when (uiState.dockStyle) {
        DockStyle.Pill -> RoundedCornerShape(50)
        else -> RoundedCornerShape(densitySpec.dockCornerRadiusDp.dp)
    }

    if (shouldRenderDockRow(uiState.dockStyle)) {
        Surface(
            shape = dockShape,
            color = dockBgColor,
            contentColor = Color.White,
            border = dockBorder,
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = if (uiState.dockStyle == DockStyle.Pill) 10.dp else 0.dp,
                )
                .padding(top = 2.dp, bottom = if (uiState.showHomeSearchBar) 0.dp else bottomOffsetDp.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = densitySpec.dockHorizontalPaddingDp.dp,
                        vertical = densitySpec.dockVerticalPaddingDp.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(2.dp),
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
                                    .height(dockCellHeight.dp)
                                    .offset(y = densitySpec.dockItemVerticalBiasDp.dp)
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
                                    null -> Spacer(Modifier.size(44.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (uiState.showHomeSearchBar) {
        Spacer(Modifier.height(8.dp))
        Surface(
            shape = RoundedCornerShape(50),
            color = Color.White.copy(alpha = 0.16f),
            contentColor = Color.White,
            border = BorderStroke(
                0.8.dp,
                Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.32f), Color.White.copy(alpha = 0.06f)),
                ),
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = bottomOffsetDp.dp)
                .height((44f * densitySpec.factor.coerceAtLeast(0.90f)).dp),
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(start = 14.dp, end = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clickable { stateHolder.setSearchOpen(true) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = LauncherIcons.Search,
                        contentDescription = stringResource(R.string.search_button),
                        tint = Color.White.copy(alpha = 0.90f),
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.search_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.84f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f))
                        .clickable { stateHolder.setDrawerOpen(true) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = LauncherIcons.AppsGrid,
                        contentDescription = stringResource(R.string.open_drawer),
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}
