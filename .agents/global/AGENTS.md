# Global Developer Workflow

- **Explore cheaply first:** If the workspace defines a specialized `flash_lite` scanner subagent (e.g., `mutlu-scanner`, `split-scanner`), delegate broad file/symbol searches to it; otherwise use `fast-scanner`.
- **Reproduce before fixing:** For bugs, crashes, or regressions, follow `diagnosing-bugs` (confirm a failing check/repro before changing code).
- **Build & test automatically:** Apply `tdd` for new logic and run the repo's relevant lint/test commands before reporting a task done. Report only checks actually executed.
- **Review before finish:** Do a concise `code-review` pass on `git diff` after code edits.
- **Project rules win:** Always obey workspace `AGENTS.md`, `.agents/rules/*`, and contract docs over these defaults.
- **Safety:** Never run `sudo`, force-push, delete files, install packages, add new dependencies, or `git commit`/`push` without asking first.
- **Context hygiene:** Prefer `rg -n` and targeted line ranges over dumping whole files; keep replies concise and direct.
- **When asked to plan ("plan hazırla"):** First scan cheaply with the scanner subagent, ask focused clarifying questions via `grilling` before committing to assumptions, then produce a concrete spec/plan (use `openspec-propose` when `openspec/` exists and a specific change is named) and wait for approval before editing code.
