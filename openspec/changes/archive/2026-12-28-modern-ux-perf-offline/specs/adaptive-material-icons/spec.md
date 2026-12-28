# adaptive-material-icons Specification

## Purpose
Ensure consistent adaptive icon geometry and Material You color adaptation across legacy apps, icon packs, and every launcher surface.

## ADDED Requirements

### Requirement: Adaptive icon normalization enabled by default
Legacy non-adaptive icons and third-party icon pack icons that lack adaptive framing SHALL be normalized into the active adaptive mask shape with balanced inset padding by default, while allowing users to opt out in Settings.

#### Scenario: Legacy square or oversized icon rendered with adaptive defaults
- **WHEN** an installed app or icon pack entry provides a non-adaptive drawable and adaptive normalization is enabled
- **THEN** the icon is wrapped inside a balanced adaptive container clipped to the active icon shape so mismatched borders are eliminated.

### Requirement: Material You icon color adaptation across surfaces
When Material You / themed icons are enabled, the launcher SHALL consistently apply dynamic or selected Material You tonal foreground/background palettes to monochrome-capable and fallback-themed icons across the home screen, dock, app drawer, folders, and settings previews.

#### Scenario: User switches themed icon palette
- **WHEN** the user changes the accent or Material You icon color mode in Settings
- **THEN** cached icons refresh and all surfaces display consistent tonal icon colors.
