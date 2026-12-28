package com.hafif.launcher.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hafif.launcher.bridge.AppCatalogEntry
import com.hafif.launcher.bridge.AppKey
import com.hafif.launcher.bridge.FolderItem
import com.hafif.launcher.cache.IconCache
import com.hafif.launcher.platform.LauncherAppsManager
import com.hafif.launcher.platform.LoadedIconPack
import com.hafif.launcher.ui.theme.LocalLauncherDensity
import com.hafif.launcher.ui.theme.LocalMotionProfile
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class IconStyleState(
    val epoch: Int = 0,
    val styleSignature: String = "",
    val activePack: LoadedIconPack? = null,
    val scalePercent: Int = 100,
    val themedIcons: Boolean = false,
    val adaptiveNormalizeIcons: Boolean = true,
    val hideAllLabels: Boolean = false,
)

val LocalIconStyle = compositionLocalOf { IconStyleState() }

data class NotificationBadgeState(
    val showNumbers: Boolean = false,
    val countsByPackage: Map<String, Int> = emptyMap(),
)

val LocalNotificationBadgeState = compositionLocalOf { NotificationBadgeState() }

@Composable
internal fun rememberPressScaleAnimatable(interactionSource: MutableInteractionSource): Animatable<Float, *> {
    val motion = LocalMotionProfile.current
    val pressScale = remember { Animatable(1f) }
    LaunchedEffect(interactionSource, motion) {
        interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> pressScale.animateTo(
                    targetValue = motion.scaleAmount,
                    animationSpec = if (motion.reduced) {
                        spring(dampingRatio = 1f, stiffness = 10_000f)
                    } else {
                        motion.springSpec(dampingMultiplier = 0.72f, stiffnessMultiplier = 1.4f)
                    },
                )
                is PressInteraction.Release, is PressInteraction.Cancel -> pressScale.animateTo(
                    targetValue = 1f,
                    animationSpec = if (motion.reduced) {
                        spring(dampingRatio = 1f, stiffness = 10_000f)
                    } else {
                        motion.springSpec(dampingMultiplier = 0.8f, stiffnessMultiplier = 1.0f)
                    },
                )
            }
        }
    }
    return pressScale
}

@Composable
internal fun Modifier.swipeUpGesture(onSwipeUp: (() -> Unit)?): Modifier {
    val haptics = LocalHapticFeedback.current
    val currentHandler by rememberUpdatedState(onSwipeUp)
    val enabled = onSwipeUp != null
    return if (!enabled) {
        this
    } else {
        this.pointerInput(Unit) {
            val thresholdPx = 44.dp.toPx()
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                var totalDx = 0f
                var totalDy = 0f
                var triggered = false
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    val delta = change.positionChange()
                    totalDx += delta.x
                    totalDy += delta.y
                    if (!triggered && totalDy < -thresholdPx && abs(totalDy) > abs(totalDx) * 1.35f) {
                        triggered = true
                        change.consume()
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        currentHandler?.invoke()
                    } else if (triggered) {
                        change.consume()
                    }
                }
            }
        }
    }
}

@Composable
fun rememberAppIconBitmap(
    key: AppKey,
    isArchived: Boolean,
    lastUpdateMs: ULong,
    iconCache: IconCache,
    appsManager: LauncherAppsManager,
): ImageBitmap? {
    val style = LocalIconStyle.current
    val sig = style.styleSignature.ifEmpty { "e${style.epoch}" }
    val cacheKey = "${key.stableId}@$lastUpdateMs:${if (isArchived) 1 else 0}:$sig"
    val state = remember(cacheKey) { mutableStateOf(iconCache.getFromMemory(cacheKey)) }
    if (state.value == null) {
        LaunchedEffect(cacheKey) {
            state.value = withContext(Dispatchers.IO) {
                iconCache.loadOrRender(
                    cacheKey = cacheKey,
                    isArchived = isArchived,
                    systemLoader = { appsManager.loadIconDrawable(key) },
                    packLoader = { style.activePack?.loadIconForApp(key) },
                )
            }
        }
    }
    return state.value
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppIconTile(
    entry: AppCatalogEntry,
    iconCache: IconCache,
    appsManager: LauncherAppsManager,
    modifier: Modifier = Modifier,
    iconSize: Dp = 54.dp,
    showLabel: Boolean = true,
    onWallpaper: Boolean = true,
    labelSizeSp: Float? = null,
    hasNotificationDot: Boolean = false,
    hasSwipeUpIndicator: Boolean = false,
    interactive: Boolean = true,
    onSwipeUp: (() -> Unit)? = null,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val iconStyle = LocalIconStyle.current
    val densitySpec = LocalLauncherDensity.current
    val scaleFactor = (iconStyle.scalePercent.coerceIn(75, 125) / 100f) * densitySpec.iconScaleMultiplier
    val actualSize = iconSize * scaleFactor
    val effectiveShowLabel = showLabel && !iconStyle.hideAllLabels
    val haptics = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressScale = rememberPressScaleAnimatable(interactionSource)
    val swipeUpMod = Modifier.swipeUpGesture(onSwipeUp)

    val bitmap = rememberAppIconBitmap(
        key = entry.key,
        isArchived = entry.isArchived,
        lastUpdateMs = entry.lastUpdateTimeMs,
        iconCache = iconCache,
        appsManager = appsManager,
    )
    val baseLabel = if (onWallpaper) {
        MaterialTheme.typography.labelSmall.copy(
            color = Color.White,
            shadow = Shadow(
                color = Color.Black.copy(alpha = 0.72f),
                offset = Offset(0f, 1.5f),
                blurRadius = 4f,
            ),
        )
    } else {
        MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurface)
    }
    val labelStyle = if (labelSizeSp != null) baseLabel.copy(fontSize = labelSizeSp.sp) else baseLabel

    Column(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .graphicsLayer {
                val sc = pressScale.value
                scaleX = sc
                scaleY = sc
            }
            .then(if (interactive) swipeUpMod else Modifier)
            .then(
                if (interactive) {
                    Modifier.combinedClickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onClick,
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLongClick()
                        },
                    )
                } else {
                    Modifier
                },
            )
            .padding(
                horizontal = densitySpec.homeCellPaddingHorizontalDp.dp,
                vertical = densitySpec.homeCellPaddingVerticalDp.dp,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(modifier = Modifier.size(actualSize), contentAlignment = Alignment.Center) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = entry.displayLabel,
                    modifier = Modifier.size(actualSize),
                    filterQuality = FilterQuality.Low,
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(actualSize)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = entry.displayLabel.take(1).uppercase(),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (hasNotificationDot && !entry.isArchived) {
                val badgeState = LocalNotificationBadgeState.current
                val badgeCount = badgeState.countsByPackage[entry.key.packageName] ?: 0
                if (badgeState.showNumbers && badgeCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .defaultMinSize(minWidth = 17.dp, minHeight = 17.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .padding(horizontal = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 10.sp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            maxLines = 1,
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
            }
            if (hasSwipeUpIndicator) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 2.dp)
                        .width(12.dp)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.72f)),
                )
            }
            if (entry.isArchived) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(16.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = LauncherIcons.Download,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(11.dp),
                    )
                }
            }
        }
        if (effectiveShowLabel) {
            Text(
                text = entry.displayLabel,
                style = labelStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 3.dp),
            )
        }
    }
}
