package com.hafif.launcher.ui

import android.content.Context
import android.os.Process
import com.hafif.launcher.R
import com.hafif.launcher.bridge.AppEntry
import com.hafif.launcher.bridge.AppKey
import com.hafif.launcher.bridge.CoreCommand
import com.hafif.launcher.bridge.CoreSnapshot
import com.hafif.launcher.bridge.DockItem
import com.hafif.launcher.bridge.HomeItemKind
import com.hafif.launcher.bridge.LauncherSettings
import com.hafif.launcher.bridge.LauncherState
import com.hafif.launcher.bridge.PersistStateException
import com.hafif.launcher.bridge.RecoveryStatus
import com.hafif.launcher.bridge.RustCore
import com.hafif.launcher.cache.IconCache
import com.hafif.launcher.cache.IconRenderConfig
import com.hafif.launcher.platform.GestureAction
import com.hafif.launcher.platform.IconPackManager
import com.hafif.launcher.platform.LauncherAppsManager
import com.hafif.launcher.platform.LegacyCoreV4PrefsSnapshot
import com.hafif.launcher.platform.LoadedIconPack
import com.hafif.launcher.platform.UiPreferences
import com.hafif.launcher.platform.planCoreV4SeedCommands
import com.hafif.launcher.platform.toPlatform
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

