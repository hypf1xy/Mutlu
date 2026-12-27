package com.hafif.launcher.ui

import android.content.Context
import android.net.Uri
import com.hafif.launcher.R
import com.hafif.launcher.bridge.BackupTooLargeException
import com.hafif.launcher.bridge.CoreSnapshot
import com.hafif.launcher.bridge.HomeItemKind
import com.hafif.launcher.bridge.LauncherSettings
import com.hafif.launcher.bridge.LauncherState
import com.hafif.launcher.bridge.RustCore
import com.hafif.launcher.bridge.readBackupBytesWithLimit
import com.hafif.launcher.cache.IconCache
import com.hafif.launcher.cache.IconRenderConfig
import com.hafif.launcher.platform.IconPackManager
import com.hafif.launcher.platform.LauncherAppsManager
import com.hafif.launcher.platform.LauncherWidgetHost
import com.hafif.launcher.platform.LoadedIconPack
import com.hafif.launcher.platform.UiPreferences
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class BackupController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val rustCore: RustCore,
    private val appsManager: LauncherAppsManager,
    private val widgetHost: LauncherWidgetHost,
    private val iconCache: IconCache,
    private val iconPackManager: IconPackManager,
    private val uiPrefs: UiPreferences,
    private val stateFile: File,
    private val uiState: MutableStateFlow<LauncherUiState>,
    private val buildIconConfig: (LauncherSettings) -> IconRenderConfig,
    private val publishState: (LauncherState?, Long?) -> Unit,
    private val preloadIcons: (LauncherState, LoadedIconPack?, Int, String) -> Unit,
    private val showStatus: (String) -> Unit,
) {
    private fun applyBackupRestoredSnapshot(snapshot: CoreSnapshot) {
        scope.launch {
            val (loadedPack, cfg) = withContext(Dispatchers.IO) {
                val pack = iconPackManager.loadPack(snapshot.state.settings.iconPackPackage)
                val renderCfg = buildIconConfig(snapshot.state.settings)
                iconCache.updateStyle(renderCfg, pack)
                pack to renderCfg
            }
            val nextEpoch = uiState.value.iconThemeEpoch + 1
            uiState.update {
                it.copy(
                    activeIconPack = loadedPack,
                    iconThemeEpoch = nextEpoch,
                    iconStyleSignature = cfg.signature,
                    themedBgColor = cfg.themedBgColor,
                    themedFgColor = cfg.themedFgColor,
                )
            }
            publishState(snapshot.state, snapshot.revision)
            preloadIcons(snapshot.state, loadedPack, nextEpoch, cfg.signature)
        }
    }

    fun exportBackupToUri(uri: Uri) {
        scope.launch {
            val prefsBlob = uiPrefs.exportAsBackupText()
            val bytesRes = rustCore.exportBackupFull(prefsBlob)
            val writeRes = bytesRes.mapCatching { bytes ->
                withContext(Dispatchers.IO) {
                    val out = context.contentResolver.openOutputStream(uri)
                        ?: error("Dosya acilamadi")
                    out.use { it.write(bytes) }
                    bytes.size
                }
            }
            writeRes.onSuccess { count ->
                showStatus(context.resources.getQuantityString(R.plurals.backup_export_ok, count, count))
            }.onFailure { err ->
                if (err is CancellationException) throw err
                showStatus(context.getString(R.string.error_generic, err.message ?: ""))
            }
        }
    }

    fun importBackupFromUri(uri: Uri) {
        scope.launch {
            val rollbackPrefs = uiPrefs.exportAsBackupText()
            val readRes = withContext(Dispatchers.IO) {
                runCatching {
                    val input = context.contentResolver.openInputStream(uri)
                        ?: error("Dosya okunamadi")
                    input.use { readBackupBytesWithLimit(it) }
                }
            }
            val bytes = readRes.getOrElse { err ->
                if (err is CancellationException) throw err
                if (err is BackupTooLargeException) {
                    showStatus(context.getString(R.string.backup_import_too_large))
                } else {
                    showStatus(context.getString(R.string.backup_import_rolled_back, err.message ?: ""))
                }
                return@launch
            }

            val importRes = rustCore.importBackupFullAtomic(
                path = stateFile.absolutePath,
                backupBytes = bytes,
                rollbackPrefsBlob = rollbackPrefs,
            )
            importRes.onSuccess { res ->
                if (res.restoredPrefsBlob != null) {
                    uiPrefs.importFromBackupText(res.restoredPrefsBlob)
                }
                val (missingApps, missingWidgets) = withContext(Dispatchers.IO) {
                    val installedIds = appsManager.loadAllApps()
                        .map { "${it.packageName}/${it.activityName}#${it.userSerial}" }
                        .toSet()
                    val mApps = res.snapshot.state.homeItems.count {
                        it.kind is HomeItemKind.App && it.kind.key.stableId !in installedIds
                    }
                    val mWidgets = res.snapshot.state.homeItems.sumOf { item ->
                        when (val k = item.kind) {
                            is HomeItemKind.Widget -> if (widgetHost.getWidgetInfo(k.widgetId) == null) 1 else 0
                            is HomeItemKind.WidgetStack -> k.stack.widgets.count { widgetHost.getWidgetInfo(it.widgetId) == null }
                            else -> 0
                        }
                    }
                    mApps to mWidgets
                }
                uiState.update {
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
                applyBackupRestoredSnapshot(res.snapshot)
                if (missingApps > 0 || missingWidgets > 0) {
                    showStatus(context.getString(R.string.backup_import_missing_report, missingApps, missingWidgets))
                } else {
                    showStatus(context.getString(R.string.backup_import_ok))
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                uiPrefs.importFromBackupText(rollbackPrefs)
                showStatus(context.getString(R.string.backup_import_rolled_back, err.message ?: ""))
            }
        }
    }
}
