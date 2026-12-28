---
name: resume-subagents
description: Resumes interrupted, errored, canceled, or quota-exhausted Antigravity subagents from where they left off without duplicating work or draining gemini-helium quota. Use when a previous turn hit 429, RESOURCE_EXHAUSTED, CANCELED, crash, or next-day continuation, or when the user asks to resume subagents or continue interrupted work.
compatibility: Designed for Google Antigravity (App and CLI) with Python 3 for read-only transcript summarization.
metadata:
  scope: global-personal
  owner: local
---

# Resume Subagents (Quota-Safe Recovery)

Recover every unfinished subagent without losing prior findings, duplicating reads, or draining the chief (`gemini-helium`) quota.

## 1. Inventory state once
- Call `manage_subagents` (`Action: "list"`). Never `kill` any subagent.
- If the list is empty (new chat, restart, or next day), run:
  `python3 ~/.gemini/config/skills/resume-subagents/scripts/summarize_transcript.py`
  to list recent conversations under `~/.gemini/antigravity/brain/`. If the target IDs are ambiguous, ask the user before resuming.
- Run `git status --short && git diff --stat` to confirm the working tree.

## 2. Digest logs cheaply (never load raw JSONL)
- Keep findings from `done` subagents; never rerun them.
- For every `error`, `canceled`, or incomplete subagent, summarize via:
  `python3 ~/.gemini/config/skills/resume-subagents/scripts/summarize_transcript.py <conversation-id-or-log-path>`
  (add `--full` only when `truncated_fields` hid a critical detail).
- Treat `CANCELED` steps left by a disconnect as incomplete, not running.

## 3. Resume with the right model tier (`inherit` FORBIDDEN)
- Leave genuinely progressing `running` subagents untouched.
- For idle/live **local** subagents that are not `killed`, wake them via `send_message` (`Recipient`, `Message`) with only the remaining task (`send_message` returns no separate delivery receipt; do not poll in a loop).
- For every read-only sub-task that cannot be messaged, start a replacement with `invoke_subagent`:
  - Heavy audit / security / code review: `TypeName: "split-auditor"`
  - Symbol lookup / file inventory / `rg` / log filtering: `TypeName: "split-scanner"`
  - **Never use `Model: "inherit"` or `TypeName: "self"`.** Verify that `split-auditor` / `split-scanner` exist and pin `model: flash` / `model: flash_lite` (leaving `Model` empty defaults to `inherit` if the custom agent does not pin a model!). If missing or unpinned, stop and ask the user.
  - Only the main agent edits files; never delegate code writes to subagents.
- Every replacement `Prompt` must include:
  1. Summary of completed findings
  2. Files/steps NOT to re-read or repeat
  3. Exact continuation point
  4. Requirement to return concise `file:line` evidence
- **Max 1–2 concurrent subagents**; forbid nested subagents.
- If `invoke_subagent` errors, run `manage_subagents` (`Action: "list"`) before retrying to confirm it was not already created.
- After launching, **do not poll `manage_subagents` in a loop**; print the summary table and wait for completion notifications.
- On transient `429` RPM throttling, reduce concurrency to 1 and pause. If quota / fallback chain is exhausted (`429` / `RESOURCE_EXHAUSTED`) or `400` occurs, stop immediately and report the exact model and error line.

## 4. Output & Safety Gate
- Show one concise table:
  `Rol | Eski Durum | Aksiyon (korundu / send_message / yeniden başlatıldı [TypeName] / bekliyor) | Kaldığı Yer`
- Do not take over sub-tasks yourself; synthesize results once they arrive.
- Before `git push`, `release`, `deploy`, `sudo`, or irreversible actions, show the diff summary and executed test results and ask for explicit approval.
