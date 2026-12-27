package com.hafif.launcher.ui

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.pm.LauncherApps
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import com.hafif.launcher.R
import com.hafif.launcher.bridge.AppCatalogEntry
import com.hafif.launcher.bridge.AppEntry
import com.hafif.launcher.bridge.AppKey
import com.hafif.launcher.bridge.DockItem
import com.hafif.launcher.bridge.FolderItem
import com.hafif.launcher.bridge.FolderSortMode
import com.hafif.launcher.bridge.FolderShape
import com.hafif.launcher.bridge.FolderPreviewStyle
import com.hafif.launcher.bridge.GridConfig
import com.hafif.launcher.bridge.GridPos
import com.hafif.launcher.bridge.HomeItem
import com.hafif.launcher.bridge.HomeItemKind
import com.hafif.launcher.bridge.LauncherSettings
import com.hafif.launcher.bridge.LauncherState
import com.hafif.launcher.bridge.ShortcutRef
import com.hafif.launcher.bridge.RecoveryStatus
import com.hafif.launcher.bridge.PersistStateException
import com.hafif.launcher.bridge.PostcardCodec
import com.hafif.launcher.bridge.CoreCommand
import com.hafif.launcher.bridge.RustCore
import com.hafif.launcher.bridge.SearchResponse
import com.hafif.launcher.bridge.SettingsRouteId
import com.hafif.launcher.bridge.SettingsSearchHit
import com.hafif.launcher.bridge.SettingsSearchResponse
import com.hafif.launcher.bridge.ThemeMode
import com.hafif.launcher.bridge.WidgetSlot
import com.hafif.launcher.cache.IconCache
import com.hafif.launcher.cache.IconRenderConfig
import com.hafif.launcher.platform.AccentPalette
import com.hafif.launcher.platform.AppShortcutItem
import com.hafif.launcher.platform.DockStyle
import com.hafif.launcher.platform.DrawerTag
import com.hafif.launcher.platform.GestureAction
import com.hafif.launcher.platform.IconPackManager
import com.hafif.launcher.platform.InstalledIconPack
import com.hafif.launcher.platform.LauncherAppsManager
import com.hafif.launcher.platform.LauncherWidgetHost
import com.hafif.launcher.platform.LoadedIconPack
import com.hafif.launcher.platform.LockAccessibilityService
import com.hafif.launcher.platform.NotificationDotService
import com.hafif.launcher.platform.PrivateSpaceState
import com.hafif.launcher.platform.NotificationBadgeMode
import com.hafif.launcher.platform.PageTransitionEffect
import com.hafif.launcher.platform.ThemedIconColor
import com.hafif.launcher.platform.TorchController
import com.hafif.launcher.platform.UiPreferences
import com.hafif.launcher.platform.WidgetProviderOption
import com.hafif.launcher.ui.theme.themedIconColors
import java.io.File
import java.text.Collator
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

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
    val widgetPickerOpen: Boolean = false,
    val installedWidgets: List<WidgetProviderOption> = emptyList(),
    val editingWidgetId: ULong? = null,
    val editingStackItemId: ULong? = null,
    val stackTargetHomeItemId: ULong? = null,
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
    val swipeUpMap: Map<String, AppKey> = emptyMap(),
    val iconThemeEpoch: Int = 0,
    val iconStyleSignature: String = "",
    val activeIconPack: LoadedIconPack? = null,
    val installedIconPacks: List<InstalledIconPack> = emptyList(),
    val showAtAGlance: Boolean = true,
    val doubleTapAction: GestureAction = GestureAction.None,
    val swipeDownAction: GestureAction = GestureAction.Search,
    val swipeUpAction: GestureAction = GestureAction.Drawer,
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

    @Volatile
    private var packageUpdateTimes: Map<String, Long> = emptyMap()
    @Volatile
    private var packageCategoriesMap: Map<String, String> = emptyMap()
    private var searchJob: Job? = null
    private var drawerSearchJob: Job? = null

    private val _uiState = MutableStateFlow(
        LauncherUiState(
            showAtAGlance = uiPrefs.showAtAGlance,
            doubleTapAction = uiPrefs.doubleTapAction,
            swipeDownAction = uiPrefs.swipeDownAction,
            swipeUpAction = uiPrefs.swipeUpAction,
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
        } catch (_: Throwable) {
            null
        }
    }

    private fun buildIconConfig(
        settings: LauncherSettings,
        palette: AccentPalette = _uiState.value.accentPalette,
        themedColor: ThemedIconColor = _uiState.value.themedIconColor,
        themedOverPack: Boolean = _uiState.value.themedOverPack,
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
            iconPackPkg = settings.iconPackPackage,
        )
    }

    fun initialize() {
        appsManager.registerPackageCallback { changedPkg ->
            if (changedPkg != null) {
                iconCache.invalidatePackage(changedPkg)
            }
            refreshCatalogFromSystem()
        }
        scope.launch {
            val loadRes = rustCore.loadStateSnapshot(stateFile.absolutePath)
            val loadResult = loadRes.getOrNull()
            val loadErr = loadRes.exceptionOrNull()
            val loadStatus = loadResult?.status
            val fastState = loadResult?.snapshot?.state
            val fastRev = loadResult?.snapshot?.revision
            persistenceBlocked = loadStatus == RecoveryStatus.NewerSchema

            val (fastPack, fastConfig) = withContext(Dispatchers.IO) {
                val pack = if (fastState?.settings?.iconPackPackage != null) {
                    iconPackManager.loadPack(fastState.settings.iconPackPackage)
                } else {
                    null
                }
                val cfg = if (fastState != null) {
                    buildIconConfig(fastState.settings).also { iconCache.updateStyle(it, pack) }
                } else {
                    IconRenderConfig()
                }
                pack to cfg
            }

            if (!uiPrefs.gesturesV2Migrated && fastState != null) {
                if (fastState.settings.doubleTapLock && uiPrefs.doubleTapAction == GestureAction.None) {
                    uiPrefs.doubleTapAction = GestureAction.LockScreen
                }
                uiPrefs.gesturesV2Migrated = true
            }

            _uiState.update {
                it.copy(
                    activeIconPack = fastPack,
                    iconStyleSignature = fastConfig.signature,
                    themedBgColor = fastConfig.themedBgColor,
                    themedFgColor = fastConfig.themedFgColor,
                    doubleTapAction = uiPrefs.doubleTapAction,
                )
            }
            publishState(fastState, ready = true, revision = fastRev)
            when {
                loadErr != null -> showStatus(context.getString(R.string.error_generic, loadErr.message ?: ""))
                loadStatus == RecoveryStatus.RecoveredFromBackup -> showStatus(context.getString(R.string.state_recovered_backup))
                loadStatus == RecoveryStatus.PreservedCorrupt -> showStatus(context.getString(R.string.state_preserved_corrupt))
                loadStatus == RecoveryStatus.NewerSchema -> showStatus(context.getString(R.string.state_newer_schema))
            }
            refreshRuntimeStatuses()

            val syncResult = withContext(Dispatchers.IO) {
                val incoming = appsManager.loadAllApps()
                val diffRes = rustCore.syncCatalog(incoming, System.currentTimeMillis())
                val diff = diffRes.getOrNull()
                val syncErr = diffRes.exceptionOrNull()
                var current = rustCore.getState().getOrNull()
                val seeded = !persistenceBlocked &&
                    loadStatus == RecoveryStatus.CreatedDefault &&
                    current != null &&
                    current.homeItems.isEmpty() &&
                    current.dockItems.all { it == null } &&
                    incoming.isNotEmpty()
                if (seeded) {
                    seedInitialLayout(current, incoming)
                }
                val hasChanges = seeded || (diff != null && (diff.added > 0u || diff.updated > 0u || diff.removed > 0u))
                var saveErr: Throwable? = null
                if (hasChanges && !persistenceBlocked) {
                    saveErr = rustCore.saveState(stateFile.absolutePath).exceptionOrNull()
                    current = rustCore.getState().getOrNull()
                }
                val pkgs = incoming.map { it.packageName }.toSet()
                val times = appsManager.loadPackageUpdateTimes(pkgs)
                val isTr = Locale.getDefault().language == "tr"
                val cats = appsManager.loadPackageCategories(pkgs).mapNotNull { (pkg, cat) ->
                    appsManager.categorySuggestionLabel(cat, isTr)?.let { pkg to it }
                }.toMap()
                packageCategoriesMap = cats
                Triple(current, hasChanges, Pair(times, syncErr ?: saveErr))
            }
            val syncedState = syncResult.first
            val changed = syncResult.second
            val pkgTimes = syncResult.third.first
            val ioErr = syncResult.third.second
            packageUpdateTimes = pkgTimes
            _uiState.update { it.copy(packageCategories = packageCategoriesMap) }
            if (ioErr != null) {
                if (persistenceBlocked && ioErr is PersistStateException) {
                    showStatus(context.getString(R.string.state_newer_schema))
                } else {
                    showStatus(context.getString(R.string.state_save_failed, ioErr.message ?: ""))
                }
            }
            if (changed || fastState == null || fastState.apps.isEmpty() || pkgTimes.isNotEmpty()) {
                publishState(syncedState ?: fastState, ready = true)
            }
            val finalState = syncedState ?: fastState
            if (finalState != null) {
                preloadIconsInBackground(
                    finalState,
                    fastPack,
                    _uiState.value.iconThemeEpoch,
                    fastConfig.signature,
                )
            }
        }
    }

    private fun seedInitialLayout(state: LauncherState, incoming: List<AppEntry>) {
        val selfPkg = context.packageName
        val candidates = incoming.filter { it.packageName != selfPkg }
        val dockPreferredHints = listOf("dialer", "telecom", "phone", "messaging", "mms", "chrome", "browser", "camera")
        val pickedDock = ArrayList<AppEntry>(4)
        for (hint in dockPreferredHints) {
            if (pickedDock.size >= state.grid.dockSlots.toInt()) break
            val match = candidates.firstOrNull { app ->
                app.packageName.lowercase(Locale.ROOT).contains(hint) &&
                    pickedDock.none { it.packageName == app.packageName }
            }
            if (match != null) pickedDock.add(match)
        }
        for (app in candidates) {
            if (pickedDock.size >= state.grid.dockSlots.toInt()) break
            if (pickedDock.none { it.packageName == app.packageName && it.activityName == app.activityName }) {
                pickedDock.add(app)
            }
        }
        pickedDock.forEachIndexed { idx, app ->
            rustCore.setDockItem(idx, DockItem.App(AppKey(app.packageName, app.activityName, app.userSerial)))
        }
        val dockSet = pickedDock.map { "${it.packageName}/${it.activityName}" }.toSet()
        val cols = state.grid.columns.toInt()
        val startRow = (state.grid.rows.toInt() - 2).coerceAtLeast(0)
        candidates
            .filter { "${it.packageName}/${it.activityName}" !in dockSet }
            .take(cols * 2)
            .forEachIndexed { i, app ->
                val key = AppKey(app.packageName, app.activityName, app.userSerial)
                rustCore.placeHomeItem(HomeItemKind.App(key), GridPos(0u, (i % cols).toUByte(), (startRow + i / cols).toUByte()))
            }
    }

    private fun preloadIconsInBackground(
        state: LauncherState,
        pack: LoadedIconPack?,
        epoch: Int,
        styleSignature: String,
    ) {
        scope.launch(Dispatchers.IO) {
            delay(350L)
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            val priorityIds = HashSet<String>()
            state.homeItems.forEach { item ->
                val k = (item.kind as? HomeItemKind.App)?.key ?: return@forEach
                priorityIds.add(k.stableId)
            }
            state.dockItems.forEach { item ->
                val k = (item as? DockItem.App)?.key ?: return@forEach
                priorityIds.add(k.stableId)
            }
            val ordered = state.apps.sortedBy { if (it.key.stableId in priorityIds) 0 else 1 }
            val drawables = appsManager.loadAllIconDrawables()
            var count = 0
            for (app in ordered) {
                if (_uiState.value.iconThemeEpoch != epoch) return@launch
                val cacheKey = "${app.key.stableId}@${app.lastUpdateTimeMs}:${if (app.isArchived) 1 else 0}:$styleSignature"
                if (iconCache.getFromMemory(cacheKey) == null) {
                    val sysDrawable = drawables[app.key.stableId] ?: continue
                    val packDrawable = pack?.loadIconForApp(app.key)
                    iconCache.putIfAbsent(cacheKey, app.isArchived, sysDrawable, packDrawable, saveToDisk = false)
                }
                count++
                if (count % 6 == 0) yield()
            }
        }
    }

    private fun refreshCatalogFromSystem() {
        scope.launch {
            val (updated, times, ioErr) = withContext(Dispatchers.IO) {
                val incoming = appsManager.loadAllApps()
                val syncErr = rustCore.syncCatalog(incoming, System.currentTimeMillis()).exceptionOrNull()
                val saveErr = if (!persistenceBlocked) {
                    rustCore.saveState(stateFile.absolutePath).exceptionOrNull()
                } else {
                    null
                }
                val st = rustCore.getState().getOrNull()
                val pkgSet = incoming.map { it.packageName }.toSet()
                val pkgTimes = appsManager.loadPackageUpdateTimes(pkgSet)
                val isTr = Locale.getDefault().language == "tr"
                packageCategoriesMap = appsManager.loadPackageCategories(pkgSet).mapNotNull { (pkg, cat) ->
                    appsManager.categorySuggestionLabel(cat, isTr)?.let { pkg to it }
                }.toMap()
                Triple(st, pkgTimes, syncErr ?: saveErr)
            }
            packageUpdateTimes = times
            _uiState.update { it.copy(packageCategories = packageCategoriesMap) }
            if (ioErr != null && !persistenceBlocked) {
                showStatus(context.getString(R.string.state_save_failed, ioErr.message ?: ""))
            }
            publishState(updated, ready = true)
        }
    }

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

        val times = packageUpdateTimes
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
                widgetPickerOpen = false,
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
            refreshCatalogFromSystem()
        }
    }

    fun dismissDefaultBanner() {
        _uiState.update { it.copy(showDefaultBanner = false) }
    }

    fun setDrawerOpen(open: Boolean) {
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

    fun openWidgetPicker() {
        closeContextMenu()
        _uiState.update {
            it.copy(workspaceMenuOpen = false, drawerOpen = false, widgetPickerOpen = true)
        }
        val grid = _uiState.value.state?.grid
        val cols = grid?.columns?.toInt() ?: 4
        val rows = grid?.rows?.toInt() ?: 5
        scope.launch {
            val list = withContext(Dispatchers.IO) { widgetHost.listInstalledWidgets(cols, rows) }
            _uiState.update { it.copy(installedWidgets = list) }
        }
    }

    fun closeWidgetPicker() {
        _uiState.update { it.copy(widgetPickerOpen = false) }
    }

    fun placeBoundWidget(
        widgetId: Int,
        provider: ComponentName,
        spanX: Int,
        spanY: Int,
        preferredPage: Int = currentHomePage,
    ) {
        val maxPage = ((_uiState.value.state?.pageCount?.toInt() ?: 1) - 1).coerceAtLeast(0)
        val page = preferredPage.coerceIn(0, maxPage).toUShort()
        scope.launch {
            val res = rustCore.mutateAndPersist(
                stateFile.absolutePath,
                CoreCommand.PlaceHomeItem(
                    HomeItemKind.Widget(widgetId, provider.flattenToString()),
                    GridPos(page, 0u, 0u, spanX.toUByte(), spanY.toUByte()),
                ),
            )
            res.onSuccess { tx ->
                publishState(tx.snapshot.state, revision = tx.snapshot.revision)
            }.onFailure { err ->
                if (err !is PersistStateException) {
                    widgetHost.deleteWidgetId(widgetId)
                }
                handlePersistFailure(err)
            }
        }
    }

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
            _uiState.update { it.copy(draggingHomeItem = null, editingWidgetId = null, editingStackItemId = null) }
        }
        updateSettings { it.copy(layoutLocked = locked) }
    }

    fun setEditingWidgetId(id: ULong?) {
        if (id != null && !guardUnlocked()) return
        _uiState.update { it.copy(editingWidgetId = id) }
    }

    fun setEditingStackItemId(id: ULong?) {
        if (id != null && !guardUnlocked()) return
        _uiState.update { it.copy(editingStackItemId = id, editingWidgetId = null) }
    }

    fun openWidgetPickerForStack(homeItemId: ULong) {
        if (!guardUnlocked()) return
        _uiState.update { it.copy(editingStackItemId = null, editingWidgetId = null, stackTargetHomeItemId = homeItemId) }
        openWidgetPicker()
    }

    fun clearStackTarget() {
        _uiState.update { it.copy(stackTargetHomeItemId = null) }
    }

    fun addWidgetToStack(homeItemId: ULong, widgetId: Int, provider: ComponentName) {
        _uiState.update { it.copy(stackTargetHomeItemId = null) }
        if (!guardUnlocked()) {
            widgetHost.deleteWidgetId(widgetId)
            return
        }
        scope.launch {
            rustCore.mutateAndPersist(
                stateFile.absolutePath,
                CoreCommand.AddWidgetToStack(homeItemId, WidgetSlot(widgetId, provider.flattenToString())),
            ).onSuccess { tx ->
                publishState(tx.snapshot.state, revision = tx.snapshot.revision)
            }.onFailure { err ->
                if (err !is PersistStateException) widgetHost.deleteWidgetId(widgetId)
                handlePersistFailure(err)
            }
        }
    }

    fun updateWidgetStack(homeItemId: ULong, oldWidgets: List<WidgetSlot>, newWidgets: List<WidgetSlot>, activeIndex: Int) {
        _uiState.update { it.copy(editingStackItemId = null) }
        if (!guardUnlocked()) return
        val keptIds = newWidgets.map { it.widgetId }.toSet()
        val removedIds = oldWidgets.filter { it.widgetId !in keptIds }.map { it.widgetId }
        scope.launch {
            rustCore.mutateAndPersist(
                stateFile.absolutePath,
                CoreCommand.UpdateWidgetStack(homeItemId, newWidgets, activeIndex.coerceAtLeast(0).toUShort()),
            ).onSuccess { tx ->
                removedIds.forEach { widgetHost.deleteWidgetId(it) }
                publishState(tx.snapshot.state, revision = tx.snapshot.revision)
            }.onFailure { err ->
                handlePersistFailure(err)
            }
        }
    }

    fun resizeWidget(item: HomeItem, newSpanX: Int, newSpanY: Int) {
        if (!guardUnlocked()) return
        val grid = _uiState.value.state?.grid ?: return
        val sx = newSpanX.coerceIn(1, grid.columns.toInt()).toUByte()
        val sy = newSpanY.coerceIn(1, grid.rows.toInt()).toUByte()
        val target = item.pos.copy(spanX = sx, spanY = sy)
        scope.launch {
            val res = rustCore.mutateAndPersist(
                stateFile.absolutePath,
                CoreCommand.MoveHomeItem(item.id, target),
            )
            res.onSuccess { tx ->
                publishState(tx.snapshot.state, revision = tx.snapshot.revision)
            }.onFailure { err ->
                handlePersistFailure(err)
            }
        }
    }

    fun removeWidgetItem(item: HomeItem) {
        if (!guardUnlocked()) return
        val widgetId = (item.kind as? HomeItemKind.Widget)?.widgetId
        _uiState.update { it.copy(editingWidgetId = null) }
        scope.launch {
            val res = rustCore.mutateAndPersist(
                stateFile.absolutePath,
                CoreCommand.RemoveHomeItem(item.id),
            )
            res.onSuccess { tx ->
                if (widgetId != null) widgetHost.deleteWidgetId(widgetId)
                publishState(tx.snapshot.state, revision = tx.snapshot.revision)
            }.onFailure { err ->
                if (err is PersistStateException && widgetId != null) {
                    widgetHost.deleteWidgetId(widgetId)
                }
                handlePersistFailure(err)
            }
        }
    }

    fun showBindDenied() {
        showStatus(context.getString(R.string.widget_bind_denied))
    }

    fun showWidgetLaunchFailed() {
        showStatus(context.getString(R.string.widget_launch_failed))
    }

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

    private fun applyIconStyleChange(
        targetState: LauncherState,
        reloadPack: Boolean,
        palette: AccentPalette = _uiState.value.accentPalette,
        themedColor: ThemedIconColor = _uiState.value.themedIconColor,
        themedOverPack: Boolean = _uiState.value.themedOverPack,
    ) {
        scope.launch {
            val (loadedPack, cfg) = withContext(Dispatchers.IO) {
                val pack = if (reloadPack) {
                    iconPackManager.loadPack(targetState.settings.iconPackPackage)
                } else {
                    _uiState.value.activeIconPack
                }
                val renderCfg = buildIconConfig(
                    settings = targetState.settings,
                    palette = palette,
                    themedColor = themedColor,
                    themedOverPack = themedOverPack,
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
            publishState(targetState)
            preloadIconsInBackground(targetState, loadedPack, nextEpoch, cfg.signature)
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
                preloadIconsInBackground(updatedState, loadedPack, nextEpoch, cfg.signature)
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
            val res = withContext(Dispatchers.IO) {
                rustCore.setDockRows(safe).mapCatching {
                    rustCore.saveState(stateFile.absolutePath).getOrThrow()
                    rustCore.getState().getOrNull()
                }
            }
            res.onSuccess { publishState(it) }
                .onFailure { showStatus(context.getString(R.string.error_generic, it.message ?: "")) }
        }
    }

    fun addEmptyPage() {
        setWorkspaceMenuOpen(false)
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                rustCore.addEmptyPage().mapCatching { count ->
                    rustCore.saveState(stateFile.absolutePath).getOrThrow()
                    count to rustCore.getState().getOrNull()
                }
            }
            res.onSuccess { (count, st) ->
                publishState(st)
                showStatus(context.getString(R.string.page_added_ok, count))
            }.onFailure {
                showStatus(context.getString(R.string.error_generic, it.message ?: ""))
            }
        }
    }

    fun deleteEmptyPage(page: Int) {
        setWorkspaceMenuOpen(false)
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                rustCore.deleteEmptyPage(page).mapCatching {
                    rustCore.saveState(stateFile.absolutePath).getOrThrow()
                    rustCore.getState().getOrNull()
                }
            }
            res.onSuccess { st ->
                publishState(st)
                showStatus(context.getString(R.string.page_deleted_ok))
            }.onFailure {
                showStatus(context.getString(R.string.error_generic, it.message ?: ""))
            }
        }
    }

    fun setDefaultPage(page: Int) {
        setWorkspaceMenuOpen(false)
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                rustCore.setDefaultPage(page).mapCatching {
                    rustCore.saveState(stateFile.absolutePath).getOrThrow()
                    rustCore.getState().getOrNull()
                }
            }
            res.onSuccess { st ->
                publishState(st)
                showStatus(context.getString(R.string.default_page_set_ok, page + 1))
            }.onFailure {
                showStatus(context.getString(R.string.error_generic, it.message ?: ""))
            }
        }
    }

    fun setShowAtAGlance(enabled: Boolean) {
        uiPrefs.showAtAGlance = enabled
        _uiState.update { it.copy(showAtAGlance = enabled) }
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

    fun selectDrawerTag(tagId: String?) {
        _uiState.update { it.copy(selectedDrawerTagId = tagId) }
    }

    fun createDrawerTag(name: String, colorArgb: Int) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        val existing = _uiState.value.drawerTags
        if (existing.any { it.name.equals(clean, ignoreCase = true) }) return
        val tag = DrawerTag(id = "t_${System.currentTimeMillis()}", name = clean, colorArgb = colorArgb)
        val updated = existing + tag
        uiPrefs.saveDrawerTags(updated)
        _uiState.update { it.copy(drawerTags = updated, selectedDrawerTagId = tag.id) }
    }

    fun deleteDrawerTag(tagId: String) {
        val updatedTags = _uiState.value.drawerTags.filterNot { it.id == tagId }
        val updatedMap = _uiState.value.appTagAssignments
            .mapValues { (_, ids) -> ids - tagId }
            .filterValues { it.isNotEmpty() }
        uiPrefs.saveDrawerTags(updatedTags)
        uiPrefs.saveAppTagAssignments(updatedMap)
        _uiState.update {
            it.copy(
                drawerTags = updatedTags,
                appTagAssignments = updatedMap,
                selectedDrawerTagId = if (it.selectedDrawerTagId == tagId) null else it.selectedDrawerTagId,
            )
        }
    }

    fun openAppTagDialog(entry: AppCatalogEntry) {
        closeContextMenu()
        _uiState.update { it.copy(tagDialogApp = entry) }
    }

    fun dismissAppTagDialog() {
        _uiState.update { it.copy(tagDialogApp = null) }
    }

    fun toggleAppTag(entry: AppCatalogEntry, tagId: String) {
        val cur = _uiState.value.appTagAssignments.toMutableMap()
        val set = (cur[entry.key.stableId] ?: emptySet()).toMutableSet()
        if (!set.add(tagId)) set.remove(tagId)
        if (set.isEmpty()) cur.remove(entry.key.stableId) else cur[entry.key.stableId] = set
        uiPrefs.saveAppTagAssignments(cur)
        _uiState.update { it.copy(appTagAssignments = cur) }
    }

    fun acceptCategorySuggestion(categoryName: String, colorArgb: Int) {
        val state = _uiState.value
        val cats = state.packageCategories
        val matchingIds = state.drawerApps
            .filter { cats[it.key.packageName] == categoryName }
            .map { it.key.stableId }
        if (matchingIds.isEmpty()) return
        val existingTag = state.drawerTags.firstOrNull { it.name.equals(categoryName, ignoreCase = true) }
        val tag = existingTag ?: DrawerTag(
            id = "cat_${System.currentTimeMillis()}",
            name = categoryName,
            colorArgb = colorArgb,
        )
        val updatedTags = if (existingTag == null) state.drawerTags + tag else state.drawerTags
        val updatedMap = state.appTagAssignments.toMutableMap()
        matchingIds.forEach { stableId ->
            updatedMap[stableId] = (updatedMap[stableId] ?: emptySet()) + tag.id
        }
        uiPrefs.saveDrawerTags(updatedTags)
        uiPrefs.saveAppTagAssignments(updatedMap)
        _uiState.update {
            it.copy(
                drawerTags = updatedTags,
                appTagAssignments = updatedMap,
                selectedDrawerTagId = tag.id,
            )
        }
    }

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
    }

    fun setShowHomeSearchBar(show: Boolean) {
        uiPrefs.showHomeSearchBar = show
        _uiState.update { it.copy(showHomeSearchBar = show) }
    }

    fun setWallpaperDimPercent(percent: Int) {
        val safe = percent.coerceIn(0, 60)
        uiPrefs.wallpaperDimPercent = safe
        _uiState.update { it.copy(wallpaperDimPercent = safe) }
    }

    fun setAccentPalette(palette: AccentPalette) {
        uiPrefs.accentPalette = palette
        _uiState.update { it.copy(accentPalette = palette) }
        val st = _uiState.value.state ?: return
        applyIconStyleChange(targetState = st, reloadPack = false, palette = palette)
    }

    fun setThemedIconColor(color: ThemedIconColor) {
        uiPrefs.themedIconColor = color
        _uiState.update { it.copy(themedIconColor = color) }
        val st = _uiState.value.state ?: return
        applyIconStyleChange(targetState = st, reloadPack = false, themedColor = color)
    }

    fun setThemedOverPack(enabled: Boolean) {
        uiPrefs.themedOverPack = enabled
        _uiState.update { it.copy(themedOverPack = enabled) }
        val st = _uiState.value.state ?: return
        applyIconStyleChange(targetState = st, reloadPack = false, themedOverPack = enabled)
    }

    fun exportBackupToUri(uri: Uri) {
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                val prefsBlob = uiPrefs.exportAsBackupText()
                rustCore.dispatch(CoreCommand.ExportBackupFull(prefsBlob))
                    .mapCatching(PostcardCodec::decodeByteArray)
                    .mapCatching { bytes ->
                        val out = context.contentResolver.openOutputStream(uri)
                            ?: error("Dosya acilamadi")
                        out.use { it.write(bytes) }
                        bytes.size
                    }
            }
            res.onSuccess { count ->
                showStatus(context.getString(R.string.backup_export_ok, count))
            }.onFailure { err ->
                showStatus(context.getString(R.string.error_generic, err.message ?: ""))
            }
        }
    }

    fun importBackupFromUri(uri: Uri) {
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                val rollbackPrefs = uiPrefs.exportAsBackupText()
                val rollbackBytes = rustCore.dispatch(CoreCommand.ExportBackupFull(rollbackPrefs))
                    .mapCatching(PostcardCodec::decodeByteArray)
                    .getOrNull()
                try {
                    val input = context.contentResolver.openInputStream(uri)
                        ?: error("Dosya okunamadi")
                    val bytes = input.use { it.readBytes() }
                    val payload = rustCore.dispatch(CoreCommand.ImportBackupFull(bytes)).getOrThrow()
                    val restoredPrefs = PostcardCodec.decodeOptionString(payload)
                    rustCore.saveState(stateFile.absolutePath).getOrThrow()
                    if (restoredPrefs != null) {
                        uiPrefs.importFromBackupText(restoredPrefs)
                    }
                    val restored = rustCore.getState().getOrNull()
                    val installedIds = appsManager.loadAllApps()
                        .map { "${it.packageName}/${it.activityName}#${it.userSerial}" }
                        .toSet()
                    val missingApps = restored?.homeItems?.count {
                        it.kind is HomeItemKind.App && it.kind.key.stableId !in installedIds
                    } ?: 0
                    val missingWidgets = restored?.homeItems?.sumOf { item ->
                        when (val k = item.kind) {
                            is HomeItemKind.Widget -> if (widgetHost.getWidgetInfo(k.widgetId) == null) 1 else 0
                            is HomeItemKind.WidgetStack -> k.stack.widgets.count { widgetHost.getWidgetInfo(it.widgetId) == null }
                            else -> 0
                        }
                    } ?: 0
                    Result.success(Triple(restored, missingApps, missingWidgets))
                } catch (err: Throwable) {
                    if (rollbackBytes != null) {
                        try {
                            val _rb = rustCore.dispatch(CoreCommand.ImportBackupFull(rollbackBytes)).getOrThrow()
                            val _sv = rustCore.saveState(stateFile.absolutePath).getOrThrow()
                            check(_rb.size >= 0 && _sv == Unit)
                        } catch (_: Throwable) {
                            // En iyi caba rollback; ana hata asagida raporlanir.
                        }
                    }
                    uiPrefs.importFromBackupText(rollbackPrefs)
                    Result.failure(err)
                }
            }
            outcome.onSuccess { (restored, missingApps, missingWidgets) ->
                _uiState.update {
                    it.copy(
                        showAtAGlance = uiPrefs.showAtAGlance,
                        doubleTapAction = uiPrefs.doubleTapAction,
                        swipeDownAction = uiPrefs.swipeDownAction,
                        swipeUpAction = uiPrefs.swipeUpAction,
                        drawerColumns = uiPrefs.drawerColumns,
                        showDrawerSuggested = uiPrefs.showDrawerSuggested,
                        showDrawerRecent = uiPrefs.showDrawerRecent,
                        drawerRowSpacingDp = uiPrefs.drawerRowSpacingDp,
                        drawerLabelSizeSp = uiPrefs.drawerLabelSizeSp,
                        drawerBottomAligned = uiPrefs.drawerBottomAligned,
                        drawerTags = uiPrefs.loadDrawerTags(),
                        appTagAssignments = uiPrefs.loadAppTagAssignments(),
                        pageTransitionEffect = uiPrefs.pageTransitionEffect,
                        dockStyle = uiPrefs.dockStyle,
                        showHomeSearchBar = uiPrefs.showHomeSearchBar,
                        wallpaperDimPercent = uiPrefs.wallpaperDimPercent,
                        accentPalette = uiPrefs.accentPalette,
                        themedIconColor = uiPrefs.themedIconColor,
                        themedOverPack = uiPrefs.themedOverPack,
                    )
                }
                if (restored != null) {
                    applyIconStyleChange(targetState = restored, reloadPack = true)
                } else {
                    publishState(null)
                }
                if (missingApps > 0 || missingWidgets > 0) {
                    showStatus(context.getString(R.string.backup_import_missing_report, missingApps, missingWidgets))
                } else {
                    showStatus(context.getString(R.string.backup_import_ok))
                }
            }.onFailure { err ->
                showStatus(context.getString(R.string.backup_import_rolled_back, err.message ?: ""))
            }
        }
    }

    fun openAccessibilitySettings() {
        try {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (_: Throwable) {
            showStatus(context.getString(R.string.error_generic, "Settings"))
        }
    }

    fun openNotificationListenerSettings() {
        try {
            val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (_: Throwable) {
            showStatus(context.getString(R.string.error_generic, "Notifications"))
        }
    }

    fun openHomeSettings() {
        try {
            val intent = Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (_: Throwable) {
            showStatus(context.getString(R.string.error_generic, "Home"))
        }
    }

    fun onWorkspaceDoubleTap() = executeGesture(_uiState.value.doubleTapAction)

    fun onWorkspaceSwipeDown() = executeGesture(_uiState.value.swipeDownAction)

    fun onWorkspaceSwipeUp() = executeGesture(_uiState.value.swipeUpAction)

    @SuppressLint("WrongConstant")
    private fun executeGesture(action: GestureAction) {
        when (action) {
            GestureAction.None -> Unit
            GestureAction.Search -> setSearchOpen(true)
            GestureAction.Drawer -> setDrawerOpen(true)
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
        publishState(_uiState.value.state)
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

    fun launchApp(entry: AppCatalogEntry) {
        appsManager.launchApp(entry.key, entry.isArchived)
            .onSuccess { unarchiveRequested ->
                if (unarchiveRequested) {
                    showStatus(context.getString(R.string.error_unarchive_started))
                } else {
                    _uiState.update { it.copy(drawerOpen = false, searchOpen = false, openFolder = null) }
                    scope.launch {
                        if (persistenceBlocked) {
                            withContext(Dispatchers.IO) {
                                rustCore.recordLaunch(entry.key, System.currentTimeMillis())
                            }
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

    fun onFolderTap(folder: FolderItem, anchor: AnchorRect? = null) {
        if ((folder.coverMode || folder.previewStyle == FolderPreviewStyle.Cover) && folder.apps.isNotEmpty()) {
            val first = folder.apps.firstOrNull()?.let { _uiState.value.appsByKey[it.stableId] }
            if (first != null) {
                launchApp(first)
                return
            }
        }
        openFolder(folder, anchor)
    }

    fun openFolder(folder: FolderItem?, anchor: AnchorRect? = null) {
        _uiState.update {
            it.copy(
                openFolder = folder,
                openFolderAnchor = if (folder != null) (anchor ?: it.openFolderAnchor) else null,
            )
        }
    }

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

    fun toggleFolderCoverMode(folder: FolderItem) {
        scope.launch {
            rustCore.mutateAndPersist(
                stateFile.absolutePath,
                CoreCommand.SetFolderCoverMode(folder.id, !folder.coverMode),
            ).onSuccess { tx ->
                publishState(tx.snapshot.state, revision = tx.snapshot.revision)
            }.onFailure { err -> handlePersistFailure(err) }
        }
    }

    fun updateFolderStyle(
        folderId: ULong,
        previewStyle: FolderPreviewStyle,
        shape: FolderShape,
        bgColorArgb: UInt?,
        bgAlphaPercent: UByte,
        openColumns: UByte,
        showLabelsInOpen: Boolean?,
        sortMode: FolderSortMode,
    ) {
        scope.launch {
            rustCore.mutateAndPersist(
                stateFile.absolutePath,
                CoreCommand.UpdateFolderStyle(
                    folderId = folderId,
                    previewStyle = previewStyle,
                    shape = shape,
                    bgColorArgb = bgColorArgb,
                    bgAlphaPercent = bgAlphaPercent,
                    openColumns = openColumns,
                    showLabelsInOpen = showLabelsInOpen,
                    sortMode = sortMode,
                ),
            ).onSuccess { tx ->
                publishState(tx.snapshot.state, revision = tx.snapshot.revision)
            }.onFailure { err -> handlePersistFailure(err) }
        }
    }

    fun setFolderApps(folderId: ULong, apps: List<AppKey>) {
        scope.launch {
            rustCore.mutateAndPersist(
                stateFile.absolutePath,
                CoreCommand.SetFolderApps(folderId, apps),
            ).onSuccess { tx ->
                val dissolved = runCatching { PostcardCodec.decodeBool(tx.payload) }.getOrDefault(false)
                publishState(tx.snapshot.state, revision = tx.snapshot.revision)
                if (dissolved) {
                    _uiState.update { it.copy(openFolder = null) }
                    showStatus(context.getString(R.string.folder_dissolved_hint))
                }
            }.onFailure { err -> handlePersistFailure(err) }
        }
    }

    fun removeAppFromFolder(folder: FolderItem, entry: AppCatalogEntry) {
        closeContextMenu()
        scope.launch {
            rustCore.mutateAndPersist(
                stateFile.absolutePath,
                CoreCommand.RemoveAppFromFolder(folder.id, entry.key),
            ).onSuccess { tx ->
                val dissolved = runCatching { PostcardCodec.decodeBool(tx.payload) }.getOrDefault(false)
                publishState(tx.snapshot.state, revision = tx.snapshot.revision)
                if (dissolved) {
                    _uiState.update { it.copy(openFolder = null) }
                    showStatus(context.getString(R.string.folder_dissolved_hint))
                }
            }.onFailure { err -> handlePersistFailure(err) }
        }
    }

    fun extractAppFromFolderToHome(folder: FolderItem, entry: AppCatalogEntry) {
        val maxPage = ((_uiState.value.state?.pageCount?.toInt() ?: 1) - 1).coerceAtLeast(0)
        val safePage = currentHomePage.coerceIn(0, maxPage).toUShort()
        scope.launch {
            val remRes = rustCore.mutateAndPersist(
                stateFile.absolutePath,
                CoreCommand.RemoveAppFromFolder(folder.id, entry.key),
            )
            remRes.onSuccess { tx ->
                val dissolved = runCatching { PostcardCodec.decodeBool(tx.payload) }.getOrDefault(false)
                publishState(tx.snapshot.state, revision = tx.snapshot.revision)
                if (dissolved) _uiState.update { it.copy(openFolder = null) }
                rustCore.mutateAndPersist(
                    stateFile.absolutePath,
                    CoreCommand.PlaceHomeItem(HomeItemKind.App(entry.key), GridPos(safePage, 0u, 0u)),
                ).onSuccess { placeTx ->
                    publishState(placeTx.snapshot.state, revision = placeTx.snapshot.revision)
                }.onFailure { err -> handlePersistFailure(err) }
            }.onFailure { err -> handlePersistFailure(err) }
        }
    }

    fun setDefaultFolderPreview(style: FolderPreviewStyle) = updateSettings {
        it.copy(defaultFolderPreview = style)
    }

    fun setDefaultFolderShape(shape: FolderShape) = updateSettings {
        it.copy(defaultFolderShape = shape)
    }

    fun setDefaultFolderColumns(columns: Int) = updateSettings {
        it.copy(defaultFolderColumns = columns.coerceIn(3, 5).toUByte())
    }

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
            val res = withContext(Dispatchers.IO) {
                rustCore.setSwipeUpAction(source.key, target?.key).mapCatching {
                    rustCore.saveState(stateFile.absolutePath).getOrThrow()
                    rustCore.getState().getOrNull()
                }
            }
            res.onSuccess { st ->
                publishState(st)
                showStatus(
                    context.getString(
                        if (target != null) R.string.swipe_up_saved_ok else R.string.swipe_up_cleared_ok,
                    ),
                )
            }.onFailure {
                showStatus(context.getString(R.string.error_generic, it.message ?: ""))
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

    fun startDraggingHomeItem(item: HomeItem) {
        closeContextMenu()
        if (!guardUnlocked()) return
        _uiState.update { it.copy(draggingHomeItem = item, editingWidgetId = null) }
    }

    fun cancelDragging() {
        _uiState.update { it.copy(draggingHomeItem = null) }
    }

    private var layoutMutationSeq: Long = 0L
    @Volatile
    private var lastPublishedRevision: Long = -1L
    @Volatile
    private var currentHomePage: Int = 0
    @Volatile
    private var persistenceBlocked: Boolean = false

    fun setCurrentHomePage(page: Int) {
        currentHomePage = page.coerceAtLeast(0)
    }

    private fun rectsOverlap(a: GridPos, b: GridPos): Boolean {
        if (a.page != b.page) return false
        val ax2 = a.col.toInt() + a.spanX.toInt()
        val ay2 = a.row.toInt() + a.spanY.toInt()
        val bx2 = b.col.toInt() + b.spanX.toInt()
        val by2 = b.row.toInt() + b.spanY.toInt()
        return a.col.toInt() < bx2 && ax2 > b.col.toInt() && a.row.toInt() < by2 && ay2 > b.row.toInt()
    }

    private fun hasCollision(items: List<HomeItem>, candidate: GridPos, ignoreId: ULong): Boolean =
        items.any { it.id != ignoreId && rectsOverlap(it.pos, candidate) }

    private fun findNearestFreeSlotOptimistic(
        items: List<HomeItem>,
        grid: GridConfig,
        preferred: GridPos,
        ignoreId: ULong,
    ): GridPos {
        if (!hasCollision(items, preferred, ignoreId)) return preferred
        val maxCol = (grid.columns.toInt() - preferred.spanX.toInt()).coerceAtLeast(0)
        val maxRow = (grid.rows.toInt() - preferred.spanY.toInt()).coerceAtLeast(0)
        var bestDist = Int.MAX_VALUE
        var bestPos: GridPos? = null
        for (r in 0..maxRow) {
            for (c in 0..maxCol) {
                val cand = preferred.copy(col = c.toUByte(), row = r.toUByte())
                if (!hasCollision(items, cand, ignoreId)) {
                    val dc = c - preferred.col.toInt()
                    val dr = r - preferred.row.toInt()
                    val dist = dc * dc + dr * dr
                    if (dist < bestDist) {
                        bestDist = dist
                        bestPos = cand
                    }
                }
            }
        }
        if (bestPos != null) return bestPos
        val maxExistingPage = items.maxOfOrNull { it.pos.page.toInt() } ?: 0
        for (page in 0..(maxExistingPage + 1)) {
            if (page == preferred.page.toInt()) continue
            for (r in 0..maxRow) {
                for (c in 0..maxCol) {
                    val cand = preferred.copy(page = page.toUShort(), col = c.toUByte(), row = r.toUByte())
                    if (!hasCollision(items, cand, ignoreId)) return cand
                }
            }
        }
        return preferred.copy(page = (maxExistingPage + 2).toUShort(), col = 0u, row = 0u)
    }

    fun dropDraggingItemOnCell(targetPos: GridPos) {
        if (isLayoutLocked()) {
            _uiState.update { it.copy(draggingHomeItem = null) }
            showStatus(context.getString(R.string.layout_locked_hint))
            return
        }
        val dragging = _uiState.value.draggingHomeItem ?: return
        val currentState = _uiState.value.state ?: return

        val clampedCol = targetPos.col.toInt()
            .coerceIn(0, (currentState.grid.columns.toInt() - dragging.pos.spanX.toInt()).coerceAtLeast(0))
            .toUByte()
        val clampedRow = targetPos.row.toInt()
            .coerceIn(0, (currentState.grid.rows.toInt() - dragging.pos.spanY.toInt()).coerceAtLeast(0))
            .toUByte()
        val resolvedTarget = dragging.pos.copy(
            page = targetPos.page,
            col = clampedCol,
            row = clampedRow,
        )

        val occupant = currentState.homeItems.firstOrNull {
            it.id != dragging.id &&
                it.pos.page == targetPos.page &&
                it.pos.col == targetPos.col &&
                it.pos.row == targetPos.row
        }
        val canFolderize = occupant != null &&
            dragging.kind is HomeItemKind.App &&
            (occupant.kind is HomeItemKind.App || occupant.kind is HomeItemKind.Folder)

        // Aynı hücreye bırakıldıysa gereksiz I/O ve yeniden çizim yapma.
        if (!canFolderize && resolvedTarget == dragging.pos) {
            _uiState.update { it.copy(draggingHomeItem = null) }
            return
        }

        // Aynı karede iyimser güncelleme: eski konumda 1 kare bile parlama olmaz!
        val dragKind = dragging.kind
        val optimisticItems: List<HomeItem> = if (occupant != null && dragKind is HomeItemKind.App && canFolderize) {
            val dragKey = dragKind.key
            currentState.homeItems.mapNotNull { item ->
                when (item.id) {
                    dragging.id -> null
                    occupant.id -> {
                        val occKind = item.kind
                        if (occKind is HomeItemKind.Folder && dragKey !in occKind.folder.apps) {
                            item.copy(kind = HomeItemKind.Folder(occKind.folder.copy(apps = occKind.folder.apps + dragKey)))
                        } else {
                            item
                        }
                    }
                    else -> item
                }
            }
        } else {
            val isUnitDrag = resolvedTarget.spanX.toInt() == 1 && resolvedTarget.spanY.toInt() == 1 &&
                dragging.pos.spanX.toInt() == 1 && dragging.pos.spanY.toInt() == 1
            val swapTarget = if (isUnitDrag) {
                currentState.homeItems.firstOrNull {
                    it.id != dragging.id &&
                        it.pos.spanX.toInt() == 1 &&
                        it.pos.spanY.toInt() == 1 &&
                        rectsOverlap(it.pos, resolvedTarget)
                }
            } else {
                null
            }
            if (swapTarget != null) {
                currentState.homeItems.map { item ->
                    when (item.id) {
                        dragging.id -> item.copy(pos = resolvedTarget)
                        swapTarget.id -> item.copy(pos = dragging.pos)
                        else -> item
                    }
                }
            } else {
                val finalPos = findNearestFreeSlotOptimistic(
                    items = currentState.homeItems,
                    grid = currentState.grid,
                    preferred = resolvedTarget,
                    ignoreId = dragging.id,
                )
                currentState.homeItems.map { item ->
                    if (item.id == dragging.id) item.copy(pos = finalPos) else item
                }
            }
        }

        val optimisticState = currentState.copy(homeItems = optimisticItems)
        _uiState.update { it.copy(draggingHomeItem = null, state = optimisticState) }

        val seq = ++layoutMutationSeq
        val defaultTitle = context.getString(R.string.folder_default_title)
        scope.launch {
            val cmd = if (canFolderize) {
                CoreCommand.CreateFolderFromPair(
                    firstId = checkNotNull(occupant).id,
                    secondId = dragging.id,
                    title = defaultTitle,
                )
            } else {
                CoreCommand.MoveHomeItem(dragging.id, resolvedTarget)
            }
            val txRes = rustCore.mutateAndPersist(stateFile.absolutePath, cmd)
            if (seq == layoutMutationSeq) {
                txRes.onSuccess { tx ->
                    publishState(tx.snapshot.state, revision = tx.snapshot.revision)
                }.onFailure { err ->
                    if (err is PersistStateException && err.snapshot != null) {
                        publishState(err.snapshot.state, revision = err.snapshot.revision)
                    } else {
                        publishState(currentState)
                    }
                    handlePersistFailure(err, publishFallback = false)
                }
            }
        }
    }

    fun addAppToHome(entry: AppCatalogEntry, page: Int = currentHomePage) {
        closeContextMenu()
        val maxPage = ((_uiState.value.state?.pageCount?.toInt() ?: 1) - 1).coerceAtLeast(0)
        val safePage = page.coerceIn(0, maxPage).toUShort()
        scope.launch {
            val res = rustCore.mutateAndPersist(
                stateFile.absolutePath,
                CoreCommand.PlaceHomeItem(HomeItemKind.App(entry.key), GridPos(safePage, 0u, 0u)),
            )
            res.onSuccess { tx ->
                publishState(tx.snapshot.state, revision = tx.snapshot.revision)
                _uiState.update { it.copy(drawerOpen = false) }
            }.onFailure { err ->
                handlePersistFailure(err)
            }
        }
    }

    fun removeHomeItem(item: HomeItem) {
        closeContextMenu()
        if (!guardUnlocked()) return
        scope.launch {
            val res = rustCore.mutateAndPersist(
                stateFile.absolutePath,
                CoreCommand.RemoveHomeItem(item.id),
            )
            res.onSuccess { tx ->
                publishState(tx.snapshot.state, revision = tx.snapshot.revision)
            }.onFailure { err ->
                handlePersistFailure(err)
            }
        }
    }

    fun pinAppToDock(entry: AppCatalogEntry) {
        closeContextMenu()
        val dock = _uiState.value.state?.dockItems ?: return
        val slot = dock.indexOfFirst { it == null }.takeIf { it >= 0 } ?: 0
        scope.launch {
            val res = rustCore.mutateAndPersist(
                stateFile.absolutePath,
                CoreCommand.SetDockItem(slot.toUByte(), DockItem.App(entry.key)),
            )
            res.onSuccess { tx ->
                publishState(tx.snapshot.state, revision = tx.snapshot.revision)
            }.onFailure { err ->
                handlePersistFailure(err)
            }
        }
    }

    fun unpinDockSlot(slot: Int) {
        closeContextMenu()
        scope.launch {
            val res = rustCore.mutateAndPersist(
                stateFile.absolutePath,
                CoreCommand.SetDockItem(slot.toUByte(), null),
            )
            res.onSuccess { tx ->
                publishState(tx.snapshot.state, revision = tx.snapshot.revision)
            }.onFailure { err ->
                handlePersistFailure(err)
            }
        }
    }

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

    fun uninstallApp(entry: AppCatalogEntry) {
        closeContextMenu()
        appsManager.requestUninstall(entry.key)
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun notifyStatus(message: String) = showStatus(message)

    private fun showStatus(message: String) {
        _uiState.update { it.copy(statusMessage = message) }
    }

    fun destroy() {
        appsManager.unregisterPackageCallback()
        scope.cancel()
    }
}
