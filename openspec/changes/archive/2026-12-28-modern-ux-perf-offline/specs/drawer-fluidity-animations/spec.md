# drawer-fluidity-animations Specification

## Purpose
Deliver responsive 120 Hz app drawer scrolling, selectable animation profiles across launcher transitions, and seamless single-gesture pointer-tracked drag-and-drop from the app drawer to the home screen.

## ADDED Requirements

### Requirement: Selectable animation profiles and motion scale
The launcher SHALL offer selectable animation presets (`Snappy`, `Fluid`, `Minimal`, `Reduced`) and a motion speed multiplier applied consistently to drawer open/close, folder open/close, page transitions, context menus, and press feedback.

#### Scenario: User changes animation preset
- **WHEN** the user selects `Snappy`, `Fluid`, `Minimal`, or `Reduced` in Settings
- **THEN** subsequent drawer, folder, menu, and page transitions use the selected preset's curve and duration scale (with `Reduced` minimizing movement for accessibility/comfort).

### Requirement: Smooth 120 Hz app drawer scrolling
App drawer opening, vertical pulling, and grid flinging SHALL avoid per-frame root recompositions, maintain stable item keys, prewarm visible/adjacent icons, and use tuned spring fling physics for responsive, jank-free motion.

#### Scenario: User opens and flings the app drawer
- **WHEN** the user drags the drawer open and flings through a large app list
- **THEN** drawer motion tracks the finger smoothly 1:1 without stutter and grid items settle naturally without dropped-frame spikes.

### Requirement: Single-gesture pointer-tracked drawer-to-home drag-and-drop
Long-pressing an app in the app drawer and dragging past touch slop SHALL keep a single uninterrupted gesture: the drawer smoothly fades out, a floating animated icon follows the user's pointer over the home screen, target cells highlight live (including page-edge turns), and releasing the pointer places the app on that cell (or cancels cleanly if layout is locked or released outside/cancelled).

#### Scenario: Successful single-gesture drag from drawer to home
- **WHEN** the user long-presses an app in the drawer, drags past touch slop, moves over a desired home cell, and releases
- **THEN** the drawer fades away automatically, a floating icon tracks the finger continuously, the hovered cell animates as highlighted, and the app is placed at that cell upon release without requiring a second tap.

#### Scenario: Drag near screen edge turns workspace page
- **WHEN** the user holds the dragged floating icon near the left or right edge of the home screen
- **THEN** the workspace smoothly turns to the adjacent page while keeping the floating icon attached to the pointer.

#### Scenario: Home layout is locked
- **WHEN** the user attempts to drag an app from the drawer to home while `layoutLocked` is enabled
- **THEN** placement is refused with concise feedback and the workspace layout remains unchanged.
