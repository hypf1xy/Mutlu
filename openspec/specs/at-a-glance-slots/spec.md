# at-a-glance-slots Specification

## Purpose
Provide core-persisted, ordered, customizable zero-permission At-a-Glance slots (`Date`, `Battery`, `NextAlarm`, `Flashlight`, `DigitalClock`, `DayProgress`, `SearchShortcut`) with offline interactive actions and graceful hardware fallbacks.

## Requirements

### Requirement: Ordered zero-permission At-a-Glance slots
The core SHALL persist `at_a_glance_enabled` (default `true`) and an ordered, deduplicated list of up to 5 `AtAGlanceSlot` entries chosen from `Date`, `Battery`, `NextAlarm`, `Flashlight`, `DigitalClock`, `DayProgress`, and `SearchShortcut`, with default `[Date, Battery, NextAlarm, Flashlight]`.

#### Scenario: Customizing and reordering slots
- **WHEN** the user enables, disables, or reorders At-a-Glance slots in Settings
- **THEN** the home At-a-Glance bar updates immediately in the selected order, persists through process restarts and `.lcfg` v2 backups, and requests no additional permissions.

#### Scenario: Deduplicating and capping submitted slot lists
- **WHEN** a client sends duplicate slots or more than 5 slots in `SetAtAGlanceConfig`
- **THEN** the core preserves first-seen order, deduplicates entries, and truncates to at most 5 slots safely.

### Requirement: Offline interactive slot actions with graceful fallback
Each At-a-Glance slot SHALL render live local data (`Date` → calendar intent, `Battery` → battery settings, `NextAlarm` → alarms when set, `Flashlight` → torch toggle when hardware exists, `DigitalClock` → clock/alarms, `DayProgress` → local day elapsed %, `SearchShortcut` → launcher search) and hide unavailable hardware/alarm pills cleanly.

#### Scenario: Flashlight hardware unavailable or no alarm scheduled
- **WHEN** the device lacks a torch or has no upcoming alarm scheduled
- **THEN** the corresponding slot omits itself gracefully without leaving an empty chip or failing on tap.
