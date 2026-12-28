# weather-forecast-card Specification

## Purpose
Deliver an opt-in, privacy-preserving Open-Meteo weather forecast in the `extended` edition using manual city search or coordinates with zero location permissions and resilient offline caching.

## ADDED Requirements

### Requirement: Opt-in Weather with manual location only
In the `extended` edition, Weather SHALL default to disabled with no preconfigured location and SHALL configure location exclusively via manual city search (Open-Meteo Geocoding API) or explicit latitude/longitude entry, never requesting `ACCESS_FINE_LOCATION` or `ACCESS_COARSE_LOCATION`.

#### Scenario: User enables Weather and selects a city
- **WHEN** the user turns on Weather in `extended` Settings, searches for a city name, and picks a result
- **THEN** the city name, latitude, longitude, and timezone are stored locally in `extended` preferences, a forecast fetch runs immediately, and no location permission prompt is shown.

#### Scenario: Manual coordinate validation
- **WHEN** the user enters out-of-range coordinates (latitude outside `[-90, 90]` or longitude outside `[-180, 180]`)
- **THEN** input validation rejects the save cleanly with an inline error message.

### Requirement: Open-Meteo caching, unit toggle, and offline fallback
The weather client SHALL fetch current conditions and short-term forecast (temperature, feels-like, weather code, precipitation probability, high/low, humidity, wind) over HTTPS with a `256 KiB` body limit, persist the latest successful snapshot locally with a timestamp, support Celsius/Fahrenheit conversion without refetching, and render stale cached data clearly when offline or on fetch failure.

#### Scenario: Switching temperature units offline
- **WHEN** the user switches between `°C` and `°F` with cached weather data while offline
- **THEN** the displayed temperature, feels-like, and high/low values update immediately from the cached snapshot without failing.

#### Scenario: Network error with existing cache vs no cache
- **WHEN** a refresh fails while a cached snapshot exists
- **THEN** the cached forecast remains visible with a subtle stale/last-updated indicator; if no cache exists, a compact retryable unavailable state is shown.

### Requirement: Compact Weather surfaces scoped to extended
When enabled and configured in `extended`, Weather SHALL display a compact condition/temperature pill in the At-a-Glance bar and a richer current/hourly forecast card in the Control Panel with manual refresh and WMO weather-code iconography; when disabled or in `offline`, both surfaces occupy zero space.

#### Scenario: Weather disabled or unconfigured
- **WHEN** Weather is toggled off or no city has been selected in `extended`
- **THEN** no weather pill or card appears on Home or in the Control Panel and zero Open-Meteo requests occur.
