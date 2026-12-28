package com.hafif.launcher.ui.drawer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items as lazyListItems
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.hafif.launcher.R
import com.hafif.launcher.cache.IconCache
import com.hafif.launcher.platform.LauncherAppsManager
import com.hafif.launcher.ui.AnchorRect
import com.hafif.launcher.ui.ContextMenuTarget
import com.hafif.launcher.ui.LauncherStateHolder
import com.hafif.launcher.ui.LauncherUiState
import com.hafif.launcher.ui.components.AppIconTile
import com.hafif.launcher.ui.components.LauncherIcons
import com.hafif.launcher.ui.components.LocalIconStyle
import com.hafif.launcher.ui.shouldStartDrawerDrag
import com.hafif.launcher.ui.theme.LocalLauncherDensity
import com.hafif.launcher.ui.theme.LocalMotionProfile
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TURKISH_RAIL = "ABCÇDEFGHIİJKLMNOÖPRSŞTUÜVYZ#"

private val TAG_SWATCH_COLORS: List<Int> = listOf(
    0xFF2563EB.toInt(),
    0xFF0F766E.toInt(),
    0xFF059669.toInt(),
    0xFFD97706.toInt(),
    0xFFE11D48.toInt(),
    0xFF7C3AED.toInt(),
    0xFF475569.toInt(),
)

