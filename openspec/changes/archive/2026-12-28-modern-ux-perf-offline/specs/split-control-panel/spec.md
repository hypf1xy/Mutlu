# split-control-panel Specification

## Purpose
Introduce a mid-screen split swipe-down gesture separating the notification shade from a new minimalist, customizable in-app Control Panel, and expose the Control Panel as a selectable workspace gesture action.

## ADDED Requirements

### Requirement: Mid-screen split swipe-down gesture
On the home screen, downward swipe gestures SHALL support split mode enabled by default: swiping down on the left half (`x < width / 2`) expands the system notification shade, and swiping down on the right half (`x >= width / 2`) opens the in-app Control Panel.

#### Scenario: Swipe down on left half of home screen
- **WHEN** split swipe-down is enabled and the user swipes down starting left of the horizontal midpoint
- **THEN** the system notification shade expands (using the existing `EXPAND_STATUS_BAR` permission, with graceful fallback if unavailable).

#### Scenario: Swipe down on right half of home screen
- **WHEN** split swipe-down is enabled and the user swipes down starting at or right of the horizontal midpoint
- **THEN** the minimalist in-app Control Panel opens smoothly.

### Requirement: Customizable minimalist in-app Control Panel
The in-app Control Panel SHALL match the launcher's minimalist aesthetic and allow users to add, remove, and reorder quick control shortcuts (e.g., Torch, Wi-Fi/Bluetooth/System Settings deep links, DND/Sound settings, Lock Screen, Restart Launcher, App Search, and pinned apps) without adding forbidden or network permissions.

#### Scenario: User customizes Control Panel tiles
- **WHEN** the user toggles or reorders tiles and pinned apps inside Control Panel edit mode or Settings
- **THEN** the Control Panel immediately reflects the updated layout and persists it locally.

### Requirement: Control Panel gesture binding
The `Control Panel` action SHALL be available for home gestures (including swipe-down left/right, swipe-up, double-tap, and horizontal/left-right swipe options where enabled).

#### Scenario: User binds a swipe gesture to Control Panel
- **WHEN** the user assigns `Control Panel` to a workspace gesture in Settings
- **THEN** performing that gesture on the home screen opens the in-app Control Panel.
