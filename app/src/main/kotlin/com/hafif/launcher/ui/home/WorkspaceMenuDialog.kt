package com.hafif.launcher.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.hafif.launcher.R
import com.hafif.launcher.bridge.SettingsRouteId
import com.hafif.launcher.ui.LauncherStateHolder
import com.hafif.launcher.ui.components.LauncherIcons
import com.hafif.launcher.ui.theme.LocalLauncherDensity
import com.hafif.launcher.ui.theme.LocalMotionProfile

@Composable
internal fun WorkspaceMenuDialog(
    currentPage: Int,
    pageCount: Int,
    isCurrentEmpty: Boolean,
    isCurrentDefault: Boolean,
    stateHolder: LauncherStateHolder,
) {
    val densitySpec = LocalLauncherDensity.current
    val motion = LocalMotionProfile.current
    val progress = remember { Animatable(if (motion.reduced) 1f else 0f) }
    LaunchedEffect(motion) {
        if (!motion.reduced) {
            progress.animateTo(1f, animationSpec = motion.springSpec(dampingMultiplier = 0.96f, stiffnessMultiplier = 1.25f))
        }
    }

    Dialog(onDismissRequest = { stateHolder.setWorkspaceMenuOpen(false) }) {
        Surface(
            shape = RoundedCornerShape(densitySpec.menuCornerRadiusDp.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 4.dp,
            shadowElevation = 10.dp,
            modifier = Modifier
                .widthIn(min = densitySpec.menuMinWidthDp.dp, max = densitySpec.menuMaxWidthDp.dp)
                .graphicsLayer {
                    val p = progress.value
                    val sc = if (motion.reduced) 1f else (0.90f + 0.10f * p)
                    scaleX = sc
                    scaleY = sc
                    alpha = p.coerceIn(0f, 1f)
                },
        ) {
            Column(modifier = Modifier.padding(vertical = 6.dp)) {
                Text(
                    text = stringResource(R.string.workspace_menu_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(
                        horizontal = densitySpec.menuRowHorizontalPaddingDp.dp,
                        vertical = 6.dp,
                    ),
                )
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                    modifier = Modifier.padding(bottom = 2.dp),
                )
                WorkspaceMenuRow(
                    label = stringResource(R.string.menu_add_widget),
                    icon = LauncherIcons.AppsGrid,
                ) {
                    stateHolder.openWidgetPicker()
                }
                WorkspaceMenuRow(
                    label = stringResource(R.string.menu_wallpaper),
                    icon = LauncherIcons.Wallpaper,
                ) {
                    stateHolder.setSettingsOpen(true, SettingsRouteId.Wallpaper)
                }
                WorkspaceMenuRow(
                    label = stringResource(R.string.menu_add_page),
                    icon = LauncherIcons.Shapes,
                ) {
                    stateHolder.addEmptyPage()
                }
                WorkspaceMenuRow(
                    label = stringResource(R.string.menu_manage_pages),
                    icon = LauncherIcons.AppsGrid,
                ) {
                    stateHolder.setPageManagerOpen(true)
                }
                if (!isCurrentDefault) {
                    WorkspaceMenuRow(
                        label = stringResource(R.string.menu_set_default_page),
                        icon = LauncherIcons.Home,
                    ) {
                        stateHolder.setDefaultPage(currentPage)
                    }
                } else {
                    Text(
                        text = stringResource(R.string.menu_default_page_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(
                            horizontal = densitySpec.menuRowHorizontalPaddingDp.dp,
                            vertical = 4.dp,
                        ),
                    )
                }
                if (pageCount > 1 && isCurrentEmpty) {
                    WorkspaceMenuRow(
                        label = stringResource(R.string.menu_delete_empty_page),
                        icon = LauncherIcons.Delete,
                        isDanger = true,
                    ) {
                        stateHolder.deleteEmptyPage(currentPage)
                    }
                }
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                    modifier = Modifier.padding(vertical = 2.dp),
                )
                WorkspaceMenuRow(
                    label = stringResource(R.string.menu_settings),
                    icon = LauncherIcons.Settings,
                ) {
                    stateHolder.setSettingsOpen(true)
                }
            }
        }
    }
}

@Composable
private fun WorkspaceMenuRow(
    label: String,
    icon: ImageVector? = null,
    isDanger: Boolean = false,
    onClick: () -> Unit,
) {
    val densitySpec = LocalLauncherDensity.current
    val contentTint = if (isDanger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    val iconTint = if (isDanger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 38.dp)
            .clickable(onClick = onClick)
            .padding(
                horizontal = densitySpec.menuRowHorizontalPaddingDp.dp,
                vertical = densitySpec.menuRowVerticalPaddingDp.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(densitySpec.menuIconSizeDp.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = densitySpec.menuFontSizeSp.sp),
            color = contentTint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
