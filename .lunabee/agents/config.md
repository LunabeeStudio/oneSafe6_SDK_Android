---
# Agents config — written by setup, edit freely.
discussion_language: en        # language Claude talk to you in
code_language: en              # identifiers, comments, log messages, commits
ui_strings_language: en        # user-facing strings
primary_language: kotlin       # swift | kotlin | typescript | generic  (picks convention pack;
                               # any other language → generic)
project_kind: app              # app | package | cli | server  (pick architecture module)

paths:                         # WHERE agents keep each kind of file. Skills refer as
                               # {backlog} {tasks} {wiki} {reports} {conventions} — never literal path.
                               # Relative path resolve from repo root; absolute allowed
                               # (wiki in sibling repo, say).
                               # Point at committed, human-browsable folder when team share them —
                               # `docs/wiki` read on GitHub, `.lunabee/agents/wiki` no.
                               # Missing key → default below, so old config still work.
  tasks: .whackagent/tasks
  wiki: docs/features
  reports: .lunabee/agents/reports          # run reports — usually local, gitignore-able
  conventions: .lunabee/agents/conventions  # convention modules copied here by setup
  worktrees: ../<repo>-worktrees  # task worktrees (branch.worktree, autopilot). <repo> = repo
                               # folder name, resolved from MAIN checkout → ../oneSafe6-worktrees.
                               # MUST sit OUTSIDE repo: nested checkout get indexed, grepped, globbed.
                               # `.lunabee/agents/config.md` itself NOT configurable: it carry these
                               # paths, so must sit at known spot.
                               # Move path after setup → move files too; nothing back-fill.

backlog:
  provider: plane              # WHERE tickets live — providers/CONTRACT.md.
                               #   local  — {backlog} + task files, one agent (default).
                               #   github — GitHub Project + issues, many agents/worktrees.
                               #   plane  — Lunabee's Plane, run by the lb-board plugin (internal,
                               #     LunabeeStudio/Lunabee-Plane): .lunabee/board/lb-board holds board,
                               #     claims and hooks (Lunabee Plane board App). API key: env PLANE_API_KEY.
                               #   github, plane: settings in repo variables (lb-backlog provision /
                               #     /lb-board-setup), not here. Forces branch.per_task: true, branch.base =
                               #     close.target (named branch). Ignores close.strategy for tickets:
                               #     validate step marks PR ready, close step merges it on your yes.
                               #   This repo: Plane project OS6,
                               #     https://projects.lunabee.ovh/lunabee/projects/a4c65b88-5666-4efe-879e-3f2835a0774f/issues/
                               #     Milestones = Plane modules. `Server` = track (branch.tracks), not release.
                               #   Moved from GitHub Project LunabeeStudio #440 on 2026-10-27 (kept as archive).

vcs:
  provider: github             # WHERE code lives (branches, PRs, claims) under a non-local backlog.
                               #   github — only value (default). Missing → github.
                               # backlog.provider github implies it; local ignores it.

release:
  doc: "oneSafe6_Android/CLAUDE.md#Production release"  # release step follow it step by step.
                               # Android only — iOS release = Fastlane (root CLAUDE.md).

review:
  when: on_validation          # WHEN verifier run.
                               #   on_validation — once, at validate step: your feu vert say feature
                               #     match spec, and THAT fire review over whole diff (code + every
                               #     feedback round). Coding and feedback round stay fast; nothing
                               #     reviewed while still moving.
                               #   each_round — also after code step and after every feedback step fix.
                               #     Catch drift earlier, cost verifier round each time. validate step
                               #     still run final pass.
                               # Either way no task close unreviewed — close step refuse task the
                               # verifier never saw.
  inline_micro_fixes: true     # feedback step may apply MICRO-fix itself instead of spawn
                               # implementer (~50k tokens context for one-liner). Bounded: ≤2 files,
                               # ≤~20 lines, no new file/type/folder, no layer or public-API change.
                               # Bigger, or any doubt → implementer.
                               # false → every change go through implementer, whatever size.
  autofix: true                # wa-code verify phase re-dispatch implementer until clean
  public_doc: kmp-only         # KDoc required on oneSafe6_KMP/ public API only (see conventions/onesafe.md)
  modules: [onesafe.md, style.md, elegance.md, architecture.md, compose.md, testing.md]
                               # what single verifier load before judging. Setup drop
                               # swiftui.md if no SwiftUI, and swap architecture-app.md for
                               # architecture-package.md. Paths relative to {conventions}.
                               # ONE verifier, not one per lens: isolated agent cost ~50k tokens
                               # context before reading a line, and every lens judge same diff
                               # against same rulebook — splitting pay twice, leave duplicate
                               # findings to dedupe. It sweep style, elegance, structure and
                               # correctness in one pass and report which ran.
                               # Legacy `categories: {conventions: [...], correctness: []}` read as
                               # union of its lists.
  focus:                       # FOCUSED verifiers — topic the single verifier keep missing
                               # (concurrency, recomposition…): long rulebook dilute attention.
                               # Each entry = one more verifier, own context, that topic only,
                               # its own modules only, spawned beside main one ONLY when `when`
                               # regex match diff's changed lines or file paths. Main one then
                               # leave topic to it. ~50k tokens per spawn — list only topics
                               # worth it. `modules` resolve like `modules` above (reference/paths.md).
                               # [] → single verifier, as before.
    - name: concurrency
      modules: [skill:lunabee-android:kotlin-concurrency-review]
      when: 'suspend|Flow\b|Channel\b|\blaunch|\basync\b|Deferred|CoroutineScope|Dispatchers|withContext|flowOn|Mutex|Semaphore|stateIn|shareIn|collect|runBlocking|runInterruptible|runCatching|withTimeout|GlobalScope|launchWhen|LaunchedEffect|rememberCoroutineScope|produceState|snapshotFlow|runTest'
    - name: recomposition
      modules: [skill:lunabee-android:compose-recomposition-review]
      when: '@Composable|UiState|Presenter|Reducer|Mapper|remember|derivedStateOf|computedStateOf|Lazy(Column|Row|Vertical|Horizontal)|CompositionLocal|@Stable|@Immutable|onSizeChanged|onGloballyPositioned'

