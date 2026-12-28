# github-update-checker Specification

## Purpose
Provide an opt-out daily GitHub Releases update checker for the `extended` edition targeting `hypf1xy/Mutlu`, surfacing newer releases without self-installing or adding `REQUEST_INSTALL_PACKAGES`.

## ADDED Requirements

### Requirement: Daily opt-out GitHub Releases check in extended
In the `extended` edition, automated daily checking against `https://api.github.com/repos/hypf1xy/Mutlu/releases/latest` SHALL be enabled by default and controllable via a user toggle in Settings. Disabling the toggle SHALL cancel scheduled checks and prevent outbound release requests until re-enabled or manually triggered.

#### Scenario: User disables daily update checks
- **WHEN** the user toggles off automatic update checks in `extended` Settings
- **THEN** the periodic daily job is cancelled immediately and no background request is made to GitHub.

#### Scenario: Manual check now request
- **WHEN** the user taps "Check now" in Settings → About / Connected
- **THEN** the checker performs a single HTTPS request immediately, displays the updated status (up to date, update available, rate-limited, or error), and updates the last-checked timestamp.

### Requirement: Conditional HTTPS fetching and strict response bounds
Update requests SHALL use HTTPS only, include an `If-None-Match` ETag header when previously cached, enforce connect/read timeouts, cap response body size (`256 KiB`), and validate the release URL host is `github.com` before offering it to the user.

#### Scenario: GitHub returns 304 Not Modified or oversized/malformed response
- **WHEN** GitHub responds with HTTP `304`, HTTP `403`/`429` rate limit, invalid JSON, or a payload exceeding `256 KiB`
- **THEN** the checker keeps the last valid state intact without crashing, records an appropriate status message, and never exposes untrusted URLs.

### Requirement: Semantic version comparison and dismissable browser handoff
The checker SHALL compare release tags (stripping optional leading `v` and handling prerelease/build suffixes cleanly) against the installed app version, allow dismissing a specific newer version, and open the verified release page in an external browser without downloading or installing APKs inside the launcher.

#### Scenario: Newer stable release available
- **WHEN** the latest non-draft, non-prerelease GitHub release tag is higher than the installed version and not dismissed
- **THEN** an update-available indicator appears in Settings → About / Connected (and optional compact status badge) with "Open Release" and "Dismiss" actions; tapping "Open Release" launches `Intent.ACTION_VIEW` for the verified `https://github.com/hypf1xy/Mutlu/releases/...` URL.

#### Scenario: Dismissing an available version
- **WHEN** the user taps "Dismiss" on version `v0.9.0`
- **THEN** the indicator stays hidden for `v0.9.0` across restarts, but reappears if `v0.9.1` or higher is published later.
