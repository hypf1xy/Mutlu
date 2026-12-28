package com.hafif.launcher.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.hafif.launcher.R
import com.hafif.launcher.bridge.AppCatalogEntry
import com.hafif.launcher.bridge.AppKey
import com.hafif.launcher.bridge.FolderItem
import com.hafif.launcher.bridge.FolderPreviewStyle
import com.hafif.launcher.bridge.FolderShape
import com.hafif.launcher.bridge.FolderSortMode
import com.hafif.launcher.bridge.IconShape
import com.hafif.launcher.cache.IconCache
import com.hafif.launcher.cache.buildIconShapePath
import com.hafif.launcher.platform.LauncherAppsManager
import com.hafif.launcher.ui.AnchorRect
import com.hafif.launcher.ui.components.AppIconTile
import com.hafif.launcher.ui.components.LauncherIcons
import com.hafif.launcher.ui.components.LocalIconStyle
import com.hafif.launcher.ui.components.rememberAppIconBitmap
import com.hafif.launcher.ui.components.rememberPressScaleAnimatable
import com.hafif.launcher.ui.components.swipeUpGesture
import com.hafif.launcher.ui.theme.LocalLauncherDensity
import com.hafif.launcher.ui.theme.LocalMotionProfile
import java.text.Collator
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.collectLatest

data class FolderDefaultsState(
    val previewStyle: FolderPreviewStyle = FolderPreviewStyle.Grid2x2,
    val shape: FolderShape = FolderShape.System,
    val openColumns: Int = 4,
    val iconShape: IconShape = IconShape.System,
)

val LocalFolderDefaults = compositionLocalOf { FolderDefaultsState() }

private val FOLDER_COLOR_SWATCHES: List<UInt?> = listOf(
    null,
    0xFF1F2937u,
    0xFF1E3A8Au,
    0xFF0F766Eu,
    0xFF065F46u,
    0xFF92400Eu,
    0xFF9F1239u,
    0xFF5B21B6u,
)

internal fun resolveFolderShape(shape: FolderShape, iconShape: IconShape): Shape = when (shape) {
    FolderShape.System, FolderShape.RoundedSquare -> RoundedCornerShape(18.dp)
    FolderShape.Circle -> CircleShape
    FolderShape.Transparent -> RoundedCornerShape(18.dp)
    FolderShape.MatchIconShape -> GenericShape { size, _ ->
        val s = min(size.width, size.height)
        val path = buildIconShapePath(iconShape, s).asComposePath()
        addPath(path, Offset((size.width - s) * 0.5f, (size.height - s) * 0.5f))
    }
}

