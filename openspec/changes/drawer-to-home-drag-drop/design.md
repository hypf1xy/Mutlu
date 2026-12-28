# Design

## Context

`WorkspacePageGrid` already supports cell highlights, edge page turning, and an overlay drag/tap drop surface when `dragging != null && !directDragActive`. Reusing that surface for `draggingDrawerApp` avoids duplicating grid hit-testing or adding fragile cross-overlay pointer forwarding.

## Goals / Non-Goals

- **Goals**:
  - Eliminate per-frame Compose recomposition during drawer pull (`derivedStateOf` + deferred `graphicsLayer` reads).
  - Match drag range and translation distance 1:1.
  - Reuse `CoreCommand.PlaceHomeItem` and honor `layoutLocked`.
- **Non-Goals**:
  - Changing `core/` Rust commands or backup schema.

## Decisions

- Extract pure `clampGridDropPos(pos, pageCount, cols, rows)` and `shouldStartDrawerDrag(distancePx, slopPx)` helpers so JVM unit tests verify clamping and slop logic.
- In `MainActivity.kt`, pass `drawerProgressProvider: () -> Float` into `WorkspaceScreen`'s `graphicsLayer` instead of reading `drawerProgress.value` at root composition.
- In `AppDrawerSheet.kt`, attach `detectDragGesturesAfterLongPress` to grid items so short long-press opens the menu and drag past slop starts `draggingDrawerApp`.
- In `WorkspacePageGrid.kt`, enable the cell drop overlay when `isDraggingAny = dragging != null || draggingDrawerApp != null`, including edge page turns (`edgePx = 28.dp`).

## Risks / Trade-offs

- Because `AppDrawerSheet` closes immediately on drag start, the user completes placement with a single tap or drag directly on the highlighted home grid (reliable across Android versions and page turns, zero lost pointer events when the sheet unmounts).
