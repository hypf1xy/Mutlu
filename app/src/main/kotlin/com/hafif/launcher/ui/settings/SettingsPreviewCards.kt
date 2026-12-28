package com.hafif.launcher.ui.settings

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hafif.launcher.R
import com.hafif.launcher.bridge.FolderPreviewStyle
import com.hafif.launcher.bridge.FolderShape
import com.hafif.launcher.bridge.IconShape
import com.hafif.launcher.bridge.LauncherSettings
import com.hafif.launcher.platform.DockStyle
import com.hafif.launcher.ui.LauncherUiState
import com.hafif.launcher.ui.components.LauncherIcons
import com.hafif.launcher.ui.home.resolveDockSurfaceAlpha
import com.hafif.launcher.ui.home.shouldRenderDockRow
import com.hafif.launcher.ui.theme.resolveDensitySpec
import com.hafif.launcher.ui.theme.resolveMotionProfile

@Composable
internal fun HomeDockLivePreview(
    settings: LauncherSettings,
    uiState: LauncherUiState,
) {
    val densitySpec = resolveDensitySpec(uiState.uiDensityScale, uiState.dockBottomOffsetDp)
    val showLabels = settings.showHomeLabels && !uiState.hideAllLabels
    val cols = settings.iconScalePercent.toInt().let { if (it <= 90) 5 else 4 }
    val dockAlpha = resolveDockSurfaceAlpha(uiState.dockStyle, uiState.dockAlphaPercent)
    val dockBg = when (uiState.dockStyle) {
        DockStyle.Glass -> Color.White.copy(alpha = dockAlpha)
        DockStyle.Dark -> Color(0xFF0E1117).copy(alpha = dockAlpha)
        DockStyle.Transparent -> Color(0xFF0E1117).copy(alpha = dockAlpha * 0.7f)
        DockStyle.Pill -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = dockAlpha)
        DockStyle.Hidden -> Color.Transparent
    }
    val iconSize = (32f * densitySpec.factor).dp

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            MaterialTheme.colorScheme.surfaceContainerHighest,
                        ),
                    ),
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.settings_live_preview_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Start),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    repeat(cols) { idx ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            IconShapeSwatch(
                                shape = settings.iconShape,
                                color = if (settings.themedIcons) Color(uiState.themedBgColor) else previewAccent(idx),
                                size = iconSize,
                            )
                            if (showLabels) {
                                Text(
                                    text = "App ${idx + 1}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                        }
                    }
                }
                if (shouldRenderDockRow(uiState.dockStyle)) {
                    Surface(
                        shape = RoundedCornerShape(if (uiState.dockStyle == DockStyle.Pill) 50 else 18),
                        color = dockBg,
                        border = if (uiState.dockStyle == DockStyle.Transparent && dockAlpha <= 0.05f) {
                            null
                        } else {
                            BorderStroke(0.7.dp, Color.White.copy(alpha = 0.25f))
                        },
                        modifier = Modifier
                            .fillMaxWidth(if (uiState.dockStyle == DockStyle.Pill) 0.86f else 1f)
                            .padding(bottom = (uiState.dockBottomOffsetDp * 0.25f).dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp, horizontal = 8.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            repeat(4) { idx ->
                                IconShapeSwatch(
                                    shape = settings.iconShape,
                                    color = if (settings.themedIcons) Color(uiState.themedBgColor) else previewAccent(idx + 2),
                                    size = (26f * densitySpec.factor).dp,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun FolderLivePreviewCard(
    settings: LauncherSettings,
    uiState: LauncherUiState,
) {
    val showChrome = uiState.showFolderChromeInOpen
    val cols = settings.defaultFolderColumns.toInt().coerceIn(3, 5)
    val previewCount = when (settings.defaultFolderPreview) {
        FolderPreviewStyle.Grid2x2 -> 4
        FolderPreviewStyle.Grid3x3 -> 9
        FolderPreviewStyle.Cover -> 1
    }
    val folderCorner = when (settings.defaultFolderShape) {
        FolderShape.Circle -> 50
        FolderShape.Transparent -> 16
        FolderShape.RoundedSquare, FolderShape.System, FolderShape.MatchIconShape -> 26
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_live_preview_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = if (showChrome) stringResource(R.string.folder_chrome_shown) else stringResource(R.string.folder_chrome_minimal),
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    text = "${cols}×${cols} • ${settings.defaultFolderPreview.name}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Surface(
                shape = RoundedCornerShape(folderCorner),
                color = if (settings.defaultFolderShape == FolderShape.Transparent) {
                    Color.Transparent
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                },
                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier.size(68.dp),
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(8.dp)) {
                    if (previewCount == 1) {
                        IconShapeSwatch(settings.iconShape, MaterialTheme.colorScheme.primary, 40.dp)
                    } else {
                        val gridSide = if (previewCount == 9) 3 else 2
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            repeat(gridSide) { r ->
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    repeat(gridSide) { c ->
                                        IconShapeSwatch(
                                            shape = settings.iconShape,
                                            color = previewAccent(r * gridSide + c),
                                            size = if (gridSide == 3) 12.dp else 20.dp,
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
}

@Composable
internal fun DrawerLivePreviewCard(
    settings: LauncherSettings,
    uiState: LauncherUiState,
) {
    val densitySpec = resolveDensitySpec(uiState.uiDensityScale)
    val cols = if (uiState.drawerColumns in 3..6) uiState.drawerColumns else 4
    val showLabels = settings.showDrawerLabels && !uiState.hideAllLabels

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_live_preview_label),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            repeat(2) { rowIdx ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    repeat(cols.coerceAtMost(5)) { colIdx ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            IconShapeSwatch(
                                shape = settings.iconShape,
                                color = if (settings.themedIcons) Color(uiState.themedBgColor) else previewAccent(rowIdx * 3 + colIdx),
                                size = (28f * densitySpec.factor).dp,
                            )
                            if (showLabels) {
                                Text(
                                    text = "A${rowIdx * cols + colIdx + 1}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = (uiState.drawerLabelSizeSp * 0.72f).sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun IconsLivePreviewRow(
    settings: LauncherSettings,
    uiState: LauncherUiState,
) {
    val scale = (settings.iconScalePercent.toInt().coerceIn(75, 125) / 100f) *
        resolveDensitySpec(uiState.uiDensityScale).factor
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(LauncherIcons.Home, LauncherIcons.Search, LauncherIcons.Palette, LauncherIcons.Folder).forEach { icon ->
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size((44f * scale).dp.coerceIn(30.dp, 54.dp))) {
                    IconShapeSwatch(
                        shape = settings.iconShape,
                        color = if (settings.themedIcons) Color(uiState.themedBgColor) else MaterialTheme.colorScheme.primaryContainer,
                        size = (42f * scale).dp.coerceIn(28.dp, 52.dp),
                    )
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (settings.themedIcons) Color(uiState.themedFgColor) else MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size((20f * scale).dp.coerceIn(14.dp, 24.dp)),
                    )
                }
            }
        }
    }
}

@Composable
internal fun MotionLivePreviewBar(uiState: LauncherUiState) {
    val profile = resolveMotionProfile(uiState.animationPreset, uiState.animationSpeedPercent)
    val transition = rememberInfiniteTransition(label = "motionPreview")
    val slide by transition.animateFloat(
        initialValue = 0f,
        targetValue = if (profile.reduced) 0f else 1f,
        animationSpec = infiniteRepeatable(
            animation = profile.tweenSpec(multiplier = 2.6f),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "motionSlide",
    )
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth().height(40.dp),
    ) {
        Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
            )
            Box(
                modifier = Modifier
                    .width(24.dp)
                    .height(24.dp)
                    .graphicsLayer {
                        translationX = slide * 180f
                    }
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

private fun previewAccent(index: Int): Color {
    val colors = listOf(
        Color(0xFF3B82F6),
        Color(0xFF10B981),
        Color(0xFFF59E0B),
        Color(0xFFEF4444),
        Color(0xFF8B5CF6),
        Color(0xFF06B6D4),
        Color(0xFFEC4899),
        Color(0xFF6366F1),
        Color(0xFF14B8A6),
    )
    return colors[index % colors.size]
}
