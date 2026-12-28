# compact-visual-system Specification

## Purpose
Establish a smaller, calmer, minimalist visual footprint with adjustable compactness, redesigned long-press context menus, universal icon label hiding, and fully customizable dock presentation.

## ADDED Requirements

### Requirement: Adjustable compact sizing across launcher surfaces
The launcher SHALL use tighter, smaller minimalist default dimensions and allow users to adjust overall UI compactness (icon scale, row/cell spacing, and label sizing) across home, drawer, folders, and settings.

#### Scenario: User selects compact density
- **WHEN** the user reduces UI density / icon scale in Settings
- **THEN** home icons, dock icons, drawer items, and folder icons render proportionally smaller with tighter spacing while remaining comfortably tappable.

### Requirement: Minimalist long-press context menus
Long-press menus for empty workspace space, apps, shortcuts, and folders SHALL present a compact, modern, Material 3 tonal surface with concise rows, clear visual hierarchy, and reduced padding compared to oversized dialog cards.

#### Scenario: User long-presses an app or empty home space
- **WHEN** the context menu opens
- **THEN** actions render in a compact, rounded tonal popup anchored smoothly with minimal footprint and no redundant borders or oversized headers.

### Requirement: Global and per-surface icon label hiding
Users SHALL be able to hide icon labels on every launcher surface—home screen, app drawer, and open folders—independently or via a single global toggle.

#### Scenario: User hides all labels
- **WHEN** the user turns off the global icon labels toggle
- **THEN** labels are hidden on the home screen, app drawer, and open folders immediately, and icons remain vertically centered within their cells.

### Requirement: Customizable dock with transparency, hide option, and optical alignment
The dock SHALL support `Glass`, `Dark`, `Transparent` (with user-adjustable alpha from 0% to 100%), `Pill`, and `Hidden` modes, customizable bottom offset/vertical padding, and optical centering so dock icons do not drift too low.

#### Scenario: User hides or makes dock fully transparent
- **WHEN** the user selects `Hidden` mode
- **THEN** the dock surface and row are removed and workspace grid space reclaims the height cleanly.
- **WHEN** the user selects `Transparent` mode with 0% opacity
- **THEN** dock icons remain interactive and optically centered with no visible background container.

#### Scenario: Dock vertical alignment
- **WHEN** the dock is visible with system gesture navigation bar insets
- **THEN** dock icons sit optically centered inside their dock container above the navigation bar inset without slipping downward.
