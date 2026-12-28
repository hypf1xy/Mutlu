# OpenCode Automation Policy (Antigravity CLI parity)

Antigravity CLI's automatic behavior (auto-hooks: plan router, auto-verify gate, cheap scanner delegation, skill routing) is active in OpenCode through `.opencode/plugins/antigravity-auto/` and the agent/skill catalog under `.agents/`. Use it automatically — never wait for the user to ask.

## Automatic Skills (always)

- Before acting on any task, inspect the advertised skill catalog and proactively load **every** relevant skill with the `skill` tool. Do not ask permission; announce loaded skills in one short line.
- Mandatory routing examples:
  - Plan/design/ambiguous request → `grilling` (or `grill-with-docs`); planning with `openspec/` present + named change → `openspec-propose`; general roadmap → file-grounded plan.
  - Bug/crash/regression → `diagnosing-bugs` (then `tdd` if code changes).
  - New Rust/core logic → `tdd` + `rust-patterns` + `rust-testing`.
  - Kotlin/Compose/Android changes → `android-clean-architecture` + `kotlin-coroutines-flows`.
  - Migrations/schema/backup → `migration` (+ `openspec-propose` per project rules).
  - After code edits → `code-review`.
  - Design/architecture → `codebase-design` + `domain-modeling`.
  - Docs/agents files → `writing-for-agents` / `perfect-docs`.
  - Caveman mode/compression skills (`caveman*`, `ultracave`, `megacave`, `cavecrew`) when the user asks or for terse output.
  - Every other skill is available too: always load matching skills instead of improvising.

## Automatic Agents / Subagents (always)

- Broad file/symbol/permission/inventory searches → delegate to `mutlu-scanner` (project-specific) or `fast-scanner` via the `subagent` tool **before** reading many files inline.
- SplitGames-related scopes → `split-scanner` / `split-auditor`.
- Bounded 1–2 file edits / locating symbols / diff review → `cavecrew-builder`, `cavecrew-investigator`, `cavecrew-reviewer`.
- Independent read-only investigations → run subagents in parallel.
- Require compact `file:line` evidence; do not re-read files a subagent already audited unless editing or confirming a critical bug.

## Automatic Gates (plugin-enforced)

- **Plan router:** plan-trigger prompts (`plan hazırla`, `planla`, `plan çıkar`, `plan oluştur`, `yol haritası`) get a `[PLAN-ROUTER POLICY]` system injection — scan cheaply first, obey `AGENTS.md`/`.agents/rules/*`, clarify with `grilling`, write the plan/proposal, and do not edit code until approved.
- **Auto-verify gate:** editing code files arms a gate; it clears only after a matching verification command (`cargo test/clippy/check/fmt/deny/build`, `./gradlew`, `scripts/check.sh`, `scripts/release-report.sh`, `pytest`, `npm/pnpm test|lint|check|build`, `go test|vet|build`, `shellcheck`, `qmllint`) runs successfully. While armed, a `[AUTO-VERIFY GATE]` system injection reminds you to run the repo's verification commands from `AGENTS.md` and review `git diff`.
- **Project rules win:** workspace `AGENTS.md`, `.agents/rules/*`, and contract docs always override these defaults.