private fun bucketLetter(label: String): Char {
    val ch = label.trim().firstOrNull() ?: return '#'
    val upper = ch.toString().uppercase(Locale.forLanguageTag("tr-TR")).firstOrNull() ?: '#'
    return if (TURKISH_RAIL.contains(upper)) upper else '#'
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppDrawerSheet(
    uiState: LauncherUiState,
    stateHolder: LauncherStateHolder,
    iconCache: IconCache,
    appsManager: LauncherAppsManager,
    blurActive: Boolean,
    activeNotifPackages: Set<String>,
    drawerProgressProvider: () -> Float = { 1f },
    onPullDelta: (Float) -> Unit = {},
    onPullSettle: (Float) -> Unit = {},
    isLiveDragging: Boolean = false,
    onLiveDragStart: (com.hafif.launcher.bridge.AppCatalogEntry, Offset) -> Unit = { _, _ -> },
    onLiveDragMove: (Offset) -> Unit = {},
    onLiveDragEnd: () -> Unit = {},
    onLiveDragCancel: () -> Unit = {},
) {
    val queryState = rememberTextFieldState(initialText = uiState.drawerSearchQuery)
    val isSearching = uiState.drawerSearchQuery.isNotBlank()
    val bottomAligned = uiState.drawerBottomAligned
    val selectedTagId = uiState.selectedDrawerTagId
    val allDrawerApps = uiState.drawerApps
    val tagFilteredApps = remember(allDrawerApps, selectedTagId, uiState.appTagAssignments) {
        if (selectedTagId == null) {
            allDrawerApps
        } else {
            allDrawerApps.filter { selectedTagId in (uiState.appTagAssignments[it.key.stableId] ?: emptySet()) }
        }
    }
    val matchedEntries = remember(uiState.drawerSearchResponse.hits, uiState.appsByKey) {
        uiState.drawerSearchResponse.hits.mapNotNull { hit -> uiState.appsByKey[hit.key.stableId] }
    }
    val categorySuggestions = remember(allDrawerApps, uiState.packageCategories, uiState.drawerTags) {
        val existingNames = uiState.drawerTags.map { it.name.lowercase(Locale.forLanguageTag("tr-TR")) }.toSet()
        val counts = LinkedHashMap<String, Int>()
        allDrawerApps.forEach { app ->
            val cat = uiState.packageCategories[app.key.packageName] ?: return@forEach
            if (cat.lowercase(Locale.forLanguageTag("tr-TR")) !in existingNames) {
                counts[cat] = (counts[cat] ?: 0) + 1
            }
        }
        counts.entries.filter { it.value >= 2 }.sortedByDescending { it.value }.take(3)
    }
    val suggested = if (!isSearching && selectedTagId == null && uiState.showDrawerSuggested) uiState.topApps else emptyList()
    val recent = if (!isSearching && selectedTagId == null && uiState.showDrawerRecent) uiState.recentApps else emptyList()
    val showDots = (uiState.state?.settings?.notificationDots == true) && uiState.notificationAccessGranted
    val densitySpec = LocalLauncherDensity.current
    val motion = LocalMotionProfile.current
    val iconStyle = LocalIconStyle.current
    val showLabels = (uiState.state?.settings?.showDrawerLabels ?: true) && !uiState.hideAllLabels && !iconStyle.hideAllLabels
    val labelSizeSp = (uiState.drawerLabelSizeSp * densitySpec.factor.coerceAtLeast(0.88f))

    val gridState = rememberLazyGridState()
    val cacheWindow = remember { LazyLayoutCacheWindow(ahead = 240.dp, behind = 120.dp) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val hostView = LocalView.current
    val density = LocalDensity.current
    val drawerDragSlopPx = with(density) { 12.dp.toPx() }
    var activeLetter by remember { mutableStateOf<Char?>(null) }
    var railHeightPx by remember { mutableIntStateOf(1) }
    var newTagDialogOpen by remember { mutableStateOf(false) }
    val drawerAnchors = remember { HashMap<String, AnchorRect>() }

    // Prewarm first screen + 1 ahead icons on IO when drawer opens for silky 120 Hz fling.
    LaunchedEffect(uiState.drawerOpen, iconStyle.styleSignature, tagFilteredApps.size) {
        if (!uiState.drawerOpen) return@LaunchedEffect
        val toWarm = tagFilteredApps.take(36)
        val sig = iconStyle.styleSignature.ifEmpty { "e${iconStyle.epoch}" }
        val pack = iconStyle.activePack
        withContext(Dispatchers.IO) {
            for (entry in toWarm) {
                val cacheKey = "${entry.key.stableId}@${entry.lastUpdateTimeMs}:${if (entry.isArchived) 1 else 0}:$sig"
                if (iconCache.getFromMemory(cacheKey) == null) {
                    iconCache.loadOrRender(
                        cacheKey = cacheKey,
                        isArchived = entry.isArchived,
                        systemLoader = { appsManager.loadIconDrawable(entry.key) },
                        packLoader = { pack?.loadIconForApp(entry.key) },
                    )
                }
            }
        }
    }

    LaunchedEffect(uiState.drawerOpen, isLiveDragging) {
        if (!uiState.drawerOpen && !isLiveDragging) {
            queryState.clearText()
            stateHolder.updateDrawerSearchQuery("")
        }
    }

    LaunchedEffect(queryState) {
        snapshotFlow { queryState.text.toString() }
            .collectLatest { text -> stateHolder.updateDrawerSearchQuery(text) }
    }

    val letterOffset = (if (suggested.isNotEmpty()) 2 else 0) + (if (recent.isNotEmpty()) 2 else 0)
    val letterIndexMap = remember(tagFilteredApps, letterOffset) {
        val map = HashMap<Char, Int>()
        tagFilteredApps.forEachIndexed { idx, app ->
            val letter = bucketLetter(app.displayLabel)
            if (letter !in map) map[letter] = idx + letterOffset
        }
        map
    }

    fun jumpToOffsetY(y: Float) {
        val ratio = (y / railHeightPx.coerceAtLeast(1)).coerceIn(0f, 0.999f)
        val charIdx = (ratio * TURKISH_RAIL.length).toInt().coerceIn(0, TURKISH_RAIL.lastIndex)
        val letter = TURKISH_RAIL[charIdx]
        if (letter != activeLetter) {
            activeLetter = letter
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        val target = letterIndexMap[letter] ?: return
        scope.launch { gridState.scrollToItem(target) }
    }

    val onSurface = MaterialTheme.colorScheme.onSurface
    val surfaceColor = if (blurActive) {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.54f)
    } else {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
    }
    val pullCloseConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y < 0f && drawerProgressProvider() < 0.999f) {
                    onPullDelta(available.y)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0f && !gridState.canScrollBackward) {
                    onPullDelta(available.y)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (drawerProgressProvider() < 0.999f) {
                    onPullSettle(available.y)
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    @Composable
    fun SearchAndControlsRow() {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            TextField(
                state = queryState,
                modifier = Modifier.weight(1f),
                lineLimits = TextFieldLineLimits.SingleLine,
                shape = RoundedCornerShape(50),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (blurActive) 0.68f else 1f),
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (blurActive) 0.58f else 1f),
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent,
                ),
                placeholder = {
                    Text(
                        text = stringResource(R.string.search_hint),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = LauncherIcons.Search,
                        contentDescription = stringResource(R.string.search_button),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                },
                trailingIcon = {
                    if (queryState.text.isNotEmpty()) {
                        IconButton(onClick = { queryState.clearText() }) {
                            Icon(
                                imageVector = LauncherIcons.Close,
                                contentDescription = stringResource(R.string.dismiss),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                onKeyboardAction = { stateHolder.launchTopDrawerSearchHit() },
            )
            IconButton(
                onClick = { stateHolder.setSettingsOpen(true) },
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = LauncherIcons.Settings,
                    contentDescription = stringResource(R.string.settings_title),
                    tint = onSurface,
                )
            }
            IconButton(
                onClick = { stateHolder.setDrawerOpen(false) },
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = LauncherIcons.Close,
                    contentDescription = stringResource(R.string.dismiss),
                    tint = onSurface,
                )
            }
        }
    }

    @Composable
    fun TagsAndSuggestionsBar() {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            item {
                FilterChip(
                    selected = selectedTagId == null,
                    onClick = { stateHolder.selectDrawerTag(null) },
                    label = { Text(stringResource(R.string.drawer_tag_all), maxLines = 1) },
                )
            }
            lazyListItems(uiState.drawerTags, key = { it.id }) { tag ->
                FilterChip(
                    selected = selectedTagId == tag.id,
                    onClick = { stateHolder.selectDrawerTag(if (selectedTagId == tag.id) null else tag.id) },
                    leadingIcon = {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Color(tag.colorArgb)),
                        )
                    },
                    label = { Text(tag.name, maxLines = 1) },
                    trailingIcon = if (selectedTagId == tag.id) {
                        {
                            Text(
                                text = "×",
                                modifier = Modifier.clickable { stateHolder.deleteDrawerTag(tag.id) },
                            )
                        }
                    } else {
                        null
                    },
                )
            }
            lazyListItems(categorySuggestions.mapIndexed { idx, entry -> idx to entry }, key = { "sug_${it.second.key}" }) { (idx, entry) ->
                val color = TAG_SWATCH_COLORS[idx % TAG_SWATCH_COLORS.size]
                AssistChip(
                    onClick = { stateHolder.acceptCategorySuggestion(entry.key, color) },
                    label = { Text(stringResource(R.string.drawer_tag_suggest_prefix, entry.key, entry.value), maxLines = 1) },
                )
            }
            item {
                AssistChip(
                    onClick = { newTagDialogOpen = true },
                    label = { Text(stringResource(R.string.drawer_tag_new), maxLines = 1) },
                )
            }
        }
    }

    Surface(
        color = surfaceColor,
        contentColor = onSurface,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        modifier = Modifier.fillMaxSize().nestedScroll(pullCloseConnection),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .imePadding(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        var lastVel = 0f
                        detectVerticalDragGestures(
                            onDragStart = { lastVel = 0f },
                            onVerticalDrag = { _, dragAmount ->
                                lastVel = dragAmount * 60f
                                onPullDelta(dragAmount)
                            },
                            onDragEnd = { onPullSettle(lastVel) },
                            onDragCancel = { onPullSettle(0f) },
                        )
                    }
                    .padding(top = 12.dp, bottom = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .width(36.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(onSurface.copy(alpha = 0.24f)),
                )
            }

            if (!bottomAligned) {
                SearchAndControlsRow()
                if (!isSearching) TagsAndSuggestionsBar()
            }

            if (isSearching) {
                uiState.drawerSearchResponse.calc?.let { calc ->
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${stringResource(R.string.calc_label)}: ${calc.expression}",
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "= ${calc.formatted}",
                                style = MaterialTheme.typography.headlineSmall,
                            )
                        }
                    }
                }
            } else if (uiState.hiddenCount > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                ) {
                    FilterChip(
                        selected = uiState.showHiddenInDrawer,
                        onClick = stateHolder::toggleShowHiddenInDrawer,
                        label = {
                            Text(
                                if (uiState.showHiddenInDrawer) {
                                    stringResource(R.string.hide_hidden)
                                } else {
                                    stringResource(R.string.show_hidden, uiState.hiddenCount)
                                },
                            )
                        },
                    )
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val visibleList = if (isSearching) matchedEntries else tagFilteredApps
                if (isSearching && visibleList.isEmpty() && uiState.drawerSearchResponse.calc == null) {
                    Text(
                        text = stringResource(R.string.no_results),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp),
                    )
                } else {
                    LazyVerticalGrid(
                        columns = if (uiState.drawerColumns in 3..6) {
                            GridCells.Fixed(uiState.drawerColumns)
                        } else {
                            GridCells.Adaptive(minSize = 82.dp)
                        },
                        state = gridState,
                        cacheWindow = cacheWindow,
                        reverseLayout = bottomAligned,
                        contentPadding = PaddingValues(
                            start = 12.dp,
                            end = if (isSearching) 12.dp else 34.dp,
                            top = 8.dp,
                            bottom = 28.dp,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy((uiState.drawerRowSpacingDp * densitySpec.drawerRowSpacingFactor).dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        if (suggested.isNotEmpty()) {
                            item(key = "hdr_suggested", span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
                                Text(
                                    text = stringResource(R.string.drawer_suggested),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 8.dp, bottom = 2.dp),
                                )
                            }
                            item(key = "row_suggested", span = { GridItemSpan(maxLineSpan) }, contentType = "suggested") {
                                Column {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceEvenly,
                                    ) {
                                        suggested.take(4).forEach { entry ->
                                            AppIconTile(
                                                entry = entry,
                                                iconCache = iconCache,
                                                appsManager = appsManager,
                                                showLabel = showLabels,
                                                labelSizeSp = labelSizeSp,
                                                onWallpaper = false,
                                                modifier = Modifier.weight(1f),
                                                onClick = { stateHolder.launchApp(entry, drawerAnchors[entry.key.stableId], hostView) },
                                                onLongClick = {
                                                    stateHolder.openContextMenu(ContextMenuTarget.AppFromDrawer(entry))
                                                },
                                            )
                                        }
                                    }
                                    HorizontalDivider(
                                        color = onSurface.copy(alpha = 0.1f),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                    )
                                }
                            }
                        }

                        if (recent.isNotEmpty()) {
                            item(key = "hdr_recent", span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
                                Text(
                                    text = stringResource(R.string.drawer_recent),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 8.dp, bottom = 2.dp),
                                )
                            }
                            item(key = "row_recent", span = { GridItemSpan(maxLineSpan) }, contentType = "recent") {
                                Column {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceEvenly,
                                    ) {
                                        recent.take(4).forEach { entry ->
                                            AppIconTile(
                                                entry = entry,
                                                iconCache = iconCache,
                                                appsManager = appsManager,
                                                showLabel = showLabels,
                                                labelSizeSp = labelSizeSp,
                                                onWallpaper = false,
                                                modifier = Modifier.weight(1f),
                                                onClick = { stateHolder.launchApp(entry, drawerAnchors[entry.key.stableId], hostView) },
                                                onLongClick = {
                                                    stateHolder.openContextMenu(ContextMenuTarget.AppFromDrawer(entry))
                                                },
                                            )
                                        }
                                    }
                                    HorizontalDivider(
                                        color = onSurface.copy(alpha = 0.1f),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                    )
                                }
                            }
                        }

                        items(visibleList, key = { it.key.stableId }, contentType = { "app" }) { entry ->
                            val curEntry by rememberUpdatedState(entry)
                            val curOnStart by rememberUpdatedState(onLiveDragStart)
                            val curOnMove by rememberUpdatedState(onLiveDragMove)
                            val curOnEnd by rememberUpdatedState(onLiveDragEnd)
                            val curOnCancel by rememberUpdatedState(onLiveDragCancel)
                            Box(
                                modifier = Modifier
                                    .onGloballyPositioned { coords ->
                                        val b = coords.boundsInRoot()
                                        drawerAnchors[entry.key.stableId] = AnchorRect(b.left, b.top, b.right, b.bottom)
                                    }
                                    .pointerInput(entry.key.stableId) {
                                        detectTapGestures(
                                            onTap = {
                                                stateHolder.launchApp(
                                                    curEntry,
                                                    drawerAnchors[curEntry.key.stableId],
                                                    hostView,
                                                )
                                            },
                                        )
                                    }
                                    .pointerInput(entry.key.stableId) {
                                        var totalDrag = Offset.Zero
                                        var dragStarted = false
                                        var startRootOffset = Offset.Zero
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = { startLocal ->
                                                totalDrag = Offset.Zero
                                                dragStarted = false
                                                val anchor = drawerAnchors[curEntry.key.stableId]
                                                startRootOffset = if (anchor != null) {
                                                    Offset(anchor.left + startLocal.x, anchor.top + startLocal.y)
                                                } else {
                                                    startLocal
                                                }
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            },
                                            onDrag = { change, dragAmount ->
                                                totalDrag += dragAmount
                                                val rootPt = startRootOffset + totalDrag
                                                if (!dragStarted && shouldStartDrawerDrag(totalDrag.getDistance(), drawerDragSlopPx)) {
                                                    dragStarted = true
                                                    change.consume()
                                                    curOnStart(curEntry, rootPt)
                                                } else if (dragStarted) {
                                                    change.consume()
                                                    curOnMove(rootPt)
                                                }
                                            },
                                            onDragEnd = {
                                                if (!dragStarted) {
                                                    stateHolder.openContextMenu(
                                                        ContextMenuTarget.AppFromDrawer(
                                                            curEntry,
                                                            drawerAnchors[curEntry.key.stableId],
                                                        ),
                                                    )
                                                } else {
                                                    curOnEnd()
                                                }
                                                dragStarted = false
                                                totalDrag = Offset.Zero
                                            },
                                            onDragCancel = {
                                                if (dragStarted) {
                                                    curOnCancel()
                                                }
                                                dragStarted = false
                                                totalDrag = Offset.Zero
                                            },
                                        )
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                AppIconTile(
                                    entry = entry,
                                    iconCache = iconCache,
                                    appsManager = appsManager,
                                    iconSize = densitySpec.drawerIconSizeDp.dp,
                                    showLabel = showLabels,
                                    labelSizeSp = labelSizeSp,
                                    onWallpaper = false,
                                    interactive = false,
                                    hasNotificationDot = showDots && entry.key.packageName in activeNotifPackages,
                                    onClick = {},
                                    onLongClick = {},
                                )
                            }
                        }
                    }
                }

                if (!isSearching) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .width(26.dp)
                            .padding(vertical = 12.dp)
                            .onSizeChanged { railHeightPx = it.height }
                            .pointerInput(letterIndexMap) {
                                detectVerticalDragGestures(
                                    onDragStart = { start -> jumpToOffsetY(start.y) },
                                    onVerticalDrag = { change, _ ->
                                        change.consume()
                                        jumpToOffsetY(change.position.y)
                                    },
                                    onDragEnd = { activeLetter = null },
                                    onDragCancel = { activeLetter = null },
                                )
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        for (ch in TURKISH_RAIL) {
                            val hasLetter = ch in letterIndexMap
                            Text(
                                text = ch.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = when {
                                    activeLetter == ch -> MaterialTheme.colorScheme.primary
                                    hasLetter -> onSurface.copy(alpha = 0.72f)
                                    else -> onSurface.copy(alpha = 0.2f)
                                },
                            )
                        }
                    }

                    val currentBubble = activeLetter
                    if (currentBubble != null) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            shadowElevation = 6.dp,
                            modifier = Modifier.align(Alignment.Center).size(68.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = currentBubble.toString(),
                                    style = MaterialTheme.typography.headlineMedium,
                                )
                            }
                        }
                    }
                }
            }

            if (uiState.privateSpace.available && !isSearching) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(
                                if (uiState.privateSpace.isLocked) R.string.private_space_locked else R.string.private_space_unlocked,
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        TextButton(onClick = stateHolder::togglePrivateSpaceLock) {
                            Text(
                                stringResource(
                                    if (uiState.privateSpace.isLocked) R.string.private_space_unlock_btn else R.string.private_space_lock_btn,
                                ),
                            )
                        }
                    }
                }
            }
            if (bottomAligned) {
                if (!isSearching) TagsAndSuggestionsBar()
                SearchAndControlsRow()
            }
        }
    }

    if (newTagDialogOpen) {
        val tagNameState = rememberTextFieldState()
        var pickedColor by remember { mutableIntStateOf(TAG_SWATCH_COLORS[0]) }
        AlertDialog(
            onDismissRequest = { newTagDialogOpen = false },
            title = { Text(stringResource(R.string.drawer_tag_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        state = tagNameState,
                        lineLimits = TextFieldLineLimits.SingleLine,
                        placeholder = { Text(stringResource(R.string.drawer_tag_name_hint)) },
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TAG_SWATCH_COLORS.forEach { color ->
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(color))
                                    .border(
                                        width = if (pickedColor == color) 2.5.dp else 1.dp,
                                        color = if (pickedColor == color) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                        shape = CircleShape,
                                    )
                                    .clickable { pickedColor = color },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    stateHolder.createDrawerTag(tagNameState.text.toString(), pickedColor)
                    newTagDialogOpen = false
                }) { Text(stringResource(R.string.drawer_tag_accept)) }
            },
            dismissButton = {
                TextButton(onClick = { newTagDialogOpen = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    uiState.tagDialogApp?.let { targetApp ->
        val assigned = uiState.appTagAssignments[targetApp.key.stableId] ?: emptySet()
        AlertDialog(
            onDismissRequest = stateHolder::dismissAppTagDialog,
            title = { Text("${stringResource(R.string.drawer_tag_assign_title)} — ${targetApp.displayLabel}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (uiState.drawerTags.isEmpty()) {
                        TextButton(onClick = {
                            stateHolder.dismissAppTagDialog()
                            newTagDialogOpen = true
                        }) { Text(stringResource(R.string.drawer_tag_new)) }
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxWidth()) {
                            lazyListItems(uiState.drawerTags, key = { it.id }) { tag ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { stateHolder.toggleAppTag(targetApp, tag.id) }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(
                                        checked = tag.id in assigned,
                                        onCheckedChange = { stateHolder.toggleAppTag(targetApp, tag.id) },
                                    )
                                    Box(
                                        modifier = Modifier
                                            .padding(end = 8.dp)
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(Color(tag.colorArgb)),
                                    )
                                    Text(tag.name, modifier = Modifier.weight(1f))
                                    TextButton(onClick = { stateHolder.deleteDrawerTag(tag.id) }) {
                                        Text(stringResource(R.string.drawer_tag_delete), color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = stateHolder::dismissAppTagDialog) {
                    Text(stringResource(R.string.dismiss))
                }
            },
        )
    }
}
