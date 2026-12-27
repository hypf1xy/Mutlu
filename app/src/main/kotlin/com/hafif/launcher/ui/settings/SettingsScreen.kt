package com.hafif.launcher.ui.settings

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import com.hafif.launcher.platform.NotificationBadgeMode
import androidx.window.core.layout.WindowSizeClass
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import com.hafif.launcher.R
import com.hafif.launcher.bridge.IconShape
import com.hafif.launcher.bridge.SettingsRouteId
import com.hafif.launcher.bridge.SettingsSearchHit
import com.hafif.launcher.bridge.SettingsSearchResponse
import com.hafif.launcher.bridge.ThemeMode
import com.hafif.launcher.cache.buildIconShapePath
import com.hafif.launcher.platform.AccentPalette
import com.hafif.launcher.platform.CrashRecorder
import com.hafif.launcher.platform.DockStyle
import com.hafif.launcher.platform.GestureAction
import com.hafif.launcher.platform.PageTransitionEffect
import com.hafif.launcher.platform.ThemedIconColor
import com.hafif.launcher.ui.LauncherStateHolder
import com.hafif.launcher.ui.LauncherUiState
import com.hafif.launcher.ui.components.LauncherIcons
import com.hafif.launcher.ui.theme.accentSwatchColor
import com.hafif.launcher.ui.theme.themedIconSwatchColor
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

private sealed interface SettingsRoute {
    data object Home : SettingsRoute
    data object HomeScreen : SettingsRoute
    data object Wallpaper : SettingsRoute
    data object Drawer : SettingsRoute
    data object Icons : SettingsRoute
    data object Search : SettingsRoute
    data object Gestures : SettingsRoute
    data object Backup : SettingsRoute
    data object About : SettingsRoute
}

