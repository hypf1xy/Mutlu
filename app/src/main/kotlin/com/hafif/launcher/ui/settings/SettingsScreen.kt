package com.hafif.launcher.ui.settings

import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import androidx.window.core.layout.WindowSizeClass
import com.hafif.launcher.R
import com.hafif.launcher.bridge.SettingsRouteId
import com.hafif.launcher.bridge.SettingsSearchHit
import com.hafif.launcher.bridge.SettingsSearchResponse
import com.hafif.launcher.extended.LocalExtendedFeatureProvider
import com.hafif.launcher.ui.LauncherStateHolder
import com.hafif.launcher.ui.LauncherUiState
import com.hafif.launcher.ui.components.LauncherIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

private sealed interface SettingsRoute {
    data object Home : SettingsRoute
    data object ThemeStudio : SettingsRoute
    data object HomeScreen : SettingsRoute
    data object Folders : SettingsRoute
    data object Wallpaper : SettingsRoute
    data object Drawer : SettingsRoute
    data object Icons : SettingsRoute
    data object Search : SettingsRoute
    data object Gestures : SettingsRoute
    data object Backup : SettingsRoute
    data object Connected : SettingsRoute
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
    SettingsRouteId.ThemeStudio -> SettingsRoute.ThemeStudio
}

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
    val extendedFeatures = LocalExtendedFeatureProvider.current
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
                            SettingsRoute.ThemeStudio to R.string.settings_theme_studio,
                            SettingsRoute.HomeScreen to R.string.settings_home,
                            SettingsRoute.Folders to R.string.settings_folders_nav,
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
                                    placeholder = {
                                        Text(
                                            text = stringResource(R.string.settings_search_hint),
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
                                    Column(verticalArrangement = Arrangement.spacedBy(2.5.dp)) {
                                        SettingsCategoryRow(
                                            icon = LauncherIcons.Palette,
                                            badgeBg = MaterialTheme.colorScheme.primaryContainer,
                                            badgeFg = MaterialTheme.colorScheme.onPrimaryContainer,
                                            title = stringResource(R.string.settings_theme_studio),
                                            subtitle = stringResource(R.string.settings_theme_studio_sub),
                                            shape = expressiveGroupShape(0, 6),
                                            onClick = { backStack.add(SettingsRoute.ThemeStudio) },
                                        )
                                        SettingsCategoryRow(
                                            icon = LauncherIcons.Home,
                                            badgeBg = MaterialTheme.colorScheme.primaryContainer,
                                            badgeFg = MaterialTheme.colorScheme.onPrimaryContainer,
                                            title = stringResource(R.string.settings_home),
                                            subtitle = stringResource(R.string.settings_home_sub),
                                            shape = expressiveGroupShape(1, 6),
                                            onClick = { backStack.add(SettingsRoute.HomeScreen) },
                                        )
                                        SettingsCategoryRow(
                                            icon = LauncherIcons.Folder,
                                            badgeBg = MaterialTheme.colorScheme.secondaryContainer,
                                            badgeFg = MaterialTheme.colorScheme.onSecondaryContainer,
                                            title = stringResource(R.string.settings_folders_nav),
                                            subtitle = stringResource(R.string.settings_folders_sub),
                                            shape = expressiveGroupShape(2, 6),
                                            onClick = { backStack.add(SettingsRoute.Folders) },
                                        )
                                        SettingsCategoryRow(
                                            icon = LauncherIcons.Wallpaper,
                                            badgeBg = MaterialTheme.colorScheme.tertiaryContainer,
                                            badgeFg = MaterialTheme.colorScheme.onTertiaryContainer,
                                            title = stringResource(R.string.settings_wallpaper),
                                            subtitle = stringResource(R.string.settings_wallpaper_sub),
                                            shape = expressiveGroupShape(3, 6),
                                            onClick = { backStack.add(SettingsRoute.Wallpaper) },
                                        )
                                        SettingsCategoryRow(
                                            icon = LauncherIcons.Palette,
                                            badgeBg = MaterialTheme.colorScheme.secondaryContainer,
                                            badgeFg = MaterialTheme.colorScheme.onSecondaryContainer,
                                            title = stringResource(R.string.settings_drawer),
                                            subtitle = stringResource(R.string.settings_drawer_sub),
                                            shape = expressiveGroupShape(4, 6),
                                            onClick = { backStack.add(SettingsRoute.Drawer) },
                                        )
                                        SettingsCategoryRow(
                                            icon = LauncherIcons.Shapes,
                                            badgeBg = MaterialTheme.colorScheme.tertiaryContainer,
                                            badgeFg = MaterialTheme.colorScheme.onTertiaryContainer,
                                            title = stringResource(R.string.settings_icons),
                                            subtitle = stringResource(R.string.settings_icons_sub),
                                            shape = expressiveGroupShape(5, 6),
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
                                        extendedFeatures.SettingsConnectedEntryCard(
                                            onOpenConnected = { backStack.add(SettingsRoute.Connected) },
                                        )
                                        SettingsCategoryRow(
                                            icon = LauncherIcons.SwapPos,
                                            badgeBg = MaterialTheme.colorScheme.tertiaryContainer,
                                            badgeFg = MaterialTheme.colorScheme.onTertiaryContainer,
                                            title = stringResource(R.string.settings_backup),
                                            subtitle = stringResource(R.string.settings_backup_sub),
                                            shape = expressiveGroupShape(0, 3),
                                            onClick = { backStack.add(SettingsRoute.Backup) },
                                        )
                                        SettingsCategoryRow(
                                            icon = LauncherIcons.Home,
                                            badgeBg = MaterialTheme.colorScheme.secondaryContainer,
                                            badgeFg = MaterialTheme.colorScheme.onSecondaryContainer,
                                            title = stringResource(R.string.settings_restart_launcher),
                                            subtitle = stringResource(R.string.settings_restart_launcher_sub),
                                            shape = expressiveGroupShape(1, 3),
                                            onClick = stateHolder::triggerRestartLauncher,
                                        )
                                        SettingsCategoryRow(
                                            icon = LauncherIcons.Info,
                                            badgeBg = MaterialTheme.colorScheme.surfaceContainerHighest,
                                            badgeFg = MaterialTheme.colorScheme.onSurfaceVariant,
                                            title = stringResource(R.string.settings_about),
                                            subtitle = stringResource(R.string.settings_about_sub),
                                            shape = expressiveGroupShape(2, 3),
                                            onClick = { backStack.add(SettingsRoute.About) },
                                        )
                                    }
                                }
                            }
                        }

                        entry<SettingsRoute.ThemeStudio> {
                            ThemeStudioPage(
                                settings = settings,
                                uiState = uiState,
                                stateHolder = stateHolder,
                                onBack = popBack,
                            )
                        }

                        entry<SettingsRoute.HomeScreen> {
                            HomeSettingsPage(
                                launcherState = launcherState,
                                uiState = uiState,
                                stateHolder = stateHolder,
                                highlightedId = highlightedId,
                                highlightNonce = highlightNonce,
                                onBack = popBack,
                            )
                        }

                        entry<SettingsRoute.Folders> {
                            SettingsPageScaffold(stringResource(R.string.settings_folders_nav), popBack) {
                                FolderLivePreviewCard(settings = settings, uiState = uiState)
                                SettingsGroupCard {
                                    SwitchPref(
                                        label = stringResource(R.string.pref_show_folder_chrome),
                                        checked = uiState.showFolderChromeInOpen,
                                        onCheckedChange = stateHolder::setShowFolderChromeInOpen,
                                    )
                                    FolderSettingsSection(settings = settings, stateHolder = stateHolder)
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
                            DrawerSettingsPage(
                                settings = settings,
                                uiState = uiState,
                                stateHolder = stateHolder,
                                highlightedId = highlightedId,
                                highlightNonce = highlightNonce,
                                onBack = popBack,
                            )
                        }

                        entry<SettingsRoute.Icons> {
                            IconsSettingsPage(
                                settings = settings,
                                uiState = uiState,
                                stateHolder = stateHolder,
                                highlightedId = highlightedId,
                                highlightNonce = highlightNonce,
                                onBack = popBack,
                            )
                        }

                        entry<SettingsRoute.Search> {
                            SearchSettingsPage(
                                settings = settings,
                                uiState = uiState,
                                stateHolder = stateHolder,
                                highlightedId = highlightedId,
                                highlightNonce = highlightNonce,
                                onBack = popBack,
                            )
                        }

                        entry<SettingsRoute.Gestures> {
                            GesturesSettingsPage(
                                uiState = uiState,
                                stateHolder = stateHolder,
                                highlightedId = highlightedId,
                                highlightNonce = highlightNonce,
                                onBack = popBack,
                            )
                        }

                        entry<SettingsRoute.Backup> {
                            BackupSettingsPage(
                                onExportBackup = onExportBackup,
                                onImportBackup = onImportBackup,
                                highlightedId = highlightedId,
                                highlightNonce = highlightNonce,
                                onBack = popBack,
                            )
                        }

                        entry<SettingsRoute.Connected> {
                            extendedFeatures.SettingsConnectedScreen(onBack = popBack)
                        }

                        entry<SettingsRoute.About> {
                            AboutSettingsPage(
                                stateHolder = stateHolder,
                                highlightedId = highlightedId,
                                highlightNonce = highlightNonce,
                                onBack = popBack,
                            )
                        }
                    },
                )
            }
        }
    }
}
