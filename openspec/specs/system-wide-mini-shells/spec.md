# system-wide-mini-shells Specification

## Purpose

Deliver the Layer 2 system-wide Dynamic Island, Assistive Touch, and count-only notification bubble in the `extended` edition with Layer 1 visual parity, safe cross-app actions, persistent positioning, and a strict no-content-reading privacy boundary.

## Requirements

### Requirement: System-wide Dynamic Island overlay
The `extended` edition SHALL render a top-center Dynamic Island capsule above other apps showing date/time, battery percentage, torch state when known, and unread notification count when the dot listener is enabled, with tap-to-expand quick actions and non-focusable window behavior.

#### Scenario: Expand and trigger quick actions over another app
- **WHEN** the system-wide Dynamic Island is enabled and the user taps it while another app is foreground
- **THEN** the capsule expands to show concise quick actions and invokes the chosen launcher, search, or control-panel action without reading the foreground app's screen content.

#### Scenario: Compact media strip availability
- **WHEN** the `extended` Media Player toggle is enabled and notification-listener access is granted with an active media session
- **THEN** the system-wide Dynamic Island shows a compact now-playing strip with play/pause, and hides or clears the strip immediately when media is disabled, permission is revoked, or no session remains active.

### Requirement: System-wide Assistive Touch overlay
The `extended` edition SHALL render a translucent, draggable edge-snapping Assistive Touch button above other apps offering the Layer 1 action set (Search, Control Panel, Notifications, Torch, Lock, Restart) and persisting its edge and vertical position across service restarts and reboots.

#### Scenario: Drag and restore position over other apps
- **WHEN** the user drags the system-wide Assistive Touch button and releases it near a screen edge
- **THEN** the button snaps to the nearest edge, clamps the vertical position within the safe range, and restores that position after the overlay service restarts.

#### Scenario: Trigger actions and handle unavailable capabilities
- **WHEN** the user taps an Assistive Touch action such as Search, Control Panel, Notifications, Torch, Lock, or Restart
- **THEN** the action is dispatched safely: launcher-scoped screens are brought to the foreground, torch toggles when hardware is available, screen lock runs only when the opt-in accessibility service is enabled, and unavailable or unpermitted actions fail gracefully without crashing.

### Requirement: Count-only system notification bubble overlay
The `extended` edition SHALL render an optional system-wide floating notification/chat bubble only when the dot listener is granted and unread counts exist, displaying count-only or app-label-plus-count information and launching the corresponding app on tap without reading notification titles, text, or content.

#### Scenario: Counts update without content access
- **WHEN** unread notification counts change while the system bubble is enabled
- **THEN** the bubble updates its count or app summary using package counts only and never reads or displays notification title or body content.

#### Scenario: Bubble launch and empty or revoked state
- **WHEN** the user taps the system bubble or notification access is revoked or all counts reach zero
- **THEN** a tap launches the corresponding app through the launcher app catalog without `QUERY_ALL_PACKAGES`, while revocation or zero counts hides the bubble immediately without crashing.

### Requirement: Non-intrusive overlay window interaction
All system-wide overlays SHALL use non-focusable overlay windows that intercept touches only within their visible controls, SHALL NOT dim or block touches on the underlying app outside those controls, and SHALL NOT request or record accessibility screen content.

#### Scenario: Underlying app remains usable around overlays
- **WHEN** one or more system overlays are visible over another app
- **THEN** taps and gestures on the underlying app outside the overlay controls reach that app normally, text input and back navigation are not stolen, and no screen content is inspected.
