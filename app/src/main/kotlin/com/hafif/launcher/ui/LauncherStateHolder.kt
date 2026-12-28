package com.hafif.launcher.ui

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.pm.LauncherApps
import android.content.Context
import android.net.Uri
import android.content.Intent
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.provider.Settings
import android.view.View
import com.hafif.launcher.R
import com.hafif.launcher.bridge.AppCatalogEntry
import com.hafif.launcher.bridge.AppKey
import com.hafif.launcher.bridge.AtAGlanceSlot
import com.hafif.launcher.bridge.BuiltinWidgetItem
import com.hafif.launcher.bridge.BuiltinWidgetKind
import com.hafif.launcher.bridge.BuiltinWidgetStyle
import com.hafif.launcher.bridge.CoreCommand
import com.hafif.launcher.bridge.CoreSnapshot
import com.hafif.launcher.bridge.DEFAULT_AT_A_GLANCE_SLOTS
import com.hafif.launcher.bridge.DockItem
import com.hafif.launcher.bridge.FolderItem
import com.hafif.launcher.bridge.FolderPreviewStyle
import com.hafif.launcher.bridge.FolderShape
import com.hafif.launcher.bridge.FolderSortMode
import com.hafif.launcher.bridge.GridConfig
import com.hafif.launcher.bridge.GridPos
import com.hafif.launcher.bridge.HomeItem
import com.hafif.launcher.bridge.HomeItemKind
import com.hafif.launcher.bridge.LauncherSettings
import com.hafif.launcher.bridge.LauncherState
import com.hafif.launcher.bridge.PersistStateException
import com.hafif.launcher.bridge.PostcardCodec
import com.hafif.launcher.bridge.RustCore
import com.hafif.launcher.bridge.SearchResponse
import com.hafif.launcher.bridge.SettingsRouteId
import com.hafif.launcher.bridge.SettingsSearchHit
import com.hafif.launcher.bridge.SettingsSearchResponse
import com.hafif.launcher.bridge.ShortcutRef
import com.hafif.launcher.bridge.ThemeMode
import com.hafif.launcher.bridge.WidgetSlot
import com.hafif.launcher.bridge.WorkspaceMode
import com.hafif.launcher.cache.IconCache
import com.hafif.launcher.cache.IconRenderConfig
import com.hafif.launcher.platform.AccentPalette
import com.hafif.launcher.platform.AnimationPreset
import com.hafif.launcher.platform.AppShortcutItem
import com.hafif.launcher.platform.DEFAULT_CONTROL_PANEL_TILES
import com.hafif.launcher.platform.DockStyle
import com.hafif.launcher.platform.DrawerTag
import com.hafif.launcher.platform.GestureAction
import com.hafif.launcher.platform.IconPackManager
import com.hafif.launcher.platform.InstalledIconPack
import com.hafif.launcher.platform.LauncherAppsManager
import com.hafif.launcher.platform.LauncherWidgetHost
import com.hafif.launcher.platform.LoadedIconPack
import com.hafif.launcher.platform.LockAccessibilityService
import com.hafif.launcher.platform.NotificationBadgeMode
import com.hafif.launcher.platform.NotificationDotService
import com.hafif.launcher.platform.PageTransitionEffect
import com.hafif.launcher.platform.PrivateSpaceState
import com.hafif.launcher.platform.ThemedIconColor
import com.hafif.launcher.platform.TorchController
import com.hafif.launcher.platform.UiDensityScale
import com.hafif.launcher.platform.UiPreferences
import com.hafif.launcher.platform.restartLauncher
import com.hafif.launcher.platform.toCore
import com.hafif.launcher.platform.toPlatform
import com.hafif.launcher.platform.WidgetProviderOption
import com.hafif.launcher.ui.theme.themedIconColors
import java.io.File
import java.text.Collator
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun clampGridDropPos(
    pos: GridPos,
    pageCount: Int,
    cols: Int,
    rows: Int,
): GridPos {
    val maxPage = (pageCount - 1).coerceAtLeast(0)
    val maxCol = (cols - pos.spanX.toInt()).coerceAtLeast(0)
    val maxRow = (rows - pos.spanY.toInt()).coerceAtLeast(0)
    return pos.copy(
        page = pos.page.toInt().coerceIn(0, maxPage).toUShort(),
        col = pos.col.toInt().coerceIn(0, maxCol).toUByte(),
        row = pos.row.toInt().coerceIn(0, maxRow).toUByte(),
    )
}

internal fun shouldStartDrawerDrag(distancePx: Float, slopPx: Float): Boolean =
    distancePx > slopPx

data class AnchorRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f
}

sealed interface ContextMenuTarget {
    val anchor: AnchorRect?
    data class AppFromHome(val item: HomeItem, val entry: AppCatalogEntry, override val anchor: AnchorRect? = null) : ContextMenuTarget
    data class AppFromDrawer(val entry: AppCatalogEntry, override val anchor: AnchorRect? = null) : ContextMenuTarget
    data class AppFromDock(val slot: Int, val entry: AppCatalogEntry, override val anchor: AnchorRect? = null) : ContextMenuTarget
    data class AppFromFolder(val folder: FolderItem, val entry: AppCatalogEntry, override val anchor: AnchorRect? = null) : ContextMenuTarget
    data class FolderFromHome(val item: HomeItem, val folder: FolderItem, override val anchor: AnchorRect? = null) : ContextMenuTarget
    data class FolderFromDock(val slot: Int, val folder: FolderItem, override val anchor: AnchorRect? = null) : ContextMenuTarget
}

sealed interface RenameTarget {
    data class App(val entry: AppCatalogEntry) : RenameTarget
    data class Folder(val folder: FolderItem) : RenameTarget
}

data class LauncherUiState(
    val ready: Boolean = false,
    val state: LauncherState? = null,
    val appsByKey: Map<String, AppCatalogEntry> = emptyMap(),
    val drawerApps: List<AppCatalogEntry> = emptyList(),
    val topApps: List<AppCatalogEntry> = emptyList(),
    val recentApps: List<AppCatalogEntry> = emptyList(),
    val hiddenCount: Int = 0,
    val showHiddenInDrawer: Boolean = false,
    val isDefaultHome: Boolean = false,
    val showDefaultBanner: Boolean = true,
    val drawerOpen: Boolean = false,
    val searchOpen: Boolean = false,
    val settingsOpen: Boolean = false,
    val settingsInitialRoute: SettingsRouteId? = null,
    val workspaceMenuOpen: Boolean = false,
    val pageManagerOpen: Boolean = false,
    val widgetPickerOpen: Boolean = false,
    val installedWidgets: List<WidgetProviderOption> = emptyList(),
    val editingWidgetId: ULong? = null,
    val editingBuiltinWidgetItemId: ULong? = null,
    val editingStackItemId: ULong? = null,
    val stackTargetHomeItemId: ULong? = null,
    val atAGlanceSlots: List<AtAGlanceSlot> = DEFAULT_AT_A_GLANCE_SLOTS,
    val searchQuery: String = "",
    val searchResponse: SearchResponse = SearchResponse(emptyList(), null),
    val drawerSearchQuery: String = "",
    val drawerSearchResponse: SearchResponse = SearchResponse(emptyList(), null),
    val openFolder: FolderItem? = null,
    val openFolderAnchor: AnchorRect? = null,
    val contextMenuTarget: ContextMenuTarget? = null,
    val contextMenuShortcuts: List<AppShortcutItem> = emptyList(),
    val pendingPinRequest: LauncherApps.PinItemRequest? = null,
    val shortcutRemoveTarget: Pair<HomeItem, ShortcutRef>? = null,
    val renameTarget: RenameTarget? = null,
    val swipeUpPickerSource: AppCatalogEntry? = null,
    val draggingHomeItem: HomeItem? = null,
    val draggingDrawerApp: AppCatalogEntry? = null,
    val swipeUpMap: Map<String, AppKey> = emptyMap(),
    val iconThemeEpoch: Int = 0,
    val iconStyleSignature: String = "",
    val activeIconPack: LoadedIconPack? = null,
    val installedIconPacks: List<InstalledIconPack> = emptyList(),
    val showAtAGlance: Boolean = true,
    val doubleTapAction: GestureAction = GestureAction.None,
    val swipeDownAction: GestureAction = GestureAction.Notifications,
    val swipeUpAction: GestureAction = GestureAction.Drawer,
    val splitSwipeDownEnabled: Boolean = true,
    val swipeDownLeftAction: GestureAction = GestureAction.Notifications,
    val swipeDownRightAction: GestureAction = GestureAction.ControlPanel,
    val swipeLeftAction: GestureAction = GestureAction.None,
    val swipeRightAction: GestureAction = GestureAction.None,
    val controlPanelOpen: Boolean = false,
    val controlPanelTiles: List<String> = DEFAULT_CONTROL_PANEL_TILES,
    val controlPanelApps: List<String> = emptyList(),
    val drawerColumns: Int = 0,
    val showDrawerSuggested: Boolean = true,
    val showDrawerRecent: Boolean = true,
    val drawerBottomAligned: Boolean = false,
    val drawerTags: List<DrawerTag> = emptyList(),
    val appTagAssignments: Map<String, Set<String>> = emptyMap(),
    val selectedDrawerTagId: String? = null,
    val packageCategories: Map<String, String> = emptyMap(),
    val tagDialogApp: AppCatalogEntry? = null,
    val searchShortcuts: List<AppShortcutItem> = emptyList(),
    val searchSettingsHits: List<SettingsSearchHit> = emptyList(),
    val drawerRowSpacingDp: Int = 16,
    val drawerLabelSizeSp: Int = 12,
    val pageTransitionEffect: PageTransitionEffect = PageTransitionEffect.Standard,
    val dockStyle: DockStyle = DockStyle.Glass,
    val dockAlphaPercent: Int = 55,
    val dockBottomOffsetDp: Int = 6,
    val uiDensityScale: UiDensityScale = UiDensityScale.Compact,
    val showFolderChromeInOpen: Boolean = false,
    val hideAllLabels: Boolean = false,
    val animationPreset: AnimationPreset = AnimationPreset.Fluid,
    val animationSpeedPercent: Int = 100,
    val adaptiveNormalizeIcons: Boolean = true,
    val inLauncherIslandEnabled: Boolean = false,
    val inLauncherAssistiveEnabled: Boolean = false,
    val inLauncherBubbleEnabled: Boolean = false,
    val assistiveTouchEdgeRight: Boolean = true,
    val assistiveTouchYFractionPercent: Int = 55,
    val showHomeSearchBar: Boolean = true,
    val wallpaperDimPercent: Int = 0,
    val accentPalette: AccentPalette = AccentPalette.Blue,
    val themedIconColor: ThemedIconColor = ThemedIconColor.Auto,
    val themedOverPack: Boolean = false,
    val themedBgColor: Int = 0xFFD3E3FD.toInt(),
    val themedFgColor: Int = 0xFF041E49.toInt(),
    val accessibilityEnabled: Boolean = false,
    val notificationAccessGranted: Boolean = false,
    val notificationBadgeMode: NotificationBadgeMode = NotificationBadgeMode.Dot,
    val privateSpace: PrivateSpaceState = PrivateSpaceState(),
    val workspaceCellWidthDp: Float? = null,
    val workspaceCellHeightDp: Float? = null,
    val homePressCounter: Int = 0,
    val statusMessage: String? = null,
)

