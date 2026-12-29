package com.hafif.launcher.extended.overlay

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

internal data class OverlayAppTarget(
    val packageName: String,
    val activityName: String,
    val label: String,
    val userSerial: ULong = 0uL,
    val isArchived: Boolean = false,
)

internal data class OverlayBubbleTarget(
    val packageName: String,
    val activityName: String,
    val label: String,
    val userSerial: ULong,
    val isArchived: Boolean,
    val count: Int,
    val totalCount: Int,
)

internal object NotificationBubblePolicy {
    fun summarize(
        counts: Map<String, Int>,
        apps: List<OverlayAppTarget>,
    ): OverlayBubbleTarget? {
        val appsByPackage = apps.associateBy { it.packageName }
        val positive = counts.filter { (pkg, count) -> count > 0 && pkg in appsByPackage }
        if (positive.isEmpty()) return null
        val total = positive.values.sum()
        val ordered = positive.entries.sortedWith(
            compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key },
        )
        for ((pkg, count) in ordered) {
            val app = appsByPackage[pkg] ?: continue
            return OverlayBubbleTarget(
                packageName = app.packageName,
                activityName = app.activityName,
                label = app.label,
                userSerial = app.userSerial,
                isArchived = app.isArchived,
                count = count,
                totalCount = total,
            )
        }
        return null
    }
}

@Composable
internal fun SystemNotificationBubbleOverlay(
    target: OverlayBubbleTarget,
    onLaunch: () -> Unit,
    onDragDelta: (Float, Float) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.94f),
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shadowElevation = 6.dp,
        modifier = modifier
            .clip(RoundedCornerShape(50))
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
            .clickable(onClick = onLaunch),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (target.totalCount > 99) "99+" else target.totalCount.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
            Text(
                text = "${target.label} (${target.count})",
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 110.dp),
            )
        }
    }
}
