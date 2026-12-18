# Conventions — oneSafe 6 (project rules)

> Convention module · read first by `wa-verifier` / `wa-implementer`, and loaded into every Claude Code session through the root `CLAUDE.md`. Holds what is specific to this repo. Kotlin rules live in `style.md`, `elegance.md`, `architecture.md`, `compose.md`, `testing.md`. None of these modules restate the repo docs below: read them, they win.

## Sources of truth (priority order)

1. **Lunabee rules MCP** (`get_effective_rules` per platform) when connected.
2. **Repo docs** — facts, module maps, commands, pitfalls:
   - `CLAUDE.md` — layout, KMP ↔ iOS integration, toolchain, cross-platform discipline.
   - `oneSafe6_Android/CLAUDE.md` — module map, flavors (`missingDimensionStrategy`), Hilt architecture, lint plugins, testing infra, pitfalls.
   - `oneSafe6_KMP/CLAUDE.md` — KMP module map, convention plugins, Wire, `expect`/`actual` DI annotations, error hierarchy, pitfalls.
   - `oneSafe6_iOS/CLAUDE.md` — iOS side of any KMP change.
3. **Tool config** — `onesafe-detekt-config.yml` (+ Lunabee detekt base via `lbDetekt`), Android lint checks. Tool wins over any module here.
4. **These modules** — conventions the docs and tools don't state.

A finding that contradicts 1–3 is wrong; fix the module instead.

## Project-wide rules

- **License header** — enforced by detekt `AbsentOrWrongFileLicense` (`Copyright (c) <year> Lunabee Studio`) everywhere except the paths excluded in `onesafe-detekt-config.yml` (`app/`, `app/core-ui`, `app/common-ui`, `app/login`, `app/help`, …). Excluded paths: match the file's neighbors.
- **Public doc** (`review.public_doc: kmp-only`) — KDoc on public API of `oneSafe6_KMP/**` only. Android app code: no KDoc requirement, minimal comments.
- **Comments** — only the non-obvious *why*. Never restate code. Keep existing relevant comments when moving code.
- **Strings** — English + French only (`values/` + `values-fr/`). `LbcTextSpec.Raw` only in dev/debug UI.
- **Dev-only code** — `src/dev/` source sets (`environment` flavor). Store builds must not see it.
- **Cross-platform** — KMP changes are a two-platform contract (Swift headers via SKIE, sealed `when`/`switch` exhaustiveness). See `oneSafe6_KMP/CLAUDE.md` → *Common pitfalls*.
- **`commonMain` APIs** — `kotlinx.io`, `kotlin.time`, `kotlinx.datetime`, `OSUri`; never `java.*` (root `CLAUDE.md` → *Architecture*).
- **Flaky tests** — before touching a test that fails on CI without a related change, read its entry in `docs/features/flaky-tests.md` (what failed, what was tried). Update the entry in the same PR as the fix; reopen it, never add a second one, when a fixed test fails again.
- **Done** = `./gradlew :app:assembleDevBetaDebug` + `./gradlew allTests` + `./gradlew detekt` green (detekt runs as a whackagent tool).
- **YAGNI · SOLID · DRY** — see `architecture.md`.
