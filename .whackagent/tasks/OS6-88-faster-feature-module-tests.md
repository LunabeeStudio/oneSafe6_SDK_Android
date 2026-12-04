---
issue: OS6-88
phase: validated
type: refactor
wiki: [[android-tests]]
note: Unattended grill (autopilot, 2026-11-19). Sibling cards OS6-86, OS6-87, OS6-89 run in parallel on other modules.
created: 2026-11-19
---

## Context / Decisions

Source: TeamCity PR build 54048 (`pull/718`, develop_synchro synced with develop), Tests tab sorted by duration.

Tests over 3 s on CI:

`:app:common-ui`:

  - `AppBetaVersionChipTest.show_bottomSheet_test`: 26.5 s

`:app:core-ui`:

  - `OSImageSpecTest.uri_test`: 18.9 s
  - `OSImageTest.osimage_uri_error_test`: 7.6 s
  - `OSImageSpecTest.saver_test`: 4.7 s

`:app:help`:

  - `CipherKeyPromptNavigationTest.navigate_out_and_back_twice_test`: 19.4 s

`:ime-android`:

  - `ImeContactScreenTest.test_empty_select_contact_screen`: 26.9 s

`:app:migration`:

  - `MigrationFromV3ToV4Test.deletes_backup_notification_channel_test`: 23.3 s
  - `AndroidMultiSafeMigrationProviderTest.no_crypto_test`: 7.1 s

`:import-export-android`:

  - `BackupExportEngineTest.backup_export_engine_empty_test`: 10.8 s
  - `AutoBackupSettingsScreenTest.show_dialog_test`: 4.5 s
  - `CloudBackupWorkerTest.retry_test`: 4.2 s
  - `CloudBackupWorkerTest.error_notification_test`: 3.6 s

What the CI data shows:

- `:app:common-ui` has one test class with one test (`AppBetaVersionChipTest`, 26.5 s): the time is the Robolectric and compose boot of the module's only JVM, not the test. `:app:core-ui`, `:app:help` and `:ime-android` look the same: the first test of the module pays the boot, the next ones take 0.1 s to 1 s.
- `MigrationFromV3ToV4Test` uses `@Config(sdk = [S_V2])` (23.3 s). An SDK other than 36 makes Robolectric load and instrument another android-all jar.
- `BackupExportEngineTest.backup_export_engine_empty_test` (10.8 s), `CloudBackupWorkerTest` and `AutoBackupSettingsScreenTest.show_dialog_test` may hold real work or waits on top of the boot.
- These module test tasks start early in the Tests step and run beside the long `:oneSafe6_server` and `:app` tasks, so on CI they run on a busy machine.

Decisions:

- Scope: the tests listed above, in `:app:common-ui`, `:app:core-ui`, `:app:help`, `:ime-android`, `:app:migration` and `:import-export-android` only. (autopilot assumption)
- `MigrationFromV3ToV4Test` keeps testing the Android 12L behavior it tests today. If what it checks (the backup notification channel is deleted) does not depend on SDK 32, it runs on the module default SDK. Otherwise it keeps SDK 32 and `## Implementation` says why. (autopilot assumption)
- A module whose only cost is the boot of its single JVM is recorded as such. Merging test classes across modules or moving tests between modules is out of scope: module test sources stay separate (see the `android-tests` wiki page). (autopilot assumption)

### Shared decisions (all four "Faster … tests" cards: OS6-86, OS6-87, OS6-88, OS6-89)

- Goal: every test of this card's list runs in under 3 s on CI. Rewrite or restructure a test when it helps, but never delete a test and never weaken what it asserts. A test that is rewritten must still cover the same behavior. (autopilot assumption)
- Fix the cause, in this order (autopilot assumption):
  1. Remove what is slow in the test itself: a `@Config(sdk = [...])` other than the module's default SDK 36 (Robolectric boots and instruments a second android-all jar for it), real waits or timeouts, big data, expensive crypto parameters, setup that is rebuilt for every test when it could be built once.
  2. Drop Robolectric or Hilt from a test that does not need the Android runtime, so it runs as a plain JVM test.
  3. Tune the module's own test task (for example `maxParallelForks`) when each fork boots Robolectric for only one or two classes.
