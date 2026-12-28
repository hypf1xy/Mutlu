import { Plugin } from "@opencode/plugin"
import { existsSync, readdirSync } from "node:fs"

const PLAN_TRIGGER = /\b(plan\s+haz[ıi]rla|planla|plan\s+[çc][ıi]kar|plan\s+olu[şs]tur|yol\s+haritas[ıi])\b/i

const CODE_EXTS = [
  ".rs", ".kt", ".kts", ".java", ".qml", ".cpp", ".cc", ".c", ".h", ".hpp",
  ".toml", ".gradle", ".xml", ".sh", ".py", ".js", ".ts", ".yml", ".yaml",
]
const CODE_NAMES = ["PKGBUILD", "Cargo.toml", "build.gradle", "settings.gradle", "install.sh"]
const IGNORE_PARTS = ["/openspec/", "/.agents/", "/.claude/", "/.opencode/", "/docs/", "/target/", "/build/"]

const VERIFY_CMD = new RegExp(
  "\\b(" +
    "cargo\\s+(test|clippy|check|fmt|deny|build)" +
    "|scripts/check\\.sh" +
    "|scripts/release-report\\.sh" +
    "|gradlew\\b" +
    "|pytest\\b" +
    "|npm\\s+(test|run\\s+(test|lint|check|build))" +
    "|pnpm\\s+(test|lint|check|build)" +
    "|go\\s+(test|vet|build)" +
    "|shellcheck\\b" +
    "|qmllint\\b" +
  ")\\b",
  "i",
)

const EDIT_TOOLS = new Set(["edit", "write", "patch", "apply_patch", "multiedit"])
const SUBAGENT_AGENTS = new Set([
  "explore", "general", "coder", "planner", "reviewer", "tester",
  "fast-scanner", "split-auditor", "split-scanner", "mutlu-scanner",
  "cavecrew-builder", "cavecrew-investigator", "cavecrew-reviewer",
])

type SessionState = { needsVerify: boolean; edited: string[]; planPolicy: boolean }

const states = new Map<string, SessionState>()

function stateFor(sessionID: string): SessionState {
  let st = states.get(sessionID)
  if (!st) {
    st = { needsVerify: false, edited: [], planPolicy: false }
    states.set(sessionID, st)
  }
  return st
}

function isCodePath(path: string): boolean {
  if (!path) return false
  const norm = path.replace(/\\/g, "/")
  if (IGNORE_PARTS.some((part) => norm.includes(part))) return false
  const base = norm.split("/").pop() || ""
  if (base.toLowerCase().endsWith(".md") || ["README", "LICENSE", ".gitignore"].includes(base)) return false
  return CODE_NAMES.includes(base) || CODE_EXTS.some((ext) => base.endsWith(ext))
}

function detectScanner(root: string): string {
  try {
    const names = readdirSync(`${root}/.agents/agents`) as string[]
    const found = names.filter((n) => n.endsWith("-scanner.md")).sort()[0]
    if (found) return found.slice(0, -3)
  } catch {}
  return "fast-scanner"
}

export default Plugin.define({
  id: "antigravity-auto",
  async setup(ctx) {
    const root = ctx.location.directory

    await ctx.session.hook("prompt", (event: any) => {
      const sessionID = event.sessionID
      if (!sessionID) return
      const st = stateFor(sessionID)
      const text = String(event.prompt?.text ?? "").trim()
      st.planPolicy = !!text && !text.startsWith("/") && PLAN_TRIGGER.test(text)
    })

    await ctx.tool.hook("execute.after", (event: any) => {
      if (!event?.sessionID || SUBAGENT_AGENTS.has(event.agent)) return
      if (event.status !== "completed") return
      const st = stateFor(event.sessionID)
      const input = event.input ?? {}

      if (EDIT_TOOLS.has(event.tool)) {
        const target = String(
          input.filePath ?? input.file_path ?? input.path ?? input.target ?? input.file ?? "",
        )
        if (isCodePath(target)) {
          st.needsVerify = true
          const base = target.replace(/\\/g, "/").split("/").pop() || ""
          if (base && !st.edited.includes(base)) {
            st.edited = [...st.edited, base].slice(-6)
          }
        }
        return
      }

      if (event.tool === "shell" || event.tool === "bash") {
        const cmd = String(input.command ?? input.cmd ?? "")
        if (VERIFY_CMD.test(cmd)) {
          st.needsVerify = false
          st.edited = []
        }
      }
    })

    await ctx.session.hook("context", (event: any) => {
      const st = states.get(event.sessionID)
      if (!st || SUBAGENT_AGENTS.has(event.agent)) return

      if (st.planPolicy) {
        const scanner = detectScanner(root)
        const hasOpenspec = existsSync(`${root}/openspec`)
        const specStep = hasOpenspec
          ? "If a specific change/feature is named, create an OpenSpec proposal via `openspec-propose` (proposal, design, specs, tasks) under `openspec/changes/`; if the request is a general project roadmap, produce a prioritized roadmap grounded in actual repo files."
          : "Write a concise, file-grounded structured plan (scope, affected files, invariants, tests, risks) and honor any project decision/spec docs."
        event.system.push({
          type: "text",
          text:
            "[PLAN-ROUTER POLICY]\n" +
            `1. Read-only first: delegate broad exploration to \`${scanner}\` before reading many files.\n` +
            "2. Check `AGENTS.md` and matching `.agents/rules/*` contracts.\n" +
            "3. If scope, requirements, or tradeoffs are ambiguous, ask focused clarifying questions via `grilling` (with recommended defaults).\n" +
            `4. ${specStep}\n` +
            "5. Do NOT edit source files until the user approves the plan.",
        })
      }

      if (st.needsVerify) {
        const editedList = st.edited.join(", ") || "code files"
        const hint = existsSync(`${root}/BACKUP_FORMAT.md`)
          ? "Run the matching Rust (`core/`) and/or Android (`./gradlew ...`) verification commands from `AGENTS.md`."
          : "Run the repo's relevant lint/test command for the edited files."
        event.system.push({
          type: "text",
          text:
            `[AUTO-VERIFY GATE] You modified ${editedList} without running verification afterwards. ` +
            `${hint} Do a quick \`git diff\` review, report only checks actually executed (and note anything requiring real hardware), then finish.`,
        })
      }
    })
  },
})
