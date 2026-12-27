package com.hafif.launcher.ui

import android.content.ComponentName
import android.content.Context
import com.hafif.launcher.R
import com.hafif.launcher.bridge.CoreCommand
import com.hafif.launcher.bridge.GridPos
import com.hafif.launcher.bridge.HomeItem
import com.hafif.launcher.bridge.HomeItemKind
import com.hafif.launcher.bridge.LauncherState
import com.hafif.launcher.bridge.PersistStateException
import com.hafif.launcher.bridge.RustCore
import com.hafif.launcher.bridge.WidgetSlot
import com.hafif.launcher.platform.LauncherWidgetHost
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class WidgetController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val rustCore: RustCore,
    private val widgetHost: LauncherWidgetHost,
    private val stateFile: File,
    private val uiState: MutableStateFlow<LauncherUiState>,
    private val guardUnlocked: () -> Boolean,
    private val closeContextMenu: () -> Unit,
    private val publishState: (LauncherState?, Long?) -> Unit,
    private val handlePersistFailure: (Throwable) -> Unit,
    private val showStatus: (String) -> Unit,
) {
    fun openWidgetPicker() {
        closeContextMenu()
        uiState.update {
            it.copy(workspaceMenuOpen = false, drawerOpen = false, widgetPickerOpen = true)
        }
        val snapshot = uiState.value
        val grid = snapshot.state?.grid
        val cols = grid?.columns?.toInt() ?: 4
        val rows = grid?.rows?.toInt() ?: 5
        val cw = snapshot.workspaceCellWidthDp
        val ch = snapshot.workspaceCellHeightDp
        scope.launch {
            val list = withContext(Dispatchers.IO) {
                widgetHost.listInstalledWidgets(cols, rows, cw, ch)
            }
            uiState.update { it.copy(installedWidgets = list) }
        }
    }

    fun closeWidgetPicker() {
        uiState.update { it.copy(widgetPickerOpen = false) }
    }

    fun placeBoundWidget(
        widgetId: Int,
        provider: ComponentName,
        spanX: Int,
        spanY: Int,
        preferredPage: Int,
    ) {
        val maxPage = ((uiState.value.state?.pageCount?.toInt() ?: 1) - 1).coerceAtLeast(0)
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
                publishState(tx.snapshot.state, tx.snapshot.revision)
            }.onFailure { err ->
                if (err !is PersistStateException) {
                    widgetHost.deleteWidgetId(widgetId)
                }
                handlePersistFailure(err)
            }
        }
    }

    fun setEditingWidgetId(id: ULong?) {
        if (id != null && !guardUnlocked()) return
        uiState.update { it.copy(editingWidgetId = id) }
    }

    fun setEditingStackItemId(id: ULong?) {
        if (id != null && !guardUnlocked()) return
        uiState.update { it.copy(editingStackItemId = id, editingWidgetId = null) }
    }

    fun openWidgetPickerForStack(homeItemId: ULong) {
        if (!guardUnlocked()) return
        uiState.update { it.copy(editingStackItemId = null, editingWidgetId = null, stackTargetHomeItemId = homeItemId) }
        openWidgetPicker()
    }

    fun clearStackTarget() {
        uiState.update { it.copy(stackTargetHomeItemId = null) }
    }

    fun addWidgetToStack(homeItemId: ULong, widgetId: Int, provider: ComponentName) {
        uiState.update { it.copy(stackTargetHomeItemId = null) }
        if (!guardUnlocked()) {
            widgetHost.deleteWidgetId(widgetId)
            return
        }
        scope.launch {
            rustCore.mutateAndPersist(
                stateFile.absolutePath,
                CoreCommand.AddWidgetToStack(homeItemId, WidgetSlot(widgetId, provider.flattenToString())),
            ).onSuccess { tx ->
                publishState(tx.snapshot.state, tx.snapshot.revision)
            }.onFailure { err ->
                if (err !is PersistStateException) widgetHost.deleteWidgetId(widgetId)
                handlePersistFailure(err)
            }
        }
    }

    fun updateWidgetStack(homeItemId: ULong, oldWidgets: List<WidgetSlot>, newWidgets: List<WidgetSlot>, activeIndex: Int) {
        uiState.update { it.copy(editingStackItemId = null) }
        if (!guardUnlocked()) return
        val keptIds = newWidgets.map { it.widgetId }.toSet()
        val removedIds = oldWidgets.filter { it.widgetId !in keptIds }.map { it.widgetId }
        scope.launch {
            rustCore.mutateAndPersist(
                stateFile.absolutePath,
                CoreCommand.UpdateWidgetStack(homeItemId, newWidgets, activeIndex.coerceAtLeast(0).toUShort()),
            ).onSuccess { tx ->
                removedIds.forEach { widgetHost.deleteWidgetId(it) }
                publishState(tx.snapshot.state, tx.snapshot.revision)
            }.onFailure { err ->
                handlePersistFailure(err)
            }
        }
    }

    fun resizeWidget(item: HomeItem, newSpanX: Int, newSpanY: Int) {
        if (!guardUnlocked()) return
        val grid = uiState.value.state?.grid ?: return
        val sx = newSpanX.coerceIn(1, grid.columns.toInt()).toUByte()
        val sy = newSpanY.coerceIn(1, grid.rows.toInt()).toUByte()
        val target = item.pos.copy(spanX = sx, spanY = sy)
        scope.launch {
            val res = rustCore.mutateAndPersist(
                stateFile.absolutePath,
                CoreCommand.MoveHomeItem(item.id, target),
            )
            res.onSuccess { tx ->
                publishState(tx.snapshot.state, tx.snapshot.revision)
            }.onFailure { err ->
                handlePersistFailure(err)
            }
        }
    }

    fun removeWidgetItem(item: HomeItem) {
        if (!guardUnlocked()) return
        val widgetId = (item.kind as? HomeItemKind.Widget)?.widgetId
        uiState.update { it.copy(editingWidgetId = null) }
        scope.launch {
            val res = rustCore.mutateAndPersist(
                stateFile.absolutePath,
                CoreCommand.RemoveHomeItem(item.id),
            )
            res.onSuccess { tx ->
                if (widgetId != null) widgetHost.deleteWidgetId(widgetId)
                publishState(tx.snapshot.state, tx.snapshot.revision)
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
}
