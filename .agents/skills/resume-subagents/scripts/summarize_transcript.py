#!/usr/bin/env python3
"""Read-only, bounded digest for Antigravity transcript.jsonl files."""
from __future__ import annotations

import argparse
import datetime as dt
import json
from pathlib import Path
from typing import Any

BRAIN_DIR = Path.home() / ".gemini" / "antigravity" / "brain"


def text_of(val: Any) -> str:
    if isinstance(val, str):
        return val
    if isinstance(val, list):
        parts: list[str] = []
        for item in val:
            if isinstance(item, str):
                parts.append(item)
            elif isinstance(item, dict):
                t = item.get("text") or item.get("content") or ""
                if isinstance(t, str) and t:
                    parts.append(t)
        return " ".join(parts)
    if isinstance(val, dict):
        return json.dumps(val, ensure_ascii=False)
    return ""


def clip(s: str, n: int = 200) -> str:
    flat = " ".join(s.replace("\r", " ").replace("\n", " ").split())
    return flat if len(flat) <= n else flat[: n - 3] + "..."


def resolve_log(target: str, use_full: bool) -> Path | None:
    p = Path(target).expanduser()
    if p.is_file():
        if use_full and p.name == "transcript.jsonl":
            alt = p.with_name("transcript_full.jsonl")
            if alt.is_file():
                return alt
        return p
    logs_dir = BRAIN_DIR / target / ".system_generated" / "logs"
    order = (
        ("transcript_full.jsonl", "transcript.jsonl")
        if use_full
        else ("transcript.jsonl", "transcript_full.jsonl")
    )
    for name in order:
        cand = logs_dir / name
        if cand.is_file():
            return cand
    return None


def list_recent(limit: int = 10) -> int:
    if not BRAIN_DIR.is_dir():
        print(f"No brain directory found at {BRAIN_DIR}")
        return 0
    items: list[tuple[float, str, Path]] = []
    for child in BRAIN_DIR.iterdir():
        if not child.is_dir():
            continue
        logs = child / ".system_generated" / "logs"
        cand = logs / "transcript.jsonl"
        if not cand.is_file():
            cand = logs / "transcript_full.jsonl"
        if cand.is_file():
            items.append((cand.stat().st_mtime, child.name, cand))
    items.sort(key=lambda x: x[0], reverse=True)
    if not items:
        print("No transcript logs found.")
        return 0
    for mtime, cid, path in items[:limit]:
        ts = dt.datetime.fromtimestamp(mtime).strftime("%Y-%m-%d %H:%M")
        last_status = "?"
        steps = 0
        try:
            with path.open("r", encoding="utf-8", errors="replace") as fh:
                for line in fh:
                    line = line.strip()
                    if not line:
                        continue
                    steps += 1
                    try:
                        rec = json.loads(line)
                    except json.JSONDecodeError:
                        continue
                    if isinstance(rec, dict) and rec.get("status"):
                        last_status = str(rec["status"])
        except OSError:
            pass
        print(f"{cid} | {ts} | steps={steps} | last_status={last_status}")
    return 0


def summarize_file(path: Path, max_lines: int) -> int:
    models: list[str] = []
    tool_targets: list[str] = []
    errors: list[str] = []
    canceled: list[str] = []
    truncated: list[str] = []
    snippets: list[str] = []
    total_steps = 0
    skipped_tail = 0
    last_status = "?"
    last_step = "?"

    with path.open("r", encoding="utf-8", errors="replace") as fh:
        for raw in fh:
            raw = raw.strip()
            if not raw:
                continue
            try:
                rec = json.loads(raw)
            except json.JSONDecodeError:
                skipped_tail += 1
                continue
            if not isinstance(rec, dict):
                continue

            total_steps += 1
            sidx = str(rec.get("step_index", total_steps))
            status = str(rec.get("status", ""))
            rtype = str(rec.get("type", ""))
            model = rec.get("model")
            if isinstance(model, str) and model and model not in models:
                models.append(model)
            if status:
                last_status = status
            last_step = sidx

            if rec.get("truncated_fields"):
                truncated.append(sidx)

            tcs = rec.get("tool_calls")
            if isinstance(tcs, list):
                for tc in tcs:
                    if not isinstance(tc, dict):
                        continue
                    tname = str(tc.get("name", "tool"))
                    args = tc.get("arguments") or tc.get("args") or {}
                    hint = ""
                    if isinstance(args, dict):
                        for k in (
                            "path",
                            "file_path",
                            "AbsolutePath",
                            "TargetFile",
                            "SearchPath",
                            "Query",
                            "CommandLine",
                            "command",
                        ):
                            v = args.get(k)
                            if v:
                                hint = clip(str(v), 90)
                                break
                    elif args:
                        hint = clip(str(args), 90)
                    entry = f"{tname}({hint})" if hint else tname
                    if entry not in tool_targets:
                        tool_targets.append(entry)

            content = text_of(rec.get("content"))
            low_status = status.upper()
            if "ERROR" in low_status or "429" in content or "RESOURCE_EXHAUSTED" in content:
                if content:
                    errors.append(f"s{sidx} [{status or rtype}]: {clip(content, 180)}")
                elif status:
                    errors.append(f"s{sidx} [{status or rtype}]")
            elif "CANCEL" in low_status:
                canceled.append(sidx)

            if content and rtype in ("PLANNER_RESPONSE", "USER_INPUT", "MODEL_RESPONSE"):
                snippets.append(f"s{sidx} [{rtype}]: {clip(content, 180)}")

    out: list[str] = [
        f"file: {path}",
        f"steps={total_steps} last_step={last_step} last_status={last_status} partial_lines_skipped={skipped_tail}",
        f"models: {', '.join(models) if models else '-'}",
    ]
    if canceled:
        out.append(f"canceled_steps: {', '.join(canceled[:20])}")
    if truncated:
        out.append(f"truncated_steps: {', '.join(truncated[:20])}")
    if errors:
        out.append("errors:")
        for e in errors[-6:]:
            out.append(f"  - {e}")
    if tool_targets:
        out.append(f"tool_targets ({len(tool_targets)} total, last 12):")
        for tt in tool_targets[-12:]:
            out.append(f"  - {tt}")
    if snippets:
        out.append("last_snippets:")
        for sn in snippets[-4:]:
            out.append(f"  - {sn}")

    for line in out[:max_lines]:
        print(line)
    if len(out) > max_lines:
        print(f"... ({len(out) - max_lines} lines omitted)")
    return 0


def main() -> int:
    ap = argparse.ArgumentParser(description="Bounded summary of Antigravity transcript JSONL.")
    ap.add_argument("target", nargs="?", help="Conversation ID or path to transcript JSONL")
    ap.add_argument("--full", action="store_true", help="Prefer transcript_full.jsonl")
    ap.add_argument("--max-lines", type=int, default=40)
    args = ap.parse_args()

    if not args.target:
        return list_recent()
    log = resolve_log(args.target, args.full)
    if not log:
        print(f"ERROR: transcript not found for {args.target!r}")
        return 1
    return summarize_file(log, max(5, args.max_lines))


if __name__ == "__main__":
    raise SystemExit(main())
