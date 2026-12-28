# local-mcp-server Specification

## Purpose
Provide an opt-in, default-OFF, loopback-only (`127.0.0.1`) Streamable HTTP MCP server in the `extended` edition with explicit consent, rotatable Bearer authentication, DNS-rebinding protection, bounded resources, and `CoreTxCoordinator`-serialized write mutations.

## ADDED Requirements

### Requirement: Default-OFF loopback-only binding with explicit consent
In the `extended` edition, the MCP server SHALL default to disabled and SHALL bind exclusively to `127.0.0.1` (default port `47821`, configurable `1024..65535`). Enabling the server SHALL require an explicit user consent confirmation explaining local loopback access, token security, and write capability.

#### Scenario: Refusing non-loopback or invalid port configuration
- **WHEN** a configuration attempts to bind outside `127.0.0.1` or sets a port outside `1024..65535`
- **THEN** the server rejects the configuration and refuses to start.

#### Scenario: Enabling MCP with explicit consent and stopping immediately
- **WHEN** the user enables MCP, confirms the consent dialog, and later toggles MCP off (or taps Stop in the service notification)
- **THEN** the server starts a foreground service (`specialUse`) listening on `127.0.0.1:<port>` while active, and closes the listening socket and cancels active connections immediately on stop.

### Requirement: CSPRNG Bearer authentication and DNS-rebinding protection
The server SHALL generate a 256-bit CSPRNG Bearer token stored only in device-local `extended` private storage (never exported in `.lcfg` v2 backups), support one-tap token rotation and revocation, verify `Authorization: Bearer <token>` using constant-time byte comparison, and validate `Host` (loopback host + configured port) and optional `Origin` headers (rejecting non-loopback origins and never returning wildcard CORS headers).

#### Scenario: Missing or invalid Bearer token
- **WHEN** a request arrives without an `Authorization` header or with an incorrect token
- **THEN** the server responds with HTTP `401 Unauthorized` and executes no MCP method or core command.

#### Scenario: Disallowed Host or Origin header (DNS rebinding attempt)
- **WHEN** a request presents a non-loopback `Host` (such as `evil.example`) or a non-loopback `Origin` header
- **THEN** the server responds with HTTP `403 Forbidden` even if a token header is present.

#### Scenario: Token rotation invalidates prior token immediately
- **WHEN** the user rotates the Bearer token while the server is running
- **THEN** requests using the old token immediately return HTTP `401`, while requests using the newly generated token succeed.

### Requirement: Streamable HTTP JSON-RPC 2.0 protocol and resource bounds
The server SHALL expose `/mcp` implementing Streamable HTTP (`2025-03-26`) with JSON-RPC 2.0 methods `initialize`, `notifications/initialized`, `ping`, `tools/list`, and `tools/call`, returning `application/json` (or `202 Accepted` for notifications), rejecting request bodies larger than `256 KiB` with HTTP `413`, enforcing read timeouts and bounded concurrent connections, and rejecting unknown methods cleanly with JSON-RPC error codes.

#### Scenario: Standard MCP initialization and tool discovery
- **WHEN** an authenticated client sends `POST /mcp` with `initialize`, then `notifications/initialized`, then `tools/list`
- **THEN** the server returns protocol version `2025-03-26`, server metadata, capabilities, and the curated list of launcher tools with JSON input schemas.

#### Scenario: Oversized payload rejected
- **WHEN** an authenticated client sends a request body exceeding `256 KiB`
- **THEN** the server rejects it with HTTP `413 Payload Too Large` without buffering the full payload into memory.

### Requirement: All MCP writes serialized through CoreTxCoordinator with safe tool allowlist
Every MCP read tool SHALL read from `CoreTxCoordinator` snapshots or read-only core search commands, and every MCP write tool SHALL execute strictly through `CoreTxCoordinator.mutateAndPersist(...)` and notify the launcher UI state holder of the new snapshot. Arbitrary filesystem/state commands (`LoadState`, `SaveState`, `ImportBackup`, `ImportBackupFull`, `ExportBackupFull`) SHALL NOT be exposed as MCP tools.

#### Scenario: Tool call updates launcher state and persists atomically
- **WHEN** an authenticated client invokes a write tool such as `launcher_set_custom_label`, `launcher_place_builtin_widget`, `launcher_set_workspace_mode`, or `launcher_reorder_pages`
- **THEN** the mutation executes serialized under `CoreTxCoordinator`'s mutex, persists atomically to the launcher state file, refreshes live UI state, and returns structured JSON tool output.

#### Scenario: Calling an unexposed or invalid tool
- **WHEN** a client requests an unknown tool name (such as `load_state` or `import_backup`) or invalid arguments
- **THEN** the server returns a structured JSON-RPC error or `isError: true` tool result without invoking any core command.
