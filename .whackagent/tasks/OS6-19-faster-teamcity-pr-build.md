---
issue: OS6-19
phase: validated
type: refactor
wiki: [[android-tests]] (created by OS6-17: add the GMD and CI part)
note: Sprint speed-up-android-connected-tests (root OS6-16). Blocked by OS6-17 and OS6-18 (the device suite must be down to the ~34 device-only tests before targets are measured). Work spans two repos: oneSafe6 (Gradle) and LunabeeStudio/TeamCity_Config (Kotlin DSL).
created: 2026-11-10
---

## Context / Decisions

**Spec** — split of OS6-16 (Speed up Android connected tests), grill of 2026-11-10; this card grilled the same day.

### Baseline

TeamCity PR job `LunabeeStudio_Android_OneSafe_PullRequest`, last 200 runs, 25 Sep → 10 Nov 2026:

- Run time: median 27.5 min, p90 42.6 min.
- Queue wait: median 13 min, p90 above 2 h.

Run 53106 (27m50):

| Step | Time |
|---|---|
| Init | 53 s |
| Build (`assembleStoreProdrelease`) | 5m15 |
| Lint | 1m17 |
| Tests | 2m07 |
| Connected tests | 16m55 |

After OS6-17 and OS6-18, the tests left on the device are 34, and they took 22 s of device time in run 53106.

### Where CI lives

- The build steps are TeamCity Kotlin DSL in `git@github.com:LunabeeStudio/TeamCity_Config.git` (`.teamcity/`).
- The shared template `Android/buildTypes/PullRequest.kt` is used by every Lunabee Android project.
- oneSafe's job is `Android_OneSafe/buildTypes/Android_OneSafe_PullRequest.kt`, and the project params are in `Android_OneSafe/Project.kt`.
- Every change in this card goes only in oneSafe's own files: param overrides, `disableSettings(...)`, or oneSafe-only steps. The shared template is not edited.

### Decisions

- **Concurrency:** remove oneSafe's `maxRunningBuilds = 1` override (set in commit 5e791d8, 2026-10-19), so the template's 2 applies. Two oneSafe PR builds can run at once, and the template still leaves 1 agent to the other projects.
- **Build step:** stays a separate step. oneSafe sets `GRADLE_ASSEMBLE_TASK = :app:assembleStoreProdDebug` instead of `assembleStoreProdrelease`.
  - No R8 or minify on PRs; the Release job keeps them.
  - The `StoreProdDebug` APK is the one the managed-device step installs, so it is built once.
  - Danger's `warnings.log` tee is unchanged.
- **Lint and Tests:** stay separate steps, as they are, IDEA coverage included. The user wants to see per-step durations.
  - If the Tests step goes over 5 min, coverage is the first suspect. Report it; do not remove it silently.
- **Gradle Managed Devices (GMD)** replace the template's emulator steps for oneSafe:
  - Device `pixel6Api36`: Pixel 6, `apiLevel = 36` (targetSdk), `systemImageSource = "aosp-atd"`. If no arm64 ATD image exists for API 36 on the Mac Studio agents, fall back to `"aosp"` and note it.
  - 2 shards: `-Pandroid.experimental.androidTest.numManagedDeviceShards=2`.
  - GMD boots from the snapshot its `pixel6Api36Setup` task creates. That replaces the planned `-wipe-data` → snapshot change; the template's `Start emulator` step is not edited.
  - One shared AVD and snapshot per Mac (default Android user home). Concurrent builds run read-only instances of it. This needs proof: 2 oneSafe builds at the same time on the same Mac, both green.
  - Fallbacks, oneSafe build type only:
    - if instances clash, use a per-agent `env.ANDROID_USER_HOME` and record why;
    - if the first setup races, pre-create the AVD once per Mac (`./gradlew pixel6Api36Setup`).
- **GMD in the repo:**
  - A shared helper in `buildSrc` (e.g. `ManagedDevices.kt`, `setupManagedDevices()`), applied by the `android-library` convention and `:app`.
  - A new root aggregate `allManagedDeviceTests`, next to `allConnectedTests`, with the same per-module variant choice. It covers only modules that still have device tests.
  - `allConnectedTests` stays for devs running on their own emulator.
  - CLAUDE.md (root *Commonly used commands* and the Android testing section) documents the new task.
