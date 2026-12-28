---
trigger: glob
globs: "**/app/**, **/baselineprofile/**, PERMISSIONS.md, BASELINE.md"
description: "Mutlu Android Compose shell invariants (permissions, R8, bridge, adaptive UI)"
---
- Never add permissions outside `PERMISSIONS.md`; opt-in services (`NotificationDotService`, `LockAccessibilityService`) must never read notification text or screen content.
- Keep Compose screens thin and modular (no business/migration logic in `ui/home/` or `ui/settings/`); route state through `bridge/RustCore.kt`.
- Keep adaptive dual-pane Settings (`sw >= 600dp`), `beyondViewportPageCount = 0` on Widget Stacks, and R8/16 KB ELF compatibility intact.
- Use Android Photo Picker for wallpapers (no storage permission).
