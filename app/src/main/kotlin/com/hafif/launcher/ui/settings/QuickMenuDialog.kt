package com.hafif.launcher.ui.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.hafif.launcher.R
import com.hafif.launcher.bridge.AppCatalogEntry
import com.hafif.launcher.bridge.AppKey
import com.hafif.launcher.platform.AppShortcutItem
import com.hafif.launcher.ui.ContextMenuTarget
import com.hafif.launcher.ui.LauncherStateHolder
import com.hafif.launcher.ui.RenameTarget
import com.hafif.launcher.ui.components.LauncherIcons
import com.hafif.launcher.ui.theme.LocalLauncherDensity
import com.hafif.launcher.ui.theme.LocalMotionProfile
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun QuickMenuDialog(
    target: ContextMenuTarget,
    shortcuts: List<AppShortcutItem>,
    appsByKey: Map<String, AppCatalogEntry>,
    swipeUpMap: Map<String, AppKey>,
    stateHolder: LauncherStateHolder,
) {
    val title = when (target) {
        is ContextMenuTarget.AppFromHome -> target.entry.displayLabel
        is ContextMenuTarget.AppFromDrawer -> target.entry.displayLabel
        is ContextMenuTarget.AppFromDock -> target.entry.displayLabel
        is ContextMenuTarget.AppFromFolder -> target.entry.displayLabel
        is ContextMenuTarget.FolderFromHome -> target.folder.title
        is ContextMenuTarget.FolderFromDock -> target.folder.title
    }
    val entry = when (target) {
        is ContextMenuTarget.AppFromHome -> target.entry
        is ContextMenuTarget.AppFromDrawer -> target.entry
        is ContextMenuTarget.AppFromDock -> target.entry
        is ContextMenuTarget.AppFromFolder -> target.entry
        is ContextMenuTarget.FolderFromHome, is ContextMenuTarget.FolderFromDock -> null
    }
    val boundTargetLabel = entry?.let { e ->
        swipeUpMap[e.key.stableId]?.let { tk -> appsByKey[tk.stableId]?.displayLabel }
    }

    val motion = LocalMotionProfile.current
    val densitySpec = LocalLauncherDensity.current
    val progress = remember { Animatable(if (motion.reduced) 1f else 0f) }
    LaunchedEffect(target, motion) {
        progress.snapTo(if (motion.reduced) 1f else 0f)
        if (!motion.reduced) {
            progress.animateTo(1f, animationSpec = motion.springSpec(dampingMultiplier = 0.94f, stiffnessMultiplier = 1.25f))
        }
    }

    val density = LocalDensity.current
    var menuSize by remember { mutableStateOf(IntSize.Zero) }
    val dismissInteraction = remember { MutableInteractionSource() }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val rootW = with(density) { maxWidth.toPx() }
        val rootH = with(density) { maxHeight.toPx() }
        val marginPx = with(density) { 10.dp.toPx() }
        val gapPx = with(density) { 8.dp.toPx() }
        val topSafePx = with(density) { 40.dp.toPx() }
        val botSafePx = with(density) { 32.dp.toPx() }

        val anchor = target.anchor
        val mw = menuSize.width.toFloat().takeIf { it > 0f } ?: with(density) { densitySpec.menuMinWidthDp.dp.toPx() }
        val mh = menuSize.height.toFloat().takeIf { it > 0f } ?: with(density) { 248.dp.toPx() }

        val showAbove = if (anchor != null) {
            val spaceBelow = rootH - botSafePx - anchor.bottom
            spaceBelow < mh + gapPx && anchor.top - topSafePx > spaceBelow
        } else {
            false
        }

        val offsetX = if (anchor != null) {
            (anchor.centerX - mw * 0.5f).coerceIn(marginPx, (rootW - mw - marginPx).coerceAtLeast(marginPx))
        } else {
            (rootW - mw) * 0.5f
        }
        val offsetY = if (anchor != null) {
            if (showAbove) {
                (anchor.top - mh - gapPx).coerceAtLeast(topSafePx)
            } else {
                (anchor.bottom + gapPx).coerceAtMost((rootH - mh - botSafePx).coerceAtLeast(topSafePx))
            }
        } else {
            ((rootH - mh) * 0.5f).coerceAtLeast(topSafePx)
        }
        val pivotX = if (anchor != null && mw > 0f) {
            ((anchor.centerX - offsetX) / mw).coerceIn(0.15f, 0.85f)
        } else {
            0.5f
        }
        val pivotY = if (anchor != null) (if (showAbove) 1f else 0f) else 0.5f

        // Arka plan karartma (ikon dokunma sürüklemesine geçerse anında kaybolur)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = progress.value }
                .background(Color.Black.copy(alpha = 0.30f))
                .clickable(
                    interactionSource = dismissInteraction,
                    indication = null,
                    onClick = stateHolder::closeContextMenu,
                ),
        )

        Surface(
            shape = RoundedCornerShape(densitySpec.menuCornerRadiusDp.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 4.dp,
            shadowElevation = 10.dp,
            modifier = Modifier
                .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                .widthIn(min = densitySpec.menuMinWidthDp.dp, max = densitySpec.menuMaxWidthDp.dp)
                .heightIn(max = 400.dp)
                .onSizeChanged { menuSize = it }
                .graphicsLayer {
                    val p = progress.value
                    val sc = if (motion.reduced) 1f else (0.90f + 0.10f * p)
                    scaleX = sc
                    scaleY = sc
                    alpha = p.coerceIn(0f, 1f)
                    transformOrigin = TransformOrigin(pivotX, pivotY)
                },
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 6.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = densitySpec.menuRowHorizontalPaddingDp.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (entry?.isArchived == true) {
                        Text(
                            text = stringResource(R.string.archived_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                if (shortcuts.isNotEmpty()) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                    Text(
                        text = stringResource(R.string.menu_shortcuts),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 2.dp),
                    )
                    shortcuts.forEach { sc ->
                        MenuRow(label = sc.label) { stateHolder.launchShortcut(sc) }
                    }
                }

                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    modifier = Modifier.padding(vertical = 4.dp),
                )

                when (target) {
                    is ContextMenuTarget.AppFromHome -> {
                        if (target.entry.isArchived) {
                            MenuRow(stringResource(R.string.menu_restore), icon = LauncherIcons.Download) {
                                stateHolder.closeContextMenu()
                                stateHolder.launchApp(target.entry)
                            }
                        }
                        MenuRow(stringResource(R.string.menu_move), icon = LauncherIcons.SwapPos) {
                            stateHolder.startDraggingHomeItem(target.item)
                        }
                        MenuRow(stringResource(R.string.menu_pin_dock), icon = LauncherIcons.Home) {
                            stateHolder.pinAppToDock(target.entry)
                        }
                        MenuRow(stringResource(R.string.menu_remove_home), icon = LauncherIcons.Close) {
                            stateHolder.removeHomeItem(target.item)
                        }
                    }
                    is ContextMenuTarget.AppFromDrawer -> {
                        if (target.entry.isArchived) {
                            MenuRow(stringResource(R.string.menu_restore), icon = LauncherIcons.Download) {
                                stateHolder.closeContextMenu()
                                stateHolder.launchApp(target.entry)
                            }
                        }
                        MenuRow(stringResource(R.string.menu_add_home), icon = LauncherIcons.Home) {
                            stateHolder.addAppToHome(target.entry)
                        }
                        MenuRow(stringResource(R.string.menu_pin_dock), icon = LauncherIcons.AppsGrid) {
                            stateHolder.pinAppToDock(target.entry)
                        }
                        MenuRow(stringResource(R.string.menu_tags), icon = LauncherIcons.Palette) {
                            stateHolder.openAppTagDialog(target.entry)
                        }
                    }
                    is ContextMenuTarget.AppFromDock -> {
                        MenuRow(stringResource(R.string.menu_remove_dock), icon = LauncherIcons.Close) {
                            stateHolder.unpinDockSlot(target.slot)
                        }
                    }
                    is ContextMenuTarget.AppFromFolder -> {
                        MenuRow(stringResource(R.string.menu_remove_from_folder), icon = LauncherIcons.Close) {
                            stateHolder.removeAppFromFolder(target.folder, target.entry)
                        }
                        MenuRow(stringResource(R.string.menu_add_home), icon = LauncherIcons.Home) {
                            stateHolder.addAppToHome(target.entry)
                        }
                        MenuRow(stringResource(R.string.menu_pin_dock), icon = LauncherIcons.AppsGrid) {
                            stateHolder.pinAppToDock(target.entry)
                        }
                    }
                    is ContextMenuTarget.FolderFromHome -> {
                        MenuRow(stringResource(R.string.menu_open_folder), icon = LauncherIcons.Folder) {
                            stateHolder.closeContextMenu()
                            stateHolder.openFolder(target.folder, target.anchor)
                        }
                        MenuRow(stringResource(R.string.menu_rename), icon = LauncherIcons.Edit) {
                            stateHolder.openRenameFolderDialog(target.folder)
                        }
                        MenuRow(
                            stringResource(
                                if (target.folder.coverMode) R.string.menu_cover_mode_on else R.string.menu_cover_mode_off,
                            ),
                            icon = LauncherIcons.Shapes,
                        ) {
                            stateHolder.closeContextMenu()
                            stateHolder.toggleFolderCoverMode(target.folder)
                        }
                        MenuRow(stringResource(R.string.menu_move), icon = LauncherIcons.SwapPos) {
                            stateHolder.startDraggingHomeItem(target.item)
                        }
                        MenuRow(stringResource(R.string.menu_remove_home), icon = LauncherIcons.Close) {
                            stateHolder.removeHomeItem(target.item)
                        }
                    }
                    is ContextMenuTarget.FolderFromDock -> {
                        MenuRow(stringResource(R.string.menu_open_folder), icon = LauncherIcons.Folder) {
                            stateHolder.closeContextMenu()
                            stateHolder.openFolder(target.folder, target.anchor)
                        }
                        MenuRow(stringResource(R.string.menu_rename), icon = LauncherIcons.Edit) {
                            stateHolder.openRenameFolderDialog(target.folder)
                        }
                        MenuRow(
                            stringResource(
                                if (target.folder.coverMode) R.string.menu_cover_mode_on else R.string.menu_cover_mode_off,
                            ),
                            icon = LauncherIcons.Shapes,
                        ) {
                            stateHolder.closeContextMenu()
                            stateHolder.toggleFolderCoverMode(target.folder)
                        }
                        MenuRow(stringResource(R.string.menu_remove_dock), icon = LauncherIcons.Close) {
                            stateHolder.unpinDockSlot(target.slot)
                        }
                    }
                }

                if (entry != null) {
                    val canUninstall = remember(entry.key.stableId) { stateHolder.canUninstall(entry) }
                    MenuRow(stringResource(R.string.menu_rename), icon = LauncherIcons.Edit) {
                        stateHolder.openRenameAppDialog(entry)
                    }
                    MenuRow(
                        label = stringResource(R.string.menu_swipe_up_action),
                        subtitle = boundTargetLabel?.let { stringResource(R.string.menu_swipe_up_set_sub, it) },
                        icon = LauncherIcons.Gesture,
                    ) {
                        stateHolder.openSwipeUpPicker(entry)
                    }
                    MenuRow(
                        label = stringResource(
                            if (entry.isHidden) R.string.menu_unhide else R.string.menu_hide,
                        ),
                        icon = if (entry.isHidden) LauncherIcons.Visibility else LauncherIcons.VisibilityOff,
                    ) { stateHolder.toggleAppHidden(entry) }
                    MenuRow(stringResource(R.string.menu_app_info), icon = LauncherIcons.Info) {
                        stateHolder.openAppInfo(entry)
                    }
                    if (canUninstall) {
                        MenuRow(
                            label = stringResource(R.string.menu_uninstall),
                            icon = LauncherIcons.Delete,
                            isDanger = true,
                        ) {
                            stateHolder.uninstallApp(entry)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RenameDialog(
    target: RenameTarget,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit,
) {
    val isApp = target is RenameTarget.App
    val initialText = when (target) {
        is RenameTarget.App -> target.entry.displayLabel
        is RenameTarget.Folder -> target.folder.title
    }
    val textState = rememberTextFieldState(initialText = initialText)
    val canSave = isApp || textState.text.toString().trim().isNotEmpty()

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(30.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(if (isApp) R.string.rename_app_title else R.string.rename_folder_title),
                    style = MaterialTheme.typography.titleLarge,
                )
                OutlinedTextField(
                    state = textState,
                    modifier = Modifier.fillMaxWidth(),
                    lineLimits = TextFieldLineLimits.SingleLine,
                    shape = RoundedCornerShape(20.dp),
                    placeholder = { Text(stringResource(R.string.rename_hint)) },
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isApp) {
                        TextButton(onClick = { onSubmit("") }) {
                            Text(stringResource(R.string.rename_reset))
                        }
                    }
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.cancel))
                    }
                    Button(
                        enabled = canSave,
                        onClick = { onSubmit(textState.text.toString()) },
                    ) {
                        Text(stringResource(R.string.save))
                    }
                }
            }
        }
    }
}

