# workspace-modes-and-pages Specification

## Purpose
Support dual workspace modes (`Drawer` and `HomeOnly`) with atomic catalog reconciliation, plus safe page creation, reordering, default selection, and empty or relocated deletion across Settings and an in-workspace Page Manager.

## Requirements

### Requirement: Dual workspace modes persisted in core
The launcher SHALL support `Drawer` (default) and `HomeOnly` workspace modes persisted in core state. Switching from `Drawer` to `HomeOnly` SHALL atomically place all visible catalog apps not already present on home, inside folders, or in the dock onto available home pages (adding pages up to `MAX_PAGES = 12`).

#### Scenario: Switching from Drawer to HomeOnly populates missing apps
- **WHEN** the user switches workspace mode from `Drawer` to `HomeOnly`
- **THEN** missing visible apps are placed onto home pages atomically, the swipe-up drawer gesture no longer opens the app drawer, and Search remains available to find apps.

#### Scenario: Switching from HomeOnly back to Drawer preserves layout
- **WHEN** the user switches workspace mode from `HomeOnly` back to `Drawer`
- **THEN** all existing home items and pages remain untouched and the app drawer gesture becomes active again.

### Requirement: Auto-placement of newly installed apps in HomeOnly mode
When `workspace_mode` is `HomeOnly`, catalog synchronization SHALL automatically place newly installed non-hidden apps onto an available home cell without duplicating apps already on home, inside folders, or in the dock.

#### Scenario: New app installed while in HomeOnly mode
- **WHEN** catalog sync detects a newly installed non-hidden app in `HomeOnly` mode
- **THEN** the app is placed in the first free slot starting at the default page (or a new page if full and below `MAX_PAGES`), preserving all existing items.

### Requirement: Safe page add, reorder, default selection, and deletion
Users SHALL be able to add empty pages (up to `MAX_PAGES = 12`), set any existing page as default, reorder pages via a complete valid permutation, delete empty pages directly, and delete non-empty pages atomically only by explicitly relocating their items to another target page.

#### Scenario: Deleting a non-empty page with relocation
- **WHEN** the user deletes a non-empty page and selects a valid target page
- **THEN** all items from the removed page are moved to free slots on the target page (or rejected without partial mutation if insufficient space exists), subsequent page indices shift down by 1, and `default_page` stays valid.

#### Scenario: Rejecting invalid reorder or last-page deletion
- **WHEN** a client requests deleting the sole remaining page or submits an incomplete/duplicate page reorder permutation
- **THEN** the core returns a typed error and leaves pages, items, and `default_page` unchanged.

### Requirement: In-workspace Page Manager access
The launcher SHALL expose a compact Page Manager sheet from the workspace long-press menu (in addition to Settings) showing each page's index, item count, and default badge with actions to add, reorder, set default, or delete pages.

#### Scenario: Managing pages from the workspace menu
- **WHEN** the user opens the workspace menu and selects `Manage Pages`
- **THEN** the Page Manager sheet opens showing all pages and applies changes immediately to the workspace.