internal fun sortFolderEntries(
    entries: List<AppCatalogEntry>,
    sortMode: FolderSortMode,
    usageByKey: Map<String, Double>,
): List<AppCatalogEntry> = when (sortMode) {
    FolderSortMode.Custom -> entries
    FolderSortMode.AlphaTr -> {
        val collator = Collator.getInstance(Locale.forLanguageTag("tr-TR"))
        entries.sortedWith { a, b -> collator.compare(a.displayLabel, b.displayLabel) }
    }
    FolderSortMode.MostUsed -> entries.sortedByDescending { usageByKey[it.key.stableId] ?: 0.0 }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FolderIconTile(
    folder: FolderItem,
    appsByKey: Map<String, AppCatalogEntry>,
    iconCache: IconCache,
    appsManager: LauncherAppsManager,
    modifier: Modifier = Modifier,
    iconSize: Dp = 54.dp,
    showLabel: Boolean = true,
    onWallpaper: Boolean = true,
    interactive: Boolean = true,
    onSwipeUp: (() -> Unit)? = null,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val defaults = LocalFolderDefaults.current
    val effectivePreview = if (folder.coverMode) {
        FolderPreviewStyle.Cover
    } else if (folder.previewStyle != FolderPreviewStyle.Grid2x2) {
        folder.previewStyle
    } else {
        defaults.previewStyle
    }
    val effectiveShape = if (folder.shape == FolderShape.System) defaults.shape else folder.shape
    val tileShape = resolveFolderShape(effectiveShape, defaults.iconShape)
    val scaleFactor = (LocalIconStyle.current.scalePercent.coerceIn(75, 125)) / 100f
    val actualSize = iconSize * scaleFactor
    val haptics = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressScale = rememberPressScaleAnimatable(interactionSource)
    val swipeUpMod = Modifier.swipeUpGesture(onSwipeUp)
    val gridMax = if (effectivePreview == FolderPreviewStyle.Grid3x3) 9 else 4
    val previewApps = folder.apps.take(gridMax).mapNotNull { appsByKey[it.stableId] }
    val coverApp = if (effectivePreview == FolderPreviewStyle.Cover) previewApps.firstOrNull() else null
    val alphaRatio = (folder.bgAlphaPercent.toInt().coerceIn(0, 100)) / 100f
    val containerColor = when {
        effectiveShape == FolderShape.Transparent -> Color.Transparent
        folder.bgColorArgb != null -> Color(folder.bgColorArgb.toInt()).copy(alpha = alphaRatio)
        onWallpaper -> Color.White.copy(alpha = alphaRatio * 0.26f)
        else -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = alphaRatio)
    }
    val borderBrush = if (effectiveShape == FolderShape.Transparent || alphaRatio < 0.05f) {
        null
    } else {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = if (onWallpaper) 0.42f else 0.14f),
                Color.White.copy(alpha = 0.06f),
            ),
        )
    }
    val labelStyle = if (onWallpaper) {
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
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onClick()
                        },
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLongClick()
                        },
                    )
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (coverApp != null) {
            val coverBmp = rememberAppIconBitmap(
                key = coverApp.key,
                isArchived = coverApp.isArchived,
                lastUpdateMs = coverApp.lastUpdateTimeMs,
                iconCache = iconCache,
                appsManager = appsManager,
            )
            Box(modifier = Modifier.size(actualSize), contentAlignment = Alignment.Center) {
                if (coverBmp != null) {
                    Image(
                        bitmap = coverBmp,
                        contentDescription = folder.title,
                        modifier = Modifier.size(actualSize),
                        filterQuality = FilterQuality.Low,
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(actualSize)
                            .clip(tileShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f)),
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        Box(
                            modifier = Modifier
                                .size(3.5.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.onSecondaryContainer),
                        )
                        Box(
                            modifier = Modifier
                                .size(3.5.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.onSecondaryContainer),
                        )
                    }
                }
            }
        } else {
            val gridCount = if (effectivePreview == FolderPreviewStyle.Grid3x3) 3 else 2
            val miniSize = if (gridCount == 3) (actualSize - 14.dp) / 3 else (actualSize - 12.dp) / 2
            val gap = if (gridCount == 3) 1.5.dp else 2.dp
            Column(
                modifier = Modifier
                    .size(actualSize)
                    .clip(tileShape)
                    .background(containerColor)
                    .then(
                        if (borderBrush != null) {
                            Modifier.border(width = 0.85.dp, brush = borderBrush, shape = tileShape)
                        } else {
                            Modifier
                        },
                    )
                    .padding(if (gridCount == 3) 4.dp else 5.dp),
                verticalArrangement = Arrangement.SpaceEvenly,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                for (row in 0 until gridCount) {
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        for (col in 0 until gridCount) {
                            val app = previewApps.getOrNull(row * gridCount + col)
                            if (app != null) {
                                val bmp = rememberAppIconBitmap(
                                    key = app.key,
                                    isArchived = app.isArchived,
                                    lastUpdateMs = app.lastUpdateTimeMs,
                                    iconCache = iconCache,
                                    appsManager = appsManager,
                                )
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp,
                                        contentDescription = null,
                                        modifier = Modifier.size(miniSize),
                                        filterQuality = FilterQuality.Low,
                                    )
                                } else {
                                    Box(modifier = Modifier.size(miniSize))
                                }
                            } else {
                                Box(modifier = Modifier.size(miniSize))
                            }
                        }
                    }
                }
            }
        }
        if (showLabel) {
            Text(
                text = folder.title,
                style = labelStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

internal fun shouldShowOpenFolderChrome(
    showFolderChromeInOpen: Boolean,
    studioOpen: Boolean,
    manageAppsOpen: Boolean,
): Boolean = showFolderChromeInOpen || studioOpen || manageAppsOpen

internal fun resolveFolderOpenLabelsVisible(
    folderShowLabelsInOpen: Boolean?,
    hideAllLabels: Boolean,
): Boolean = (folderShowLabelsInOpen ?: true) && !hideAllLabels

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun FolderModalDialog(
    folder: FolderItem,
    anchor: AnchorRect?,
    allApps: List<AppCatalogEntry>,
    appsByKey: Map<String, AppCatalogEntry>,
    usageByKey: Map<String, Double>,
    iconCache: IconCache,
    appsManager: LauncherAppsManager,
    showChromeInOpen: Boolean = false,
    hideAllLabels: Boolean = false,
    onDismiss: () -> Unit,
    onRenameClick: () -> Unit,
    onToggleCover: () -> Unit,
    onUpdateStyle: (FolderPreviewStyle, FolderShape, UInt?, UByte, UByte, Boolean?, FolderSortMode) -> Unit,
    onSetApps: (List<AppKey>) -> Unit,
    onExtractToHome: (AppCatalogEntry) -> Unit,
    onAppClick: (AppCatalogEntry) -> Unit,
    onAppLongClick: (AppCatalogEntry) -> Unit,
) {
    val defaults = LocalFolderDefaults.current
    val motion = LocalMotionProfile.current
    val densitySpec = LocalLauncherDensity.current
    val effectiveColumns = if (folder.openColumns.toInt() in 3..5) {
        folder.openColumns.toInt()
    } else {
        defaults.openColumns.coerceIn(3, 5)
    }
    val showLabels = resolveFolderOpenLabelsVisible(folder.showLabelsInOpen, hideAllLabels || LocalIconStyle.current.hideAllLabels)
    val rawEntries = folder.apps.mapNotNull { appsByKey[it.stableId] }
    val sortedEntries = remember(rawEntries, folder.sortMode, usageByKey) {
        sortFolderEntries(rawEntries, folder.sortMode, usageByKey)
    }

    var studioOpen by remember(folder.id) { mutableStateOf(false) }
    var manageAppsOpen by remember(folder.id) { mutableStateOf(false) }
    val showHeaderChrome = shouldShowOpenFolderChrome(showChromeInOpen, studioOpen, manageAppsOpen)
    val searchState = rememberTextFieldState()
    var filterQuery by remember(folder.id) { mutableStateOf("") }
    LaunchedEffect(folder.id) {
        snapshotFlow { searchState.text.toString() }.collectLatest { filterQuery = it.trim() }
    }
    val displayedEntries = remember(sortedEntries, filterQuery, showHeaderChrome) {
        if (filterQuery.isEmpty() || !showHeaderChrome) {
            sortedEntries
        } else {
            val low = filterQuery.lowercase(Locale.forLanguageTag("tr-TR"))
            sortedEntries.filter { it.displayLabel.lowercase(Locale.forLanguageTag("tr-TR")).contains(low) }
        }
    }

    val progress = remember { Animatable(0f) }
    var modalSize by remember { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(folder.id, motion) {
        progress.snapTo(if (motion.reduced) 1f else 0f)
        if (!motion.reduced) {
            progress.animateTo(1f, animationSpec = motion.springSpec(dampingMultiplier = 0.94f, stiffnessMultiplier = 0.92f))
        }
    }

    val modalAlpha = (folder.bgAlphaPercent.toInt().coerceIn(22, 100)) / 100f
    val modalBg = folder.bgColorArgb?.let { Color(it.toInt()).copy(alpha = modalAlpha) }
        ?: MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = modalAlpha.coerceAtLeast(0.84f))

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { modalSize = it },
            contentAlignment = Alignment.Center,
        ) {
            val startDx = if (anchor != null && modalSize.width > 0) anchor.centerX - modalSize.width * 0.5f else 0f
            val startDy = if (anchor != null && modalSize.height > 0) anchor.centerY - modalSize.height * 0.5f else 0f

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = progress.value }
                    .background(Color.Black.copy(alpha = 0.42f))
                    .clickable(onClick = onDismiss),
            )

            Surface(
                shape = RoundedCornerShape(28.dp),
                color = modalBg,
                contentColor = MaterialTheme.colorScheme.onSurface,
                shadowElevation = 18.dp,
                border = BorderStroke(
                    0.9.dp,
                    Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.06f)),
                    ),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 28.dp)
                    .heightIn(max = 560.dp)
                    .graphicsLayer {
                        val p = progress.value
                        val sc = if (motion.reduced) 1f else (0.34f + 0.66f * p)
                        scaleX = sc
                        scaleY = sc
                        translationX = if (motion.reduced) 0f else startDx * (1f - p)
                        translationY = if (motion.reduced) 0f else startDy * (1f - p)
                        alpha = (p * 1.4f).coerceIn(0f, 1f)
                        transformOrigin = TransformOrigin.Center
                    }
                    .combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                        onLongClick = {
                            if (!studioOpen && !manageAppsOpen) {
                                studioOpen = true
                            }
                        },
                    ),
            ) {
                Column(modifier = Modifier.padding(densitySpec.folderPaddingDp.dp)) {
                    if (showHeaderChrome) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = folder.title,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { manageAppsOpen = !manageAppsOpen; studioOpen = false }, modifier = Modifier.size(34.dp)) {
                                Text("+", style = MaterialTheme.typography.titleMedium)
                            }
                            IconButton(onClick = { studioOpen = !studioOpen; manageAppsOpen = false }, modifier = Modifier.size(34.dp)) {
                                Icon(
                                    imageVector = LauncherIcons.Palette,
                                    contentDescription = stringResource(R.string.folder_studio_title),
                                    tint = if (studioOpen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            IconButton(onClick = onRenameClick, modifier = Modifier.size(34.dp)) {
                                Icon(
                                    imageVector = LauncherIcons.Edit,
                                    contentDescription = stringResource(R.string.menu_rename),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            FilterChip(
                                selected = folder.coverMode,
                                onClick = onToggleCover,
                                label = { Text(stringResource(R.string.folder_cover_active), maxLines = 1) },
                            )
                        }
                    }

                    when {
                        studioOpen -> FolderStudioPanel(
                            folder = folder,
                            onUpdateStyle = onUpdateStyle,
                        )
                        manageAppsOpen -> FolderManageAppsPanel(
                            folder = folder,
                            allApps = allApps,
                            appsByKey = appsByKey,
                            onSetApps = onSetApps,
                            onExtractToHome = onExtractToHome,
                            onDone = { manageAppsOpen = false },
                        )
                        else -> {
                            if (showHeaderChrome && sortedEntries.size >= 6) {
                                OutlinedTextField(
                                    state = searchState,
                                    lineLimits = TextFieldLineLimits.SingleLine,
                                    placeholder = {
                                        Text(
                                            text = stringResource(R.string.folder_search_hint),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                )
                            }
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(effectiveColumns),
                                horizontalArrangement = Arrangement.spacedBy(densitySpec.folderIconSpacingDp.dp),
                                verticalArrangement = Arrangement.spacedBy((densitySpec.folderIconSpacingDp + 4f).dp),
                            ) {
                                items(displayedEntries, key = { it.key.stableId }) { entry ->
                                    AppIconTile(
                                        entry = entry,
                                        iconCache = iconCache,
                                        appsManager = appsManager,
                                        showLabel = showLabels,
                                        onWallpaper = false,
                                        onClick = { onAppClick(entry) },
                                        onLongClick = { onAppLongClick(entry) },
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

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun FolderStudioPanel(
    folder: FolderItem,
    onUpdateStyle: (FolderPreviewStyle, FolderShape, UInt?, UByte, UByte, Boolean?, FolderSortMode) -> Unit,
) {
    val sliderState = rememberSliderState(
        value = folder.bgAlphaPercent.toFloat(),
        steps = 19,
        trackRange = 0f..100f,
    )
    LaunchedEffect(folder.bgAlphaPercent) {
        val target = folder.bgAlphaPercent.toFloat()
        if (sliderState.value != target) sliderState.value = target
    }
    var alphaPreview by remember(folder.bgAlphaPercent) { mutableIntStateOf(folder.bgAlphaPercent.toInt()) }

    fun push(
        preview: FolderPreviewStyle = folder.previewStyle,
        shape: FolderShape = folder.shape,
        bgColor: UInt? = folder.bgColorArgb,
        bgAlpha: UByte = folder.bgAlphaPercent,
        cols: UByte = folder.openColumns,
        showLabels: Boolean? = folder.showLabelsInOpen,
        sort: FolderSortMode = folder.sortMode,
    ) = onUpdateStyle(preview, shape, bgColor, bgAlpha, cols, showLabels, sort)

    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(stringResource(R.string.folder_preview_label), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                FolderPreviewStyle.Grid2x2 to R.string.folder_preview_2x2,
                FolderPreviewStyle.Grid3x3 to R.string.folder_preview_3x3,
                FolderPreviewStyle.Cover to R.string.folder_preview_cover,
            ).forEach { (st, lbl) ->
                FilterChip(
                    selected = folder.previewStyle == st,
                    onClick = { push(preview = st) },
                    label = { Text(stringResource(lbl)) },
                )
            }
        }

        Text(stringResource(R.string.folder_shape_label), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                FolderShape.System to R.string.folder_shape_system,
                FolderShape.MatchIconShape to R.string.folder_shape_match_icon,
                FolderShape.Circle to R.string.folder_shape_circle,
                FolderShape.RoundedSquare to R.string.folder_shape_rounded,
                FolderShape.Transparent to R.string.folder_shape_transparent,
            ).forEach { (sh, lbl) ->
                FilterChip(
                    selected = folder.shape == sh,
                    onClick = { push(shape = sh) },
                    label = { Text(stringResource(lbl)) },
                )
            }
        }

        Text(stringResource(R.string.folder_color_label), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FOLDER_COLOR_SWATCHES.forEach { argb ->
                val selected = folder.bgColorArgb == argb
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(argb?.let { Color(it.toInt()) } ?: MaterialTheme.colorScheme.surfaceVariant)
                        .border(
                            width = if (selected) 2.5.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            shape = CircleShape,
                        )
                        .clickable { push(bgColor = argb) },
                )
            }
        }

        Text(stringResource(R.string.folder_opacity_label, alphaPreview), style = MaterialTheme.typography.titleSmall)
        Slider(
            state = sliderState,
            onValueChange = {
                sliderState.value = it
                alphaPreview = it.roundToInt()
            },
            onValueChangeFinished = {
                push(bgAlpha = sliderState.value.roundToInt().coerceIn(0, 100).toUByte())
            },
        )

        Text(stringResource(R.string.folder_open_columns_label), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0, 3, 4, 5).forEach { c ->
                FilterChip(
                    selected = folder.openColumns.toInt() == c,
                    onClick = { push(cols = c.toUByte()) },
                    label = { Text(if (c == 0) stringResource(R.string.folder_default_opt) else "$c") },
                )
            }
        }

        Text(stringResource(R.string.folder_open_labels_label), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                null to R.string.folder_default_opt,
                true to R.string.folder_labels_on,
                false to R.string.folder_labels_off,
            ).forEach { (v, lbl) ->
                FilterChip(
                    selected = folder.showLabelsInOpen == v,
                    onClick = { push(showLabels = v) },
                    label = { Text(stringResource(lbl)) },
                )
            }
        }

        Text(stringResource(R.string.folder_sort_label), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                FolderSortMode.Custom to R.string.folder_sort_custom,
                FolderSortMode.AlphaTr to R.string.folder_sort_alpha_tr,
                FolderSortMode.MostUsed to R.string.folder_sort_most_used,
            ).forEach { (sm, lbl) ->
                FilterChip(
                    selected = folder.sortMode == sm,
                    onClick = { push(sort = sm) },
                    label = { Text(stringResource(lbl)) },
                )
            }
        }
    }
}

@Composable
private fun FolderManageAppsPanel(
    folder: FolderItem,
    allApps: List<AppCatalogEntry>,
    appsByKey: Map<String, AppCatalogEntry>,
    onSetApps: (List<AppKey>) -> Unit,
    onExtractToHome: (AppCatalogEntry) -> Unit,
    onDone: () -> Unit,
) {
    val collator = remember { Collator.getInstance(Locale.forLanguageTag("tr-TR")) }
    val selectedOrdered = remember(folder.apps) { mutableStateOf(folder.apps) }
    val selectedSet = remember(selectedOrdered.value) { selectedOrdered.value.map { it.stableId }.toSet() }
    val nonSelected = remember(allApps, selectedSet) {
        allApps.filter { !it.isHidden && it.key.stableId !in selectedSet }
            .sortedWith { a, b -> collator.compare(a.displayLabel, b.displayLabel) }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(stringResource(R.string.folder_manage_apps), style = MaterialTheme.typography.titleSmall)
            TextButton(onClick = {
                onSetApps(selectedOrdered.value)
                onDone()
            }) {
                Text(stringResource(R.string.folder_done))
            }
        }
        LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp)) {
            itemsIndexed(selectedOrdered.value, key = { _, k -> "sel_${k.stableId}" }) { idx, key ->
                val entry = appsByKey[key.stableId]
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = true,
                        onCheckedChange = {
                            selectedOrdered.value = selectedOrdered.value.filterNot { it == key }
                        },
                    )
                    Text(
                        text = (if (idx == 0) "★ " else "") + (entry?.displayLabel ?: key.packageName),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (entry != null) {
                        TextButton(
                            contentPadding = PaddingValues(horizontal = 4.dp),
                            onClick = { onExtractToHome(entry) },
                        ) {
                            Text("↗", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    TextButton(
                        contentPadding = PaddingValues(horizontal = 4.dp),
                        enabled = idx > 0,
                        onClick = {
                            val list = selectedOrdered.value.toMutableList()
                            val tmp = list[idx - 1]
                            list[idx - 1] = list[idx]
                            list[idx] = tmp
                            selectedOrdered.value = list
                        },
                    ) { Text("▲") }
                    TextButton(
                        contentPadding = PaddingValues(horizontal = 4.dp),
                        enabled = idx < selectedOrdered.value.lastIndex,
                        onClick = {
                            val list = selectedOrdered.value.toMutableList()
                            val tmp = list[idx + 1]
                            list[idx + 1] = list[idx]
                            list[idx] = tmp
                            selectedOrdered.value = list
                        },
                    ) { Text("▼") }
                }
            }
            item { HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp)) }
            itemsIndexed(nonSelected, key = { _, e -> "add_${e.key.stableId}" }) { _, entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            selectedOrdered.value = selectedOrdered.value + entry.key
                        }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = false,
                        onCheckedChange = {
                            selectedOrdered.value = selectedOrdered.value + entry.key
                        },
                    )
                    Text(
                        text = entry.displayLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
    }
}
