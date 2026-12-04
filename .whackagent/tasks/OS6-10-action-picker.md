---
issue: OS6-10
phase: validated
type: feature
wiki: [dev-actions]
note: Follow-up of OS6-6 (dev CLI) and OS6-8 (#613). Dashboard only; the `./os6 action` command is unchanged.
created: 2026-11-06
---

## Context / Decisions

Source: Plane card OS6-10, from the user's request of 2026-11-06: "cant we have an interactive list for actions like quick signup". In the user's words: "os6 dashboard: pick dev actions from a filterable list (catalog from action list, prompt for required params, masked password params)". Grilled unattended by autopilot; every answer below is an `(autopilot assumption)` unless marked otherwise.

### Why

- Today the dashboard `a` key opens a free-text line (`<id> [key=value …]`), so the user has to know the action ids and their params by heart. The app already publishes a machine-readable catalog through the `list` dev action (`docs/features/dev-actions.md`, *Protocol*):
  - `action=<id> doc=<text>` once per action, sorted by id;
  - `action=<id> param=<name> required|optional doc=<text>` once per param, right after its action;
  - `OK action=list count=N` as the final line.
- The doc text may hold spaces and `=`. It is everything after the first `doc=` of the line.

### Decisions

- **Dashboard only** (autopilot assumption, YAGNI, as the card suggests). `./os6 action` keeps its current behaviour: an id is still required, and no terminal picker is added. Scripts and agents already know the ids.
- **The picker replaces the free-text line** (autopilot assumption). The filter field of the picker covers the same need (type a few letters, press Enter), so the `<id> [key=value …]` input line goes away. `./os6 action <id> k=v` stays available from the shell.
- **Secret params are found by name** (autopilot assumption). A param whose name contains `password` (case-insensitive) is secret. No app or Kotlin change: today the only such param is `unlock password=`, and the catalog format stays as is. If a future action adds a secret with another name, the catalog gets a flag then.
- **The catalog is cached per device for the dashboard session** (autopilot assumption). The first `a` on a device fetches the catalog with the `list` action, through the same path as any action (`system_action`, deeplink over stdin, logcat result). Later `a` presses on that device reuse it, so the picker opens at once and the app is not relaunched each time. A run (`r`) on that device drops its cached catalog, because a new build may add or remove actions. Each device has its own cache entry, keyed by serial. Nothing is written to disk.
- **Fetch failure** (app not installed, no result before the timeout, a `FAILED` line) → the output pane shows the `os6: …` error, no picker opens, nothing is cached, and the keys are enabled again.
- **Picker screen**: a modal screen over the dashboard with a filter `Input` on top and an `OptionList` below. Each row shows the action id and its doc. The filter keeps actions whose id or doc contains the typed text, case-insensitive, in catalog order. Up and Down move in the list while the filter keeps focus. After each keystroke the highlight goes to the action whose id equals the filter text, else to the first action whose id contains it, else to the first row: a doc match must never be picked over an id match, since some actions are destructive (`lock` must not land on `delete-safe`, whose doc says "Lock and delete…"). (validation round 1) Enter picks the highlighted action; Escape closes the picker and runs nothing. An empty filter result shows `no matching action`.
- **Param form**: picking an action with no params runs it at once. Picking an action with params opens a second modal with one `Input` per param, in catalog order. Each field is labelled with the param name, `required` or `optional`, and its doc. Secret params use a masked `Input` (`password=True`). Enter in the last field, or a `Run` button, submits; Escape cancels and runs nothing.
  - An empty optional field is not sent.
  - An empty required field blocks the submit: the form shows `<name> is required` and nothing is fired.
  - A param value is sent as typed (spaces included); `core.action_uri` already percent-encodes it.
- **Secrets never shown**: the run goes through `system_action.run_action` on the selected device only, as today. The request echo (`<serial> -> <id>`, as today) never holds a param value. A secret value never reaches the output pane: no app error echoes `unlock password=`. A non-secret value can: the app's `FAILED` line for an invalid value quotes it (`invalid delaySeconds: expected an integer, got x`), and the dashboard forwards that line as is. (feedback round 1) Field values are dropped when the form closes. The app side already masks args in its logs (`DevActionRequest.toString`).
- **Where the code lives** (RunMotion split from OS6-6):
  - `src/os6/android/core.py`: pure catalog parsing. A `CatalogAction` (id, doc, params) and a `CatalogParam` (name, required, doc, plus a `secret` property from the name rule), and a `parse_catalog(lines)` that ignores any line it does not recognise (the `OK` line included).
  - `src/os6/android/system_action.py`: `fetch_catalog(serial, timeout, warn)` runs `list` on one device and returns the parsed catalog, or raises `Os6Error` with the failure. It reuses the fire and await steps of `run_action` rather than copying them.
  - `src/os6/tui/model.py`: the pure filter function, and the request built from the form values (empty optionals dropped, missing required names reported).
  - `src/os6/tui/action_picker.py` (new): the two modal screens. `src/os6/tui/app.py` wires `a` to fetch-or-reuse, then the picker, then the form, then `run_dev_action`, and owns the per-serial cache.
- **Busy state**: fetching the catalog is exclusive work, like a run, so `r`, `l`, `s`, `a` and `q` are disabled until the fetch ends. While the picker or the form is open, the dashboard keys do not fire.

### Tests

- pytest on `core.parse_catalog`: actions with and without params, doc text holding spaces and `=`, required and optional, the `OK` line and unknown lines ignored, an empty result. On the secret rule: `password`, `newPassword`, `PASSWORD` are secret; `safeId` and `name` are not.
- pytest on the `model` filter (id match, doc match, case-insensitive, empty filter keeps all, no match) and on the form request (empty optional dropped, missing required named, order kept).
- Textual pilot tests, with the catalog fetch monkeypatched: `a` opens the picker with every action; typing filters it; Escape runs nothing; Enter on an action without params runs it on the selected device; a param form has a masked field for `password`; an empty required field blocks the submit; the password value never appears in the output pane; a second `a` does not fetch again, and after `r` it does; a fetch failure writes the error and opens no picker.
- `ruff check` and `ruff format --check` clean.

## Acceptance criteria

1. Dashboard, a device with the dev app installed selected: `a` writes one `os6: fetching action catalog from <serial>` line, then opens a picker listing every catalog action with its doc (66 today). The catalog lines are not dumped into the output pane.
2. Typing `sign` in the picker filter narrows the list to the actions whose id or doc contains `sign` (case-insensitive), `quick-signup` among them. Escape closes the picker and fires nothing on the device.
3. Picking `quick-signup` (no params) runs it at once on the selected device only, and the output pane ends with `OK action=quick-signup`.
4. Picking `unlock` opens a form with one `password` field labelled `optional` and its doc, and the typed characters are masked. Submitting it empty runs `unlock` with no param; submitting a value runs `unlock password=<value>`.
5. Picking `switch-safe` and submitting with `safeId` empty shows `safeId is required` in the form, and nothing is fired on the device.
6. After `unlock` with a typed password, that password appears nowhere in the output pane, in `tools/cli/.run/android.log`, or in the device logcat.
7. A second `a` on the same device opens the picker with no new fetch line. After `r` on that device, the next `a` fetches again. Another device fetches its own catalog.
8. With a device that lacks the dev app, `a` writes the `os6:` error to the output pane, opens no picker, and the dashboard keys work again.
9. `./os6 action --list`, `./os6 action <id> [k=v …]` and `./os6 --help` behave as before.
10. `docs/features/dev-actions.md` describes the dashboard picker instead of the free-text line.
11. `uv run --project tools/cli pytest`, `ruff check` and `ruff format --check` pass. `./gradlew :app:assembleDevBetaDebug`, `./gradlew allTests` and `./gradlew detekt` stay green (no Kotlin change expected).

## Implementation

### Round 1 — 2026-11-06 (autopilot)

- **Brick 1, catalog, fetch, filter and form request.**
  - `tools/cli/src/os6/android/core.py`: `CatalogParam` (`secret` property: the name contains `password`, case-insensitive), `CatalogAction`, and `parse_catalog(lines)`. Unrecognised lines are ignored, and so is a param line that does not follow its own action.
  - `tools/cli/src/os6/android/system_action.py`: `fetch_catalog(serial, timeout, warn)` runs `list` through the same `_fire` / `_await_result` steps as `run_action`. On failure it raises `Os6Error` with the last notice (`<serial>: … is not installed`, `no DevAction result for list within Ns`, or `<serial>: <FAILED line>`). It does not forward the `<serial> -> list` notice.
  - `tools/cli/src/os6/tui/model.py`: `filter_actions(catalog, text)` and `build_request(action, values)`. `build_request` returns an `ActionRequest`, or `core.Refused("<name> is required")` naming the first missing required param.
- **Brick 2, picker and form.**
  - `tools/cli/src/os6/tui/action_picker.py` (new): the `ActionPicker` and `ParamForm` modal screens. Picker rows are `<id>  <doc>`, built as `rich.Text`, so a doc is never read as markup.
  - `tools/cli/src/os6/tui/app.py`: the free-text `#action-input` line is removed. `a` uses the per-serial `_catalogs` cache, or else writes `os6: fetching action catalog from <serial>` and runs the `fetch_action_catalog` worker. `r` drops that serial's cache entry. `check_action` disables the dashboard keys while a modal screen is open.
- **Tests.** `tests/test_core.py` (`TestParseCatalog`, `TestSecretParam`), `tests/test_tui_model.py` (`TestFilterActions`, `TestBuildRequest`), and `tests/test_tui_app.py`, where 13 pilot tests replace the 3 free-text-line tests.
- **Proof.**
  - pytest 173 passed. `ruff check` and `ruff format --check` are clean.
  - `./gradlew :app:assembleDevBetaDebug` and `./gradlew allTests` are green. No Kotlin changed.
- **Notes.**
  - `allTests` first failed on the four `iosSimulatorArm64Test` tasks (`Error while evaluating property 'device'`). The cause was environmental: the configuration cache, and a `DEVELOPER_DIR`, pointed at Xcode 27.1, which had been replaced by 27.2. With `--no-configuration-cache` and no `DEVELOPER_DIR` the tasks pass.
  - The stale Room KSP crash (`MainDatabase_Impl`) was fixed with `:oneSafe6_KMP:local-room:clean` and `--no-build-cache`.
- **Warnings**: 0 new. The `UrlMetadataApi.kt:70` deprecation and the redundant `-Xcontext-parameters` warning are both outside the diff.
- **Autofix** (validation):
  - The picker highlight now starts on `model.initial_highlight(shown, text)`: the exact id, else the first id match, else row 0. Before, row 0 was always highlighted, so `lock` + Enter ran `delete-safe`.
  - The fetch stays exclusive work and stops the log follow. A `--pid` logcat capture would otherwise stream the `list` output into the pane.
  - One stale test was renamed, and the pilot test waits are bounded.
- **Wiki**: `docs/features/dev-actions.md` *Driving it*: the dashboard bullet now describes the picker (cache, filter and highlight rule, form, secret rule). Written by the main thread and reviewed by the verifier in round 2.

### Validation autofix — 2026-11-09

- `tools/cli/src/os6/tui/app.py`: `check_action` now blocks only the dashboard actions (`model.DASHBOARD_ACTIONS`, the `Action` values) while a modal screen is open. Before, it blocked every app action, so Tab and Shift+Tab (`focus_next`, `focus_previous`) and the command palette did nothing in the picker and the form.
- `tools/cli/src/os6/android/system_action.py`: on a `FAILED` result, `fetch_catalog` forwards every collected notice; only a timeout keeps the last notice back to raise it. The request echo is built once, by `core.request_echo(serial, action_id)`, for both `_fire` and the `fetch_catalog` filter.
- Tests: `test_tab_moves_focus_between_form_fields_and_run` in `tests/test_tui_app.py`, and `tests/test_system_action.py` (new, 4 tests on the `fetch_catalog` branches).
- Warnings: 0 new.

## Review

### Validation (autopilot) — 2026-11-06

- Tools: `./gradlew detekt` green. `allTests` green once the stale configuration cache was bypassed (see `## Implementation`).
- Lenses: style ✓ · elegance ✓ · structure ✓ · correctness ✓ (one verifier; checked secrets, cache, busy state, worker threads and modal key gating).
- Round 1 found 1 🔴, 1 🟠 and 2 🟡:
  - 🔴 `action_picker.py:81`: Enter could run an earlier doc match. `lock` ran `delete-safe`. Fixed.
  - 🟠 `dev-actions.md` still described the free-text line. Fixed by the wiki sync.
  - 🟡 `app.py:97`: the fetch stopped the log follow. Later withdrawn by the verifier: stopping the follow is what keeps the catalog out of the pane.
  - 🟡 A stale `cancel_input` test. Fixed.
- Round 2 found 1 🟠. `app.py:97`: the round-1 change let the follow stream the catalog into the pane, which broke criterion 1. Fixed: reverted to exclusive work, and a pilot test now pins it.
- Round 3 found 2 🟡 in that pilot test: an unbounded wait on private state, and a dead monkeypatch. Fixed.
- Final check: clean. Withdrawn: 1 (round-1 🟡 `app.py:97`). Disputed: 0.
- Proof after autofix: pytest 181 passed, and `ruff check` and `ruff format --check` are clean. The runtime re-drive on a leased emulator showed:
  - `lock` highlights and runs `lock`, with no `delete-safe` received, and the safe is still present.
  - `unlock` highlights `unlock`.
  - With `l` following, the first `a` streams no catalog lines.

### Validation — 2026-11-09

- Scope: the whole ticket range (`aff2bed7f^..HEAD`) plus the working tree. The feedback round 1 hunks, written inline, were flagged for a harder look; the verifier found nothing in them.
- Tools: `./gradlew detekt` green. No open build warnings.
- Lenses: style ✓ · elegance ✓ · structure ✓ · correctness ✓.
- Round 1 found 1 🟠 and 2 🟡, all confirmed by the implementer and fixed:
  - 🟠 `app.py:67`: `check_action` blocked Tab and Shift+Tab in the modals, so `Run` could not be reached by keyboard. Fixed.
  - 🟡 `system_action.py:58`: a `FAILED` result dropped the last notice. Fixed.
  - 🟡 `system_action.py:46`: the request echo format was copied to filter it. Fixed.
- Round 2 found 1 🟡: `tests/test_system_action.py:14`, the `_await_result` double hid a side effect in a lambda, and its timeout case did not end on the real timeout line. Fixed.
- Round 3: clean. Withdrawn: 0. Disputed: 0.

## Verification

Agent runtime proof, round 1 (2026-11-06). The real `DashboardApp` ran through a Textual pilot with the real adb path, because no pty or tmux was available. It ran on two `berth`-leased emulators. A scratchpad adb shim listed only those two emulators, so the attached physical phone was never targeted.
- ✅ 1 `a` writes one `os6: fetching action catalog from emulator-5554` line, then the picker shows 66 actions with their docs. No catalog lines go to the pane.
- ✅ 2 Filter `sign` → `quick-signup`, `setup-benchmark`. Escape fires nothing: the `RECEIVED` count in logcat stays the same.
- ✅ 3 `quick-signup` runs on the selected emulator only, and the pane ends with `OK action=quick-signup`.
- ✅ 4 The `unlock` form shows `password (optional) Master password (default a)` in a masked field. An empty submit fires `unlock`, and so does a typed value. That the value is sent as `password=<value>` is proved by a pilot test, not on the device.
- ✅ 5 `switch-safe` with an empty `safeId` shows `safeId is required`, and nothing is fired.
- ✅ 6 The typed password is absent from the pane, from `tools/cli/.run/android.log`, and from the full device logcat.
- ✅ 7 A second `a` does not fetch again. After `r`, `a` fetches again. The second emulator fetches its own catalog.
- ✅ 8 Device without the app → `os6: emulator-5556: studio.lunabee.onesafe.dev is not installed`. No picker opens, and the keys are enabled again.
- ✅ 9 `./os6 action --list --device emulator-5554` → `OK action=list count=66`. `./os6 --help` is unchanged.
- ✅ 10 `docs/features/dev-actions.md` describes the picker (wiki sync, reviewed).
- ✅ 11 pytest, ruff, `assembleDevBetaDebug` and `allTests` are green; detekt is reported under `## Review`.

After the validation autofix (2026-11-06), on one berth-leased emulator behind the same adb shim:
- ✅ 2 Filter `lock` highlights `lock`, and Enter runs `lock` (`RECEIVED action=lock`, no `delete-safe`). The safe is still there afterwards (`list-items` → `OK`). Filter `unlock` highlights `unlock`.
- ✅ 1 With `l` following a running app, the first `a` adds only the fetch line: no `action=… doc=` or `param=` lines. The picker then opens.
- ✅ 11 pytest 181 passed, and `ruff check` and `ruff format --check` are clean. The changes were Python only, so Gradle was not re-run.

Round 2 (feedback round 1, 2026-11-07): no runtime re-drive. The round changed one pytest double and the task file only; no code the app or the dashboard runs changed, so the round-1 runtime proof still holds.

Validation autofix (2026-11-09), real `DashboardApp` through a Textual pilot with the real adb path, on berth-leased emulator-5554 only (the existing dev APK from the main checkout, installed with `adb install -r`, no data wiped):
- ✅ 1 `a` fetches the catalog and opens the picker. The pane holds only the fetch line, with no `emulator-5554 -> list` echo.
- ✅ `r`, `l`, `s`, `a`, `q` fire nothing while the picker or the form is open.
- ✅ 5 With `auto-backup-error`, an empty required `source` shows `source is required`. Tab and Shift+Tab then move focus between the field and `Run`.
- Not driven on the device: a two-field form, which is covered by `test_tab_moves_focus_between_form_fields_and_run`.
- ✅ 11 pytest 186 passed, and `ruff check` and `ruff format --check` are clean. Only Python files changed, so Gradle was not re-run; detekt is green.

## Feedback

### Round 1 — 2026-11-07

- **Asked**: "cubic PR review", the two cubic-dev-ai comments on PR #615.
  1. `tools/cli/tests/test_tui_app.py:182`: "Setting `release` makes this mock return `True`, so the `follow_log` worker tries to iterate a boolean and raises `TypeError`. Return an iterator after the wait."
  2. `.whackagent/tasks/OS6-10-action-picker.md:34`: "This guarantee is too broad: invalid `lock.delaySeconds` is included in the app's `FAILED` message and forwarded to the output pane."
- **Triage**:
  1. Defect, confirmed. `release.wait(5)` returns `True` once the event is set, so `or iter(())` never runs and the follow worker iterates a bool.
  2. Adjustment, confirmed. `DevActionArgs.int` (and `boolean`, `enum`, `uuid`) throws `invalid <name>: …, got <value>`, and the dashboard forwards that `FAILED` line. Secret values are not affected: `unlock` reads `password` with `args.string`, which never throws with the value. The wiki (`dev-actions.md`) already scopes the promise to secret params.
- **Changed** (both `inline`, written by the main thread, no convention pass: the verifier should judge these hunks harder):
  - `test_tui_app.py`: the `follow_log` double is a local function that waits, then returns `iter(())`.
  - `## Context / Decisions`, *Secrets never shown*: the promise is narrowed to secret values; non-secret values may appear in a forwarded `FAILED` line. The acceptance criteria are unchanged: criterion 6 already names the password only.
- **Proof**: pytest 181 passed; `ruff check` and `ruff format --check` clean. Gradle build, `allTests` and detekt were not re-run: no Kotlin or Gradle file changed.
- **Warnings**: none new.
- **Review**: deferred to `/wa-validate`.
- **Verify**: not re-driven, see `## Verification`.
- **Rule captured**: none.
