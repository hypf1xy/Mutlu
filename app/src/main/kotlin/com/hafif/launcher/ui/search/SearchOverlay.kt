package com.hafif.launcher.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items as lazyListItems
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hafif.launcher.R
import com.hafif.launcher.cache.IconCache
import com.hafif.launcher.platform.LauncherAppsManager
import com.hafif.launcher.ui.ContextMenuTarget
import com.hafif.launcher.ui.LauncherStateHolder
import com.hafif.launcher.ui.LauncherUiState
import com.hafif.launcher.ui.components.AppIconTile
import com.hafif.launcher.ui.components.LauncherIcons
import kotlinx.coroutines.flow.collectLatest

@Composable
fun SearchOverlay(
    uiState: LauncherUiState,
    stateHolder: LauncherStateHolder,
    iconCache: IconCache,
    appsManager: LauncherAppsManager,
    blurActive: Boolean,
) {
    val searchBottom = uiState.state?.settings?.searchBarBottom == true
    val queryState = rememberTextFieldState(initialText = uiState.searchQuery)
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    LaunchedEffect(queryState) {
        snapshotFlow { queryState.text.toString() }
            .collectLatest { text -> stateHolder.updateSearchQuery(text) }
    }

    val matchedEntries = remember(uiState.searchResponse.hits, uiState.appsByKey) {
        uiState.searchResponse.hits.mapNotNull { hit -> uiState.appsByKey[hit.key.stableId] }
    }

    @Composable
    fun SearchBarRow() {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            TextField(
                state = queryState,
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester),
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
                        contentDescription = null,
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
                onKeyboardAction = { stateHolder.launchTopSearchHit() },
            )
            IconButton(
                onClick = stateHolder::toggleSearchBarPosition,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = LauncherIcons.SwapPos,
                    contentDescription = stringResource(
                        if (searchBottom) R.string.search_bar_top else R.string.search_bar_bottom,
                    ),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            IconButton(
                onClick = { stateHolder.setSearchOpen(false) },
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = LauncherIcons.Close,
                    contentDescription = stringResource(R.string.dismiss),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }

    @Composable
    fun ExtraResultsSection() {
        if (uiState.searchShortcuts.isNotEmpty()) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp)) {
                Text(
                    text = stringResource(R.string.search_shortcuts_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                ) {
                    lazyListItems(uiState.searchShortcuts) { sc ->
                        AssistChip(
                            onClick = { stateHolder.launchShortcut(sc) },
                            label = { Text(sc.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        )
                    }
                }
            }
        }
        if (uiState.searchSettingsHits.isNotEmpty()) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp)) {
                Text(
                    text = stringResource(R.string.search_settings_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                ) {
                    lazyListItems(uiState.searchSettingsHits, key = { it.id }) { hit ->
                        AssistChip(
                            onClick = { stateHolder.openSettingsAt(hit.route) },
                            leadingIcon = {
                                Icon(
                                    imageVector = LauncherIcons.Settings,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            label = { Text(hit.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        )
                    }
                }
            }
        }
    }

    Surface(
        color = if (blurActive) MaterialTheme.colorScheme.surface.copy(alpha = 0.56f) else MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            if (!searchBottom) SearchBarRow()

            uiState.searchResponse.calc?.let { calc ->
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${stringResource(R.string.calc_label)}: ${calc.expression}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "= ${calc.formatted}",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }

            if (!searchBottom) ExtraResultsSection()

            val noMatches = uiState.searchQuery.isNotBlank() &&
                matchedEntries.isEmpty() &&
                uiState.searchResponse.calc == null &&
                uiState.searchShortcuts.isEmpty() &&
                uiState.searchSettingsHits.isEmpty()

            Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (noMatches) {
                    Text(
                        text = stringResource(R.string.no_results),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp),
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 80.dp),
                        contentPadding = PaddingValues(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        reverseLayout = searchBottom,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(matchedEntries, key = { it.key.stableId }, contentType = { "app" }) { entry ->
                            AppIconTile(
                                entry = entry,
                                iconCache = iconCache,
                                appsManager = appsManager,
                                onWallpaper = false,
                                onClick = { stateHolder.launchApp(entry) },
                                onLongClick = {
                                    stateHolder.openContextMenu(ContextMenuTarget.AppFromDrawer(entry))
                                },
                            )
                        }
                    }
                }
            }

            if (searchBottom) {
                ExtraResultsSection()
                SearchBarRow()
            }
        }
    }
}
