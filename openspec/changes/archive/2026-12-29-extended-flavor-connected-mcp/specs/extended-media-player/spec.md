# extended-media-player Specification

## Purpose
Provide an opt-in modern Media Player card and compact Dynamic Island now-playing controls in the `extended` edition using active media sessions over the existing user-granted notification listener component, while keeping `offline` strictly zero-content-access.

## ADDED Requirements

### Requirement: Opt-in media session access strictly in extended
The `extended` edition SHALL default the Media Player toggle to disabled and SHALL read active media sessions exclusively when both the user toggle is enabled and notification listener access is already granted to the launcher's existing listener service. The `offline` edition SHALL never query `MediaSessionManager` or read media metadata.

#### Scenario: Media Player enabled without listener permission
- **WHEN** the user enables Media Player in `extended` before granting notification listener access
- **THEN** the UI shows a non-blocking prompt linking to system Notification Access settings and does not crash or throw a `SecurityException`.

#### Scenario: Listener permission revoked at runtime
- **WHEN** the user revokes notification listener access while Media Player is active
- **THEN** the active media snapshot clears immediately and no stale track metadata or artwork remains displayed.

### Requirement: Modern Media Player card and Dynamic Island controls
When an active or paused media session exists in `extended`, the Control Panel Media Player card SHALL display track title, artist, optional album art thumbnail (falling back cleanly to a music icon), playback state, elapsed/duration progress bar with seek support when supported by the session, and previous / play-pause / next transport buttons. When the in-launcher Dynamic Island is enabled, it SHALL reflect a compact now-playing strip with play/pause control.

#### Scenario: Controlling active playback
- **WHEN** the user taps play/pause, previous, next, or seeks on the progress bar
- **THEN** the corresponding transport control is dispatched to the active `MediaController` and the UI reflects the updated playback state/position smoothly.

#### Scenario: No active media session or missing artwork
- **WHEN** no media app has an active session or the active session provides no album artwork
- **THEN** the Control Panel shows a compact idle state (when enabled) or falls back to a styled placeholder artwork without crashing.

### Requirement: Source switching across multiple active sessions
When multiple apps expose active media sessions, the Media Player SHALL prefer a currently playing session over a paused one and allow the user to cycle to another active session cleanly.

#### Scenario: Two media apps registered simultaneously
- **WHEN** App A is paused and App B is playing
- **THEN** the Media Player selects App B automatically and displays a switch indicator when more than one session is available.
