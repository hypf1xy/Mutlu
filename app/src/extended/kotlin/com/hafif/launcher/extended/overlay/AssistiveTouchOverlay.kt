package com.hafif.launcher.extended.overlay

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hafif.launcher.R
import com.hafif.launcher.platform.LauncherAction
import com.hafif.launcher.ui.components.LauncherIcons

internal enum class SystemOverlayAction {
    Search,
    ControlPanel,
    Notifications,
    Torch,
    Lock,
    Restart;

    fun toLauncherAction(): LauncherAction? = when (this) {
        Search -> LauncherAction.Search
        ControlPanel -> LauncherAction.ControlPanel
        Notifications -> LauncherAction.Notifications
        Torch -> LauncherAction.Flashlight
        Lock -> LauncherAction.LockScreen
        Restart -> LauncherAction.Restart
    }
}

@Composable
internal fun SystemAssistiveTouchButton(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onDragDelta: (Float, Float) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = CircleShape,
        color = Color(0xFF141820).copy(alpha = 0.72f),
        contentColor = Color.White,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.32f)),
        shadowElevation = 8.dp,
        modifier = modifier
            .size(44.dp)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDrag = { change, dragAmount ->
                        change.consume()
                        onDragDelta(dragAmount.x, dragAmount.y)
                    },
                    onDragEnd = { onDragEnd() },
                    onDragCancel = { onDragEnd() },
                )
            }
            .clickable { onExpandedChange(!expanded) },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.85f)),
            )
        }
    }
}

@Composable
internal fun SystemAssistiveTouchPanel(
    onAction: (SystemOverlayAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 12.dp,
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SystemAssistiveChipBtn(stringResource(R.string.cp_tile_search), LauncherIcons.Search) {
                    onAction(SystemOverlayAction.Search)
                }
                SystemAssistiveChipBtn(stringResource(R.string.control_panel_title), LauncherIcons.AppsGrid) {
                    onAction(SystemOverlayAction.ControlPanel)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SystemAssistiveChipBtn(stringResource(R.string.cp_tile_notifications), LauncherIcons.Info) {
                    onAction(SystemOverlayAction.Notifications)
                }
                SystemAssistiveChipBtn(stringResource(R.string.cp_tile_torch), LauncherIcons.Flashlight) {
                    onAction(SystemOverlayAction.Torch)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SystemAssistiveChipBtn(stringResource(R.string.cp_tile_lock), LauncherIcons.Visibility) {
                    onAction(SystemOverlayAction.Lock)
                }
                SystemAssistiveChipBtn(stringResource(R.string.cp_tile_restart), LauncherIcons.Home) {
                    onAction(SystemOverlayAction.Restart)
                }
            }
        }
    }
}

@Composable
private fun SystemAssistiveChipBtn(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(text = label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