@Composable
fun SwipeUpAppPickerDialog(
    source: AppCatalogEntry,
    apps: List<AppCatalogEntry>,
    hasExisting: Boolean,
    onDismiss: () -> Unit,
    onSelect: (AppCatalogEntry?) -> Unit,
) {
    val filterState = rememberTextFieldState("")
    val trLocale = remember { Locale.forLanguageTag("tr-TR") }
    val needle = filterState.text.toString().trim().lowercase(trLocale)
    val filtered = remember(apps, source.key.stableId, needle) {
        apps.filter {
            it.key.stableId != source.key.stableId &&
                (needle.isEmpty() || it.displayLabel.lowercase(trLocale).contains(needle))
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(30.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.swipe_up_picker_title),
                    style = MaterialTheme.typography.titleLarge,
                )
                OutlinedTextField(
                    state = filterState,
                    modifier = Modifier.fillMaxWidth(),
                    lineLimits = TextFieldLineLimits.SingleLine,
                    shape = RoundedCornerShape(50),
                    placeholder = {
                        Text(
                            text = stringResource(R.string.search_hint),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    trailingIcon = {
                        if (filterState.text.isNotEmpty()) {
                            TextButton(onClick = { filterState.clearText() }) { Text("×") }
                        }
                    },
                )
                if (hasExisting) {
                    TextButton(
                        onClick = { onSelect(null) },
                        modifier = Modifier.align(Alignment.Start),
                    ) {
                        Text(
                            text = stringResource(R.string.swipe_up_clear),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
                    items(filtered, key = { it.key.stableId }) { app ->
                        MenuRow(label = app.displayLabel) { onSelect(app) }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuRow(
    label: String,
    subtitle: String? = null,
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
            .heightIn(min = 36.dp)
            .clickable(onClick = onClick)
            .padding(
                horizontal = densitySpec.menuRowHorizontalPaddingDp.dp,
                vertical = (densitySpec.menuRowVerticalPaddingDp - 1f).coerceAtLeast(5f).dp,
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
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = densitySpec.menuFontSizeSp.sp),
                color = contentTint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
