# in-launcher-mini-shells Specification

## Purpose
Deliver optional, zero-new-permission Layer 1 in-launcher previews/shells for Dynamic Island, Assistive Touch, and minimal notification bubble chips strictly scoped within the launcher process.

## ADDED Requirements

### Requirement: Optional in-launcher Dynamic Island pill
The launcher SHALL provide an optional minimalist top pill inside the home screen displaying live offline launcher status (date/time, active torch, battery percentage, and notification-dot count when dot listener is enabled) with expandable quick actions.

#### Scenario: Dynamic Island enabled inside offline launcher
- **WHEN** the user enables the in-launcher Dynamic Island toggle in Settings
- **THEN** a compact capsule renders on the home screen without requesting `SYSTEM_ALERT_WINDOW` or reading notification text content, and tapping it expands concise quick actions.

### Requirement: Optional in-launcher Assistive Touch button
The launcher SHALL provide an optional translucent, draggable floating quick button inside the launcher that opens a compact radial/card menu (Home, Control Panel, Notifications, Torch, Lock, Restart, pinned shortcut apps).

#### Scenario: User drags and taps Assistive Touch button
- **WHEN** the user drags the Assistive Touch button to a screen edge inside the launcher and taps it
- **THEN** it snaps softly to the nearest edge, persists its position, and opens the minimalist quick menu on tap.

### Requirement: Optional in-launcher minimal notification bubble chip
When the existing optional notification-dot listener is enabled, the launcher SHALL provide an optional minimalist Messenger-style floating badge chip inside the home screen summarizing apps with unread counts and allowing quick launch on tap.

#### Scenario: Bubble chip displays unread count without content access
- **WHEN** the user enables the in-launcher bubble chip and apps have active unread notification counts
- **THEN** a minimal floating icon/count bubble renders inside the launcher and tapping opens the corresponding app without reading notification message content.