internal class CatalogSyncController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val rustCore: RustCore,
    private val appsManager: LauncherAppsManager,
    private val iconCache: IconCache,
    private val iconPackManager: IconPackManager,
    private val uiPrefs: UiPreferences,
    private val stateFile: File,
    private val uiState: MutableStateFlow<LauncherUiState>,
    private val buildIconConfig: (LauncherSettings) -> IconRenderConfig,
    private val isPersistenceBlocked: () -> Boolean,
    private val setPersistenceBlocked: (Boolean) -> Unit,
    private val publishState: (LauncherState?, Boolean, Long?) -> Unit,
    private val showStatus: (String) -> Unit,
    private val refreshRuntimeStatuses: () -> Unit,
) {
    @Volatile
    var packageUpdateTimes: Map<String, Long> = emptyMap()
        private set

    private val catalogSyncMutex = Mutex()
    private var catalogDebounceJob: Job? = null
    private var catalogSyncJob: Job? = null

    @Volatile
    private var catalogSyncDirty: Boolean = false
    private var preloadJob: Job? = null

    private data class CatalogSyncBundle(
        val snapshot: CoreSnapshot?,
        val changed: Boolean,
        val pkgTimes: Map<String, Long>,
        val pkgCategories: Map<String, String>,
        val error: Throwable?,
    )

    fun initialize() {
        appsManager.registerPackageCallback { changedPkg ->
            if (changedPkg != null) {
                iconCache.invalidatePackage(changedPkg)
            }
            scheduleCatalogSync()
        }
        scope.launch {
            val loadRes = rustCore.loadStateSnapshot(stateFile.absolutePath)
            val loadResult = loadRes.getOrNull()
            val loadErr = loadRes.exceptionOrNull()
            val loadStatus = loadResult?.status
            val fastState = loadResult?.snapshot?.state
            val fastRev = loadResult?.snapshot?.revision
            setPersistenceBlocked(loadStatus == RecoveryStatus.NewerSchema)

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

            var effectiveState = fastState
            var effectiveRev = fastRev
            if (fastState != null && !isPersistenceBlocked()) {
                val (markSeeded, seedCmds) = planCoreV4SeedCommands(
                    loadStatus = loadStatus,
                    alreadySeeded = uiPrefs.coreV4PrefsSeeded,
                    currentSettings = fastState.settings,
                    legacy = LegacyCoreV4PrefsSnapshot(
                        accentPalette = uiPrefs.accentPalette,
                        themedIconColor = uiPrefs.themedIconColor,
                        themedOverPack = uiPrefs.themedOverPack,
                        uiDensityScale = uiPrefs.uiDensityScale,
                        dockStyle = uiPrefs.dockStyle,
                        dockAlphaPercent = uiPrefs.dockAlphaPercent,
                        dockBottomOffsetDp = uiPrefs.dockBottomOffsetDp,
                        animationPreset = uiPrefs.animationPreset,
                        animationSpeedPercent = uiPrefs.animationSpeedPercent,
                        adaptiveNormalizeIcons = uiPrefs.adaptiveNormalizeIcons,
                        hideAllLabels = uiPrefs.hideAllLabels,
                        showFolderChromeInOpen = uiPrefs.showFolderChromeInOpen,
                        splitSwipeDownEnabled = uiPrefs.splitSwipeDownEnabled,
                        showAtAGlance = uiPrefs.showAtAGlance,
                        wallpaperDimPercent = uiPrefs.wallpaperDimPercent,
                    ),
                )
                if (seedCmds.isNotEmpty()) {
                    var failed = false
                    for (cmd in seedCmds) {
                        val res = rustCore.mutateAndPersist(stateFile.absolutePath, cmd)
                        res.onSuccess { tx ->
                            effectiveState = tx.snapshot.state
                            effectiveRev = tx.snapshot.revision
                        }.onFailure {
                            failed = true
                        }
                    }
                    if (!failed && markSeeded) {
                        uiPrefs.coreV4PrefsSeeded = true
                    }
                } else if (markSeeded) {
                    uiPrefs.coreV4PrefsSeeded = true
                }
            }

            val effSettings = effectiveState?.settings
            if (effSettings != null) {
                uiPrefs.appLocaleCache = effSettings.appLocale
            }

            uiState.update {
                it.copy(
                    activeIconPack = fastPack,
                    iconStyleSignature = fastConfig.signature,
                    themedBgColor = fastConfig.themedBgColor,
                    themedFgColor = fastConfig.themedFgColor,
                    doubleTapAction = uiPrefs.doubleTapAction,
                    accentPalette = effSettings?.accentPalette?.toPlatform() ?: it.accentPalette,
                    themedIconColor = effSettings?.themedIconColor?.toPlatform() ?: it.themedIconColor,
                    themedOverPack = effSettings?.themedOverPack ?: it.themedOverPack,
                    uiDensityScale = effSettings?.uiDensityScale?.toPlatform() ?: it.uiDensityScale,
                    dockStyle = effSettings?.dockStyle?.toPlatform() ?: it.dockStyle,
                    dockAlphaPercent = effSettings?.dockAlphaPercent?.toInt() ?: it.dockAlphaPercent,
                    dockBottomOffsetDp = effSettings?.dockBottomOffsetDp?.toInt() ?: it.dockBottomOffsetDp,
                    animationPreset = effSettings?.animationPreset?.toPlatform() ?: it.animationPreset,
                    animationSpeedPercent = effSettings?.animationSpeedPercent?.toInt() ?: it.animationSpeedPercent,
                    adaptiveNormalizeIcons = effSettings?.adaptiveNormalizeIcons ?: it.adaptiveNormalizeIcons,
                    hideAllLabels = effSettings?.hideAllLabels ?: it.hideAllLabels,
                    showFolderChromeInOpen = effSettings?.showFolderChromeInOpen ?: it.showFolderChromeInOpen,
                    splitSwipeDownEnabled = effSettings?.splitSwipeDownEnabled ?: it.splitSwipeDownEnabled,
                    showAtAGlance = effSettings?.atAGlanceEnabled ?: it.showAtAGlance,
                    wallpaperDimPercent = effSettings?.wallpaperDimPercent?.toInt() ?: it.wallpaperDimPercent,
                )
            }
            publishState(effectiveState, true, effectiveRev)
            when {
                loadErr != null -> showStatus(context.getString(R.string.error_generic, loadErr.message ?: ""))
                loadStatus == RecoveryStatus.RecoveredFromBackup -> showStatus(context.getString(R.string.state_recovered_backup))
                loadStatus == RecoveryStatus.PreservedCorrupt -> showStatus(context.getString(R.string.state_preserved_corrupt))
                loadStatus == RecoveryStatus.NewerSchema -> showStatus(context.getString(R.string.state_newer_schema))
            }
            refreshRuntimeStatuses()

            val bundle = catalogSyncMutex.withLock {
                val incoming = withContext(Dispatchers.IO) { appsManager.loadAllApps() }
                val syncRes = rustCore.syncCatalogAndMaybeSeed(
                    path = stateFile.absolutePath,
                    incoming = incoming,
                    nowMs = System.currentTimeMillis(),
                    persistenceBlocked = isPersistenceBlocked(),
                    seedPlanner = { st, inc ->
                        if (loadStatus == RecoveryStatus.CreatedDefault &&
                            st.homeItems.isEmpty() &&
                            st.dockItems.all { it == null } &&
                            inc.isNotEmpty()
                        ) {
                            buildInitialSeedCommands(st, inc)
                        } else {
                            emptyList()
                        }
                    },
                )
                val (times, cats) = withContext(Dispatchers.IO) {
                    val pkgs = incoming.map { it.packageName }.toSet()
                    val t = appsManager.loadPackageUpdateTimes(pkgs)
                    val isTr = Locale.getDefault().language == "tr"
                    val c = appsManager.loadPackageCategories(pkgs).mapNotNull { (pkg, cat) ->
                        appsManager.categorySuggestionLabel(cat, isTr)?.let { pkg to it }
                    }.toMap()
                    t to c
                }
                val resVal = syncRes.getOrNull()
                val diff = resVal?.diff
                val changed = resVal != null && (
                    resVal.seeded || (diff != null && (diff.added > 0u || diff.updated > 0u || diff.removed > 0u))
                    )
                CatalogSyncBundle(
                    snapshot = resVal?.snapshot,
                    changed = changed,
                    pkgTimes = times,
                    pkgCategories = cats,
                    error = syncRes.exceptionOrNull() ?: resVal?.saveError,
                )
            }
            packageUpdateTimes = bundle.pkgTimes
            uiState.update { it.copy(packageCategories = bundle.pkgCategories) }
            val ioErr = bundle.error
            if (ioErr != null) {
                if (isPersistenceBlocked() && ioErr is PersistStateException) {
                    showStatus(context.getString(R.string.state_newer_schema))
                } else {
                    showStatus(context.getString(R.string.state_save_failed, ioErr.message ?: ""))
                }
            }
            val syncedSnapshot = bundle.snapshot
            if (syncedSnapshot != null && (bundle.changed || fastState == null || fastState.apps.isEmpty() || bundle.pkgTimes.isNotEmpty())) {
                publishState(syncedSnapshot.state, true, syncedSnapshot.revision)
            }
            val finalState = syncedSnapshot?.state ?: fastState
            if (finalState != null) {
                preloadIconsInBackground(
                    finalState,
                    fastPack,
                    uiState.value.iconThemeEpoch,
                    fastConfig.signature,
                )
            }
        }
    }

    private fun buildInitialSeedCommands(state: LauncherState, incoming: List<AppEntry>): List<CoreCommand> {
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
        val commands = ArrayList<CoreCommand>(pickedDock.size + state.grid.columns.toInt() * 2)
        pickedDock.forEachIndexed { idx, app ->
            commands.add(
                CoreCommand.SetDockItem(
                    idx.toUByte(),
                    DockItem.App(AppKey(app.packageName, app.activityName, app.userSerial)),
                ),
            )
        }
        val dockSet = pickedDock.map { "${it.packageName}/${it.activityName}" }.toSet()
        val cols = state.grid.columns.toInt()
        val startRow = (state.grid.rows.toInt() - 2).coerceAtLeast(0)
        candidates
            .filter { "${it.packageName}/${it.activityName}" !in dockSet }
            .take(cols * 2)
            .forEachIndexed { i, app ->
                val key = AppKey(app.packageName, app.activityName, app.userSerial)
                commands.add(
                    CoreCommand.PlaceHomeItem(
                        HomeItemKind.App(key),
                        com.hafif.launcher.bridge.GridPos(0u, (i % cols).toUByte(), (startRow + i / cols).toUByte()),
                    ),
                )
            }
        return commands
    }

    fun preloadIconsInBackground(
        state: LauncherState,
        pack: LoadedIconPack?,
        epoch: Int,
        styleSignature: String,
    ) {
        preloadJob?.cancel()
        preloadJob = scope.launch(Dispatchers.IO) {
            delay(350L)
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            val priorityIds = HashSet<String>()
            state.homeItems.forEach { item ->
                when (val k = item.kind) {
                    is HomeItemKind.App -> priorityIds.add(k.key.stableId)
                    is HomeItemKind.Folder -> k.folder.apps.forEach { priorityIds.add(it.stableId) }
                    else -> Unit
                }
            }
            state.dockItems.forEach { item ->
                when (item) {
                    is DockItem.App -> priorityIds.add(item.key.stableId)
                    is DockItem.Folder -> item.folder.apps.forEach { priorityIds.add(it.stableId) }
                    null -> Unit
                }
            }
            // Cekmece ikonlari once, ana ekran/dock/klasor ikonlari EN SON yuklenir;
            // boylece 12 MiB LruCache icinde sicak kalirlar.
            val ordered = state.apps.sortedBy { if (it.key.stableId in priorityIds) 1 else 0 }
            val activityInfos = appsManager.loadLauncherActivityInfos()
            var count = 0
            for (app in ordered) {
                if (!isActive || uiState.value.iconThemeEpoch != epoch) return@launch
                val cacheKey = "${app.key.stableId}@${app.lastUpdateTimeMs}:${if (app.isArchived) 1 else 0}:$styleSignature"
                if (iconCache.getFromMemory(cacheKey) == null) {
                    val info = activityInfos[app.key.stableId] ?: continue
                    val sysDrawable = appsManager.loadBadgedIcon(info) ?: continue
                    val packDrawable = pack?.loadIconForApp(app.key)
                    iconCache.putIfAbsent(cacheKey, app.isArchived, sysDrawable, packDrawable, saveToDisk = false)
                }
                count++
                if (count % 6 == 0) yield()
            }
        }
    }

    fun scheduleCatalogSync(debounceMs: Long = 320L) {
        catalogDebounceJob?.cancel()
        catalogDebounceJob = scope.launch {
            delay(debounceMs)
            triggerCatalogSync()
        }
    }

    fun triggerCatalogSync() {
        if (catalogSyncJob?.isActive == true) {
            catalogSyncDirty = true
            return
        }
        catalogSyncJob = scope.launch {
            do {
                catalogSyncDirty = false
                refreshCatalogFromSystem()
            } while (catalogSyncDirty && isActive)
        }
    }

    private suspend fun refreshCatalogFromSystem() {
        val bundle = catalogSyncMutex.withLock {
            val incoming = withContext(Dispatchers.IO) { appsManager.loadAllApps() }
            val syncRes = rustCore.syncCatalogAndMaybeSeed(
                path = stateFile.absolutePath,
                incoming = incoming,
                nowMs = System.currentTimeMillis(),
                persistenceBlocked = isPersistenceBlocked(),
            )
            val (pkgTimes, pkgCats) = withContext(Dispatchers.IO) {
                val pkgSet = incoming.map { it.packageName }.toSet()
                val t = appsManager.loadPackageUpdateTimes(pkgSet)
                val isTr = Locale.getDefault().language == "tr"
                val c = appsManager.loadPackageCategories(pkgSet).mapNotNull { (pkg, cat) ->
                    appsManager.categorySuggestionLabel(cat, isTr)?.let { pkg to it }
                }.toMap()
                t to c
            }
            val resVal = syncRes.getOrNull()
            CatalogSyncBundle(
                snapshot = resVal?.snapshot,
                changed = true,
                pkgTimes = pkgTimes,
                pkgCategories = pkgCats,
                error = syncRes.exceptionOrNull() ?: resVal?.saveError,
            )
        }
        packageUpdateTimes = bundle.pkgTimes
        uiState.update { it.copy(packageCategories = bundle.pkgCategories) }
        val ioErr = bundle.error
        if (ioErr != null && !isPersistenceBlocked()) {
            showStatus(context.getString(R.string.state_save_failed, ioErr.message ?: ""))
        }
        val snap = bundle.snapshot
        if (snap != null) {
            publishState(snap.state, true, snap.revision)
        } else {
            publishState(null, true, null)
        }
    }

    fun destroy() {
        appsManager.unregisterPackageCallback()
    }
}
