# Local Antigravity Free-Tier Routing Rules (SplitGames)

- Chief (main agent) runs on `gemini-helium`. Orchestrate, edit files, synthesize findings, and run final verification—delegate bulky module reads when cheaper.
- **Never spawn subagents with `Model: inherit`** on the free tier (drains `gemini-helium` quota). Use:
  - `split-auditor` (`model: flash`) for single-crate/module audits (fallback order: `gemini-4-hydrogen` -> `gemini-3.8-flash` -> `gemini-3.6-flash` -> `gemini-3.5-flash-lite`).
  - `split-scanner` (`model: flash_lite`) for symbol lookup, inventory, and log filtering.
- Read-only parallel, single writer: only the main agent edits files. At most 1–2 concurrent subagents; never nested.
- Require concise `file:line` evidence from subagents; do not re-read files they already audited unless editing or confirming a critical bug.
- On `429` / `RESOURCE_EXHAUSTED`, do not blindly retry or `kill` errored subagents; inspect their transcript/log, keep completed findings, and resume only remaining work.

## SplitGames Free-Tier Routing Rules
- Chief (main agent) runs on `gemini-helium`. Orchestrate, edit files, synthesize findings, and run final verification—delegate bulky module reads when cheaper.
- **Never spawn subagents with `Model: inherit`** on the free tier (drains `gemini-helium` quota). Use:
  - `split-auditor` (`model: flash`) for single-crate/module audits (fallback order: `gemini-4-hydrogen` -> `gemini-3.8-flash` -> `gemini-3.6-flash` -> `gemini-3.5-flash-lite`).
  - `split-scanner` (`model: flash_lite`) for symbol lookup, inventory, and log filtering.
- Read-only parallel, single writer: only the main agent edits files. At most 1–2 concurrent subagents; never nested.
- Require concise `file:line` evidence from subagents; do not re-read files they already audited unless editing or confirming a critical bug.
- On `429` / `RESOURCE_EXHAUSTED`, do not blindly retry or `kill` errored subagents; inspect their transcript/log, keep completed findings, and resume only remaining work.
