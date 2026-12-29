# system-overlay-access Specification

## Purpose

Provide an explicitly opt-in, default-off system-wide overlay capability limited to the `extended` edition, with informed consent, system overlay permission handling, foreground-service lifecycle, safe revocation cleanup, and boot restore while keeping `offline` untouched.

## Requirements

### Requirement: Default-off opt-in overlay access with explicit consent
System-wide overlay controls SHALL appear only in the `extended` edition, SHALL default all overlay toggles to disabled for fresh installs, and SHALL require an explicit consent dialog explaining system-wide overlay access, the persistent notification, and the count-only privacy boundary before first enable.

#### Scenario: First enable requires consent before starting
- **WHEN** the user turns on any system overlay toggle in `extended` without prior consent
- **THEN** the launcher shows the consent explanation, starts overlays only after the user confirms and grants system overlay access, and leaves all toggles off if the user cancels.

#### Scenario: Offline edition exposes no overlay access
- **WHEN** the `offline` edition is installed and Settings is opened
- **THEN** no system overlay toggle, consent dialog, overlay service, or overlay permission is present or reachable.

### Requirement: System overlay permission flow and settings status
The `extended` settings SHALL check the system overlay access grant, show a clear permission-required state when missing or revoked, provide a direct action to open the system overlay permission screen, and never crash or start the overlay service without the grant.

#### Scenario: Overlay permission missing or revoked
- **WHEN** the user requests an overlay and the system overlay permission is not granted, or the permission is revoked while the service is running
- **THEN** the launcher shows the permission-required state, starts no overlay window, removes any active overlays immediately, and handles the revocation without crashing.

### Requirement: Foreground overlay service with stop action
When at least one overlay is enabled and permission is granted, the `extended` edition SHALL run a non-exported `specialUse` foreground service with a persistent notification summarizing active overlays and offering an immediate Stop action.

#### Scenario: Stop action from the persistent notification
- **WHEN** the user taps Stop in the overlay service notification
- **THEN** every overlay window is removed immediately, the foreground service stops, and the overlay toggles return to off.

#### Scenario: Last overlay toggle turned off
- **WHEN** the user disables the final active overlay toggle in settings
- **THEN** the service stops and removes all overlay windows without leaving a stale foreground notification.

### Requirement: Boot restore only for previously enabled overlays
Overlay toggles and per-surface positions SHALL persist only in `extended` private device-local preferences, and after reboot the service SHALL restore active overlays only when the user previously enabled at least one overlay and system overlay permission is still granted.

#### Scenario: Reboot with prior opt-in and valid permission
- **WHEN** the device reboots after the user enabled an overlay and still grants system overlay access
- **THEN** the enabled overlay surfaces are restored with their saved positions and the foreground notification is shown again.

#### Scenario: Reboot without permission
- **WHEN** the device reboots after the user enabled an overlay but system overlay access is no longer granted
- **THEN** no overlay window starts, the service does not crash, and settings show the permission-required state.
