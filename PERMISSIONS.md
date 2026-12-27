# Permissions & Services
- `EXPAND_STATUS_BAR`: optional swipe-down to open notifications.
- `ACCESS_HIDDEN_PROFILES`: API 35+ Private Space control (only while holding `ROLE_HOME`; zero leak when locked).
- `SET_WALLPAPER`: apply wallpapers via Photo Picker (no storage permission).
- Optional services: `LockAccessibilityService` (double-tap lock only, no content reading) and `NotificationDotService` (per-package count only, no content reading).
- Forbidden: `INTERNET`, `QUERY_ALL_PACKAGES`, `REQUEST_INSTALL_PACKAGES`, `READ_MEDIA_IMAGES`, `CAMERA`.
