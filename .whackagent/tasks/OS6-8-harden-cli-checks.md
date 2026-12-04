---
issue: OS6-8
phase: validated
type: improvement
wiki:
note: Follow-up of OS6-6 (#610). Quick win, no interview.
created: 2026-11-06
---

## Context / Decisions

Source: cubic review comments left open at the OS6-6 merge (PR #610: 4490826888, 4490826911, 4490826922). Quick win, so the decisions below are the grill's defaults, not interview answers.

- **`ANDROID_SDK_ROOT`**: `system_adb.sdk_roots()` adds `$ANDROID_SDK_ROOT` as a candidate right after `$ANDROID_HOME`, before `oneSafe6_Android/local.properties`. Everything that uses `sdk_dir()` (adb, emulator, doctor) follows.
- **Doctor SDK platform**: the SDK row also checks that `<sdk>/platforms/android-<CompileSdk>` or `android-<CompileSdk>.0` exists (current SDKs name it `android-37.0`; a minor platform like `android-37.2` does not count). `CompileSdk` is read from `buildSrc/src/main/kotlin/AndroidConfig.kt` (`const val CompileSdk: Int = <n>`, the version source of truth), so the CLI keeps no second copy. Missing platform → `✗` with fix `sdkmanager "platforms;android-<n>"`. The parsing lives in `doctor/core.py` (pure, unit-tested), the file read in `doctor/system.py`.
- **Action id validation**: `./os6 action <id>` rejects an id not matching `[a-z0-9-]+` (the app-side pattern, `docs/features/dev-actions.md`) with an `os6: ` error and exit 1, before building the request or touching a device. The rejected id is never echoed raw. `list` stays valid.

## Acceptance criteria

1. With `ANDROID_HOME` unset and `ANDROID_SDK_ROOT` pointing to the SDK, `./os6 doctor` reports the SDK and adb rows `✓`, and `./os6 devices` finds adb in that SDK.
2. `./os6 doctor` shows the SDK row `✓` only when `platforms/android-37` or `platforms/android-37.0` (the current `CompileSdk`) exists in the SDK. With an SDK dir lacking it, the row is `✗` with `sdkmanager "platforms;android-37"` and exit is 1.
3. `./os6 action 'Bad$Id'` (or an id holding an escape character) exits 1 with an `os6: ` error before any device is touched, and the output never carries the raw id. `./os6 action --list` and valid ids work as before.
4. `uv run --project tools/cli pytest` passes with tests for the new parsing and validation; `ruff check tools/cli` and `ruff format --check tools/cli` are clean.

## Implementation

### Round 1 — 2026-11-06

- **One brick**, files under `tools/cli/`:
  - `src/os6/android/system_adb.py`: `sdk_roots()` is `$ANDROID_HOME`, `$ANDROID_SDK_ROOT`, `local.properties` `sdk.dir`, then `~/Library/Android/sdk`.
  - `src/os6/doctor/core.py`: pure `compile_sdk(text)` (parses `const val CompileSdk: Int = <n>`) and `sdk_check(...)`. `src/os6/doctor/system.py`: `_sdk()` reads `buildSrc/src/main/kotlin/AndroidConfig.kt` and lists `<sdk>/platforms`. Unreadable or unparsable AndroidConfig.kt → `✗` row, never a crash.
  - `src/os6/android/core.py`: action id must match `[a-z0-9-]+` (`list` included), else `os6: invalid action id: use [a-z0-9-]+`. Error messages on the `action` path no longer echo a raw user word: `only one action id expected`, `invalid param name: use [A-Za-z0-9]+`, `invalid choice`, `no device matches --device in state device` (the ready serials still follow).
  - Tests: `tests/test_core.py`, `tests/test_doctor_core.py`, `tests/test_tui_app.py`, new `tests/test_system_adb.py` (env ordering via monkeypatch).
- **Proof**: pytest 141 passed, `ruff check` + `ruff format --check` on `tools/cli` clean. Gradle build, `allTests`, detekt skipped: Python-only diff, no Kotlin touched.
- **Notes**:
  - The SDK names the compileSdk 37 platform `android-37.0` (plus a minor `android-37.2`), not `android-37`. `sdk_check` accepts `android-37` or `android-37.0`; criterion 2 updated.
  - A physical phone was connected during the run. `./os6 devices` listed it (read-only, nothing installed or fired). The other checks never reach adb.

## Review

### validation — 2026-11-06

- **Tools**: `./gradlew detekt` passed (exit 0). The diff is Python only, so detekt does not cover any changed file.
- **Verifier**, first pass: 3 findings, all 🟡 minor. All four lenses ran: style, elegance, structure, correctness.
  - [structure] `doctor/core.py`: `sdk_check` took an `sdk_fix` parameter, but its only caller always passed the same value. Fixed: `SDK_FIX` moved into `doctor/core.py` and the parameter was dropped.
  - [elegance] `android/core.py`: the `action_id != LIST_ACTION` guard never changed the result, because `list` already matches `[a-z0-9-]+`. Fixed: the guard was removed.
  - [elegance] `doctor/system.py`: `sorted(...)` built an order that nothing read. Fixed: it is now a plain list.
- **Security check** of the `action` path: clean. No error message echoes a raw user word. `action_id` is printed only after it passes validation. Param values only ever go into the percent-encoded URI.
- **Re-verify**: clean. The 3 findings were fixed, with no new findings, none withdrawn and none disputed.
- **Autofix proof**: pytest 141 passed, and `ruff check` and `ruff format --check` were clean. The runtime CLI checks for criteria 2 and 3 were re-run and passed. No adb command was run, and no device was touched.
- **Wiki**: `docs/features/dev-actions.md` now documents the CLI action id rule. The `./os6 doctor` line in `CLAUDE.md` now names the compileSdk platform check.
- **Code changed after the user's test**: `tools/cli/src/os6/doctor/core.py`, `tools/cli/src/os6/doctor/system.py` and `tools/cli/src/os6/android/core.py`. Behavior did not change: these were refactors only.

## Verification

Agent runtime proof, round 1 (2026-11-06):
- ✅ 1 `env -u ANDROID_HOME ANDROID_SDK_ROOT=~/Library/Android/sdk ./os6 doctor` → exit 0, `✓ android sdk …/Library/Android/sdk`; `./os6 devices` with the same env finds adb and lists the connected device.
- ✅ 2 `ANDROID_HOME=<tmp dir with an empty platforms/> ./os6 doctor` → exit 1, `✗ android sdk …: platform android-37 missing — sdkmanager "platforms;android-37"`.
- ✅ 3 `./os6 action 'Bad$Id'` and an id holding an escape char → exit 1, `os6: invalid action id: use [a-z0-9-]+`, no raw id under `cat -v`; a second word or param name with an escape char → generic message, exit 1. All rejected before any adb call.
- ✅ 4 pytest 141 passed, ruff clean.
- Not run: `./os6 action --list` on a device (only a physical phone was connected).

## Feedback
