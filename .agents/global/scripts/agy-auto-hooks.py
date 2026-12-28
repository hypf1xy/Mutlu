#!/usr/bin/env python3
"""Antigravity CLI (agy 1.6.4+) PreInvocation + PostToolUse + Stop hooks."""
import json
import os
import re
import sys
import tempfile

STATE_DIR = os.path.join(tempfile.gettempdir(), f"agy-hook-state-{os.getuid()}")

PLAN_TRIGGER = re.compile(
    r"\b(plan\s+haz[ıi]rla|planla|plan\s+[çc][ıi]kar|plan\s+olu[şs]tur|yol\s+haritas[ıi])\b",
    re.IGNORECASE,
)

CODE_EXTS = (
    ".rs", ".kt", ".kts", ".java", ".qml", ".cpp", ".cc", ".c", ".h", ".hpp",
    ".toml", ".gradle", ".xml", ".sh", ".py", ".js", ".ts", ".yml", ".yaml",
)
CODE_NAMES = ("PKGBUILD", "Cargo.toml", "build.gradle", "settings.gradle", "install.sh")
IGNORE_PARTS = ("/openspec/", "/.agents/", "/.claude/", "/docs/", "/target/", "/build/")

VERIFY_CMD = re.compile(
    r"\b("
    r"cargo\s+(test|clippy|check|fmt|deny|build)"
    r"|scripts/check\.sh"
    r"|scripts/release-report\.sh"
    r"|gradlew\b"
    r"|pytest\b"
    r"|npm\s+(test|run\s+(test|lint|check|build))"
    r"|pnpm\s+(test|lint|check|build)"
    r"|go\s+(test|vet|build)"
    r"|shellcheck\b"
    r"|qmllint\b"
    r")\b",
    re.IGNORECASE,
)

PATH_KEYS = ("TargetFile", "file_path", "path", "AbsolutePath", "target_file", "filePath", "filename")
CMD_KEYS = ("CommandLine", "command", "cmd")


def state_path(conv_id: str) -> str:
    safe = re.sub(r"[^A-Za-z0-9._-]", "_", conv_id or "default")[:80]
    os.makedirs(STATE_DIR, mode=0o700, exist_ok=True)
    return os.path.join(STATE_DIR, f"{safe}.json")


def load_state(conv_id: str) -> dict:
    try:
        with open(state_path(conv_id), encoding="utf-8") as f:
            return json.load(f)
    except Exception:
        return {"needs_verify": False, "nudged": False, "edited": []}


def save_state(conv_id: str, state: dict) -> None:
    try:
        p = state_path(conv_id)
        tmp = f"{p}.tmp"
        with open(tmp, "w", encoding="utf-8") as f:
            json.dump(state, f)
        os.replace(tmp, p)
    except Exception:
        pass


def is_subagent(event: dict) -> bool:
    conv_id = event.get("conversationId") or event.get("session_id") or ""
    root_id = event.get("rootConversationId") or ""
    return bool(root_id and conv_id and root_id != conv_id)


def get_roots(event: dict) -> list[str]:
    roots = event.get("workspacePaths") or []
    if not roots and event.get("cwd"):
        roots = [event["cwd"]]
    return [r for r in roots if isinstance(r, str) and r]


def detect_scanner(roots: list[str]) -> str:
    for r in roots:
        agents_dir = os.path.join(r, ".agents", "agents")
        if os.path.isdir(agents_dir):
            for name in sorted(os.listdir(agents_dir)):
                if name.endswith("-scanner.md"):
                    return name[:-3]
    return "fast-scanner"


def is_code_path(path: str) -> bool:
    if not path:
        return False
    norm = path.replace("\\", "/")
    if any(part in norm for part in IGNORE_PARTS):
        return False
    base = os.path.basename(norm)
    if base.lower().endswith(".md") or base in ("README", "LICENSE", ".gitignore"):
        return False
    return base in CODE_NAMES or base.endswith(CODE_EXTS)


def extract_tool_info(event: dict) -> tuple[str, dict, bool]:
    """Return (tool_name, args_dict, failed)."""
    tc = event.get("toolCall")
    if isinstance(tc, dict):
        name = tc.get("name") or ""
        args = tc.get("args") if isinstance(tc.get("args"), dict) else {}
    else:
        name = event.get("tool_name") or ""
        args = event.get("tool_input") if isinstance(event.get("tool_input"), dict) else {}

    err = event.get("error")
    failed = bool(err)
    res = event.get("tool_result")
    if isinstance(res, dict) and (res.get("is_error") or res.get("error")):
        failed = True
    return name, args, failed


