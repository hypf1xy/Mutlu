# Drawer Drag-and-Drop Specification

## ADDED Requirements

### Requirement: Long-press drag arms home placement mode
Long-pressing an app in `AppDrawerSheet` without dragging SHALL continue to open `QuickMenuDialog`; dragging past touch slop SHALL close the drawer and activate `draggingDrawerApp` placement mode on the home grid.

#### Scenario: Layout locked blocks drawer drag placement
- **WHEN** `settings.layoutLocked` is `true` and the user attempts to drag a drawer app to the home screen
- **THEN** placement mode is not entered and the `layout_locked_hint` status message is shown

#### Scenario: User drops drawer app on chosen cell
- **WHEN** the user drags an app from `AppDrawerSheet` past slop, navigates pages if desired, and drops/taps cell `(page, col, row)`
- **THEN** `CoreCommand.PlaceHomeItem(HomeItemKind.App(entry.key), clampedPos)` is persisted and `draggingDrawerApp` is cleared

#### Scenario: User cancels drawer drop mode
- **WHEN** the user taps Cancel or presses Back while `draggingDrawerApp` is active
- **THEN** `draggingDrawerApp` is cleared without mutating `homeItems`