private fun SettingsRouteId.toRoute(): SettingsRoute = when (this) {
    SettingsRouteId.HomeScreen -> SettingsRoute.HomeScreen
    SettingsRouteId.Wallpaper -> SettingsRoute.Wallpaper
    SettingsRouteId.Drawer -> SettingsRoute.Drawer
    SettingsRouteId.Icons -> SettingsRoute.Icons
    SettingsRouteId.Search -> SettingsRoute.Search
    SettingsRouteId.Gestures -> SettingsRoute.Gestures
    SettingsRouteId.Backup -> SettingsRoute.Backup
    SettingsRouteId.About -> SettingsRoute.About
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    uiState: LauncherUiState,
    stateHolder: LauncherStateHolder,
    onClose: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
) {
    val launcherState = uiState.state ?: return
    val settings = launcherState.settings
    val grid = launcherState.grid
    val backStack = remember { mutableStateListOf<SettingsRoute>(SettingsRoute.Home) }
    val searchState = rememberTextFieldState("")
    var searchResponse by remember { mutableStateOf(SettingsSearchResponse(emptyList(), emptyList())) }
    var highlightedId by remember { mutableStateOf<String?>(null) }
    var highlightNonce by remember { mutableIntStateOf(0) }

    val popBack: () -> Unit = {
        if (backStack.size > 1) {
            backStack.removeAt(backStack.lastIndex)
        } else {
            onClose()
        }
    }

    LaunchedEffect(uiState.settingsInitialRoute) {
        val initial = uiState.settingsInitialRoute ?: return@LaunchedEffect
        val target = initial.toRoute()
        if (backStack.lastOrNull() != target) {
            backStack.add(target)
        }
        stateHolder.consumeSettingsInitialRoute()
    }

    LaunchedEffect(searchState) {
        snapshotFlow { searchState.text.toString() }
            .collectLatest { raw ->
                val trimmed = raw.trim()
                searchResponse = if (trimmed.isEmpty()) {
                    SettingsSearchResponse(emptyList(), emptyList())
                } else {
                    stateHolder.searchSettings(trimmed, limit = 20)
                }
            }
    }

    LaunchedEffect(highlightNonce) {
        if (highlightNonce > 0 && highlightedId != null) {
            delay(1900L)
            highlightedId = null
        }
    }

    val openSearchHit: (SettingsSearchHit) -> Unit = { hit ->
        highlightedId = hit.id
        highlightNonce += 1
        val target = hit.route.toRoute()
        if (backStack.lastOrNull() != target) {
            backStack.add(target)
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxSize(),
    ) {
        val windowSizeClass = currentWindowAdaptiveInfoV2().windowSizeClass
        val isWidePane = windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND) &&
            windowSizeClass.isHeightAtLeastBreakpoint(WindowSizeClass.HEIGHT_DP_MEDIUM_LOWER_BOUND)
        Row(modifier = Modifier.fillMaxSize()) {
            if (isWidePane) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.width(232.dp).fillMaxHeight(),
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.settings_title),
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                        listOf(
                            SettingsRoute.HomeScreen to R.string.settings_home,
                            SettingsRoute.Drawer to R.string.settings_drawer,
                            SettingsRoute.Icons to R.string.settings_icons,
                            SettingsRoute.Search to R.string.settings_search,
                            SettingsRoute.Gestures to R.string.settings_gestures,
                            SettingsRoute.Wallpaper to R.string.settings_wallpaper,
                            SettingsRoute.Backup to R.string.settings_backup,
                            SettingsRoute.About to R.string.settings_about,
                        ).forEach { (route, labelRes) ->
                            val selected = backStack.lastOrNull() == route
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    if (backStack.lastOrNull() != route) {
                                        while (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
                                        backStack.add(route)
                                    }
                                },
                                label = { Text(stringResource(labelRes), maxLines = 1) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
        NavDisplay(
            backStack = backStack,
            onBack = popBack,
            transitionSpec = {
                slideInHorizontally(animationSpec = tween(220)) { it } togetherWith
                    slideOutHorizontally(animationSpec = tween(220)) { -it / 3 }
            },
            popTransitionSpec = {
                slideInHorizontally(animationSpec = tween(200)) { -it / 3 } togetherWith
                    slideOutHorizontally(animationSpec = tween(200)) { it }
            },
            predictivePopTransitionSpec = {
                slideInHorizontally(animationSpec = tween(200)) { -it / 3 } togetherWith
                    slideOutHorizontally(animationSpec = tween(200)) { it }
            },
            entryProvider = entryProvider {
                entry<SettingsRoute.Home> {
                    val queryActive = searchState.text.toString().isNotBlank()
                    SettingsPageScaffold(title = stringResource(R.string.settings_title), onBack = popBack) {
                        OutlinedTextField(
                            state = searchState,
                            modifier = Modifier.fillMaxWidth(),
                            lineLimits = TextFieldLineLimits.SingleLine,
                            shape = RoundedCornerShape(24.dp),
                            placeholder = { Text(stringResource(R.string.settings_search_hint)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = LauncherIcons.Search,
                                    contentDescription = stringResource(R.string.search_button),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            },
                            trailingIcon = {
                                if (queryActive) {
                                    IconButton(onClick = { searchState.clearText() }) {
                                        Icon(
                                            imageVector = LauncherIcons.Close,
                                            contentDescription = stringResource(R.string.settings_search_clear),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            },
                        )

                        if (queryActive) {
                            if (searchResponse.hits.isEmpty()) {
                                SettingsGroupCard {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = stringResource(R.string.settings_search_empty),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f),
                                        )
                                        TextButton(onClick = { searchState.clearText() }) {
                                            Text(stringResource(R.string.settings_search_clear))
                                        }
                                    }
                                }
                            } else {
                                searchResponse.hits.forEach { hit ->
                                    SettingsSearchHitRow(
                                        hit = hit,
                                        onClick = { openSearchHit(hit) },
                                    )
                                }
                            }

                            if (searchResponse.related.isNotEmpty()) {
                                Text(
                                    text = stringResource(R.string.settings_search_related_label),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(start = 6.dp, top = 6.dp),
                                )
                                searchResponse.related.forEach { rel ->
                                    SettingsSearchHitRow(
                                        hit = rel,
                                        isRelated = true,
                                        onClick = { openSearchHit(rel) },
                                    )
                                }
                            }
                        } else {
                            // M3 Expressive segmentli gruplar (dış 24dp / iç 6dp / 2.5dp boşluk)
                            Column(verticalArrangement = Arrangement.spacedBy(2.5.dp)) {
                                SettingsCategoryRow(
                                    icon = LauncherIcons.Home,
                                    badgeBg = MaterialTheme.colorScheme.primaryContainer,
                                    badgeFg = MaterialTheme.colorScheme.onPrimaryContainer,
                                    title = stringResource(R.string.settings_home),
                                    subtitle = stringResource(R.string.settings_home_sub),
                                    shape = expressiveGroupShape(0, 4),
                                    onClick = { backStack.add(SettingsRoute.HomeScreen) },
                                )
                                SettingsCategoryRow(
                                    icon = LauncherIcons.Wallpaper,
                                    badgeBg = MaterialTheme.colorScheme.tertiaryContainer,
                                    badgeFg = MaterialTheme.colorScheme.onTertiaryContainer,
                                    title = stringResource(R.string.settings_wallpaper),
                                    subtitle = stringResource(R.string.settings_wallpaper_sub),
                                    shape = expressiveGroupShape(1, 4),
                                    onClick = { backStack.add(SettingsRoute.Wallpaper) },
                                )
                                SettingsCategoryRow(
                                    icon = LauncherIcons.Palette,
                                    badgeBg = MaterialTheme.colorScheme.secondaryContainer,
                                    badgeFg = MaterialTheme.colorScheme.onSecondaryContainer,
                                    title = stringResource(R.string.settings_drawer),
                                    subtitle = stringResource(R.string.settings_drawer_sub),
                                    shape = expressiveGroupShape(2, 4),
                                    onClick = { backStack.add(SettingsRoute.Drawer) },
                                )
                                SettingsCategoryRow(
                                    icon = LauncherIcons.Shapes,
                                    badgeBg = MaterialTheme.colorScheme.tertiaryContainer,
                                    badgeFg = MaterialTheme.colorScheme.onTertiaryContainer,
                                    title = stringResource(R.string.settings_icons),
                                    subtitle = stringResource(R.string.settings_icons_sub),
                                    shape = expressiveGroupShape(3, 4),
                                    onClick = { backStack.add(SettingsRoute.Icons) },
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.5.dp)) {
                                SettingsCategoryRow(
                                    icon = LauncherIcons.Search,
                                    badgeBg = MaterialTheme.colorScheme.primaryContainer,
                                    badgeFg = MaterialTheme.colorScheme.onPrimaryContainer,
                                    title = stringResource(R.string.settings_search),
                                    subtitle = stringResource(R.string.settings_search_sub),
                                    shape = expressiveGroupShape(0, 2),
                                    onClick = { backStack.add(SettingsRoute.Search) },
                                )
                                SettingsCategoryRow(
                                    icon = LauncherIcons.Gesture,
                                    badgeBg = MaterialTheme.colorScheme.secondaryContainer,
                                    badgeFg = MaterialTheme.colorScheme.onSecondaryContainer,
                                    title = stringResource(R.string.settings_gestures),
                                    subtitle = stringResource(R.string.settings_gestures_sub),
                                    shape = expressiveGroupShape(1, 2),
                                    onClick = { backStack.add(SettingsRoute.Gestures) },
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.5.dp)) {
                                SettingsCategoryRow(
                                    icon = LauncherIcons.SwapPos,
                                    badgeBg = MaterialTheme.colorScheme.tertiaryContainer,
                                    badgeFg = MaterialTheme.colorScheme.onTertiaryContainer,
                                    title = stringResource(R.string.settings_backup),
                                    subtitle = stringResource(R.string.settings_backup_sub),
                                    shape = expressiveGroupShape(0, 2),
                                    onClick = { backStack.add(SettingsRoute.Backup) },
                                )
                                SettingsCategoryRow(
                                    icon = LauncherIcons.Info,
                                    badgeBg = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    badgeFg = MaterialTheme.colorScheme.onSurfaceVariant,
                                    title = stringResource(R.string.settings_about),
                                    subtitle = stringResource(R.string.settings_about_sub),
                                    shape = expressiveGroupShape(1, 2),
                                    onClick = { backStack.add(SettingsRoute.About) },
                                )
                            }
                        }
                    }
                }

                entry<SettingsRoute.HomeScreen> {
                    val pageCount = maxOf(
                        launcherState.pageCount.toInt(),
                        (launcherState.homeItems.maxOfOrNull { it.pos.page.toInt() } ?: 0) + 1,
                    ).coerceAtLeast(1)
                    val defaultPage = launcherState.defaultPage.toInt().coerceIn(0, pageCount - 1)
                    val occupiedPages = launcherState.homeItems.map { it.pos.page.toInt() }.toSet()
                    val emptyPages = (0 until pageCount).filter { it !in occupiedPages }

                    SettingsPageScaffold(stringResource(R.string.settings_home), popBack) {
                        SettingsGroupCard {
                            HighlightableTarget("home.columns", highlightedId, highlightNonce) {
                                SliderPref(
                                    labelFor = { stringResource(R.string.pref_columns, it) },
                                    value = grid.columns.toFloat(),
                                    range = 3f..6f,
                                    steps = 2,
                                    onCommitted = { v ->
                                        stateHolder.resizeGrid(v.roundToInt(), grid.rows.toInt(), grid.dockSlots.toInt())
                                    },
                                )
                            }
                            HighlightableTarget("home.rows", highlightedId, highlightNonce) {
                                SliderPref(
                                    labelFor = { stringResource(R.string.pref_rows, it) },
                                    value = grid.rows.toFloat(),
                                    range = 4f..7f,
                                    steps = 2,
                                    onCommitted = { v ->
                                        stateHolder.resizeGrid(grid.columns.toInt(), v.roundToInt(), grid.dockSlots.toInt())
                                    },
                                )
                            }
                            HighlightableTarget("home.dock_slots", highlightedId, highlightNonce) {
                                SliderPref(
                                    labelFor = { stringResource(R.string.pref_dock_slots, it) },
                                    value = grid.dockSlots.toFloat(),
                                    range = 3f..5f,
                                    steps = 1,
                                    onCommitted = { v ->
                                        stateHolder.resizeGrid(grid.columns.toInt(), grid.rows.toInt(), v.roundToInt())
                                    },
                                )
                            }
                            HighlightableTarget("home.dock_rows", highlightedId, highlightNonce) {
                                Column {
                                    Text(
                                        text = stringResource(R.string.pref_dock_rows),
                                        style = MaterialTheme.typography.titleSmall,
                                        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                                    )
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(1, 2).forEach { rows ->
                                            FilterChip(
                                                selected = launcherState.dockRows.toInt() == rows,
                                                onClick = { stateHolder.setDockRows(rows) },
                                                label = { Text(rows.toString()) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        SettingsGroupCard {
                            HighlightableTarget("home.pages", highlightedId, highlightNonce) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = stringResource(R.string.pref_pages_section),
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    Text(
                                        text = stringResource(R.string.pref_pages_count, pageCount),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = stringResource(R.string.pref_default_page),
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.padding(top = 4.dp),
                                    )
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        for (p in 0 until pageCount) {
                                            FilterChip(
                                                selected = defaultPage == p,
                                                onClick = { stateHolder.setDefaultPage(p) },
                                                label = { Text(stringResource(R.string.pref_page_number, p + 1)) },
                                            )
                                        }
                                    }
                                    OutlinedButton(onClick = stateHolder::addEmptyPage) {
                                        Text(stringResource(R.string.pref_add_empty_page))
                                    }
                                    if (pageCount > 1 && emptyPages.isNotEmpty()) {
                                        Text(
                                            text = stringResource(R.string.pref_delete_empty_page),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(top = 4.dp),
                                        )
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            emptyPages.forEach { p ->
                                                FilterChip(
                                                    selected = false,
                                                    onClick = { stateHolder.deleteEmptyPage(p) },
                                                    label = { Text("${p + 1} ×") },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            HighlightableTarget("home.folders", highlightedId, highlightNonce) {
                                Column(
                                    modifier = Modifier.padding(vertical = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_folders_title),
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    Text(
                                        text = stringResource(R.string.settings_folders_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    HighlightableTarget("home.folder_defaults", highlightedId, highlightNonce) {
                                        FolderSettingsSection(settings = settings, stateHolder = stateHolder)
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                    HighlightableTarget("home.layout_lock", highlightedId, highlightNonce) {
                                        SwitchPref(
                                            label = stringResource(R.string.pref_layout_lock),
                                            checked = settings.layoutLocked,
                                            onCheckedChange = stateHolder::setLayoutLocked,
                                        )
                                    }
                                }
                            }
                        }
                        SettingsGroupCard {
                            HighlightableTarget("home.page_transition", highlightedId, highlightNonce) {
                                Column {
                                    Text(
                                        text = stringResource(R.string.pref_page_transition),
                                        style = MaterialTheme.typography.titleSmall,
                                        modifier = Modifier.padding(bottom = 4.dp),
                                    )
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(
                                            PageTransitionEffect.Standard to R.string.transition_standard,
                                            PageTransitionEffect.Depth to R.string.transition_depth,
                                            PageTransitionEffect.Scale to R.string.transition_scale,
                                        ).forEach { (effect, resId) ->
                                            FilterChip(
                                                selected = uiState.pageTransitionEffect == effect,
                                                onClick = { stateHolder.setPageTransition(effect) },
                                                label = { Text(stringResource(resId)) },
                                            )
                                        }
                                    }
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            HighlightableTarget("home.dock_style", highlightedId, highlightNonce) {
                                Column {
                                    Text(
                                        text = stringResource(R.string.pref_dock_style),
                                        style = MaterialTheme.typography.titleSmall,
                                        modifier = Modifier.padding(top = 4.dp, bottom = 4.dp),
                                    )
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(
                                            DockStyle.Glass to R.string.dock_glass,
                                            DockStyle.Dark to R.string.dock_dark,
                                            DockStyle.Hidden to R.string.dock_hidden,
                                        ).forEach { (style, resId) ->
                                            FilterChip(
                                                selected = uiState.dockStyle == style,
                                                onClick = { stateHolder.setDockStyle(style) },
                                                label = { Text(stringResource(resId)) },
                                            )
                                        }
                                    }
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            HighlightableTarget("home.wallpaper_dim", highlightedId, highlightNonce) {
                                SliderPref(
                                    labelFor = { stringResource(R.string.pref_wallpaper_dim, it) },
                                    value = uiState.wallpaperDimPercent.toFloat(),
                                    range = 0f..60f,
                                    steps = 11,
                                    onCommitted = { v -> stateHolder.setWallpaperDimPercent(v.roundToInt()) },
                                )
                            }
                        }
                        SettingsGroupCard {
                            HighlightableTarget("home.labels", highlightedId, highlightNonce) {
                                SwitchPref(
                                    label = stringResource(R.string.pref_home_labels),
                                    checked = settings.showHomeLabels,
                                    onCheckedChange = { c -> stateHolder.updateSettings { it.copy(showHomeLabels = c) } },
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            HighlightableTarget("home.at_a_glance", highlightedId, highlightNonce) {
                                SwitchPref(
                                    label = stringResource(R.string.pref_at_a_glance),
                                    checked = uiState.showAtAGlance,
                                    onCheckedChange = stateHolder::setShowAtAGlance,
                                )
                            }
                        }
                    }
                }

                entry<SettingsRoute.Wallpaper> {
                    SettingsPageScaffold(stringResource(R.string.settings_wallpaper), popBack) {
                        WallpaperSettingsContent(
                            uiState = uiState,
                            stateHolder = stateHolder,
                            highlightedId = highlightedId,
                            highlightNonce = highlightNonce,
                        )
                    }
                }

                entry<SettingsRoute.Drawer> {
                    val dynamicActive = settings.useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                    SettingsPageScaffold(stringResource(R.string.settings_drawer), popBack) {
                        SettingsGroupCard {
                            HighlightableTarget("drawer.labels", highlightedId, highlightNonce) {
                                SwitchPref(
                                    label = stringResource(R.string.pref_drawer_labels),
                                    checked = settings.showDrawerLabels,
                                    onCheckedChange = { c -> stateHolder.updateSettings { it.copy(showDrawerLabels = c) } },
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            HighlightableTarget("drawer.suggested", highlightedId, highlightNonce) {
                                SwitchPref(
                                    label = stringResource(R.string.pref_drawer_suggested),
                                    checked = uiState.showDrawerSuggested,
                                    onCheckedChange = stateHolder::setShowDrawerSuggested,
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            HighlightableTarget("drawer.recent", highlightedId, highlightNonce) {
                                SwitchPref(
                                    label = stringResource(R.string.pref_drawer_recent),
                                    checked = uiState.showDrawerRecent,
                                    onCheckedChange = stateHolder::setShowDrawerRecent,
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            HighlightableTarget("drawer.bottom_aligned", highlightedId, highlightNonce) {
                                SwitchPref(
                                    label = stringResource(R.string.pref_drawer_bottom_aligned),
                                    checked = uiState.drawerBottomAligned,
                                    onCheckedChange = stateHolder::setDrawerBottomAligned,
                                )
                            }
                            HighlightableTarget("drawer.columns", highlightedId, highlightNonce) {
                                Column {
                                    Text(
                                        text = stringResource(R.string.pref_drawer_columns),
                                        style = MaterialTheme.typography.titleSmall,
                                        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                                    )
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(0, 3, 4, 5, 6).forEach { cols ->
                                            FilterChip(
                                                selected = uiState.drawerColumns == cols,
                                                onClick = { stateHolder.setDrawerColumns(cols) },
                                                label = {
                                                    Text(
                                                        if (cols == 0) stringResource(R.string.cols_auto) else cols.toString(),
                                                    )
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            HighlightableTarget("drawer.row_spacing", highlightedId, highlightNonce) {
                                SliderPref(
                                    labelFor = { stringResource(R.string.pref_drawer_row_spacing, it) },
                                    value = uiState.drawerRowSpacingDp.toFloat(),
                                    range = 8f..28f,
                                    steps = 9,
                                    onCommitted = { v -> stateHolder.setDrawerRowSpacingDp(v.roundToInt()) },
                                )
                            }
                            HighlightableTarget("drawer.label_size", highlightedId, highlightNonce) {
                                SliderPref(
                                    labelFor = { stringResource(R.string.pref_drawer_label_size, it) },
                                    value = uiState.drawerLabelSizeSp.toFloat(),
                                    range = 10f..15f,
                                    steps = 4,
                                    onCommitted = { v -> stateHolder.setDrawerLabelSizeSp(v.roundToInt()) },
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            HighlightableTarget("drawer.notification_dots", highlightedId, highlightNonce) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = stringResource(R.string.badge_mode_label),
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf(
                                            NotificationBadgeMode.Off to R.string.badge_mode_off,
                                            NotificationBadgeMode.Dot to R.string.badge_mode_dot,
                                            NotificationBadgeMode.Count to R.string.badge_mode_count,
                                        ).forEach { (mode, lbl) ->
                                            FilterChip(
                                                selected = uiState.notificationBadgeMode == mode,
                                                onClick = { stateHolder.setNotificationBadgeMode(mode) },
                                                label = { Text(stringResource(lbl)) },
                                            )
                                        }
                                    }
                                    Text(
                                        text = stringResource(
                                            if (uiState.notificationAccessGranted) {
                                                R.string.pref_notif_status_on
                                            } else {
                                                R.string.pref_notif_status_off
                                            },
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    OutlinedButton(onClick = stateHolder::openNotificationListenerSettings) {
                                        Text(stringResource(R.string.pref_open_notif_settings))
                                    }
                                }
                            }
                        }
                        SettingsGroupCard {
                            HighlightableTarget("drawer.theme_mode", highlightedId, highlightNonce) {
                                Column {
                                    Text(
                                        text = stringResource(R.string.pref_theme_mode),
                                        style = MaterialTheme.typography.titleSmall,
                                        modifier = Modifier.padding(bottom = 6.dp),
                                    )
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(
                                            ThemeMode.System to R.string.theme_system,
                                            ThemeMode.Light to R.string.theme_light,
                                            ThemeMode.Dark to R.string.theme_dark,
                                            ThemeMode.Amoled to R.string.theme_amoled,
                                        ).forEach { (mode, resId) ->
                                            FilterChip(
                                                selected = settings.themeMode == mode,
                                                onClick = { stateHolder.updateSettings { it.copy(themeMode = mode) } },
                                                label = { Text(stringResource(resId)) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        SettingsGroupCard {
                            HighlightableTarget("drawer.dynamic_color", highlightedId, highlightNonce) {
                                SwitchPref(
                                    label = stringResource(R.string.pref_dynamic_color),
                                    checked = settings.useDynamicColor,
                                    onCheckedChange = { c -> stateHolder.updateSettings { it.copy(useDynamicColor = c) } },
                                )
                            }
                            HighlightableTarget("drawer.accent_palette", highlightedId, highlightNonce) {
                                Column {
                                    Text(
                                        text = stringResource(R.string.pref_accent_palette),
                                        style = MaterialTheme.typography.titleSmall,
                                        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                                    )
                                    Text(
                                        text = stringResource(R.string.pref_accent_palette_note),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(bottom = 6.dp),
                                    )
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(
                                            AccentPalette.Blue to R.string.accent_blue,
                                            AccentPalette.Teal to R.string.accent_teal,
                                            AccentPalette.Emerald to R.string.accent_emerald,
                                            AccentPalette.Amber to R.string.accent_amber,
                                            AccentPalette.Rose to R.string.accent_rose,
                                            AccentPalette.Violet to R.string.accent_violet,
                                            AccentPalette.Slate to R.string.accent_slate,
                                        ).forEach { (palette, resId) ->
                                            FilterChip(
                                                enabled = !dynamicActive,
                                                selected = uiState.accentPalette == palette,
                                                onClick = { stateHolder.setAccentPalette(palette) },
                                                leadingIcon = {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(14.dp)
                                                            .clip(CircleShape)
                                                            .background(accentSwatchColor(palette)),
                                                    )
                                                },
                                                label = { Text(stringResource(resId)) },
                                            )
                                        }
                                    }
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            HighlightableTarget("drawer.blur", highlightedId, highlightNonce) {
                                Column {
                                    SwitchPref(
                                        label = stringResource(R.string.pref_blur),
                                        checked = settings.blurEnabled,
                                        onCheckedChange = { c -> stateHolder.updateSettings { it.copy(blurEnabled = c) } },
                                    )
                                    Text(
                                        text = stringResource(R.string.pref_blur_note),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }

                entry<SettingsRoute.Icons> {
                    SettingsPageScaffold(stringResource(R.string.settings_icons), popBack) {
                        SettingsGroupCard {
                            HighlightableTarget("icons.shape", highlightedId, highlightNonce) {
                                Column {
                                    Text(
                                        text = stringResource(R.string.pref_icon_shape),
                                        style = MaterialTheme.typography.titleSmall,
                                        modifier = Modifier.padding(bottom = 6.dp),
                                    )
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(
                                            IconShape.System to R.string.shape_system,
                                            IconShape.Circle to R.string.shape_circle,
                                            IconShape.Squircle to R.string.shape_squircle,
                                            IconShape.RoundedSquare to R.string.shape_rounded,
                                            IconShape.Teardrop to R.string.shape_teardrop,
                                            IconShape.Hexagon to R.string.shape_hexagon,
                                            IconShape.Cookie to R.string.shape_cookie,
                                            IconShape.Flower to R.string.shape_flower,
                                            IconShape.Shield to R.string.shape_shield,
                                            IconShape.PillSquare to R.string.shape_pill_square,
                                        ).forEach { (shape, resId) ->
                                            val selected = settings.iconShape == shape
                                            FilterChip(
                                                selected = selected,
                                                onClick = { stateHolder.updateSettings { it.copy(iconShape = shape) } },
                                                leadingIcon = {
                                                    IconShapeSwatch(
                                                        shape = shape,
                                                        color = if (selected) {
                                                            MaterialTheme.colorScheme.primary
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurfaceVariant
                                                        },
                                                        size = 16.dp,
                                                    )
                                                },
                                                label = { Text(stringResource(resId)) },
                                            )
                                        }
                                    }
                                }
                            }
                            HighlightableTarget("icons.size", highlightedId, highlightNonce) {
                                SliderPref(
                                    labelFor = { stringResource(R.string.pref_icon_size, it) },
                                    value = settings.iconScalePercent.toFloat(),
                                    range = 75f..125f,
                                    steps = 9,
                                    onCommitted = { v ->
                                        stateHolder.updateSettings { it.copy(iconScalePercent = v.roundToInt().toUByte()) }
                                    },
                                )
                            }
                        }
                        SettingsGroupCard {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(R.string.pref_themed_preview),
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Box(
                                    modifier = Modifier.size(48.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    IconShapeSwatch(
                                        shape = settings.iconShape,
                                        color = Color(uiState.themedBgColor),
                                        size = 44.dp,
                                    )
                                    Icon(
                                        imageVector = LauncherIcons.Home,
                                        contentDescription = null,
                                        tint = Color(uiState.themedFgColor),
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }
                            HighlightableTarget("icons.themed", highlightedId, highlightNonce) {
                                SwitchPref(
                                    label = stringResource(R.string.pref_themed_icons),
                                    checked = settings.themedIcons,
                                    onCheckedChange = { c -> stateHolder.updateSettings { it.copy(themedIcons = c) } },
                                )
                            }
                            HighlightableTarget("icons.themed_over_pack", highlightedId, highlightNonce) {
                                SwitchPref(
                                    label = stringResource(R.string.pref_themed_over_pack),
                                    checked = uiState.themedOverPack,
                                    onCheckedChange = stateHolder::setThemedOverPack,
                                )
                            }
                            HighlightableTarget("icons.themed_color", highlightedId, highlightNonce) {
                                Column {
                                    Text(
                                        text = stringResource(R.string.pref_themed_color),
                                        style = MaterialTheme.typography.titleSmall,
                                        modifier = Modifier.padding(top = 6.dp, bottom = 4.dp),
                                    )
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(
                                            ThemedIconColor.Auto to R.string.themed_color_auto,
                                            ThemedIconColor.Blue to R.string.accent_blue,
                                            ThemedIconColor.Emerald to R.string.accent_emerald,
                                            ThemedIconColor.Amber to R.string.accent_amber,
                                            ThemedIconColor.Rose to R.string.accent_rose,
                                            ThemedIconColor.Violet to R.string.accent_violet,
                                            ThemedIconColor.Mono to R.string.themed_color_mono,
                                        ).forEach { (choice, resId) ->
                                            val selected = uiState.themedIconColor == choice
                                            FilterChip(
                                                selected = selected,
                                                onClick = { stateHolder.setThemedIconColor(choice) },
                                                leadingIcon = {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(14.dp)
                                                            .clip(CircleShape)
                                                            .background(themedIconSwatchColor(choice, uiState.accentPalette))
                                                            .then(
                                                                if (selected) {
                                                                    Modifier.border(1.5.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                                                } else {
                                                                    Modifier
                                                                },
                                                            ),
                                                    )
                                                },
                                                label = { Text(stringResource(resId)) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        SettingsGroupCard {
                            HighlightableTarget("icons.pack", highlightedId, highlightNonce) {
                                Column {
                                    Text(
                                        text = stringResource(R.string.pref_icon_pack),
                                        style = MaterialTheme.typography.titleSmall,
                                        modifier = Modifier.padding(bottom = 4.dp),
                                    )
                                    uiState.activeIconPack?.let { pack ->
                                        Text(
                                            text = pluralStringResource(R.plurals.icon_pack_loaded, pack.mappedCount, pack.mappedCount),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(bottom = 4.dp),
                                        )
                                    }
                                    RadioRow(
                                        label = stringResource(R.string.icon_pack_none),
                                        selected = settings.iconPackPackage == null,
                                        onClick = { stateHolder.updateSettings { it.copy(iconPackPackage = null) } },
                                    )
                                    if (uiState.installedIconPacks.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.icon_pack_empty),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(top = 4.dp),
                                        )
                                    } else {
                                        uiState.installedIconPacks.forEach { pack ->
                                            RadioRow(
                                                label = pack.label,
                                                selected = settings.iconPackPackage == pack.packageName,
                                                onClick = {
                                                    stateHolder.updateSettings { it.copy(iconPackPackage = pack.packageName) }
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                entry<SettingsRoute.Search> {
                    SettingsPageScaffold(stringResource(R.string.settings_search), popBack) {
                        SettingsGroupCard {
                            HighlightableTarget("search.show_bar", highlightedId, highlightNonce) {
                                Column {
                                    SwitchPref(
                                        label = stringResource(R.string.pref_show_home_search_bar),
                                        checked = uiState.showHomeSearchBar,
                                        onCheckedChange = stateHolder::setShowHomeSearchBar,
                                    )
                                    Text(
                                        text = stringResource(R.string.pref_show_home_search_hint),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            HighlightableTarget("search.position", highlightedId, highlightNonce) {
                                SwitchPref(
                                    label = stringResource(R.string.pref_search_bottom),
                                    checked = settings.searchBarBottom,
                                    onCheckedChange = { c -> stateHolder.updateSettings { it.copy(searchBarBottom = c) } },
                                )
                            }
                        }
                    }
                }

                entry<SettingsRoute.Gestures> {
                    val drawerReachable = uiState.showHomeSearchBar ||
                        uiState.doubleTapAction == GestureAction.Drawer ||
                        uiState.swipeDownAction == GestureAction.Drawer ||
                        uiState.swipeUpAction == GestureAction.Drawer ||
                        uiState.doubleTapAction == GestureAction.Search ||
                        uiState.swipeDownAction == GestureAction.Search ||
                        uiState.swipeUpAction == GestureAction.Search

                    SettingsPageScaffold(stringResource(R.string.settings_gestures), popBack) {
                        SettingsGroupCard {
                            HighlightableTarget("gestures.double_tap", highlightedId, highlightNonce) {
                                GestureSelectorRow(
                                    title = stringResource(R.string.pref_gesture_double_tap),
                                    selected = uiState.doubleTapAction,
                                    onSelect = stateHolder::setDoubleTapAction,
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            HighlightableTarget("gestures.swipe_down", highlightedId, highlightNonce) {
                                GestureSelectorRow(
                                    title = stringResource(R.string.pref_gesture_swipe_down),
                                    selected = uiState.swipeDownAction,
                                    onSelect = stateHolder::setSwipeDownAction,
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            HighlightableTarget("gestures.swipe_up", highlightedId, highlightNonce) {
                                GestureSelectorRow(
                                    title = stringResource(R.string.pref_gesture_swipe_up),
                                    selected = uiState.swipeUpAction,
                                    onSelect = stateHolder::setSwipeUpAction,
                                )
                            }
                            if (!drawerReachable) {
                                Text(
                                    text = stringResource(R.string.gesture_drawer_unreachable_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(top = 6.dp),
                                )
                            }
                        }
                        SettingsGroupCard {
                            HighlightableTarget("gestures.accessibility", highlightedId, highlightNonce) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = stringResource(
                                            if (uiState.accessibilityEnabled) {
                                                R.string.pref_accessibility_status_on
                                            } else {
                                                R.string.pref_accessibility_status_off
                                            },
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = 4.dp),
                                    )
                                    OutlinedButton(onClick = stateHolder::openAccessibilitySettings) {
                                        Text(stringResource(R.string.pref_open_accessibility))
                                    }
                                }
                            }
                        }
                    }
                }

                entry<SettingsRoute.Backup> {
                    SettingsPageScaffold(stringResource(R.string.settings_backup), popBack) {
                        SettingsGroupCard {
                            Text(
                                text = stringResource(R.string.backup_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 12.dp),
                            )
                            HighlightableTarget("backup.export", highlightedId, highlightNonce) {
                                Button(
                                    onClick = onExportBackup,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(stringResource(R.string.backup_export))
                                }
                            }
                            HighlightableTarget("backup.import", highlightedId, highlightNonce) {
                                OutlinedButton(
                                    onClick = onImportBackup,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(stringResource(R.string.backup_import))
                                }
                            }
                        }
                    }
                }

                entry<SettingsRoute.About> {
                    val aboutContext = LocalContext.current
                    var crashText by remember { mutableStateOf(CrashRecorder.read(aboutContext)) }
                    SettingsPageScaffold(stringResource(R.string.settings_about), popBack) {
                        SettingsGroupCard {
                            HighlightableTarget("about.info", highlightedId, highlightNonce) {
                                Column {
                                    Text(
                                        text = stringResource(R.string.about_version),
                                        style = MaterialTheme.typography.titleMedium,
                                        modifier = Modifier.padding(bottom = 6.dp),
                                    )
                                    Text(
                                        text = stringResource(R.string.about_body),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(bottom = 14.dp),
                                    )
                                }
                            }
                            HighlightableTarget("about.default_home", highlightedId, highlightNonce) {
                                Button(onClick = stateHolder::openHomeSettings) {
                                    Text(stringResource(R.string.about_open_home_settings))
                                }
                            }
                        }
                        if (!crashText.isNullOrBlank()) {
                            SettingsGroupCard {
                                val crashCopiedMsg = stringResource(R.string.crash_log_copied)
                                Text(
                                    text = stringResource(R.string.crash_log_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = {
                                        CrashRecorder.copyToClipboard(aboutContext, crashText.orEmpty())
                                        stateHolder.notifyStatus(crashCopiedMsg)
                                    }) {
                                        Text(stringResource(R.string.crash_log_copy))
                                    }
                                    TextButton(onClick = {
                                        CrashRecorder.clear(aboutContext)
                                        crashText = null
                                    }) {
                                        Text(stringResource(R.string.crash_log_clear))
                                    }
                                }
                                Text(
                                    text = crashText.orEmpty().take(2500),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            },
        )
            }
        }
    }
}

@Composable
private fun SettingsSearchHitRow(
    hit: SettingsSearchHit,
    isRelated: Boolean = false,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (isRelated) {
            MaterialTheme.colorScheme.surfaceContainerLowest
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = hit.title,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ) {
                    Text(
                        text = hit.section,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            Text(
                text = hit.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!hit.matchedReason.isNullOrBlank()) {
                Text(
                    text = stringResource(R.string.settings_search_reason_prefix, hit.matchedReason),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
internal fun HighlightableTarget(
    id: String,
    highlightedId: String?,
    highlightNonce: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val isHighlighted = highlightedId == id
    val animAlpha = remember { Animatable(0f) }

    LaunchedEffect(isHighlighted, highlightNonce) {
        if (isHighlighted) {
            delay(240L)
            try {
                bringIntoViewRequester.bringIntoView()
            } catch (_: IllegalStateException) {
                // Geçiş sırasında kullanıcı geri dönerse sessizce geç.
            }
            animAlpha.snapTo(1f)
            animAlpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 1500),
            )
        } else {
            animAlpha.snapTo(0f)
        }
    }

    val highlightColor = MaterialTheme.colorScheme.primary
    Box(
        modifier = modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoViewRequester)
            .clip(RoundedCornerShape(16.dp))
            .drawBehind {
                val a = animAlpha.value
                if (a > 0.01f) {
                    drawRoundRect(
                        color = highlightColor.copy(alpha = a * 0.22f),
                        cornerRadius = CornerRadius(16.dp.toPx(), 16.dp.toPx()),
                    )
                }
            }
            .then(
                if (isHighlighted) {
                    Modifier.border(
                        width = 1.5.dp,
                        color = highlightColor.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(16.dp),
                    )
                } else {
                    Modifier
                },
            ),
    ) {
        content()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GestureSelectorRow(
    title: String,
    selected: GestureAction,
    onSelect: (GestureAction) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(bottom = 6.dp),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                GestureAction.None to R.string.gesture_none,
                GestureAction.Search to R.string.gesture_search,
                GestureAction.Drawer to R.string.gesture_drawer,
                GestureAction.Notifications to R.string.gesture_notifications,
                GestureAction.LockScreen to R.string.gesture_lock,
                GestureAction.Flashlight to R.string.gesture_flashlight,
            ).forEach { (action, resId) ->
                FilterChip(
                    selected = selected == action,
                    onClick = { onSelect(action) },
                    label = { Text(stringResource(resId)) },
                )
            }
        }
    }
}

@Composable
private fun IconShapeSwatch(
    shape: IconShape,
    color: Color,
    size: Dp,
) {
    val sizePx = with(LocalDensity.current) { size.toPx() }
    val composePath = remember(shape, sizePx) {
        buildIconShapePath(shape, sizePx).asComposePath()
    }
    Canvas(modifier = Modifier.size(size)) {
        drawPath(path = composePath, color = color)
    }
}

@Composable
private fun SettingsPageScaffold(
    title: String,
    onBack: () -> Unit,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .systemBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = LauncherIcons.Back,
                    contentDescription = stringResource(R.string.back),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 6.dp),
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            content()
        }
    }
}

@Composable
internal fun SettingsGroupCard(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            content()
        }
    }
}

private fun expressiveGroupShape(index: Int, count: Int): Shape {
    val outer = 24.dp
    val inner = 6.dp
    val top = if (index == 0) outer else inner
    val bottom = if (index == count - 1) outer else inner
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

@Composable
private fun SettingsCategoryRow(
    icon: ImageVector,
    badgeBg: Color,
    badgeFg: Color,
    title: String,
    subtitle: String,
    shape: Shape = RoundedCornerShape(24.dp),
    onClick: () -> Unit,
) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(badgeBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = badgeFg,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = LauncherIcons.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun SwitchPref(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
internal fun SliderPref(
    labelFor: @Composable (Int) -> String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onCommitted: (Float) -> Unit,
) {
    val sliderState = rememberSliderState(
        value = value,
        steps = steps,
        trackRange = range,
    )
    LaunchedEffect(value) {
        if (sliderState.value != value) {
            sliderState.value = value
        }
    }
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(text = labelFor(sliderState.value.roundToInt()), style = MaterialTheme.typography.bodyLarge)
        Slider(
            state = sliderState,
            onValueChange = { sliderState.value = it },
            onValueChangeFinished = { onCommitted(sliderState.value) },
        )
    }
}

@Composable
private fun RadioRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(text = label, style = MaterialTheme.typography.bodyLarge)
    }
}
