---
issue: OS6-6
phase: validated
type: feature
wiki: [dev-actions]
note: Server half (server run/logs/stop, sync-setup, sync-user, e2e, hassio, doctor docker check, deleting tools/*.sh and tools/os6) is OS6-7 on develop_synchro, after this lands and develop_synchro is rebased onto develop.
created: 2026-11-05
---

## Context / Decisions

Source: user request (2026-11-05), "Update CLI tools with same architecture as the cli ~/dev/RunMotion_Android and setup /lb-cli:lb-cli". Grilled unattended by autopilot; answers the user gave live are marked `(user)`, the rest `(autopilot assumption)`.

### Why

- Today the `os6` CLI lives only on `develop_synchro`: a setuptools venv (`tools/install-os6.sh`), Typer + questionary menu, each command a thin wrapper over a `tools/*.sh` script (~4,800 lines of bash). `develop` has no CLI at all, only the `onesafedev://action/<id>` deeplink (`docs/features/dev-actions.md`) driven by hand through `adb shell`.
- RunMotion_Android's `tools/cli` (RM-40, PR #1280, merged) is the reference architecture: a uv project with no install step, a bash launcher plus root symlink, Typer commands, a `commands.py` / `core.py` / `system_*.py` split, a Textual dashboard, pytest, and a `/lb-cli` manifest.

### Decisions

- **Lands on `develop`** (user). `develop_synchro` gets rebased onto develop once this merges, on the user's explicit yes, then OS6-7 ports the server commands.
- **Full Python, no shell scripts** (user). The Android behaviours of `tools/dev.sh`, `tools/action.sh`, `tools/lib.sh` and `tools/doctor.sh` (from `develop_synchro`) are rewritten in Python. Nothing calls a `tools/*.sh`.
- **Scope = Android subject + doctor** (user, card split). Server, sync-setup, sync-user, e2e, hassio: OS6-7.
- **Name stays `os6`** (autopilot assumption): `tools/cli/` is the uv project, package `src/os6/`, launcher `tools/cli/os6`, root relative symlink `os6 -> tools/cli/os6`. Env var to skip the dashboard: `OS6_NO_TUI`.
- **Variant = devBetaDebug** (autopilot assumption): it is the build `os6 run` already uses and the whackagent build command. Package `studio.lunabee.onesafe.dev`, activity `studio.lunabee.onesafe.MainActivity`, main process `studio.lunabee.onesafe.dev:main`.
- **`action` targets every ready device by default** (autopilot assumption): keeps `action.sh` behaviour, used for two-device tests. `--device` narrows it, repeatable and comma-separated. `android` and `stop` follow RunMotion's one-device rules instead.
- **`doctor` reports, never installs** (autopilot assumption, YAGNI): `doctor.sh install` ran `brew install --cask …` unattended. Each missing tool prints its Homebrew command instead. The docker check belongs to the server and goes to OS6-7.
- **lb-cli exposes `actions android` (`./os6 action --list`) only** (autopilot assumption). lb-cli params are limited to `device`, `variant` and `env`, and an action id takes no extra words, so a specific dev action with params cannot be a manifest entry. The user picked `action` + `sync-setup / sync-user`; sync ones need the server and come with OS6-7.
- **Dashboard `a` key runs a dev action** (autopilot assumption): the os6 menu had it. An input line takes `<id> [key=value …]` and runs it on the selected device only.
- **Write fresh, mirror RunMotion's structure** (autopilot assumption): same module names and responsibilities, stock Textual widgets, no shared library across repos (YAGNI).

### Layout and bootstrap

- `tools/cli/` is a uv project: `pyproject.toml` (`requires-python = ">=3.12"`, deps `typer`, `rich`, `textual`; dev deps `pytest`, `ruff`; each pinned `>=` the latest stable release, checked on PyPI), committed `uv.lock`, `src/os6/`, `tests/`. Ruff config as RunMotion (line length 100, `E F I UP B SIM`).
- `tools/cli/os6`: bash launcher. Resolves the repo root through symlinks, then `exec uv run --quiet --project <root>/tools/cli os6 "$@"`. `uv` missing → prints `uv not found: brew install uv`, exits 1. The repo root holds `os6 -> tools/cli/os6`.
- No install step: uv fetches Python ≥3.12 if needed and syncs `tools/cli/.venv` from `uv.lock`.
- `tools/cli/.gitignore`: `.venv/`, `.run/`, caches. Root `.gitignore` gains `.lunabee/.run/` (lb-cli contract).
- Package layout:
  - `src/os6/cli.py`: the Typer app. Bare call → dashboard when stdout is a TTY and `OS6_NO_TUI` is unset, else the help, exit 0.
  - `src/os6/android/commands.py`: Typer commands, no logic, no I/O beyond calling core/system.
  - `src/os6/android/core.py`: pure functions (parse `adb devices -l`, device choice, deeplink URI encoding, DevAction result extraction from logcat lines, messages). Unit-tested.
  - `src/os6/android/system_adb.py`, `system_run.py`, `system_log.py`, `system_action.py`: side effects (adb, `./gradlew`, logcat capture, deeplink fire + result polling).
  - `src/os6/doctor/commands.py`, `core.py`, `system.py`: same split for `doctor`.
  - `src/os6/tui/`: Textual app (`app.py`, `model.py`).
- `adb` is `$ANDROID_HOME/platform-tools/adb`, else `oneSafe6_Android/local.properties` `sdk.dir`, else `$HOME/Library/Android/sdk/platform-tools/adb`, else `adb` on `PATH`. `emulator` only for `-list-avds`.
- Errors print `os6: <message>` on stderr. Gradle and adb progress goes to stderr; stdout carries only command results (`devices` rows, action output).

### Commands

Non-interactive: what `/lb-cli`, scripts and agents call. The dashboard calls the same functions.

- `android [--device <serial>] [--clear-app]`:
  1. `ANDROID_SERIAL=<serial> ./gradlew :app:installDevBetaDebug` from the repo root.
  2. `--clear-app` → `adb -s <serial> shell pm clear studio.lunabee.onesafe.dev`.
  3. `adb -s <serial> shell am start -n studio.lunabee.onesafe.dev/studio.lunabee.onesafe.MainActivity --activity-clear-top`.
  4. Stop any capture left by a previous run, empty `tools/cli/.run/android.log`, then a detached `adb -s <serial> logcat --pid=<main process pid>` writes to it; its pid goes to `tools/cli/.run/logcat.pid`.
  Exit 0.
- `devices`: one line per device in adb state `device`, `<serial>\t<model>`, nothing else on stdout.
- `logs`: follows `tools/cli/.run/android.log` until Ctrl-C, restarting from the top when a new run replaces the file (each run unlinks and recreates it, so the follower compares the path's `st_dev`/`st_ino` with the open file and reopens on a mismatch, after reading the old one to its end). No run yet → `no log yet: run ./os6 android first`, exit 1.
- `stop [--device <serial>]`: `adb -s <serial> shell am force-stop studio.lunabee.onesafe.dev`, and stops the logcat capture.
- `action <id> [key=value …] [--device <serial>]… [--timeout N]` and `action --list [--device …]` (port of `action.sh`):
  - URI `onesafedev://action/<id>?k=v&…`, every part percent-encoded (RFC 3986 unreserved kept). Param names must match `[A-Za-z0-9]+`, else exit 1 before touching a device.
  - The `am start -a android.intent.action.VIEW -d '<uri>'` command goes through `adb -s <serial> shell` **stdin**, never argv: adbd logs argv to logcat and the URI may carry a password.
  - Per device: app not installed → warn, failed. Read the device clock (`date +%s.%N`, ms precision) before firing, fire on every device first, then poll `logcat -d -v raw -s DevAction -T <clock>` every 0.5 s until a result or the timeout (default 30 s).
  - Result = lines after the first `START action=<id>` that follows this request's `RECEIVED action=<id>` (the runner serializes runs in `RECEIVED` order), up to the first `OK action=<id>` / `FAILED action=<id>` after it, skipping `---------` and `RECEIVED|LOCKED|LOCK_FAILED action=` status lines. Final lines of runs started before this request and the start of later same-id runs never match (a same-id request queued just before this one can still be taken). A `FAILED action=?` line (malformed deeplink, id unreadable) is this request's result only when logged before this request's `RECEIVED`. After it, the `?` line belongs to another client and is skipped, before and inside our run. (feedback round 1, replaces the earlier "last START" rule)
  - Re-send once after 10 s when no `RECEIVED action=<id>` was logged and the main process is gone (intent raced a dying process).
  - Output lines on stdout, prefixed `<serial>: ` when several devices are targeted. Exit 1 when any device failed or timed out, naming them on stderr.
  - An empty `--device` token (`,`, `a,`, `""`) → `os6: empty --device value`, exit 1, before touching a device. No `--device`: every device in state `device`. None → `no device: plug one in or start an emulator`, exit 1.
- `doctor`: checks git, JDK 21 (`javac -version` major, so a runtime-only Java fails; fix `brew install --cask temurin@21`), Android SDK (rule above), `adb`, executable `./gradlew`, `uv`. A tool whose version command exits non-zero is `✗` (`--version exited N`). One `✓`/`✗` row each; each `✗` names its fix (`brew install …`, or set `ANDROID_HOME`). Exit 1 when any required check fails.
- **Device rules** for `android` and `stop` (RunMotion RM-39 rules):
  - Only adb state `device` counts. `unauthorized` / `offline` devices are named on stderr, never used.
  - `--device` must name a `device`-state serial, else exit 1 listing the serials, nothing built.
  - No `--device` + one device → that one. Several in a terminal → numbered prompt. Several without a TTY → exit 1 listing serials and saying to pass `--device <serial>`.
  - No device → exit 1, `no device: plug one in or start an emulator`, then the AVD names. Never boots an emulator.
- `--help` at every level. Unknown command or flag → non-zero (Typer default 2).

### Dashboard

Bare `./os6` in a terminal opens it.

- **Devices pane**: every adb device (serial, model, state), refreshed every 2 s. Non-`device` rows dimmed and not selectable. No device → `no device: plug one in or start an emulator`.
- **Keys**: `r` Run app (the `android` flow on the selected device), `l` Show logs, `s` Stop app, `a` Dev action, `q` quit, shown in the footer. Disabled while a run, stop or action is in progress, and `r`/`l`/`s`/`a` when no usable device is selected.
- **Show logs**: app already running on the selected device → same capture as a run, output pane follows it, nothing built. Not running → `app not running on <serial>: press r to run it`.
- **Dev action**: `a` opens an input line; `<id> [key=value …]` runs `action` on the selected device only, output in the output pane. Escape cancels.
- **Output pane**: streams Gradle and launch output during a run, then follows `tools/cli/.run/android.log`.
- Quitting leaves the app and the logcat capture running.

### lb-cli and docs

- `.lunabee/actions.json` (version 1):
  - `doctor`: `./os6 doctor`, `safe`.
  - `run android`: `./os6 android`, `safe`, `--device` param, `log: tools/cli/.run/android.log`.
  - `devices`: `./os6 devices`, `safe`.
  - `logs android`: `./os6 logs`, `safe`, `background: true`, same `log`.
  - `stop android`: `./os6 stop`, `safe`, `--device` param.
  - `actions android`: `./os6 action --list`, `safe`, `--device` param.
- Root `CLAUDE.md` → Commonly used commands lists `./os6` (dashboard), each command, and `uv run --project tools/cli pytest`. Its *Dev action deeplink* paragraph points to `./os6 action <id> [k=v…]` as the way to fire one.
- `docs/features/dev-actions.md`: replace "no `tools/` scripts (`os6 action`… live on `develop_synchro` only)" and the *Driving it* section with `./os6 action`.
- CI does not run the CLI tests (out of scope, as RunMotion).

### Tests

- pytest on `android/core.py`: `adb devices -l` parsing (ready, unauthorized, offline, missing model, empty), device choice (`--device` hit/miss, one, several with/without TTY, none), URI encoding (spaces, `&`, `=`, non-ASCII), param-name validation, DevAction result extraction (status lines skipped, `RECEIVED`-anchored first `START`, earlier and later same-id runs ignored, `action=?`, missing final line), messages.
- pytest on `doctor/core.py` (Java version parsing, report rows) and `tui/model.py` (key enablement); one Textual pilot test (not-running message).
- `ruff check` and `ruff format --check` clean. Side-effect modules verified at runtime, not mocked.

## Acceptance criteria

1. On a machine with `uv`, a fresh clone runs `./os6 --help` with no install step; help lists `android`, `devices`, `logs`, `stop`, `action`, `doctor`. Without `uv` on `PATH`, `./os6` prints `uv not found: brew install uv` and exits 1.
2. Bare `./os6` in a terminal opens the dashboard. `./os6 </dev/null | cat` or `OS6_NO_TUI=1 ./os6` prints the help, exit 0.
3. With two emulators, the devices pane lists both (serial, model, state) within 2 s; a third started while open appears, a stopped one disappears.
4. Dashboard: select a device, `r` → Gradle output streams in the output pane, `studio.lunabee.onesafe.dev` ends in the foreground on that device only, then the pane follows its logcat.
5. Dashboard: `s` force-stops the app on the selected device; `q` quits to the shell.
6. Dashboard: app running on the selected device (started from the launcher), `l` builds nothing and the pane follows its logcat; app not running → `app not running on <serial>: press r to run it`.
7. Dashboard: `a`, type `list` → the action catalog from the selected device shows in the output pane.
8. One emulator: `./os6 android` exits 0, the app is in the foreground, `tools/cli/.run/android.log` keeps growing after the command returned. `--clear-app` starts the app on onboarding (data cleared).
9. Two devices: `./os6 android --device <second>` installs and launches on that one only. No TTY (`</dev/null`): exits 1 without building, lists both serials, says to pass `--device <serial>`. From a terminal: numbered prompt, the pick runs there.
10. No device: `./os6 android` exits 1 without building, says `no device: plug one in or start an emulator`, lists AVD names. `--device not-a-serial` exits 1 without building and lists the serials.
11. `./os6 devices` prints exactly one `<serial>\t<model>` line per `device`-state device, nothing else on stdout.
12. `./os6 logs` prints the captured log and follows new lines; before any run → `no log yet: run ./os6 android first`, exit 1. `./os6 stop` force-stops the app and `android.log` stops growing.
13. `./os6 action --list` prints the catalog ending with `OK action=list`, exit 0. With two devices, `./os6 action unlock password=<pw>` runs on both, lines prefixed `<serial>: `; an unknown id exits 1 with the `FAILED` line; `bad-name!=x` exits 1 before touching a device. Logcat holds no line carrying the deeplink URI (stdin, not argv).
14. `./os6 doctor` prints one row per check and exits 0 on a ready machine; with `ANDROID_HOME` pointing to a missing dir and no other SDK, the SDK row is `✗` with its fix and exit is 1. The JDK row checks `javac -version` major 21: a missing or failing `javac` is `✗` with `brew install --cask temurin@21`, and a `git` or `uv` whose `--version` exits non-zero is `✗`.
15. `uv run --project tools/cli pytest` passes; `uv run --project tools/cli ruff check` and `ruff format --check` are clean.
16. `.lunabee/actions.json` passes `lbcli.py validate`; `lbcli.py resolve run android --device emulator-5554` returns `./os6 android --device emulator-5554`, risk `safe`.
17. `git status` stays clean after runs (`.venv/`, `.run/` ignored). Root `CLAUDE.md` and `docs/features/dev-actions.md` describe `./os6`.
18. `./gradlew :app:assembleDevBetaDebug`, `./gradlew allTests`, `./gradlew detekt` stay green (no Kotlin change expected).

## Implementation

### Round 1 — 2026-11-05 (autopilot)

- **Brick 1, uv project and commands.** `tools/cli/` uv project: typer 0.27.3, rich 15.0.0, textual 8.2.8, dev deps pytest 9.2.0 and ruff 0.17.3 (latest on PyPI, same as RunMotion). `uv.lock` committed. Launcher `tools/cli/os6`, root symlink `os6`.
  - `src/os6/android/{commands,core,system_adb,system_run,system_log,system_action}.py`, `src/os6/doctor/{commands,core,system}.py`, error type `Os6Error`, prefix `os6: `.
  - SDK lookup: `$ANDROID_HOME`, then `oneSafe6_Android/local.properties` `sdk.dir`, then `~/Library/Android/sdk`. `system_adb.find_adb()` falls back to `adb` on `PATH`; `adb_path()` and doctor share it.
  - `action`: `[ID] [KEY=VALUE]…`, `--list`, `--device` repeatable / comma-separated (serials must be in state `device`), `--timeout` ≥ 1. Main process found with `pidof studio.lunabee.onesafe.dev:main`.
- **Brick 2, dashboard.** `src/os6/tui/{__init__,app,model}.py`. Devices polled every 2 s, keys `r` `l` `s` `a` `q` enabled through `model.action_enabled`. `a` reuses `core.parse_action_words` and `system_action.run_action`. A dev action cancels the log follower; `l` resumes it.
- **Brick 3, lb-cli and docs.** `.lunabee/actions.json` (doctor, run android, devices, logs android, stop android, actions android). Root `CLAUDE.md` gains a *Dev CLI* block, and its *Dev action deeplink* paragraph points to `./os6 action`. `docs/features/dev-actions.md` *Driving it* rewritten around `./os6 action`. Root `.gitignore` += `.lunabee/.run/`.
- **Autofix** (validation): every dashboard worker has `exit_on_error=False` and catches `Exception`. Only an `Os6Error` message reaches the pane; any other exception shows its class name, so a traceback with locals (the URI may carry a password) is never printed. The busy flag is set on the main thread before a worker starts. A repeated poll error is written once. The invalid param error names only the param, never its value.
- **Proof.** pytest 105 passed, `ruff check` and `ruff format --check` clean, `./gradlew :app:assembleDevBetaDebug`, `allTests`, `detekt` green.
- **Notes.**
  - `allTests` first failed on stale KSP outputs (`Unresolved reference 'BinReducerFactory'` in `:app:compileStoreBetaDebugKotlin`), with no Kotlin change. `./gradlew :app:kspStoreBetaDebugKotlin --rerun --no-build-cache` (and `kspStoreProdDebugKotlin`) fixed it.
  - Runtime checks ran on berth-leased emulators behind a scratchpad `adb` shim that lists only `emulator-*`. Before the shim existed, one `./os6 android` picked up a physical phone and started Gradle. The process was killed before `:app:installDevBetaDebug`; the phone's state was not verified.

## Feedback

### Round 1 — 2026-11-06

- **Asked** (user): "address cubic review comments", the 9 P2 comments cubic posted on PR #610 after the rebase. Earlier the same day: "Add run iOS entry + log iOS" was triaged as new scope (iOS simulator subject, own ticket), not coded here.
- **Triage and route**, each claim checked against the code by the implementer, all 8 code claims confirmed:
  1. `doctor/system.py:65` (4490376231): `_output()` dropped the exit code, so `git` / `uv` passed on a failing `--version`. Defect, implementer. `git` and `uv` go through `core.tool_check`, which fails on a non-zero exit (`--version exited N`).
  2. Task file line 142 (4490376239): a physical phone's serial in a public repo. Defect, `inline` (task file, run report and PR body text only, no code). Replaced by "a physical phone".
  3. `system_run.py:45` (4490376270): a failing `force_stop` skipped the capture cleanup. Defect, implementer. `stop_capture()` moved to a `finally`.
  4. `doctor/core.py:33` (4490376288): `java -version` passed a runtime-only Java. Adjustment, implementer. The JDK row checks `javac -version` major 21. Spec and criterion 14 updated.
  5. `system_log.py:53` (4490376297): a fast or equal-size rewrite of the log was not detected. Defect, implementer. `start_capture` unlinks and recreates `android.log` (new inode). `follow_log` compares `st_dev`/`st_ino` at EOF and reopens from the top. Spec updated.
  6. and 8. `system_action.py:68` (4490376310), `core.py:221` (4490376331): a final line of another same-id run could be taken as this request's result. Defect, implementer. `extract_result` anchors on this request's `RECEIVED`, then the first `START` after it. Spec and `docs/features/dev-actions.md` updated. Known edge: a same-id request queued milliseconds earlier, whose `RECEIVED` falls inside the `-T` window, is still taken for this one.
  7. `tui/app.py:79` (4490376315): `s` left the dashboard idle while stopping. Defect, implementer. Stop runs through `_start_exclusive_work`; busy cleared in a `finally`.
  9. `core.py:130` (4490376346): `--device ,` widened to every device. Defect, implementer. Any empty token → `os6: empty --device value`, exit 1, nothing touched.
- **Changed**: `tools/cli/src/os6/android/{core,system_log,system_run}.py`, `tools/cli/src/os6/doctor/{core,system}.py`, `tools/cli/src/os6/tui/app.py`, tests `test_core.py`, `test_doctor_core.py`, `test_system_log.py`, `test_tui_app.py`. Docs: this file (spec, criterion 14), `docs/features/dev-actions.md` result rule (`inline`).
- **Warnings**: none new.
- **Review**: deferred to `/wa-validate`. The `inline` hunks (task file, `dev-actions.md`) were written by the main thread without a convention pass.
- **Verify**: see `## Verification`, feedback round 1.
- **Notes**: AVDs `emu_1` / `emu_2` don't exist on this Mac. The implementer leased two `Pixel_10_Pro` emulators through `berth` (`emulator-5554`, `emulator-5556`). The serial stays in older commits of the ticket branch and in the PR body's edit history; the squash merge keeps it out of `develop`.

## Verification

Agent runtime proof on berth-leased emulators (API 36), physical devices hidden:
- ✅ 1, 2 help, no install step, `uv not found: brew install uv`, help when no TTY / `OS6_NO_TUI`.
- ✅ 3 devices pane: two emulators listed in 0.25 s, a third claimed while open appears, a hidden one disappears in 1.8 s (a real emulator stop stood in by the shim hide-file).
- ✅ 4 `r` streams Gradle output, app in the foreground on the selected emulator only, then logcat follows. `r` twice runs Gradle once.
- ✅ 5 `s` force-stops, `q` quits, capture keeps running.
- ✅ 6 `l` on a launcher-started app follows logcat with no build; not running → `app not running on emulator-5556: press r to run it`.
- ✅ 7 `a` `list` shows the catalog and `OK action=list count=66`.
- ✅ 8–12 `android` (+ `--clear-app` lands on onboarding), `--device`, no-TTY error, pty numbered prompt, no device + AVD names, bad serial, `devices` output, `logs` follow / no log, `stop`.
- ✅ 13 `action --list`, `quick-signup` / `lock` / `unlock password=a` on two emulators with serial prefixes, unknown id exit 1, bad param name exit 1 before any device, no deeplink URI or password in logcat.
- ✅ 14 doctor 6 rows ✓, SDK ✗ with its fix and exit 1 when missing.
- ✅ 15–18 pytest, ruff, `lbcli.py validate` (`ok, 6 actions`) and `resolve run android --device emulator-5554` → `./os6 android --device emulator-5554` `safe`, `git status` clean, Gradle build + tests + detekt green.

Feedback round 1 (2026-11-06), agent runtime proof on two berth-leased `Pixel_10_Pro` emulators, `adb devices -l` checked emulator-only before every call:
- ✅ 12 `logs` running across a new `./os6 android`: `android.log` inode changed, the follower printed the new capture from the top (`beginning of main` twice). `./os6 stop` left no logcat process and no app process.
- ✅ 13 `action --list` catalog; unknown id → `FAILED action=nosuchaction unknown action`, exit 1; `unlock password=a` on both emulators with serial prefixes (`FAILED … no safe`, exit 1); device without the app named.
- ✅ 14 doctor 6 rows ✓ (`jdk 21  javac 21.0.12.1`); a fake failing `javac` first on `PATH` → `✗ jdk 21  javac -version exited 1 — brew install --cask temurin@21`.
- ✅ 9/10 `action --list --device ,` and `--device emulator-5554,` → `os6: empty --device value`, exit 1, nothing sent; `./os6 android --device ,` → exit 1 listing serials, nothing built.
- ✅ 5 dashboard `s` disables `run_app`, `show_logs`, `quit` until the stop finishes (Textual pilot test, not driven live).
- ✅ 15, 18 pytest 117 passed, `ruff check` + `ruff format --check` on `tools/cli` clean, `assembleDevBetaDebug`, `allTests`, `detekt` green.

## Review

### Validation (autopilot) — 2026-11-05

- Lenses: style ✓ · elegance ✓ · structure ✓ · correctness ✓ (one verifier, security sweep of the deeplink/password paths included).
- Round 1: 4 🟡 (password in a crash traceback with locals, busy-flag race allowing two Gradle runs, poll error flooding the pane, duplicated adb lookup), all fixed.
- Round 2: 1 🟡 (invalid param error repeating the value), fixed.
- Round 3: clean.

### Validation (attended) — 2026-11-06

- The user validated the feature with `/wa-validate`. No code changed since the autopilot review, so the verifier did not run again.
- Rebased onto `develop` (`179b29d64`, Kotlin 2.4.21) with no conflicts. After the rebase: pytest 105 passed, `ruff check` and `ruff format --check` clean, `./gradlew :app:assembleDevBetaDebug allTests detekt` green.
- The first Gradle runs in the fresh worktree failed for environment reasons only: `xcode-select` pointed at CommandLineTools (fixed for the run with `DEVELOPER_DIR=/Applications/Xcode-27.1.0.app/Contents/Developer`), and stale Room KSP output in `:oneSafe6_KMP:local-room` (fixed with `:oneSafe6_KMP:local-room:clean` and `--no-build-cache`).
- Feedback note "Add run iOS entry + log iOS" was triaged as new scope (iOS simulator subject) and goes to its own ticket.
- Verdict: clean, PR marked ready.

### Validation (attended, after feedback round 1) — 2026-11-06

- Lenses: style ✓ · elegance ✓ · structure ✓ · correctness ✓ over the cumulative ticket diff (`b67fdebcd^..HEAD`, `uv.lock` excluded), with the feedback round and the main-thread `inline` edits judged harder. detekt green on the whole project.
- Round 1: 5 🟡. `extract_result` took another client's `FAILED action=?` as this request's result (`core.py:228`, `:232`); `dev-actions.md:32` overclaimed which same-id runs never match; the task file `## Tests` line still said "last START wins"; `adb()` had no return type; `_is_status_line` re-split a line already split. All confirmed by the implementer and fixed.
- Round 2: 2 new 🟡 in the fix. A foreign `FAILED action=?` inside our run still reached the output (`core.py:233`); the `extract_result` docstring kept the overclaim. Both confirmed and fixed. Task file line 65 updated by the main thread (`inline`).
- Round 3: clean. Withdrawn: 0. Disputed: 0.
- Proof after autofix: pytest 119 passed, `ruff check` + `ruff format --check` on `tools/cli` clean. Runtime on two berth-leased emulators: `action --list` ends `OK action=list count=66`, an unknown id exits 1 with the `FAILED` line on both devices, `quick-signup --device emulator-5554` ends `OK action=quick-signup`.
- Autofix touched `tools/cli/src/os6/android/{core,system_adb}.py`, `tools/cli/tests/test_core.py`, `docs/features/dev-actions.md` after the user's last test.