class LauncherStateHolder(
    private val context: Context,
    private val rustCore: RustCore,
    private val appsManager: LauncherAppsManager,
    private val iconCache: IconCache,
    private val iconPackManager: IconPackManager,
    private val widgetHost: LauncherWidgetHost,
    private val uiPrefs: UiPreferences,
    private val torchController: TorchController,
    private val stateFile: File,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val collator = Collator.getInstance(Locale.forLanguageTag("tr-TR")).apply {
        strength = Collator.PRIMARY
    }

    private var searchJob: Job? = null
    private var drawerSearchJob: Job? = null

    private val _uiState = MutableStateFlow(
        LauncherUiState(
            showAtAGlance = uiPrefs.showAtAGlance,
            doubleTapAction = uiPrefs.doubleTapAction,
            swipeDownAction = uiPrefs.swipeDownAction,
            swipeUpAction = uiPrefs.swipeUpAction,
            splitSwipeDownEnabled = uiPrefs.splitSwipeDownEnabled,
            swipeDownLeftAction = uiPrefs.swipeDownLeftAction,
            swipeDownRightAction = uiPrefs.swipeDownRightAction,
            swipeLeftAction = uiPrefs.swipeLeftAction,
            swipeRightAction = uiPrefs.swipeRightAction,
            controlPanelTiles = uiPrefs.controlPanelTiles,
            controlPanelApps = uiPrefs.controlPanelApps,
            drawerColumns = uiPrefs.drawerColumns,
            showDrawerSuggested = uiPrefs.showDrawerSuggested,
            showDrawerRecent = uiPrefs.showDrawerRecent,
            drawerBottomAligned = uiPrefs.drawerBottomAligned,
            drawerTags = uiPrefs.loadDrawerTags(),
            appTagAssignments = uiPrefs.loadAppTagAssignments(),
            drawerRowSpacingDp = uiPrefs.drawerRowSpacingDp,
            drawerLabelSizeSp = uiPrefs.drawerLabelSizeSp,
            pageTransitionEffect = uiPrefs.pageTransitionEffect,
            dockStyle = uiPrefs.dockStyle,
            dockAlphaPercent = uiPrefs.dockAlphaPercent,
            dockBottomOffsetDp = uiPrefs.dockBottomOffsetDp,
            uiDensityScale = uiPrefs.uiDensityScale,
            showFolderChromeInOpen = uiPrefs.showFolderChromeInOpen,
            hideAllLabels = uiPrefs.hideAllLabels,
            animationPreset = uiPrefs.animationPreset,
            animationSpeedPercent = uiPrefs.animationSpeedPercent,
            adaptiveNormalizeIcons = uiPrefs.adaptiveNormalizeIcons,
            inLauncherIslandEnabled = uiPrefs.inLauncherIslandEnabled,
            inLauncherAssistiveEnabled = uiPrefs.inLauncherAssistiveEnabled,
            inLauncherBubbleEnabled = uiPrefs.inLauncherBubbleEnabled,
            assistiveTouchEdgeRight = uiPrefs.assistiveTouchEdgeRight,
            assistiveTouchYFractionPercent = uiPrefs.assistiveTouchYFractionPercent,
            showHomeSearchBar = uiPrefs.showHomeSearchBar,
            wallpaperDimPercent = uiPrefs.wallpaperDimPercent,
            accentPalette = uiPrefs.accentPalette,
            themedIconColor = uiPrefs.themedIconColor,
            themedOverPack = uiPrefs.themedOverPack,
            accessibilityEnabled = LockAccessibilityService.isEnabled(),
            notificationAccessGranted = NotificationDotService.isPermissionGranted(context),
            notificationBadgeMode = uiPrefs.notificationBadgeMode,
        ),
    )
    val uiState: StateFlow<LauncherUiState> = _uiState.asStateFlow()

    private val catalogSyncController = CatalogSyncController(
        context = context,
        scope = scope,
        rustCore = rustCore,
        appsManager = appsManager,
        iconCache = iconCache,
        iconPackManager = iconPackManager,
        uiPrefs = uiPrefs,
        stateFile = stateFile,
        uiState = _uiState,
        buildIconConfig = { settings -> buildIconConfig(settings) },
        isPersistenceBlocked = { persistenceBlocked },
        setPersistenceBlocked = { blocked -> persistenceBlocked = blocked },
        publishState = { st, ready, rev -> publishState(st, ready = ready, revision = rev) },
        showStatus = { msg -> showStatus(msg) },
        refreshRuntimeStatuses = { refreshRuntimeStatuses() },
    )

    private val backupController = BackupController(
        context = context,
        scope = scope,
        rustCore = rustCore,
        appsManager = appsManager,
        widgetHost = widgetHost,
        iconCache = iconCache,
        iconPackManager = iconPackManager,
        uiPrefs = uiPrefs,
        stateFile = stateFile,
        uiState = _uiState,
        buildIconConfig = { settings -> buildIconConfig(settings) },
        publishState = { st, rev -> publishState(st, revision = rev) },
        preloadIcons = { st, pack, epoch, sig -> catalogSyncController.preloadIconsInBackground(st, pack, epoch, sig) },
        showStatus = { msg -> showStatus(msg) },
    )

    private val tagController = TagController(
        uiPrefs = uiPrefs,
        uiState = _uiState,
        closeContextMenu = { closeContextMenu() },
    )

    private val widgetController = WidgetController(
        context = context,
        scope = scope,
        rustCore = rustCore,
        widgetHost = widgetHost,
        stateFile = stateFile,
        uiState = _uiState,
        guardUnlocked = { guardUnlocked() },
        closeContextMenu = { closeContextMenu() },
        publishState = { st, rev -> publishState(st, revision = rev) },
        handlePersistFailure = { err -> handlePersistFailure(err) },
        showStatus = { msg -> showStatus(msg) },
    )

    private val folderController = FolderController(
        context = context,
        scope = scope,
        rustCore = rustCore,
        stateFile = stateFile,
        uiState = _uiState,
        currentHomePage = { currentHomePage },
        closeContextMenu = { closeContextMenu() },
        launchApp = { entry -> launchApp(entry) },
        updateSettings = { transform -> updateSettings(transform) },
        publishState = { st, rev -> publishState(st, revision = rev) },
        handlePersistFailure = { err -> handlePersistFailure(err) },
        showStatus = { msg -> showStatus(msg) },
    )

    private val layoutDragController = LayoutDragController(
        context = context,
        scope = scope,
        rustCore = rustCore,
        stateFile = stateFile,
        uiState = _uiState,
        isLayoutLocked = { isLayoutLocked() },
        guardUnlocked = { guardUnlocked() },
        closeContextMenu = { closeContextMenu() },
        publishState = { st, rev -> publishState(st, revision = rev) },
        handlePersistFailure = { err, publishFallback -> handlePersistFailure(err, publishFallback) },
        showStatus = { msg -> showStatus(msg) },
    )

    private fun isDarkThemeActive(mode: ThemeMode): Boolean = when (mode) {
        ThemeMode.Light -> false
        ThemeMode.Dark, ThemeMode.Amoled -> true
        ThemeMode.System ->
            (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
    }

    private fun resolveDynamicThemedPair(dark: Boolean): Pair<Int, Int>? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        return try {
            if (dark) {
                context.getColor(android.R.color.system_accent1_800) to
                    context.getColor(android.R.color.system_accent1_100)
            } else {
                context.getColor(android.R.color.system_accent1_100) to
                    context.getColor(android.R.color.system_accent1_900)
            }
        } catch (_: Resources.NotFoundException) {
            null
        }
    }

    private fun buildIconConfig(
        settings: LauncherSettings,
        palette: AccentPalette = _uiState.value.accentPalette,
        themedColor: ThemedIconColor = _uiState.value.themedIconColor,
        themedOverPack: Boolean = _uiState.value.themedOverPack,
        adaptiveNormalize: Boolean = _uiState.value.adaptiveNormalizeIcons,
    ): IconRenderConfig {
        val dark = isDarkThemeActive(settings.themeMode)
        val dynamicPair = if (settings.useDynamicColor) resolveDynamicThemedPair(dark) else null
        val (bg, fg) = themedIconColors(themedColor, palette, dark, dynamicPair)
        return IconRenderConfig(
            shape = settings.iconShape,
            themedIcons = settings.themedIcons,
            themedOverPack = themedOverPack,
            themedBgColor = bg,
            themedFgColor = fg,
            adaptiveNormalizeIcons = adaptiveNormalize,
            iconPackPkg = settings.iconPackPackage,
        )
    }

    fun initialize() = catalogSyncController.initialize()

    private fun findFolderById(state: LauncherState, id: ULong): FolderItem? {
        for (item in state.homeItems) {
            val f = (item.kind as? HomeItemKind.Folder)?.folder
            if (f != null && f.id == id) return f
        }
        for (slot in state.dockItems) {
            val f = (slot as? DockItem.Folder)?.folder
            if (f != null && f.id == id) return f
        }
        return null
    }

    private fun publishState(
        state: LauncherState?,
        ready: Boolean = _uiState.value.ready,
        revision: Long? = null,
    ) {
        if (revision != null) {
            if (revision < lastPublishedRevision) return
            lastPublishedRevision = revision
        }
        if (state == null) {
            _uiState.update { it.copy(ready = ready) }
            return
        }
        val map = state.apps.associateBy { it.key.stableId }
        val hiddenCount = state.apps.count { it.isHidden }
        val showHidden = _uiState.value.showHiddenInDrawer
        val sortedDrawer = state.apps
            .filter { showHidden || !it.isHidden }
            .sortedWith { a, b -> collator.compare(a.displayLabel, b.displayLabel) }

        val topEntries = rustCore.topApps(System.currentTimeMillis(), 8)
            .getOrDefault(emptyList())
            .mapNotNull { map[it.stableId] }
            .filter { showHidden || !it.isHidden }
            .take(4)

        val times = catalogSyncController.packageUpdateTimes
        val recentEntries = state.apps
            .filter { showHidden || !it.isHidden }
            .sortedByDescending { app ->
                maxOf(times[app.key.packageName] ?: 0L, app.lastUpdateTimeMs.toLong())
            }
            .take(4)

        val swipeMap = state.swipeUpActions.associate { it.source.stableId to it.target }
        val refreshedFolder = _uiState.value.openFolder?.let { current ->
            findFolderById(state, current.id)
        }
        val coreSettings = state.settings
        uiPrefs.appLocaleCache = coreSettings.appLocale

        _uiState.update {
            it.copy(
                ready = ready,
                state = state,
                appsByKey = map,
                drawerApps = sortedDrawer,
                topApps = topEntries,
                recentApps = recentEntries,
                hiddenCount = hiddenCount,
                swipeUpMap = swipeMap,
                openFolder = refreshedFolder,
                showAtAGlance = coreSettings.atAGlanceEnabled,
                atAGlanceSlots = coreSettings.atAGlanceSlots,
                accentPalette = coreSettings.accentPalette.toPlatform(),
                themedIconColor = coreSettings.themedIconColor.toPlatform(),
                themedOverPack = coreSettings.themedOverPack,
                uiDensityScale = coreSettings.uiDensityScale.toPlatform(),
                dockStyle = coreSettings.dockStyle.toPlatform(),
                dockAlphaPercent = coreSettings.dockAlphaPercent.toInt(),
                dockBottomOffsetDp = coreSettings.dockBottomOffsetDp.toInt(),
                animationPreset = coreSettings.animationPreset.toPlatform(),
                animationSpeedPercent = coreSettings.animationSpeedPercent.toInt(),
                adaptiveNormalizeIcons = coreSettings.adaptiveNormalizeIcons,
                hideAllLabels = coreSettings.hideAllLabels,
                showFolderChromeInOpen = coreSettings.showFolderChromeInOpen,
                splitSwipeDownEnabled = coreSettings.splitSwipeDownEnabled,
                wallpaperDimPercent = coreSettings.wallpaperDimPercent.toInt(),
            )
        }
    }

    fun onHomeIntent() {
        closeContextMenu()
        _uiState.update {
            it.copy(
                drawerOpen = false,
                searchOpen = false,
                settingsOpen = false,
                settingsInitialRoute = null,
                workspaceMenuOpen = false,
                pageManagerOpen = false,
                widgetPickerOpen = false,
                editingBuiltinWidgetItemId = null,
                renameTarget = null,
                swipeUpPickerSource = null,
                openFolder = null,
                openFolderAnchor = null,
                editingWidgetId = null,
                draggingHomeItem = null,
                homePressCounter = it.homePressCounter + 1,
            )
        }
    }

    fun refreshRuntimeStatuses() {
        val badgeMode = _uiState.value.notificationBadgeMode
        NotificationDotService.setCountingEnabled(badgeMode != NotificationBadgeMode.Off)
        _uiState.update {
            it.copy(
                isDefaultHome = appsManager.isDefaultHome(),
                accessibilityEnabled = LockAccessibilityService.isEnabled(),
                notificationAccessGranted = NotificationDotService.isPermissionGranted(context),
                privateSpace = appsManager.getPrivateSpaceState(),
            )
        }
    }

    fun setNotificationBadgeMode(mode: NotificationBadgeMode) {
        uiPrefs.notificationBadgeMode = mode
        NotificationDotService.setCountingEnabled(mode != NotificationBadgeMode.Off)
        _uiState.update { it.copy(notificationBadgeMode = mode) }
        updateSettings { it.copy(notificationDots = mode != NotificationBadgeMode.Off) }
    }

    fun togglePrivateSpaceLock() {
        val ps = _uiState.value.privateSpace
        val user = ps.userHandle ?: return
        scope.launch {
            withContext(Dispatchers.IO) {
                appsManager.setPrivateSpaceLocked(user, !ps.isLocked)
            }
            delay(250L)
            refreshRuntimeStatuses()
            catalogSyncController.triggerCatalogSync()
        }
    }

    fun dismissDefaultBanner() {
        _uiState.update { it.copy(showDefaultBanner = false) }
    }

    fun setDrawerOpen(open: Boolean) {
        if (open && _uiState.value.state?.settings?.workspaceMode == WorkspaceMode.HomeOnly) {
            return
        }
        _uiState.update {
            it.copy(
                drawerOpen = open,
                searchOpen = if (open) false else it.searchOpen,
                settingsOpen = if (open) false else it.settingsOpen,
                drawerSearchQuery = if (open) it.drawerSearchQuery else "",
                drawerSearchResponse = if (open) it.drawerSearchResponse else SearchResponse(emptyList(), null),
                workspaceMenuOpen = false,
            )
        }
    }

    fun setSearchOpen(open: Boolean) {
        _uiState.update {
            it.copy(
                searchOpen = open,
                settingsOpen = if (open) false else it.settingsOpen,
                searchQuery = if (open) it.searchQuery else "",
                searchResponse = if (open) it.searchResponse else SearchResponse(emptyList(), null),
            )
        }
    }

    fun setSettingsOpen(open: Boolean, initialRoute: SettingsRouteId? = null) {
        closeContextMenu()
        _uiState.update {
            it.copy(
                settingsOpen = open,
                settingsInitialRoute = if (open) initialRoute else null,
                drawerOpen = if (open) false else it.drawerOpen,
                searchOpen = if (open) false else it.searchOpen,
                workspaceMenuOpen = false,
            )
        }
        if (open) {
            refreshInstalledIconPacks()
            refreshRuntimeStatuses()
        }
    }

    fun consumeSettingsInitialRoute() {
        _uiState.update { it.copy(settingsInitialRoute = null) }
    }

    fun setWorkspaceMenuOpen(open: Boolean) {
        _uiState.update { it.copy(workspaceMenuOpen = open) }
    }

    fun setPageManagerOpen(open: Boolean) {
        _uiState.update {
            it.copy(
                pageManagerOpen = open,
                workspaceMenuOpen = if (open) false else it.workspaceMenuOpen,
            )
        }
    }

    fun setEditingBuiltinWidgetItemId(id: ULong?) {
        _uiState.update { it.copy(editingBuiltinWidgetItemId = id) }
    }

    fun setWorkspaceMode(mode: WorkspaceMode) {
        scope.launch {
            rustCore.mutateAndPersist(
                stateFile.absolutePath,
                CoreCommand.SetWorkspaceMode(mode),
            ).onSuccess { tx ->
                val placed = runCatching { PostcardCodec.decodeUShort(tx.payload).toInt() }.getOrDefault(0)
                publishState(tx.snapshot.state, revision = tx.snapshot.revision)
                if (mode == WorkspaceMode.HomeOnly) {
                    _uiState.update { it.copy(drawerOpen = false) }
                    showStatus(context.getString(R.string.workspace_mode_placed_count, placed))
                } else {
                    showStatus(context.getString(R.string.workspace_mode_drawer_restored))
                }
            }.onFailure { err ->
                handlePersistFailure(err)
            }
        }
    }

    fun setAtAGlanceConfig(enabled: Boolean, slots: List<AtAGlanceSlot>) {
        val clean = slots.distinct().take(5)
        uiPrefs.showAtAGlance = enabled
        _uiState.update { it.copy(showAtAGlance = enabled, atAGlanceSlots = clean) }
        scope.launch {
            rustCore.mutateAndPersist(
                stateFile.absolutePath,
                CoreCommand.SetAtAGlanceConfig(enabled, clean),
            ).onSuccess { tx ->
                publishState(tx.snapshot.state, revision = tx.snapshot.revision)
            }.onFailure { err ->
                handlePersistFailure(err)
            }
        }
    }

    fun placeBuiltinWidget(kind: BuiltinWidgetKind, style: BuiltinWidgetStyle) {
        closeWidgetPicker()
        val maxPage = ((_uiState.value.state?.pageCount?.toInt() ?: 1) - 1).coerceAtLeast(0)
        val safePage = currentHomePage.coerceIn(0, maxPage).toUShort()
        val (spanX, spanY) = when (kind) {
            BuiltinWidgetKind.QuickNote -> 2u.toUByte() to 2u.toUByte()
            BuiltinWidgetKind.Clock, BuiltinWidgetKind.Countdown -> 2u.toUByte() to 1u.toUByte()
            BuiltinWidgetKind.Calendar, BuiltinWidgetKind.Battery, BuiltinWidgetKind.FlashlightTile -> 2u.toUByte() to 1u.toUByte()
        }
        val defaultTarget = if (kind == BuiltinWidgetKind.Countdown) {
            System.currentTimeMillis() + 7L * 86_400_000L
        } else {
            null
        }
        val item = BuiltinWidgetItem(
            id = 0UL,
            kind = kind,
            style = style,
            label = "",
            note = "",
            targetEpochMs = defaultTarget,
        )
        scope.launch {
            rustCore.mutateAndPersist(
                stateFile.absolutePath,
                CoreCommand.PlaceBuiltinWidget(item, GridPos(safePage, 0u, 0u, spanX, spanY)),
            ).onSuccess { tx ->
                publishState(tx.snapshot.state, revision = tx.snapshot.revision)
            }.onFailure { err ->
                handlePersistFailure(err)
            }
        }
    }

    fun updateBuiltinWidget(
        homeItemId: ULong,
        kind: BuiltinWidgetKind,
        style: BuiltinWidgetStyle,
        label: String,
        note: String,
        targetEpochMs: Long?,
    ) {
        setEditingBuiltinWidgetItemId(null)
        scope.launch {
            rustCore.mutateAndPersist(
                stateFile.absolutePath,
                CoreCommand.UpdateBuiltinWidget(homeItemId, kind, style, label, note, targetEpochMs),
            ).onSuccess { tx ->
                publishState(tx.snapshot.state, revision = tx.snapshot.revision)
            }.onFailure { err ->
                handlePersistFailure(err)
            }
        }
    }

    fun reorderPages(order: List<Int>) {
        scope.launch {
            rustCore.mutateAndPersist(
                stateFile.absolutePath,
                CoreCommand.ReorderPages(order.map { it.toUShort() }),
            ).onSuccess { tx ->
                publishState(tx.snapshot.state, revision = tx.snapshot.revision)
            }.onFailure { err ->
                handlePersistFailure(err)
            }
        }
    }

    fun deletePageWithRelocate(page: Int, targetPage: Int?) {
        scope.launch {
            rustCore.mutateAndPersist(
                stateFile.absolutePath,
                CoreCommand.DeletePageWithRelocate(page.toUShort(), targetPage?.toUShort()),
            ).onSuccess { tx ->
                publishState(tx.snapshot.state, revision = tx.snapshot.revision)
                showStatus(context.getString(R.string.page_deleted_ok))
            }.onFailure { err ->
                handlePersistFailure(err)
            }
        }
    }

    fun setAppLocale(tag: String, onPersisted: (() -> Unit)? = null) {
        scope.launch {
            rustCore.mutateAndPersist(
                stateFile.absolutePath,
                CoreCommand.SetAppLocale(tag),
            ).onSuccess { tx ->
                publishState(tx.snapshot.state, revision = tx.snapshot.revision)
                onPersisted?.invoke()
                showStatus(context.getString(R.string.lang_applied_restart_hint))
            }.onFailure { err ->
                handlePersistFailure(err)
            }
        }
    }

    fun updateWorkspaceCellSizeDp(cellWidthDp: Float, cellHeightDp: Float) {
        if (!cellWidthDp.isFinite() || !cellHeightDp.isFinite() || cellWidthDp <= 0f || cellHeightDp <= 0f) return
        val cur = _uiState.value
        if (cur.workspaceCellWidthDp != cellWidthDp || cur.workspaceCellHeightDp != cellHeightDp) {
            _uiState.update {
                it.copy(
                    workspaceCellWidthDp = cellWidthDp,
                    workspaceCellHeightDp = cellHeightDp,
                )
            }
        }
    }

    fun openWidgetPicker() = widgetController.openWidgetPicker()

    fun closeWidgetPicker() = widgetController.closeWidgetPicker()

    fun placeBoundWidget(
        widgetId: Int,
        provider: ComponentName,
        spanX: Int,
        spanY: Int,
        preferredPage: Int = currentHomePage,
    ) = widgetController.placeBoundWidget(widgetId, provider, spanX, spanY, preferredPage)

    private fun isLayoutLocked(): Boolean = _uiState.value.state?.settings?.layoutLocked == true

    private fun guardUnlocked(): Boolean {
        if (isLayoutLocked()) {
            showStatus(context.getString(R.string.layout_locked_hint))
            return false
        }
        return true
    }

    fun setLayoutLocked(locked: Boolean) {
        if (locked) {
            _uiState.update {
                it.copy(
                    draggingHomeItem = null,
                    draggingDrawerApp = null,
                    editingWidgetId = null,
                    editingStackItemId = null,
                )
            }
        }
        updateSettings { it.copy(layoutLocked = locked) }
    }

    fun setEditingWidgetId(id: ULong?) = widgetController.setEditingWidgetId(id)

    fun setEditingStackItemId(id: ULong?) = widgetController.setEditingStackItemId(id)

    fun openWidgetPickerForStack(homeItemId: ULong) = widgetController.openWidgetPickerForStack(homeItemId)

    fun clearStackTarget() = widgetController.clearStackTarget()

    fun addWidgetToStack(homeItemId: ULong, widgetId: Int, provider: ComponentName) =
        widgetController.addWidgetToStack(homeItemId, widgetId, provider)

    fun updateWidgetStack(homeItemId: ULong, oldWidgets: List<WidgetSlot>, newWidgets: List<WidgetSlot>, activeIndex: Int) =
        widgetController.updateWidgetStack(homeItemId, oldWidgets, newWidgets, activeIndex)

    fun resizeWidget(item: HomeItem, newSpanX: Int, newSpanY: Int) =
        widgetController.resizeWidget(item, newSpanX, newSpanY)

    fun removeWidgetItem(item: HomeItem) = widgetController.removeWidgetItem(item)

    fun showBindDenied() = widgetController.showBindDenied()

    fun showWidgetLaunchFailed() = widgetController.showWidgetLaunchFailed()

    fun onPinItemIntent(intent: Intent?) {
        val req = appsManager.extractPinItemRequest(intent) ?: return
        _uiState.update { it.copy(pendingPinRequest = req) }
    }

    fun dismissPinRequest() {
        _uiState.update { it.copy(pendingPinRequest = null) }
    }

    fun confirmPendingPinShortcut() {
        val req = _uiState.value.pendingPinRequest ?: return
        _uiState.update { it.copy(pendingPinRequest = null) }
        val info = req.shortcutInfo
        if (!req.isValid || info == null) {
            showStatus(context.getString(R.string.pin_failed))
            return
        }
        val accepted = runCatching { req.accept() }.getOrDefault(false)
        if (!accepted) {
            showStatus(context.getString(R.string.pin_failed))
            return
        }
        val label = info.shortLabel?.toString()?.takeIf { it.isNotBlank() }
            ?: info.longLabel?.toString()?.takeIf { it.isNotBlank() }
            ?: info.id
        val ref = ShortcutRef(
            packageName = info.`package`,
            shortcutId = info.id,
            userSerial = appsManager.userSerialForHandle(info.userHandle),
            label = label,
        )
        val maxPage = ((_uiState.value.state?.pageCount?.toInt() ?: 1) - 1).coerceAtLeast(0)
        val safePage = currentHomePage.coerceIn(0, maxPage).toUShort()
        scope.launch {
            val res = rustCore.mutateAndPersist(
                stateFile.absolutePath,
                CoreCommand.PlaceHomeItem(HomeItemKind.Shortcut(ref), GridPos(safePage, 0u, 0u)),
            )
            res.onSuccess { tx ->
                publishState(tx.snapshot.state, revision = tx.snapshot.revision)
            }.onFailure { err ->
                handlePersistFailure(err)
            }
        }
    }

    fun launchPinnedShortcut(ref: ShortcutRef) {
        appsManager.launchShortcutByRef(ref).onFailure {
            showStatus(context.getString(R.string.shortcut_launch_failed))
        }
    }

    fun requestRemoveShortcut(item: HomeItem, ref: ShortcutRef) {
        _uiState.update { it.copy(shortcutRemoveTarget = item to ref) }
    }

    fun dismissRemoveShortcut() {
        _uiState.update { it.copy(shortcutRemoveTarget = null) }
    }

    fun confirmRemoveShortcut() {
        val target = _uiState.value.shortcutRemoveTarget ?: return
        _uiState.update { it.copy(shortcutRemoveTarget = null) }
        removeHomeItem(target.first)
    }

    fun refreshInstalledIconPacks() {
        scope.launch {
            val packs = withContext(Dispatchers.IO) { iconPackManager.listInstalledIconPacks() }
            _uiState.update { it.copy(installedIconPacks = packs) }
        }
    }

    private fun refreshIconStyleOnly(
        palette: AccentPalette = _uiState.value.accentPalette,
        themedColor: ThemedIconColor = _uiState.value.themedIconColor,
        themedOverPack: Boolean = _uiState.value.themedOverPack,
        adaptiveNormalize: Boolean = _uiState.value.adaptiveNormalizeIcons,
    ) {
        val targetState = _uiState.value.state ?: return
        scope.launch {
            val (loadedPack, cfg) = withContext(Dispatchers.IO) {
                val pack = _uiState.value.activeIconPack
                val renderCfg = buildIconConfig(
                    settings = targetState.settings,
                    palette = palette,
                    themedColor = themedColor,
                    themedOverPack = themedOverPack,
                    adaptiveNormalize = adaptiveNormalize,
                )
                iconCache.updateStyle(renderCfg, pack)
                pack to renderCfg
            }
            val nextEpoch = _uiState.value.iconThemeEpoch + 1
            _uiState.update {
                it.copy(
                    activeIconPack = loadedPack,
                    iconThemeEpoch = nextEpoch,
                    iconStyleSignature = cfg.signature,
                    themedBgColor = cfg.themedBgColor,
                    themedFgColor = cfg.themedFgColor,
                )
            }
            val latestState = _uiState.value.state ?: targetState
            catalogSyncController.preloadIconsInBackground(latestState, loadedPack, nextEpoch, cfg.signature)
        }
    }

    fun updateSettings(transform: (LauncherSettings) -> LauncherSettings) {
        val current = _uiState.value.state?.settings ?: return
        val next = transform(current)
        val packChanged = next.iconPackPackage != current.iconPackPackage
        val styleChanged = packChanged ||
            next.iconShape != current.iconShape ||
            next.themedIcons != current.themedIcons ||
            next.themeMode != current.themeMode ||
            next.useDynamicColor != current.useDynamicColor

        scope.launch {
            val txRes = rustCore.mutateAndPersist(
                stateFile.absolutePath,
                CoreCommand.ReplaceSettings(next),
            )
            val tx = txRes.getOrNull()
            val txErr = txRes.exceptionOrNull()
            val updatedState = tx?.snapshot?.state ?: (txErr as? PersistStateException)?.snapshot?.state
            val updatedRev = tx?.snapshot?.revision ?: (txErr as? PersistStateException)?.snapshot?.revision
            if (txErr != null) {
                handlePersistFailure(txErr, publishFallback = false)
            }
            if (updatedState == null) return@launch

            val (loadedPack, cfg) = withContext(Dispatchers.IO) {
                val pack = if (packChanged) {
                    iconPackManager.loadPack(next.iconPackPackage)
                } else {
                    _uiState.value.activeIconPack
                }
                val renderCfg = if (styleChanged) {
                    buildIconConfig(next).also { iconCache.updateStyle(it, pack) }
                } else {
                    null
                }
                pack to renderCfg
            }
            if (styleChanged && cfg != null) {
                val nextEpoch = _uiState.value.iconThemeEpoch + 1
                _uiState.update {
                    it.copy(
                        activeIconPack = loadedPack,
                        iconThemeEpoch = nextEpoch,
                        iconStyleSignature = cfg.signature,
                        themedBgColor = cfg.themedBgColor,
                        themedFgColor = cfg.themedFgColor,
                    )
                }
                publishState(updatedState, revision = updatedRev)
                catalogSyncController.preloadIconsInBackground(updatedState, loadedPack, nextEpoch, cfg.signature)
            } else {
                publishState(updatedState, revision = updatedRev)
            }
        }
    }

    fun resizeGrid(columns: Int, rows: Int, dockSlots: Int) {
        val newGrid = GridConfig(columns.toUByte(), rows.toUByte(), dockSlots.toUByte())
        scope.launch {
            val res = rustCore.mutateAndPersist(
                stateFile.absolutePath,
                CoreCommand.ResizeGrid(newGrid),
            )
            res.onSuccess { tx ->
                publishState(tx.snapshot.state, revision = tx.snapshot.revision)
            }.onFailure { err ->
                handlePersistFailure(err)
            }
        }
    }

    fun setDockRows(rows: Int) {
        val safe = rows.coerceIn(1, 2)
        scope.launch {
            rustCore.mutateAndPersist(
                stateFile.absolutePath,
                CoreCommand.SetDockRows(safe.toUByte()),
            ).onSuccess { tx ->
                publishState(tx.snapshot.state, revision = tx.snapshot.revision)
            }.onFailure { err ->
                handlePersistFailure(err)
            }
        }
    }

    fun addEmptyPage() {
        setWorkspaceMenuOpen(false)
        scope.launch {
            rustCore.mutateAndPersist(
                stateFile.absolutePath,
                CoreCommand.AddEmptyPage,
            ).onSuccess { tx ->
                val count = runCatching { PostcardCodec.decodeUShort(tx.payload).toInt() }
                    .getOrElse { tx.snapshot.state.pageCount.toInt() }
                publishState(tx.snapshot.state, revision = tx.snapshot.revision)
                showStatus(context.getString(R.string.page_added_ok, count))
            }.onFailure { err ->
                handlePersistFailure(err)
            }
        }
    }

    fun deleteEmptyPage(page: Int) {
        setWorkspaceMenuOpen(false)
        scope.launch {
            rustCore.mutateAndPersist(
                stateFile.absolutePath,
                CoreCommand.DeleteEmptyPage(page.toUShort()),
            ).onSuccess { tx ->
                publishState(tx.snapshot.state, revision = tx.snapshot.revision)
                showStatus(context.getString(R.string.page_deleted_ok))
            }.onFailure { err ->
                handlePersistFailure(err)
            }
        }
    }

    fun setDefaultPage(page: Int) {
        setWorkspaceMenuOpen(false)
        scope.launch {
            rustCore.mutateAndPersist(
                stateFile.absolutePath,
                CoreCommand.SetDefaultPage(page.toUShort()),
            ).onSuccess { tx ->
                publishState(tx.snapshot.state, revision = tx.snapshot.revision)
                showStatus(context.getString(R.string.default_page_set_ok, page + 1))
            }.onFailure { err ->
                handlePersistFailure(err)
            }
        }
    }

    fun setShowAtAGlance(enabled: Boolean) {
        setAtAGlanceConfig(enabled, _uiState.value.atAGlanceSlots)
    }

    fun setDoubleTapAction(action: GestureAction) {
        uiPrefs.doubleTapAction = action
        uiPrefs.gesturesV2Migrated = true
        _uiState.update { it.copy(doubleTapAction = action) }
        val lockEnabled = action == GestureAction.LockScreen
        if (_uiState.value.state?.settings?.doubleTapLock != lockEnabled) {
            updateSettings { it.copy(doubleTapLock = lockEnabled) }
        }
    }

    fun setSwipeDownAction(action: GestureAction) {
        uiPrefs.swipeDownAction = action
        _uiState.update { it.copy(swipeDownAction = action) }
    }

    fun setSwipeUpAction(action: GestureAction) {
        uiPrefs.swipeUpAction = action
        _uiState.update { it.copy(swipeUpAction = action) }
    }

    fun setSplitSwipeDownEnabled(enabled: Boolean) {
        uiPrefs.splitSwipeDownEnabled = enabled
        _uiState.update { it.copy(splitSwipeDownEnabled = enabled) }
        updateSettings { it.copy(splitSwipeDownEnabled = enabled) }
    }

    fun setSwipeDownLeftAction(action: GestureAction) {
        uiPrefs.swipeDownLeftAction = action
        _uiState.update { it.copy(swipeDownLeftAction = action) }
    }

    fun setSwipeDownRightAction(action: GestureAction) {
        uiPrefs.swipeDownRightAction = action
        _uiState.update { it.copy(swipeDownRightAction = action) }
    }

    fun setSwipeLeftAction(action: GestureAction) {
        uiPrefs.swipeLeftAction = action
        _uiState.update { it.copy(swipeLeftAction = action) }
    }

    fun setSwipeRightAction(action: GestureAction) {
        uiPrefs.swipeRightAction = action
        _uiState.update { it.copy(swipeRightAction = action) }
    }

    fun setControlPanelOpen(open: Boolean) {
        _uiState.update { it.copy(controlPanelOpen = open, workspaceMenuOpen = if (open) false else it.workspaceMenuOpen) }
    }

    fun setControlPanelTiles(tiles: List<String>) {
        val cleaned = tiles.distinct()
        uiPrefs.controlPanelTiles = cleaned
        _uiState.update { it.copy(controlPanelTiles = cleaned) }
    }

    fun setControlPanelApps(apps: List<String>) {
        val cleaned = apps.distinct()
        uiPrefs.controlPanelApps = cleaned
        _uiState.update { it.copy(controlPanelApps = cleaned) }
    }

    fun setDockAlphaPercent(percent: Int) {
        val safe = percent.coerceIn(0, 100)
        uiPrefs.dockAlphaPercent = safe
        _uiState.update { it.copy(dockAlphaPercent = safe) }
        updateSettings { it.copy(dockAlphaPercent = safe.toUByte()) }
    }

    fun setDockBottomOffsetDp(offsetDp: Int) {
        val safe = offsetDp.coerceIn(0, 32)
        uiPrefs.dockBottomOffsetDp = safe
        _uiState.update { it.copy(dockBottomOffsetDp = safe) }
        updateSettings { it.copy(dockBottomOffsetDp = safe.toUByte()) }
    }

    fun setUiDensityScale(scale: UiDensityScale) {
        uiPrefs.uiDensityScale = scale
        _uiState.update { it.copy(uiDensityScale = scale) }
        updateSettings { it.copy(uiDensityScale = scale.toCore()) }
    }

    fun setShowFolderChromeInOpen(show: Boolean) {
        uiPrefs.showFolderChromeInOpen = show
        _uiState.update { it.copy(showFolderChromeInOpen = show) }
        updateSettings { it.copy(showFolderChromeInOpen = show) }
    }

    fun setHideAllLabels(hide: Boolean) {
        uiPrefs.hideAllLabels = hide
        _uiState.update { it.copy(hideAllLabels = hide) }
        updateSettings { it.copy(hideAllLabels = hide) }
    }

    fun setAnimationPreset(preset: AnimationPreset) {
        uiPrefs.animationPreset = preset
        _uiState.update { it.copy(animationPreset = preset) }
        updateSettings { it.copy(animationPreset = preset.toCore()) }
    }

    fun setAnimationSpeedPercent(percent: Int) {
        val safe = percent.coerceIn(50, 150)
        uiPrefs.animationSpeedPercent = safe
        _uiState.update { it.copy(animationSpeedPercent = safe) }
        updateSettings { it.copy(animationSpeedPercent = safe.toUByte()) }
    }

    fun setAdaptiveNormalizeIcons(enabled: Boolean) {
        uiPrefs.adaptiveNormalizeIcons = enabled
        _uiState.update { it.copy(adaptiveNormalizeIcons = enabled) }
        updateSettings { it.copy(adaptiveNormalizeIcons = enabled) }
        refreshIconStyleOnly(adaptiveNormalize = enabled)
    }

    fun setInLauncherIslandEnabled(enabled: Boolean) {
        uiPrefs.inLauncherIslandEnabled = enabled
        _uiState.update { it.copy(inLauncherIslandEnabled = enabled) }
    }

    fun setInLauncherAssistiveEnabled(enabled: Boolean) {
        uiPrefs.inLauncherAssistiveEnabled = enabled
        _uiState.update { it.copy(inLauncherAssistiveEnabled = enabled) }
    }

    fun setInLauncherBubbleEnabled(enabled: Boolean) {
        uiPrefs.inLauncherBubbleEnabled = enabled
        _uiState.update { it.copy(inLauncherBubbleEnabled = enabled) }
    }

    fun setAssistiveTouchPosition(edgeRight: Boolean, yFractionPercent: Int) {
        val safeY = yFractionPercent.coerceIn(12, 85)
        uiPrefs.assistiveTouchEdgeRight = edgeRight
        uiPrefs.assistiveTouchYFractionPercent = safeY
        _uiState.update { it.copy(assistiveTouchEdgeRight = edgeRight, assistiveTouchYFractionPercent = safeY) }
    }

    fun triggerRestartLauncher() {
        restartLauncher(context)
    }

    fun setDrawerColumns(columns: Int) {
        uiPrefs.drawerColumns = columns
        _uiState.update { it.copy(drawerColumns = if (columns in 3..6) columns else 0) }
    }

    fun setShowDrawerSuggested(show: Boolean) {
        uiPrefs.showDrawerSuggested = show
        _uiState.update { it.copy(showDrawerSuggested = show) }
    }

    fun setShowDrawerRecent(show: Boolean) {
        uiPrefs.showDrawerRecent = show
        _uiState.update { it.copy(showDrawerRecent = show) }
    }

    fun setDrawerBottomAligned(enabled: Boolean) {
        uiPrefs.drawerBottomAligned = enabled
        _uiState.update { it.copy(drawerBottomAligned = enabled) }
    }

    fun openSettingsAt(route: SettingsRouteId) {
        _uiState.update {
            it.copy(
                searchOpen = false,
                drawerOpen = false,
                settingsInitialRoute = route,
                settingsOpen = true,
            )
        }
    }

    fun selectDrawerTag(tagId: String?) = tagController.selectDrawerTag(tagId)

    fun createDrawerTag(name: String, colorArgb: Int) = tagController.createDrawerTag(name, colorArgb)

    fun deleteDrawerTag(tagId: String) = tagController.deleteDrawerTag(tagId)

    fun openAppTagDialog(entry: AppCatalogEntry) = tagController.openAppTagDialog(entry)

    fun dismissAppTagDialog() = tagController.dismissAppTagDialog()

    fun toggleAppTag(entry: AppCatalogEntry, tagId: String) = tagController.toggleAppTag(entry, tagId)

    fun acceptCategorySuggestion(categoryName: String, colorArgb: Int) =
        tagController.acceptCategorySuggestion(categoryName, colorArgb)

    fun setDrawerRowSpacingDp(dp: Int) {
        val safe = dp.coerceIn(8, 28)
        uiPrefs.drawerRowSpacingDp = safe
        _uiState.update { it.copy(drawerRowSpacingDp = safe) }
    }

    fun setDrawerLabelSizeSp(sp: Int) {
        val safe = sp.coerceIn(10, 15)
        uiPrefs.drawerLabelSizeSp = safe
        _uiState.update { it.copy(drawerLabelSizeSp = safe) }
    }

    fun setPageTransition(effect: PageTransitionEffect) {
        uiPrefs.pageTransitionEffect = effect
        _uiState.update { it.copy(pageTransitionEffect = effect) }
    }

    fun setDockStyle(style: DockStyle) {
        uiPrefs.dockStyle = style
        _uiState.update { it.copy(dockStyle = style) }
        updateSettings { it.copy(dockStyle = style.toCore()) }
    }

    fun setShowHomeSearchBar(show: Boolean) {
        uiPrefs.showHomeSearchBar = show
        _uiState.update { it.copy(showHomeSearchBar = show) }
    }

    fun setWallpaperDimPercent(percent: Int) {
        val safe = percent.coerceIn(0, 60)
        uiPrefs.wallpaperDimPercent = safe
        _uiState.update { it.copy(wallpaperDimPercent = safe) }
        updateSettings { it.copy(wallpaperDimPercent = safe.toUByte()) }
    }

    fun setAccentPalette(palette: AccentPalette) {
        uiPrefs.accentPalette = palette
        _uiState.update { it.copy(accentPalette = palette) }
        updateSettings { it.copy(accentPalette = palette.toCore()) }
        refreshIconStyleOnly(palette = palette)
    }

    fun setThemedIconColor(color: ThemedIconColor) {
        uiPrefs.themedIconColor = color
        _uiState.update { it.copy(themedIconColor = color) }
        updateSettings { it.copy(themedIconColor = color.toCore()) }
        refreshIconStyleOnly(themedColor = color)
    }

    fun setThemedOverPack(enabled: Boolean) {
        uiPrefs.themedOverPack = enabled
        _uiState.update { it.copy(themedOverPack = enabled) }
        updateSettings { it.copy(themedOverPack = enabled) }
        refreshIconStyleOnly(themedOverPack = enabled)
    }

    fun exportBackupToUri(uri: Uri) = backupController.exportBackupToUri(uri)

    fun importBackupFromUri(uri: Uri) = backupController.importBackupFromUri(uri)

    fun openAccessibilitySettings() {
        try {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            showStatus(context.getString(R.string.error_generic, "Settings"))
        } catch (_: SecurityException) {
            showStatus(context.getString(R.string.error_generic, "Settings"))
        }
    }

    fun openNotificationListenerSettings() {
        try {
            val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            showStatus(context.getString(R.string.error_generic, "Notifications"))
        } catch (_: SecurityException) {
            showStatus(context.getString(R.string.error_generic, "Notifications"))
        }
    }

    fun openHomeSettings() {
        try {
            val intent = Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            showStatus(context.getString(R.string.error_generic, "Home"))
        } catch (_: SecurityException) {
            showStatus(context.getString(R.string.error_generic, "Home"))
        }
    }

    fun onWorkspaceDoubleTap() = executeGesture(_uiState.value.doubleTapAction)

    fun onWorkspaceSwipeDown() = executeGesture(_uiState.value.swipeDownAction)

    fun onWorkspaceSwipeDownSplit(isLeftHalf: Boolean) {
        val st = _uiState.value
        val action = if (st.splitSwipeDownEnabled) {
            if (isLeftHalf) st.swipeDownLeftAction else st.swipeDownRightAction
        } else {
            st.swipeDownAction
        }
        executeGesture(action)
    }

    fun onWorkspaceSwipeLeft() = executeGesture(_uiState.value.swipeLeftAction)

    fun onWorkspaceSwipeRight() = executeGesture(_uiState.value.swipeRightAction)

    fun onWorkspaceSwipeUp() = executeGesture(_uiState.value.swipeUpAction)

    fun executeControlPanelAction(action: GestureAction) = executeGesture(action)

    @SuppressLint("WrongConstant")
    private fun executeGesture(action: GestureAction) {
        when (action) {
            GestureAction.None -> Unit
            GestureAction.Search -> setSearchOpen(true)
            GestureAction.Drawer -> setDrawerOpen(true)
            GestureAction.ControlPanel -> setControlPanelOpen(true)
            GestureAction.Notifications -> {
                if (LockAccessibilityService.expandNotifications()) return
                val expanded = runCatching {
                    val sb = context.getSystemService("statusbar") ?: return@runCatching false
                    val method = sb.javaClass.getMethod("expandNotificationsPanel")
                    method.invoke(sb)
                    true
                }.getOrDefault(false)
                if (!expanded) {
                    showStatus(context.getString(R.string.pref_notifications_hint))
                }
            }
            GestureAction.LockScreen -> {
                if (!LockAccessibilityService.lockScreen()) {
                    showStatus(context.getString(R.string.pref_accessibility_status_off))
                }
            }
            GestureAction.Flashlight -> {
                if (!torchController.toggle()) {
                    showStatus(context.getString(R.string.torch_unavailable))
                }
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        searchJob?.cancel()
        if (query.isBlank()) {
            _uiState.update {
                it.copy(
                    searchResponse = SearchResponse(emptyList(), null),
                    searchShortcuts = emptyList(),
                    searchSettingsHits = emptyList(),
                )
            }
            return
        }
        searchJob = scope.launch {
            delay(35L)
            val (response, settingsHits, shortcuts) = withContext(Dispatchers.Default) {
                val appResp = rustCore.search(query, System.currentTimeMillis(), 24)
                    .getOrDefault(SearchResponse(emptyList(), null))
                val setHits = rustCore.searchSettings(query, 4)
                    .getOrDefault(SettingsSearchResponse(emptyList(), emptyList()))
                    .hits
                val scList = withContext(Dispatchers.IO) {
                    appResp.hits.take(2).flatMap { hit ->
                        appsManager.loadShortcuts(hit.key, maxCount = 2)
                    }.take(4)
                }
                Triple(appResp, setHits, scList)
            }
            if (isActive && _uiState.value.searchQuery == query) {
                _uiState.update {
                    it.copy(
                        searchResponse = response,
                        searchSettingsHits = settingsHits,
                        searchShortcuts = shortcuts,
                    )
                }
            }
        }
    }

    fun updateDrawerSearchQuery(query: String) {
        _uiState.update { it.copy(drawerSearchQuery = query) }
        drawerSearchJob?.cancel()
        if (query.isBlank()) {
            _uiState.update { it.copy(drawerSearchResponse = SearchResponse(emptyList(), null)) }
            return
        }
        drawerSearchJob = scope.launch {
            delay(35L)
            val response = withContext(Dispatchers.Default) {
                rustCore.search(query, System.currentTimeMillis(), 40)
                    .getOrDefault(SearchResponse(emptyList(), null))
            }
            if (isActive && _uiState.value.drawerSearchQuery == query) {
                _uiState.update { it.copy(drawerSearchResponse = response) }
            }
        }
    }

    suspend fun searchSettings(query: String, limit: Int = 20): SettingsSearchResponse =
        withContext(Dispatchers.Default) {
            rustCore.searchSettings(query, limit)
                .getOrDefault(SettingsSearchResponse(emptyList(), emptyList()))
        }

    fun toggleSearchBarPosition() {
        updateSettings { it.copy(searchBarBottom = !it.searchBarBottom) }
    }

    fun toggleShowHiddenInDrawer() {
        _uiState.update { it.copy(showHiddenInDrawer = !it.showHiddenInDrawer) }
        publishState(_uiState.value.state, revision = lastPublishedRevision.takeIf { it >= 0L })
    }

    fun launchTopSearchHit() {
        val topKey = _uiState.value.searchResponse.hits.firstOrNull()?.key ?: return
        val entry = _uiState.value.appsByKey[topKey.stableId] ?: return
        launchApp(entry)
    }

    fun launchTopDrawerSearchHit() {
        val topKey = _uiState.value.drawerSearchResponse.hits.firstOrNull()?.key ?: return
        val entry = _uiState.value.appsByKey[topKey.stableId] ?: return
        launchApp(entry)
    }

    fun launchApp(entry: AppCatalogEntry, sourceAnchor: AnchorRect? = null, sourceView: View? = null) {
        appsManager.launchApp(entry.key, entry.isArchived, sourceAnchor, sourceView)
            .onSuccess { unarchiveRequested ->
                if (unarchiveRequested) {
                    showStatus(context.getString(R.string.error_unarchive_started))
                } else {
                    _uiState.update { it.copy(drawerOpen = false, searchOpen = false, openFolder = null) }
                    scope.launch {
                        if (persistenceBlocked) {
                            rustCore.recordLaunchInMemory(entry.key, System.currentTimeMillis())
                        } else {
                            rustCore.mutateAndPersist(
                                stateFile.absolutePath,
                                CoreCommand.RecordLaunch(entry.key, System.currentTimeMillis().toULong()),
                            ).onFailure { err ->
                                handlePersistFailure(err, publishFallback = false)
                            }
                        }
                    }
                }
            }.onFailure { err ->
                showStatus(context.getString(R.string.error_generic, err.message ?: ""))
            }
    }

    fun onFolderTap(folder: FolderItem, anchor: AnchorRect? = null) =
        folderController.onFolderTap(folder, anchor)

    fun openFolder(folder: FolderItem?, anchor: AnchorRect? = null) =
        folderController.openFolder(folder, anchor)

    fun openRenameAppDialog(entry: AppCatalogEntry) {
        closeContextMenu()
        _uiState.update { it.copy(renameTarget = RenameTarget.App(entry)) }
    }

    fun openRenameFolderDialog(folder: FolderItem) {
        closeContextMenu()
        _uiState.update { it.copy(renameTarget = RenameTarget.Folder(folder)) }
    }

    fun dismissRenameDialog() {
        _uiState.update { it.copy(renameTarget = null) }
    }

    fun submitRename(target: RenameTarget, newName: String) {
        _uiState.update { it.copy(renameTarget = null) }
        val clean = newName.trim()
        val cmd = when (target) {
            is RenameTarget.App -> CoreCommand.SetCustomLabel(target.entry.key, clean.ifEmpty { null })
            is RenameTarget.Folder -> if (clean.isEmpty()) return else CoreCommand.RenameFolder(target.folder.id, clean)
        }
        scope.launch {
            rustCore.mutateAndPersist(stateFile.absolutePath, cmd)
                .onSuccess { tx -> publishState(tx.snapshot.state, revision = tx.snapshot.revision) }
                .onFailure { err -> handlePersistFailure(err) }
        }
    }

    fun toggleFolderCoverMode(folder: FolderItem) =
        folderController.toggleFolderCoverMode(folder)

    fun updateFolderStyle(
        folderId: ULong,
        previewStyle: FolderPreviewStyle,
        shape: FolderShape,
        bgColorArgb: UInt?,
        bgAlphaPercent: UByte,
        openColumns: UByte,
        showLabelsInOpen: Boolean?,
        sortMode: FolderSortMode,
    ) = folderController.updateFolderStyle(
        folderId = folderId,
        previewStyle = previewStyle,
        shape = shape,
        bgColorArgb = bgColorArgb,
        bgAlphaPercent = bgAlphaPercent,
        openColumns = openColumns,
        showLabelsInOpen = showLabelsInOpen,
        sortMode = sortMode,
    )

    fun setFolderApps(folderId: ULong, apps: List<AppKey>) =
        folderController.setFolderApps(folderId, apps)

    fun removeAppFromFolder(folder: FolderItem, entry: AppCatalogEntry) =
        folderController.removeAppFromFolder(folder, entry)

    fun extractAppFromFolderToHome(folder: FolderItem, entry: AppCatalogEntry) =
        folderController.extractAppFromFolderToHome(folder, entry)

    fun setDefaultFolderPreview(style: FolderPreviewStyle) =
        folderController.setDefaultFolderPreview(style)

    fun setDefaultFolderShape(shape: FolderShape) =
        folderController.setDefaultFolderShape(shape)

    fun setDefaultFolderColumns(columns: Int) =
        folderController.setDefaultFolderColumns(columns)

    fun openSwipeUpPicker(entry: AppCatalogEntry) {
        closeContextMenu()
        _uiState.update { it.copy(swipeUpPickerSource = entry) }
    }

    fun dismissSwipeUpPicker() {
        _uiState.update { it.copy(swipeUpPickerSource = null) }
    }

    fun setSwipeUpTarget(source: AppCatalogEntry, target: AppCatalogEntry?) {
        _uiState.update { it.copy(swipeUpPickerSource = null) }
        scope.launch {
            rustCore.mutateAndPersist(
                stateFile.absolutePath,
                CoreCommand.SetSwipeUpAction(source.key, target?.key),
            ).onSuccess { tx ->
                publishState(tx.snapshot.state, revision = tx.snapshot.revision)
                showStatus(
                    context.getString(
                        if (target != null) R.string.swipe_up_saved_ok else R.string.swipe_up_cleared_ok,
                    ),
                )
            }.onFailure { err ->
                handlePersistFailure(err)
            }
        }
    }

    fun launchSwipeUpAction(source: AppCatalogEntry) {
        val targetKey = _uiState.value.swipeUpMap[source.key.stableId] ?: return
        val targetEntry = _uiState.value.appsByKey[targetKey.stableId] ?: return
        launchApp(targetEntry)
    }

    fun openContextMenu(target: ContextMenuTarget) {
        _uiState.update { it.copy(contextMenuTarget = target, contextMenuShortcuts = emptyList()) }
        val appKey = when (target) {
            is ContextMenuTarget.AppFromHome -> target.entry.key
            is ContextMenuTarget.AppFromDrawer -> target.entry.key
            is ContextMenuTarget.AppFromDock -> target.entry.key
            is ContextMenuTarget.AppFromFolder -> target.entry.key
            is ContextMenuTarget.FolderFromHome, is ContextMenuTarget.FolderFromDock -> null
        }
        if (appKey != null) {
            scope.launch {
                val shortcuts = withContext(Dispatchers.IO) { appsManager.loadShortcuts(appKey) }
                if (_uiState.value.contextMenuTarget == target) {
                    _uiState.update { it.copy(contextMenuShortcuts = shortcuts) }
                }
            }
        }
    }

    fun closeContextMenu() {
        _uiState.update { it.copy(contextMenuTarget = null, contextMenuShortcuts = emptyList()) }
    }

    fun launchShortcut(item: AppShortcutItem) {
        closeContextMenu()
        appsManager.launchShortcut(item.info).onFailure { err ->
            showStatus(context.getString(R.string.error_generic, err.message ?: ""))
        }
    }

    @Volatile
    private var lastPublishedRevision: Long = -1L
    @Volatile
    private var currentHomePage: Int = 0
    @Volatile
    private var persistenceBlocked: Boolean = false

    fun setCurrentHomePage(page: Int) {
        currentHomePage = page.coerceAtLeast(0)
    }

    fun getCurrentHomePage(): Int = currentHomePage

    fun startDraggingHomeItem(item: HomeItem) = layoutDragController.startDraggingHomeItem(item)

    fun startDraggingDrawerApp(entry: AppCatalogEntry) = layoutDragController.startDraggingDrawerApp(entry)

    fun dropDraggingDrawerAppOnCell(targetPos: GridPos) = layoutDragController.dropDraggingDrawerAppOnCell(targetPos)

    fun dropDrawerAppDirectly(entry: AppCatalogEntry, targetPos: GridPos) = layoutDragController.dropDrawerAppDirectly(entry, targetPos)

    fun cancelDragging() = layoutDragController.cancelDragging()

    fun dropDraggingItemOnCell(targetPos: GridPos) = layoutDragController.dropDraggingItemOnCell(targetPos)

    fun addAppToHome(entry: AppCatalogEntry, page: Int = currentHomePage) =
        layoutDragController.addAppToHome(entry, page)

    fun removeHomeItem(item: HomeItem) = layoutDragController.removeHomeItem(item)

    fun pinAppToDock(entry: AppCatalogEntry) = layoutDragController.pinAppToDock(entry)

    fun unpinDockSlot(slot: Int) = layoutDragController.unpinDockSlot(slot)

    fun toggleAppHidden(entry: AppCatalogEntry) {
        closeContextMenu()
        scope.launch {
            val res = rustCore.mutateAndPersist(
                stateFile.absolutePath,
                CoreCommand.SetAppHidden(entry.key, !entry.isHidden),
            )
            res.onSuccess { tx ->
                publishState(tx.snapshot.state, revision = tx.snapshot.revision)
            }.onFailure { err ->
                handlePersistFailure(err)
            }
        }
    }

    private fun handlePersistFailure(err: Throwable, publishFallback: Boolean = true) {
        if (err is PersistStateException) {
            if (publishFallback && err.snapshot != null) {
                publishState(err.snapshot.state, revision = err.snapshot.revision)
            }
            showStatus(context.getString(R.string.state_save_failed, err.message ?: ""))
        } else {
            showStatus(context.getString(R.string.error_generic, err.message ?: ""))
        }
    }

    fun openAppInfo(entry: AppCatalogEntry) {
        closeContextMenu()
        appsManager.openAppInfo(entry.key)
    }

    fun canUninstall(entry: AppCatalogEntry): Boolean = appsManager.canUninstall(entry.key)

    fun uninstallApp(entry: AppCatalogEntry) {
        closeContextMenu()
        appsManager.requestUninstall(entry.key).onFailure { err ->
            showStatus(context.getString(R.string.error_generic, err.message ?: ""))
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun notifyStatus(message: String) = showStatus(message)

    fun applyExternalSnapshot(snapshot: CoreSnapshot) {
        scope.launch {
            publishState(snapshot.state, revision = snapshot.revision)
        }
    }

    private fun showStatus(message: String) {
        _uiState.update { it.copy(statusMessage = message) }
    }

    fun destroy() {
        catalogSyncController.destroy()
        scope.cancel()
    }
}
