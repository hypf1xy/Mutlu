# minimal-folder-studio Specification

## Purpose
Define the minimal, chrome-free open folder experience, long-press folder configuration access, and dedicated folder settings section with live preview.

## ADDED Requirements

### Requirement: Chrome-free open folder presentation
Open folders SHALL display only the folder's app icons in normal usage, hiding titles, action buttons, edit affordances, and auxiliary toolbars by default.

#### Scenario: User taps a folder on the home screen or dock
- **WHEN** the user taps a folder to open it
- **THEN** only the apps inside the folder are rendered inside the folder container, with no title bar, settings icon, add button, or extra chrome visible by default.

#### Scenario: User enables optional labels inside open folders
- **WHEN** the user enables labels inside open folders in folder settings
- **THEN** app labels appear beneath icons inside the open folder while extra header/toolbar chrome remains hidden unless configured.

### Requirement: Long-press folder customization
Users SHALL be able to configure a folder's style, shape, layout, background, sorting, and chrome visibility by long-pressing the folder icon on the home screen/dock or long-pressing an empty area inside the open folder.

#### Scenario: Long-press inside an open folder
- **WHEN** the user long-presses an empty area within an open folder
- **THEN** the folder customization sheet (Folder Studio) opens without requiring permanent visible chrome.

### Requirement: Dedicated Folders settings tab with live preview
Settings SHALL provide a top-level `Folders` route/section where users can configure global default folder preview style, shape, grid columns, background opacity, sorting, label visibility, and open chrome mode while viewing a live folder preview card.

#### Scenario: Adjusting folder defaults updates the preview immediately
- **WHEN** the user changes folder shape, preview style, columns, background opacity, or label visibility inside the `Folders` settings section
- **THEN** the live preview card updates immediately to reflect the pending/saved appearance.