build:                         # how THIS project build — project win over plugin default
  command: "./gradlew :app:assembleDevBetaDebug"  # e.g. "ign app", "make build", "./scripts/build.sh". Empty → XcodeBuildMCP
                               # for Apple targets, `swift build` for SwiftPM, project runner otherwise.
  test_command: "./gradlew allTests"  # e.g. "make test". Empty → language default (`swift test`, …).

tools:                         # project tools agents run — lint, static analysis, format check.
  - name: detekt
    run: ./gradlew detekt      # lbDetekt plugin, whole project; exit ≠ 0 = fail
    when: [code, validation]
                               # when — code: implementer run it after build + tests, every brick and
                               #   feedback round; failure in changed file = red build.
                               #   validation: validate step run it before verifier; failures join
                               #   autofix loop as `tool:<name>` findings.
                               # Failure only in file task never touched = pre-existing: reported,
                               # never fixed — not this task scope.
                               # swiftlint not listed: runs in Xcode build phase.

verify:                        # runtime check — implementer drive app it just built
  mode: always                 # WHO exercise app after green build:
                               #   autopilot — agent drive it in autopilot only (nobody there
                               #     to test); attended code step + feedback step stop at build + tests and
                               #     YOU validate by testing app yourself. Default for app targets.
                               #   always — agent drive it every run, attended or not.
                               #   off — agent never drive it; build + tests whole proof.
                               # Under `autopilot` and `off` implementer may STILL launch app when
                               # it can't write feature without seeing it run (reproduce bug, judge
                               # layout, follow nav flow). That implementation, not proof: it drive
                               # minimum it need and say so in NOTES.
                               # Legacy `enabled: true` / `false` read as `always` / `off`.
  platform: android            # ios | android | both  (ios drive via XcodeBuildMCP, else mobile-mcp)
  target: emulator             # simulator | emulator | device

commit:
  auto_commit_after_validation: true    # may Claude commit once YOU validate feature?
                               # (name kept for old configs: it gate the commit close step make)
  author_name: ""              # commits use this — never "Claude". Empty → committer's own
  author_email: ""             # `git config user.name` / `user.email`. Config versioned, shared →
                               # never personal identity here.

branch:
  per_task: true               # forced by backlog.provider: plane — feature/<key>-<slug> (feature/OS6-42-…), plain branch
  worktree: true               # each task branch checked out in own git worktree at {worktrees}/<n>-<slug>
                               #   main checkout never switch branch, tasks open side by side.
                               #   Cost: cold Gradle build per worktree, open IDE there.
  prefix: "feature/"           # branch name: <prefix><slug> → feature/login-apple
  base: develop                # fork point: current | main | <branch name>
  sprint_prefix: "sprint/"     # task carrying `sprint:` branch off SPRINT branch, not base:
                               #   sprint/login-refacto ← created from base: on first task of sprint
                               #   feature/login-apple  ← forked from it, merged back by close step
                               # So task 3 of sprint see task 1 work — same screen, no blind conflict.
                               # Created by whoever need it first: code step (step 0) or autopilot
                               # wave setup. Empty string → sprint get no branch, tasks use base:.
  tracks:                      # long-shot features on own long-lived trunk beside base.
    Server: develop_synchro    #   key = milestone title, value = branch. Tasks in milestone
                               #   Server fork from + land on develop_synchro. New tasks never
                               #   join it by default (LB_TRACKS repo variable); agent suggests,
                               #   you decide. Rules: reference/tracks.md. You own list.
  checkout_next: true          # after close step commit, hop onto next task branch
                               # (only when per_task AND commit.auto_commit_after_validation)
  test_branch: false           # with per_task: ≥2 coded tasks waiting your test on one base
                               #   (sprint branch or trunk) → merged into LOCAL throwaway branch
                               #   lb-test/<base> (worktree mode: own worktree; else checked out at end
                               #   of attended round, clean tree only), so you test them
                               #   in one launch. Rebuilt after each delivery. Never pushed, never
                               #   landed; conflicting task skipped. Rules: reference/test-branch.md.
                               #   false or missing → no test branch, test each task branch.

