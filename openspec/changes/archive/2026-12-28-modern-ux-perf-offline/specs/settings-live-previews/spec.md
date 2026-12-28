# settings-live-previews Specification

## Purpose
Provide immediate visual feedback through compact live previews across Settings sections and allow users to restart the launcher process safely from Settings.

## ADDED Requirements

### Requirement: Compact live previews in Settings
Applicable Settings sections (Home Screen, Folders, Drawer, Icons, Appearance/Wallpaper, Gestures/Animations) SHALL display a compact, non-blocking live preview reflecting current configuration changes in real time.

#### Scenario: Changing an icon, dock, or density option
- **WHEN** the user modifies icon scale, shape, Material You tint, label visibility, dock style/opacity, or drawer spacing in Settings
- **THEN** the section's live preview card updates immediately without requiring the user to return to the home screen.

### Requirement: Launcher restart action in Settings
Settings SHALL expose a controlled `Restart Launcher` action that cleanly relaunches the launcher activity/process and preserves persisted state.

#### Scenario: User triggers launcher restart
- **WHEN** the user taps `Restart Launcher` and confirms (or activates the row)
- **THEN** pending state writes flush, the launcher restarts cleanly onto the default home screen, and all persisted layout and preferences remain intact.
