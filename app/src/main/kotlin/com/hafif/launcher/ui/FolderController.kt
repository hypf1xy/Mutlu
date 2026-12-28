package com.hafif.launcher.ui

import android.content.Context
import com.hafif.launcher.R
import com.hafif.launcher.bridge.AppCatalogEntry
import com.hafif.launcher.bridge.AppKey
import com.hafif.launcher.bridge.CoreCommand
import com.hafif.launcher.bridge.FolderItem
import com.hafif.launcher.bridge.FolderPreviewStyle
import com.hafif.launcher.bridge.FolderShape
import com.hafif.launcher.bridge.FolderSortMode
import com.hafif.launcher.bridge.GridPos
import com.hafif.launcher.bridge.HomeItemKind
import com.hafif.launcher.bridge.LauncherSettings
import com.hafif.launcher.bridge.LauncherState
import com.hafif.launcher.bridge.PostcardCodec
import com.hafif.launcher.bridge.RustCore
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class FolderController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val rustCore: RustCore,
    private val stateFile: File,
    private val uiState: MutableStateFlow<LauncherUiState>,
    private val currentHomePage: () -> Int,
    private val closeContextMenu: () -> Unit,
    private val launchApp: (AppCatalogEntry) -> Unit,
    private val updateSettings: ((LauncherSettings) -> LauncherSettings) -> Unit,
    private val publishState: (LauncherState, Long) -> Unit,
    private val handlePersistFailure: (Throwable) -> Unit,
    private val showStatus: (String) -> Unit,
) {
    fun onFolderTap(folder: FolderItem, anchor: AnchorRect? = null) {
        if ((folder.coverMode || folder.previewStyle == FolderPreviewStyle.Cover) && folder.apps.isNotEmpty()) {
            val first = folder.apps.firstOrNull()?.let { uiState.value.appsByKey[it.stableId] }
            if (first != null) {
                launchApp(first)
                return
            }
        }
        openFolder(folder, anchor)
    }

    fun openFolder(folder: FolderItem?, anchor: AnchorRect? = null) {
        uiState.update {
            it.copy(
                openFolder = folder,
                openFolderAnchor = if (folder != null) (anchor ?: it.openFolderAnchor) else null,
            )
        }
    }

    fun toggleFolderCoverMode(folder: FolderItem) {
        scope.launch {
            rustCore.mutateAndPersist(
                stateFile.absolutePath,
                CoreCommand.SetFolderCoverMode(folder.id, !folder.coverMode),
            ).onSuccess { tx ->
                publishState(tx.snapshot.state, tx.snapshot.revision)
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
                publishState(tx.snapshot.state, tx.snapshot.revision)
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
                publishState(tx.snapshot.state, tx.snapshot.revision)
                if (dissolved) {
                    uiState.update { it.copy(openFolder = null) }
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
                publishState(tx.snapshot.state, tx.snapshot.revision)
                if (dissolved) {
                    uiState.update { it.copy(openFolder = null) }
                    showStatus(context.getString(R.string.folder_dissolved_hint))
                }
            }.onFailure { err -> handlePersistFailure(err) }
        }
    }

    fun extractAppFromFolderToHome(folder: FolderItem, entry: AppCatalogEntry) {
        val maxPage = ((uiState.value.state?.pageCount?.toInt() ?: 1) - 1).coerceAtLeast(0)
        val safePage = currentHomePage().coerceIn(0, maxPage).toUShort()
        scope.launch {
            val remRes = rustCore.mutateAndPersist(
                stateFile.absolutePath,
                CoreCommand.RemoveAppFromFolder(folder.id, entry.key),
            )
            remRes.onSuccess { tx ->
                val dissolved = runCatching { PostcardCodec.decodeBool(tx.payload) }.getOrDefault(false)
                publishState(tx.snapshot.state, tx.snapshot.revision)
                if (dissolved) uiState.update { it.copy(openFolder = null) }
                rustCore.mutateAndPersist(
                    stateFile.absolutePath,
                    CoreCommand.PlaceHomeItem(HomeItemKind.App(entry.key), GridPos(safePage, 0u, 0u)),
                ).onSuccess { placeTx ->
                    publishState(placeTx.snapshot.state, placeTx.snapshot.revision)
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
}
