# builtin-offline-widgets Specification

## Purpose
Provide zero-permission built-in offline home widgets (`Clock`, `Calendar`, `Battery`, `Countdown`, `QuickNote`, `FlashlightTile`) with `Minimal`, `Tonal`, and `Glass` styles, persisted inside `LauncherState` and editable in place.

## Requirements

### Requirement: Zero-permission built-in widget types and styles
The core SHALL persist built-in widgets as `HomeItemKind::BuiltinWidget` (ordinal `5`) supporting `Clock`, `Calendar`, `Battery`, `Countdown`, `QuickNote`, and `FlashlightTile` with visual styles `Minimal`, `Tonal`, and `Glass`, requiring zero extra permissions and zero `AppWidgetHost` binding.

#### Scenario: Placing a built-in widget from the picker
- **WHEN** the user opens the Widget Picker, chooses the `Built-in` section, and selects a widget type and style
- **THEN** the widget is placed on the home grid as a standard movable/removable `HomeItem`, persists in core state, and exports/imports cleanly inside `.lcfg` v2 backups.

### Requirement: Inline editing and bounds validation for Countdown and QuickNote
Users SHALL be able to edit a built-in widget's style, label, target timestamp (`Countdown`), and note text (`QuickNote`) in place, with the core enforcing a maximum label length of `80` characters and a maximum note/text length of `512` characters.

#### Scenario: Updating a Countdown or QuickNote widget
- **WHEN** the user long-presses a `Countdown` or `QuickNote` widget, chooses `Edit`, updates its text or target date, and saves
- **THEN** the core validates and persists the updated values (rejecting oversized text cleanly) and the widget renders the updated countdown or note immediately.

#### Scenario: Countdown in the past or Flashlight unavailable
- **WHEN** a `Countdown` target timestamp has already passed or a `FlashlightTile` runs on hardware without a torch
- **THEN** `Countdown` displays elapsed/done state cleanly and `FlashlightTile` displays an inactive unavailable state without crashing or requesting camera permission.