def handle_pre_invocation(event: dict) -> dict:
    if is_subagent(event) or event.get("invocationNum") != 0:
        return {}

    conv_id = event.get("conversationId") or event.get("session_id") or ""
    # Her yeni kullanıcı turunda önceki 'nudged' kilidini sıfırla
    if conv_id:
        st = load_state(conv_id)
        if st.get("nudged"):
            st["nudged"] = False
            save_state(conv_id, st)

    prompt = (event.get("lastUserInput") or event.get("prompt") or "").strip()
    if not prompt or prompt.startswith("/") or not PLAN_TRIGGER.search(prompt):
        return {}

    roots = get_roots(event)
    has_openspec = any(os.path.isdir(os.path.join(r, "openspec")) for r in roots)
    scanner = detect_scanner(roots)

    spec_step = (
        "If a specific change/feature is named, create an OpenSpec proposal via `openspec-propose` "
        "(proposal, design, specs, tasks) under `openspec/changes/`; if the request is a general project roadmap, "
        "produce a prioritized roadmap grounded in actual repo files."
        if has_openspec
        else "Write a concise, file-grounded structured plan (scope, affected files, invariants, tests, risks) "
        "and honor any project decision/spec docs."
    )

    msg = (
        "[PLAN-ROUTER POLICY]\n"
        f"1. Read-only first: delegate broad exploration to `{scanner}` (`flash_lite`) before reading many files.\n"
        "2. Check `AGENTS.md` and matching `.agents/rules/*` contracts.\n"
        "3. If scope, requirements, or tradeoffs are ambiguous, ask focused clarifying questions via `grilling` (with recommended defaults).\n"
        f"4. {spec_step}\n"
        "5. Do NOT edit source files until the user approves the plan."
    )
    # metadata ekleme (agy proto_utils panic bug'ından kaçınmak için)
    return {"injectSteps": [{"systemMessage": {"systemMessage": msg}}]}


def handle_post_tool(event: dict) -> dict:
    if is_subagent(event):
        return {}
    conv_id = event.get("conversationId") or event.get("session_id") or ""
    if not conv_id:
        return {}

    name, args, failed = extract_tool_info(event)
    if not name:
        return {}

    st = load_state(conv_id)

    if name in ("edit_file", "write_file", "write_to_file", "replace_file_content", "multi_replace_file_content"):
        if failed:
            return {}
        target = next((str(args[k]) for k in PATH_KEYS if args.get(k)), "")
        if is_code_path(target):
            st["needs_verify"] = True
            st["nudged"] = False
            edited = st.get("edited") or []
            base = os.path.basename(target)
            if base and base not in edited:
                edited = (edited + [base])[-6:]
            st["edited"] = edited
            save_state(conv_id, st)
    elif name == "run_command":
        cmd = next((str(args[k]) for k in CMD_KEYS if args.get(k)), "")
        if not failed and VERIFY_CMD.search(cmd):
            st["needs_verify"] = False
            st["nudged"] = False
            st["edited"] = []
            save_state(conv_id, st)

    return {}


def handle_stop(event: dict) -> dict:
    allow = {"decision": "stop"}
    if is_subagent(event):
        return allow

    # Yalnızca normal tamamlanmada ve arka plan işleri bittiyse kontrol et
    term = event.get("terminationReason")
    if term and term != "NO_TOOL_CALL":
        return allow
    if event.get("error"):
        return allow
    if event.get("fullyIdle") is False:
        return allow

    # Çoklu sonsuz döngü kilidi
    if event.get("continuationActive") or event.get("continuation_active"):
        return allow
    exec_num = event.get("executionNum")
    if isinstance(exec_num, int) and exec_num > 0:
        return allow

    conv_id = event.get("conversationId") or event.get("session_id") or ""
    if not conv_id:
        return allow

    st = load_state(conv_id)
    if not st.get("needs_verify") or st.get("nudged"):
        return allow

    st["nudged"] = True
    save_state(conv_id, st)

    roots = get_roots(event)
    has_verify_skill = any(
        os.path.isfile(os.path.join(r, ".agents", "skills", "verify", "SKILL.md")) for r in roots
    )
    has_mutlu = any(os.path.isfile(os.path.join(r, "BACKUP_FORMAT.md")) for r in roots)
    edited_list = ", ".join(st.get("edited") or []) or "code files"

    if has_verify_skill:
        hint = "Follow `.agents/skills/verify/SKILL.md` (inner-loop clippy+test for edited crates, or `scripts/check.sh` if ready)."
    elif has_mutlu:
        hint = "Run the matching Rust (`core/`) and/or Android (`./gradlew ...`) verification commands from `AGENTS.md`."
    else:
        hint = "Run the repo's relevant lint/test command for the edited files."

    return {
        "decision": "continue",
        "reason": (
            f"[AUTO-VERIFY GATE] You modified {edited_list} without running verification afterwards. "
            f"{hint} Do a quick `git diff` review, report only checks actually executed (and note anything requiring real hardware), then finish."
        ),
    }


def main() -> None:
    mode = sys.argv[1] if len(sys.argv) > 1 else ""
    try:
        event = json.load(sys.stdin)
    except Exception:
        print('{"decision":"stop"}' if mode == "stop" else "{}")
        return

    if mode == "pre-invocation":
        out = handle_pre_invocation(event)
    elif mode == "post-tool":
        out = handle_post_tool(event)
    elif mode == "stop":
        out = handle_stop(event)
    else:
        out = {}

    print(json.dumps(out, ensure_ascii=False))


if __name__ == "__main__":
    main()