- **CI target:** oneSafe sets `env.GRADLE_CONNECTED_TEST_TARGET = allManagedDeviceTests -Pandroid.experimental.androidTest.numManagedDeviceShards=2`.
  - The existing `Connected tests` step (`RUNNER_16`) runs it.
  - `-Pstudio.lunabee.onesafe.instrumentedTestProcess='true'` is kept if the device tests still need it.
- **Template steps disabled for oneSafe:**
  - `Start emulator` (`RUNNER_11`), `Wait for emulator` (`RUNNER_17`), `Prepare emulator` (`RUNNER_56`), `Dump logcat` (`RUNNER_57`), `Fetch screenshots` (`RUNNER_22`), `ADB Screenshot`, `Kill emulator` (`RUNNER_14`).
  - The oneSafe-only `Install dummy oneSafe 5` step (`RUNNER_62`) is deleted. After OS6-17 and OS6-18, no device test needs the `mockos5` APK: `EmptyHomeNavigationTest`, the only test that saw its Migrate page, runs on Robolectric.
- **Animations** are off on the managed device through `testOptions.animationsDisabled` (`:app` already sets it). Add it where a remaining device-test module lacks it.
- **Reports:**
  - oneSafe adds an `xmlReport` (Google Test) rule for `**/build/outputs/androidTest-results/managedDevice/**/TEST-*.xml`.
  - The artifact rules pick up GMD results and logcat from `**/build/outputs/androidTest-results/managedDevice/**`.
- **Sharding is kept** even though the device suite is ~22 s (decided against the YAGNI warning). Each shard must still report its tests, and no test may be lost between shards.

### Rollout

1. **TeamCity_Config PR 1:** a temporary manual job "Pull Request (GMD)" in `Android_OneSafe`.
   - It copies the PR job with every change above.
   - It has no VCS trigger and no commit status publisher, so it does not post statuses on PRs.
   - It is used to prove the targets on the sprint branch, which carries OS6-17, OS6-18 and this card.
2. **oneSafe6 PR (this card):** the Gradle part (GMD helper, `allManagedDeviceTests`, docs). Its body links both TeamCity_Config PRs.
3. **TeamCity_Config PR 2**, merged right after the sprint lands on `develop`:
   - it moves the settings into the real `Pull Request` job (concurrency 2, Build = StoreProdDebug, GMD target, disabled steps, mockos5 step removed, report rules);
   - it deletes the temporary job.
4. Each TeamCity_Config PR is opened as a draft and confirmed before merge. It is outward-facing and shared with every Lunabee project.

## Acceptance criteria

- [x] `./gradlew allManagedDeviceTests -Pandroid.experimental.androidTest.numManagedDeviceShards=2` passes locally on a Mac. It runs exactly the device-only tests (about 34) across 2 shards, and none is missing or run twice.
- [x] `./gradlew allConnectedTests` still passes on a plain connected emulator.
- [x] `./gradlew allTests`, `./gradlew :app:assembleDevBetaDebug` and `./gradlew detekt` are green.
- [ ] Every TeamCity_Config change touches only `Android_OneSafe/**`. `Android/buildTypes/PullRequest.kt` and the other projects are unchanged. The TeamCity settings validate.
- [ ] A "Pull Request (GMD)" run on the sprint branch shows:
  - the whole build in 15 min or less (baseline median 27.5 min);
  - `Connected tests` in 4 min or less (baseline 16m55);
  - `Tests` in 5 min or less (baseline 2m07);
  - `Build` with no `assembleStoreProdRelease` or R8 task.
- [ ] That run's Tests tab lists the managed-device tests, and its artifacts hold their results and logcat.
- [ ] Two "Pull Request (GMD)" runs started at the same time on agents of the same Mac both pass. The fallback used, if any, is recorded under `## Implementation`.
- [ ] After TeamCity_Config PR 2, the oneSafe `Pull Request` job:
  - can run 2 builds at once;
  - has no `Install dummy oneSafe 5` step and no classic emulator steps;
  - has its first PR run green.

  The temporary job is gone.
- [x] CLAUDE.md documents `allManagedDeviceTests` next to `allConnectedTests`.

## Implementation

Gradle part only. The TeamCity_Config PRs and the CI timing criteria stay with the user.

