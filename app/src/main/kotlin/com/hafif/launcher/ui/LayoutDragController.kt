package com.hafif.launcher.ui

import android.content.Context
import com.hafif.launcher.R
import com.hafif.launcher.bridge.AppCatalogEntry
import com.hafif.launcher.bridge.CoreCommand
import com.hafif.launcher.bridge.DockItem
import com.hafif.launcher.bridge.GridConfig
import com.hafif.launcher.bridge.GridPos
import com.hafif.launcher.bridge.HomeItem
import com.hafif.launcher.bridge.HomeItemKind
import com.hafif.launcher.bridge.LauncherState
import com.hafif.launcher.bridge.PersistStateException
import com.hafif.launcher.bridge.RustCore
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class LayoutDragController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val rustCore: RustCore,
    private val stateFile: File,
    private val uiState: MutableStateFlow<LauncherUiState>,
    private val isLayoutLocked: () -> Boolean,
    private val guardUnlocked: () -> Boolean,
    private val closeContextMenu: () -> Unit,
    private val publishState: (LauncherState, Long) -> Unit,
    private val handlePersistFailure: (Throwable, Boolean) -> Unit,
    private val showStatus: (String) -> Unit,
) {
    private var layoutMutationSeq: Long = 0L

    fun startDraggingHomeItem(item: HomeItem) {
        closeContextMenu()
        if (!guardUnlocked()) return
        uiState.update { it.copy(draggingHomeItem = item, draggingDrawerApp = null, editingWidgetId = null) }
    }

    fun startDraggingDrawerApp(entry: AppCatalogEntry) {
        closeContextMenu()
        if (!guardUnlocked()) return
        uiState.update {
            it.copy(
                drawerOpen = false,
                draggingHomeItem = null,
                draggingDrawerApp = entry,
                editingWidgetId = null,
            )
        }
    }

    fun dropDraggingDrawerAppOnCell(targetPos: GridPos) {
        if (isLayoutLocked()) {
            uiState.update { it.copy(draggingDrawerApp = null) }
            showStatus(context.getString(R.string.layout_locked_hint))
            return
        }
        val entry = uiState.value.draggingDrawerApp ?: return
        dropDrawerAppDirectly(entry, targetPos)
    }

    fun dropDrawerAppDirectly(entry: AppCatalogEntry, targetPos: GridPos) {
        if (isLayoutLocked()) {
            uiState.update { it.copy(draggingDrawerApp = null) }
            showStatus(context.getString(R.string.layout_locked_hint))
            return
        }
        val currentState = uiState.value.state ?: return
        val clamped = clampGridDropPos(
            pos = targetPos,
            pageCount = currentState.pageCount.toInt().coerceAtLeast(1),
            cols = currentState.grid.columns.toInt(),
            rows = currentState.grid.rows.toInt(),
        )
        uiState.update { it.copy(draggingDrawerApp = null) }
        scope.launch {
            rustCore.mutateAndPersist(
                stateFile.absolutePath,
                CoreCommand.PlaceHomeItem(HomeItemKind.App(entry.key), clamped),
            ).onSuccess { tx ->
                publishState(tx.snapshot.state, tx.snapshot.revision)
            }.onFailure { err ->
                handlePersistFailure(err, true)
            }
        }
    }

    fun cancelDragging() {
        uiState.update { it.copy(draggingHomeItem = null, draggingDrawerApp = null) }
    }

    fun dropDraggingItemOnCell(targetPos: GridPos) {
        if (isLayoutLocked()) {
            uiState.update { it.copy(draggingHomeItem = null) }
            showStatus(context.getString(R.string.layout_locked_hint))
            return
        }
        val dragging = uiState.value.draggingHomeItem ?: return
        val currentState = uiState.value.state ?: return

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

        if (!canFolderize && resolvedTarget == dragging.pos) {
            uiState.update { it.copy(draggingHomeItem = null) }
            return
        }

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
        uiState.update { it.copy(draggingHomeItem = null, state = optimisticState) }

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
                    publishState(tx.snapshot.state, tx.snapshot.revision)
                }.onFailure { err ->
                    if (err is PersistStateException && err.snapshot != null) {
                        publishState(err.snapshot.state, err.snapshot.revision)
                    } else {
                        rustCore.getStateSnapshot().onSuccess { snap ->
                            publishState(snap.state, snap.revision)
                        }
                    }
                    handlePersistFailure(err, false)
                }
            }
        }
    }

    fun addAppToHome(entry: AppCatalogEntry, page: Int) {
        closeContextMenu()
        val maxPage = ((uiState.value.state?.pageCount?.toInt() ?: 1) - 1).coerceAtLeast(0)
        val safePage = page.coerceIn(0, maxPage).toUShort()
        scope.launch {
            val res = rustCore.mutateAndPersist(
                stateFile.absolutePath,
                CoreCommand.PlaceHomeItem(HomeItemKind.App(entry.key), GridPos(safePage, 0u, 0u)),
            )
            res.onSuccess { tx ->
                publishState(tx.snapshot.state, tx.snapshot.revision)
                uiState.update { it.copy(drawerOpen = false) }
            }.onFailure { err ->
                handlePersistFailure(err, true)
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
                publishState(tx.snapshot.state, tx.snapshot.revision)
            }.onFailure { err ->
                handlePersistFailure(err, true)
            }
        }
    }

    fun pinAppToDock(entry: AppCatalogEntry) {
        closeContextMenu()
        val dock = uiState.value.state?.dockItems ?: return
        val slot = dock.indexOfFirst { it == null }.takeIf { it >= 0 } ?: 0
        scope.launch {
            val res = rustCore.mutateAndPersist(
                stateFile.absolutePath,
                CoreCommand.SetDockItem(slot.toUByte(), DockItem.App(entry.key)),
            )
            res.onSuccess { tx ->
                publishState(tx.snapshot.state, tx.snapshot.revision)
            }.onFailure { err ->
                handlePersistFailure(err, true)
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
                publishState(tx.snapshot.state, tx.snapshot.revision)
            }.onFailure { err ->
                handlePersistFailure(err, true)
            }
        }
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
}