close:                         # WHERE work land when close step finish a task. Task in a sprint
                               # always merge into its sprint branch first — this block say what
                               # happen to branch that has nowhere left to go (standalone task,
                               # or sprint branch itself once its last task close).
  strategy: pr                 # PR self-assigned, draft until verifier clean (see notes). nothing — close step stop after commit, branch left alone.
                               #   YOU open the PR. Safest, and default.
                               # pr     — push branch + open PR onto target: (`gh pr create`).
                               #   Outward-facing: close step ALWAYS confirm before, every time.
                               # merge  — merge branch into target: locally, no push.
  target: develop              # where pr/merge land. Ignored by `nothing`.
  delete_branch: auto          # auto   — delete only once code live elsewhere (merged into sprint
                               #   branch, or merged into target). `pr` and `nothing` keep it:
                               #   PR need its branch, and so do you.
                               # always — delete after close whatever happen. Ask first when
                               #   branch unmerged — that throw work away.
                               # never  — close step never delete a branch.
                               # Worktree for the slug (autopilot leftover) removed with it.

pr:                            # HOW every PR agents open look — ticket draft, close step PR, sprint PR.
  template: auto               # .github/pull_request_template.md, sections filled from task file,
                               #   checkboxes ticked only when proved. Notion `DONE:` link when ticket exist.
  title: "{title}"             # Conventional Commits title, e.g. "fix(export): …"
  labels: []                   # platform labels added by labeler workflow
  assignees: ["@me"]
  reviewers: []                # CODEOWNERS apply
  doc: ""
  screenshots: validation      # PR screenshots when diff changes UI:
                               #   validation — once, at validate step clean verdict: new screen as is,
                               #     changed screen before | after (base built in temp worktree).
                               #     Re-shot only when screen moved since. Coding rounds shoot none.
                               #   each_round — final state after every coding round (key missing → this).
                               #   off — none.

autopilot:
  on_blocker: skip-and-log     # never invent; freeze task, move on
                               # autopilot ALWAYS branch per task, whatever branch.per_task say

yagni: strict
compress_wiki: true            # caveman-compress config + wiki pages to save re-read tokens
                               # (at setup and after every wiki step update; .original backups removed)
---
# Project config

Free-form notes every skill keep in mind.
Edit frontmatter above to change behavior.

## Core rule — stop and ask

Outside autopilot, anything unclear, ambiguous, or blocked beyond task spec: **stop and ask**. Never guess scope.

**Every question come with recommended answer**, no exception. One line pick, one line why, plus alternative if real one exist. No basis? Recommend most reversible option, say it guess. Bare question without proposal never OK: answer must be confirm-or-correct, not homework.

Inside autopilot: never ask (nobody watching). Freeze task, log open question, move to next.
## oneSafe 6 notes

- **Branch rule**: Plane backlog → every ticket codes on `feature/<key>-<slug>` (e.g. `feature/OS6-42-…`, plain branch from `develop`, pushed at once) in its own worktree under `../oneSafe6-worktrees/`. Prefix was `wa/` until 2026-11-17: tickets started before keep their `wa/…` branch and PR (the board finds the key anywhere in the branch name).
- **Legacy PRs**: open PRs at setup (2026-10-05) got tracking issues #553–#566 (state `review`, linked via `link-pr`). Their branches don't match `wa/`, so hooks only move them on merge/close.
- **Plane move (2026-10-27)**: GitHub tickets in review moved by hand, branch names kept (open PRs): #566 → OS6-4 (PR #495, `feature/passkey`), #585 → OS6-5 (PR #588, `wa/585-migration-core`, task file still `585-migration-core.md`). Hooks find them through the card link in the PR body. GitHub issues #3 (Renovate), #566, #585 carry `wa-ignore`: never migrated again.
- **PR rule**: open **ready** once the verifier has run with a clean verdict (validated); otherwise **draft** (`--draft`): no verifier run yet, or findings still open. Shape from `pr:` block. Still confirm before open (autopilot: no confirm, unattended).
- **Commits**: Conventional Commits, committer's own git identity, plus session Claude attribution trailer when harness provide one.
- **Runtime proof**: Android emulators via `adb` (+ `uiautomator dump`, `screencap`). mobile-mcp not configured. Never wipe emulator app data unless user allowed it for task. Ask for credentials instead.
- **Rulebook**: priority order in `conventions/onesafe.md`.