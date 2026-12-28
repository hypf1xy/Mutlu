# localization-i18n Specification

## Purpose
Serve English default fallback strings from `values/` and Turkish translations from `values-tr/`, expose a zero-dependency per-app locale selector (`System`, `en`, `tr`) across API 29-37, and format dates and percentages according to the active locale.

## Requirements

### Requirement: English default fallback and Turkish localization resources
The app SHALL serve English strings from `app/src/main/res/values/strings.xml` as the default fallback and Turkish strings from `app/src/main/res/values-tr/strings.xml` with complete key parity across all user-facing strings.

#### Scenario: Unsupported system locale falls back to English
- **WHEN** the device system language is set to a locale other than Turkish (e.g., German or French) and per-app locale is `System`
- **THEN** the launcher renders all strings in English from `values/strings.xml`.

#### Scenario: Turkish system locale renders Turkish strings
- **WHEN** the device system language is Turkish and per-app locale is `System`
- **THEN** the launcher renders all strings in Turkish from `values-tr/strings.xml`.

### Requirement: Zero-dependency per-app locale selector on API 29-37
Settings SHALL provide a per-app language selector (`System`, `English`, `Türkçe`) persisted in core `LauncherSettings.app_locale` (`""`, `"en"`, `"tr"`), using framework `LocaleManager` plus `locales_config.xml` on API 33+ and `createConfigurationContext` on API 29–32 without adding `androidx.appcompat`.

#### Scenario: User switches app language to English or Turkish
- **WHEN** the user selects `English` or `Türkçe` in Settings
- **THEN** the core validates and persists the locale tag, the UI updates to the chosen language immediately (via `LocaleManager` on API 33+ or context recreation on API 29–32), and the choice persists across restarts.

#### Scenario: Rejecting unsupported locale tags in core
- **WHEN** a client sends an unsupported locale tag (anything other than `""`, `"en"`, or `"tr"`) to `SetAppLocale`
- **THEN** the core rejects the request with a typed error and leaves `app_locale` unchanged.

### Requirement: Locale-aware date and percentage formatting
At-a-Glance and built-in offline widgets SHALL format dates, times, and percentages using the active app locale rather than hardcoded Turkish prefixes (e.g., `85%` in English, `%85` in Turkish).

#### Scenario: Battery percentage reflects active locale
- **WHEN** the active locale switches between English and Turkish
- **THEN** battery and day-progress percentages format according to that locale's conventions.