- Moving work to a `@BeforeClass` or a class rule only to hide it from the per-test duration is not a fix, because the module wall time stays the same.
- When the remaining time over 3 s is the one-off Robolectric (or lint, or Ktor) boot paid by the first test of a JVM fork, keep it and record it in `## Implementation` with the measured numbers. The number of forks that pay this boot must not grow.
- Measure before and after on the same machine. Run the module test task with `--rerun`, read the per-test durations from `build/test-results/**/TEST-*.xml`, and record the module task wall time. Put a before/after table in `## Implementation`.
- Scope fence: change only the test sources and the `build.gradle.kts` of this card's own modules. Do not change shared test harnesses (`:common-test-robolectric`, `:dependency-injection:test-component`, other `common-test*` modules), `buildSrc`, the root `build.gradle.kts` or `gradle.properties`. The four cards run in parallel, and those files are shared. When a shared change looks worth it, write it as a follow-up in `## Implementation`. (autopilot assumption)
- Production code may change only when a test cannot be made fast without it (for example an injectable timeout). Keep such a change minimal and behavior-neutral.
- No app runtime surface: the test runs are the runtime proof.

## Acceptance criteria

- Every test listed above runs in under 3 s in a local `--rerun` of the module unit-test task that `allTests` runs (`./gradlew allTests --dry-run`), or `## Implementation` shows with measured numbers that its remaining time is the one-off boot of its JVM fork.
- No test class of these modules pins an SDK other than its module default (Robolectric's default, or the module-wide `robolectric.properties`) unless `## Implementation` says why that SDK is needed. (autopilot assumption: the grill took 36 as the default; brick 1 found Robolectric 4.18.1 defaults to 37 and `:import-export-android`, `:app:help` pin 32 module-wide, which loads one jar, not a second one)
- The wall time of each module's unit-test task is not longer than before, measured on the same machine.
- No test is deleted and no assertion is weakened. The number of unit tests in each module is the same or higher.
- `./gradlew allTests`, `./gradlew :app:assembleDevBetaDebug` and `./gradlew detekt` are green.

## Implementation

### Brick 1: `:app:migration` + `:import-export-android`

Measured on a machine at load 40-130, `testDevDebugUnitTest --rerun --no-build-cache`, per-test time from `TEST-*.xml`. Robolectric 4.18.1 default SDK is **37** in both modules (not 36); `:import-export-android` pins sdk=32 in `src/test/resources/studio/lunabee/onesafe/robolectric.properties`.

| Test | CI s | local before | local after | Cause | Fix |
|---|---|---|---|---|---|
| `MigrationFromV3ToV4Test.deletes_backup_notification_channel_test` | 23.3 | 2.5 s (alone: 3.6 s) | 0.10-0.13 s | `@Config(sdk=[S_V2])` loaded a second android-all jar (SDK 32) beside the default one; the test only checks that `NotificationManagerCompat` deletes a channel, which the default SDK supports (channels exist from API 26) | Removed `@Config` pin, its stale comment and the 2 imports; test passes on the default SDK |
| `AndroidMultiSafeMigrationProviderTest.no_crypto_test` | 7.1 | 4.2 s | 3.9-5.0 s | One-off Robolectric+Hilt+Room boot: it is the first test of the module's only JVM (alphabetical). Test body measured at 83 ms with `nanoTime` probes (temporary, removed); alone it takes 3.2-6.6 s | none, boot |
| `BackupExportEngineTest.backup_export_engine_empty_test` | 10.8 | 3.3 s | unchanged (3.2 s) | First test of the module's only JVM; the 2nd test of the class takes 0.088 s. Real PBKDF2 (120k iterations, `@UninstallModules(CryptoConstantsTestModule)`) tried: removing it left 3.2 s, so not the cause; reverted | none, boot |
| `AutoBackupSettingsScreenTest.show_dialog_test` | 4.5 | 2.0-2.5 s | unchanged | First Compose test of the JVM (compose boot); the other tests of the class take 0.1-0.3 s | none, boot |
| `CloudBackupWorkerTest.retry_test` | 4.2 | 0.4 s | unchanged | CI load only | none |
| `CloudBackupWorkerTest.error_notification_test` | 3.6 | 0.13 s | unchanged | CI load only | none |

Both modules run one test JVM (no `maxParallelForks` anywhere in these modules, Gradle default 1), so the boot is paid once per module and nothing to tune; the number of forks that pay it does not grow. Task wall `:app:migration:testDevDebugUnitTest` (3 back-to-back `--rerun --no-build-cache` runs each inside the measure lock, load average 1 min 27 -> 18, falling): before 8, 7, 7 s (median 7 s); after 13, 7, 6 s (median 7 s; the first run of a group pays Gradle/daemon warm-up). Same 23 classes / 45 tests. Earlier single runs (29 s / 30-31 s at load 60-100) were noise. `:import-export-android`: 22 s, 30 tests, unchanged code.

SDK pins:
- `:import-export-android` keeps `sdk=32` (module-wide, single jar, no second jar to load). Dropping it moved every test to SDK 37 and measured 1m33s-1m46s at load 74-128, not comparable and no proven gain, so it was reverted. No SDK_INT branch was checked either way; it is a legacy pin from the repo move, left as is.
- `:app:migration` has no pin left.

Follow-up (out of scope): `:common-test-robolectric` could share a pre-booted Robolectric/Hilt environment; the 3-5 s boot of the first test per module remains.
### Brick 2: `:app:common-ui`, `:app:core-ui`, `:app:help`, `:ime-android`

No test class of these modules pins an SDK (`:app:help` pins sdk=32 module-wide in `robolectric.properties`, one jar; the others use the default, 37). Local `--rerun --no-build-cache`, load 60-130:

| Test | CI s | Local | Cause | Fix |
|---|---|---|---|---|
| `AppBetaVersionChipTest.show_bottomSheet_test` | 26.5 | 4.8 s | only test of the module: Robolectric+Compose boot | none, boot |
| `OSImageTest.osimage_uri_error_test` | 7.6 | 2.8 s | first test of the `GraphicsMode.NATIVE` sandbox (a second sandbox boot); the next test takes 0.12 s | none. Tried dropping NATIVE: `osimage_data_error_test` then fails (legacy shadow bitmap decode does not reject the garbage bytes), so it is needed; reverted |
| `OSImageSpecTest.uri_test` / `saver_test` | 18.9 / 4.7 | 2.3 / 1.8 s | Compose boot of the legacy sandbox, load-inflated; no wait bound hit | none |
| `CipherKeyPromptNavigationTest.navigate_out_and_back_twice_test` | 19.4 | 7.4 s | first test of the module JVM (activity+Compose boot); next test of the class 0.44 s | none, boot |
| `ImeContactScreenTest.test_empty_select_contact_screen` | 26.9 | 20.6 s (load 106) | first test of the module JVM; siblings 0.15-0.6 s (one 2.4 s) | none, boot |

No real cost found (no timeout waits, no Coil wait bound, no slow data). No source change in brick 2. Test counts unchanged.

## Verification

- `./gradlew allTests --continue`: only failure is `:app` `ItemDetailsDeleteNavigationTest.item_details_nav_to_delete_test` (`ComposeTimeoutException`, `ItemDetailsDeleteNavigationTest.kt:17`, 570 tests, 1 failed, load >100) in testStoreProdDebug and testStoreBetaDebug. Known pre-existing under load; re-run isolated (`:app:testStoreBetaDebugUnitTest --tests *ItemDetailsDeleteNavigationTest --rerun`) green.
- `./gradlew :app:assembleDevBetaDebug`: green. `./gradlew detekt`: green.
- Whole card diff: one test file, `MigrationFromV3ToV4Test.kt` (SDK pin removed).


## Review

### validation (autopilot), 2026-11-19

- Tools: detekt green.
- Verifier pass 1. Lenses: style ✓ · elegance ✓ · structure ✓ · correctness ✓. One minor finding:
  - The `:app:migration` wall-time criterion rested on one "before" run (29 s before, 30-31 s after). Fixed: re-measured with 3 back-to-back runs per side, median 7 s before and 7 s after.
- The verifier checked that `:app:migration` has no `robolectric.properties` and no class `@Config(sdk)`. The test therefore runs on Robolectric's default SDK 37, where notification channels exist, and the `assertNotNull` before the step guards against a vacuous pass.
- Verdict: clean.

## Feedback
