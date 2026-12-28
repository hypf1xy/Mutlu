# Proposal

## Why

Users cannot drag an app icon from the app drawer onto a chosen home screen cell, and vertical drawer pulls currently trigger per-frame root recompositions with a non-1:1 drag ratio (`0.36f` range vs `0.72f` translation).

## What Changes

- Fix `MainActivity.kt` drawer pull gesture so `drawerProgress.value` is read only inside `graphicsLayer` and `derivedStateOf`, eliminating per-frame root/workspace recompositions, and match drag range to translation distance (`0.85f`) for 1:1 finger tracking.
- Add drawer-to-home placement drag: long-press + drag past slop on an app in `AppDrawerSheet` closes the drawer and arms `draggingDrawerApp` on `WorkspaceScreen` / `WorkspacePageGrid`, highlighting cells and supporting page-edge turns, cell drop via `CoreCommand.PlaceHomeItem`, Cancel/Back dismissal, and `layoutLocked` protection.

## Capabilities

### New Capabilities
- `drawer-drag-drop`: Dragging an app from `AppDrawerSheet` onto a chosen cell on `WorkspacePageGrid` with `layoutLocked`, cancel, and page-edge turn support.

### Modified Capabilities

## Impact

- **Contracts affected**: None (`PROTOCOL.md`, `BACKUP_FORMAT.md`, `PERMISSIONS.md` unchanged; reuses existing `CoreCommand.PlaceHomeItem`).
- **Out of scope**: Cross-app Android `View.startDragAndDrop` or Rust schema changes.
- **Files**: `MainActivity.kt`, `AppDrawerSheet.kt`, `WorkspaceScreen.kt`, `WorkspacePageGrid.kt`, `LauncherStateHolder.kt`, `HomeComponentsUnitTest.kt`.