- **Brick 1, GMD helper**: `buildSrc/src/main/kotlin/ManagedDevices.kt`.
  - `ManagedDevices.Pixel6Api36` holds the device name.
  - `TestOptions.setupManagedDevices()` sets `animationsDisabled = true` and declares `pixel6Api36` (device "Pixel 6", `apiLevel = 36`, `systemImageSource = "aosp-atd"`).
  - It is a `TestOptions` extension: the `testOptions { }` and `managedDevices { }` DSL lambdas do not resolve in a buildSrc `.kt` file.
  - Applied by the `android-library` convention and by `:app`. The `animationsDisabled = true` line in `:app` moved into the helper.
- **Brick 2, `allManagedDeviceTests`**: in the root `build.gradle.kts`, `androidTestTaskPaths` takes the task prefix. `allConnectedTests` uses `connected`, and `allManagedDeviceTests` uses `pixel6Api36`. Same modules and variants: only modules with files under `src/androidTest*`.
- **Brick 3, docs**: `CLAUDE.md`, `oneSafe6_Android/CLAUDE.md` and `docs/features/android-tests.md`. They warn against `pixel6Api36Check` and `allDevicesCheck`, which run every variant.
- **Proof**:
  - `allManagedDeviceTests --dry-run` lists 6 tasks: `:app` StoreProdDebug, `:bubbles-crypto-android`, `:crypto-android` Jce and Tink, `:import-export-android` StoreDebug, `:local-android`.
  - The `aosp_atd` arm64-v8a API 36 image downloaded on its own. No fallback to `aosp` was needed.
  - `allManagedDeviceTests -Pandroid.experimental.androidTest.numManagedDeviceShards=2 -Pstudio.lunabee.onesafe.instrumentedTestProcess=true` is green in 4m59 (image download and AVD creation included, loaded machine).
    - Tests ran on `pixel6Api36_0` and `pixel6Api36_1`.
    - 34 distinct tests, 37 runs, because `EncryptedDatastoreTest` runs once per crypto flavor.
    - None is missing and none ran twice in a task, checked against the `@Test` count of each source set.
  - `allConnectedTests -Pstudio.lunabee.onesafe.instrumentedTestProcess=true` is green on a berth emulator (Pixel_10_Pro, Android 17), in 2m04.
  - `./gradlew allTests :app:assembleDevBetaDebug detekt` is green in 9m37.
- **Not tested here, TeamCity side**: two concurrent builds on one Mac, and `leaveApksInstalledAfterRun=true` with GMD.

## Review

### validation (autopilot), 2026-11-12

- Verifier pass 1. Lenses: style ✓ · elegance ✓ · structure ✓ · correctness ✓. It found 2 minor findings, and the PM fixed both:
  - The `setupManagedDevices()` KDoc and the wiki implied that animations are off only on the managed device. They now say the setting covers every instrumented run of the module, connected devices included.
  - In `:app`, `setupManagedDevices()` now runs inside the `testOptions { }` block instead of just above it.
- The verifier checked the AGP 9.5.1 DSL: `apiLevel` is stable (`sdkVersion` is still incubating), `maybeCreate` works on `localDevices`, and `aosp-atd` is a valid image source.
- `allConnectedTests` and `allManagedDeviceTests --dry-run` list the same 6 module and variant pairs, before and after the fix. detekt is green.
- Verdict: clean. The TeamCity criteria were out of scope and stay with the user.

## Verification

## Feedback

### Round 1 — 2026-11-16

- Asked (sprint PR #656 review): "ManagedDevices.kt fallback comment: real. AGP never falls back on its own [...] Comment misleads." Also "Double blank line after license header: wrong."
- Triage: fallback comment → defect, `inline`. Double blank line → invalid (one blank line at `ManagedDevices.kt:16`), no change.
- Changed: `buildSrc/src/main/kotlin/ManagedDevices.kt:32` comment now says why ATD and that the switch to `aosp` is manual (`inline`, comment only).
- Landed on the sprint branch: the ticket branch is already merged. Phase stays `validated` (user's call); the sprint PR review covers the hunk.
- Build: `:app:assembleDevBetaDebug` + `detekt` re-run. Tests not re-run: comment only.
- Review: deferred to sprint PR #656. Verify: not run, comment only, no runtime change.
