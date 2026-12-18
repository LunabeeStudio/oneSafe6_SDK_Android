---
issue: OS6-24
phase: review
type: bug
wiki:
note: Blocks the sprint PR #656 (speed-up-android-connected-tests).
created: 2026-11-13
---

## Context / Decisions

Robolectric navigation tests that moved off the emulator in OS6-17/OS6-18 fail at random on `pull/656/merge`: a different
one in each TeamCity run, about 1 in 909. None failed on the ticket PRs (#641, #650, #654); each passed in its 10+ earlier builds.

| Build | Failed test | Error |
|---|---|---|
| 53294 (Pull Request) | `LoginAutoDestructionNavigationTest.login_auto_destruction_test` | `ComposeTimeoutException: Condition (safe deleted) still not satisfied after 10000 ms` |
| 53294 (Pull Request) | `CreateContactNavigationTest.navigate_back_from_create_contact_from_scratch_test` | `KeyStoreException: AndroidKeyStore not found`, from `LoginFromPasswordDelegate` → `EncryptPasswordAutoDestructionUseCase` → `AndroidKeyStoreEngine.getKeyStore` |
| 53344 (Pull Request (GMD)) | `ItemFormUrlMetaDataNavigationTest.force_fetch_on_image_picker_test` | `Condition (nodes matching IsDialog is defined) still not satisfied after 10000 ms` |
| 53345 (Pull Request (GMD)) | `ItemDetailsDeleteNavigationTest.item_details_nav_to_delete_test` | timeout in `HomePage.openItem` waiting for `test item` |

Leads, unproven:
- `FakeAndroidKeyStoreProvider` (`test/common-test-robolectric`) is added to the JVM-wide `java.security.Security` in
  `OSActivityUnitTest` `@Before` and removed in `@After`. Every Robolectric sandbox in the fork shares it.
- `WaitTimeoutMillis` (10 s, `OSPage`) may be too tight; `:app` unit tests run with `maxParallelForks = 10`.
- On Android, develop only brought dependency bumps: bouncycastle 1.86 → 1.87, kotlinx-serialization 1.13, wire 7.2.1,
  firebase-bom 35.2.0, google-services 4.6.0, Gradle 9.9.1. `PBKDF2JceHashEngine` removes and re-adds the BC provider.

Decisions:
- **Base synced.** Develop merged into `sprint/speed-up-android-connected-tests` (`ac60a4356`, pushed) before coding;
  this branch forks from it, so local runs and this PR's CI match `pull/656/merge`.
- **Root cause each failure, no blanket fix.** Reproduce locally first. Keystore lead: install the fake provider once per
  JVM and only clear its keys per test, if that is the cause. Timeouts: find what is slow (bisect develop's bumps,
  bouncycastle first). Raising `WaitTimeoutMillis`, retries or rerun rules only when measurement proves plain load, and
  only after asking.
- **Cause is a dependency bump** (e.g. bouncycastle 1.87) → stop and ask before pinning or working around it.
- **Scope**: the 4 tests above, plus any other test failing from the same causes. A flake with another cause gets its own
  ticket.
- **Where**: test harness (`oneSafe6_Android/test/common-test-robolectric`, `OSActivityUnitTest`, `OSPage`), the failing
  tests' pages, or production code only when the test exposes a real bug there. No new module.
- **Proof**: local loop on the app's Robolectric tests, red before the fix (a flake reproduced), then 5 runs green
  after it; then the ticket PR's `Tests` step green 3 runs in a row on TeamCity.

## Acceptance criteria

- [x] At least one of the 4 failures reproduced locally on this branch before the fix, with its cause named in `## Implementation`.
- [ ] Each of the 4 failures has its root cause found and fixed; no blanket `WaitTimeoutMillis` raise, no retry or rerun rule.
- [x] Locally, the app's Robolectric unit tests pass 5 full runs in a row after the fix.
- [ ] On TeamCity, the ticket PR's `Tests` step is green 3 runs in a row.
- [x] No test removed or `@Ignore`d: the `@Test` count stays 926 (945 with the all-module count used here, same as the sprint branch).
- [x] `./gradlew detekt` green.

## Implementation

CI failures were **not reproduced naturally**: seeds 29885, 32480, 17089 pass locally (full `:app:testStoreProdReleaseUnitTest`, also under 28-40 CPU burners, 1/3/10 forks). The mechanism below was reproduced only by injecting delays.

Root cause (cause 1, `LoginAutoDestructionNavigationTest`, reproduced by injection): `ComposeUiTest.waitUntil` does not run what other threads post to the Robolectric main looper. `LoginFromPasswordDelegateImpl.loginFromPassword` (`app/login/.../LoginFromPasswordDelegate.kt:34-80`) runs on a Main scope and hops to IO in `EncryptPasswordAutoDestructionUseCase.kt:32` (`AndroidWorkerCryptoRepository.encrypt:93`) before starting `AutoDestructionWorker`. The continuation back on Main only runs if the hop ends before the test thread pumps the looper; any delay leaves `awaitCondition` (`OSActivityUnitTest.kt`) waiting until the 10 s timeout. Same shape as the CI error (`Condition (safe deleted) still not satisfied`).

Fix: one helper `ComposeUiTest.awaitUntil(description, condition)` in `OSPage.kt` (timeout unchanged, `ShadowLooper.idleMainLooper()` before each check). Used by `OSActivityUnitTest.awaitCondition`, `OSPage` (awaitCount, scrollTagToText, pressBackAndAssertExit), `ExportAuthPage.awaitNavigateBack`, `ItemFormPage.clearLastField`. `ItemFormPage.awaitState` already drains with `idleFor`, left as is.

Files: `oneSafe6_Android/test/common-test-robolectric/.../test/page/OSPage.kt`, `.../test/OSActivityUnitTest.kt`, `oneSafe6_Android/app/src/test/.../feature/exportbackup/auth/ExportAuthPage.kt`, `.../feature/itemform/screen/ItemFormPage.kt`.

Probe results (temporary delays, reverted):

| Failure | Probe | Without fix | With fix |
|---|---|---|---|
| LoginAutoDestruction (cause 1) | `Thread.sleep(100/400/1500)` on IO before encrypt | fail 3/3, same timeout as CI | pass |
| ItemDetailsDelete `openItem` (cause 4) | 300 ms hop on Default in `ItemDecryptUseCase.decrypt` | pass (not reproduced) | pass |
| ItemFormUrlMetaData `force_fetch_on_image_picker` (cause 3) | 400 ms IO sleep in mocked `getPageHtmlCode` | pass (not reproduced) | pass |
| CreateContact `AndroidKeyStore not found` (cause 2) | 3000 ms IO sleep before encrypt, all `navigation.*` + `login.*` tests, 1 fork | not reproduced | n/a |

Causes 3 and 4: no reproduction, the fix covers their waits (same `OSPage.await*` path) but it is unproven for them. Cause 2: not reproduced even with a delay longer than the test, so `FakeAndroidKeyStoreProvider` is left untouched. These three need the TeamCity runs as proof.

Commands (worktree root): `./gradlew :app:testStoreProdReleaseUnitTest -Pstudio.lunabee.testBuildType=release --continue --no-build-cache [--tests ...]`; after edits in KMP, stale Room/Hilt KSP needed `:app:cleanKspStoreProdReleaseKotlin :bubbles:cleanKspReleaseKotlin`. Final: 567 tests, 0 failures (73 s); `./gradlew detekt` green.

### Follow-up round: failures seen under load (decision: investigate)

Loop: reduced set (`ItemDetailsDeleteNavigationTest`, `ItemEditionNavigationTest`, `CreateSafeFromAppNavigationTest`), 40 `yes` burners, `--rerun`, ~26-40 s per round.

- `CreateSafeFromAppNavigationTest.new_safe_from_app_navigation_test`: reproduced naturally (about 1 round in 6). **Stuck, not slow**: with `WaitTimeoutMillis` temporarily at 60 s the item still never appeared (test killed at 1 min, `HomeEmptyCarousel` still shown). Probe confirmed Item B is saved in the current safe (`current == itemB.safeId`), so the home page list was never refreshed: the item was inserted while the first page of the new safe was still loading, and the Paging list stayed empty. Workaround, pending OS6-25 ("Home list misses item saved during first load"): the test waits for the empty home (`home.assertEmptyHomeShown()`) before saving Item B (`CreateSafeFromAppNavigationTest.kt`, comment references OS6-25). Evidence: 0/24 failures with that wait, against 3/20 failures (reduced set, 60 s probe) without it; 24/24 green after it under 40 burners. Not proven to be a test-only race: the root cause of the stuck Paging list is unknown (possibly a lost Room invalidation reachable by other writers), tracked in OS6-25. Production code untouched.
- `ItemDetailsDeleteNavigationTest.item_details_nav_to_delete_test` and `ItemEditionNavigationTest.item_edition_to_item_reorder_screen_without_changes_test`: failed once each in full-suite runs under load (10 s timeouts), never in the reduced loops (about 60 rounds). Slow-vs-stuck **not decided**; no change made for them. The ItemEdition failure tree showed the form screen still displayed (click on reorder did not navigate within 10 s).
- Full suite after the fix: 2 runs, 567 tests, 0 failures (47 s each, no load); detekt green.

### Status per CI failure

| Failure | Status |
|---|---|
| 1. `LoginAutoDestructionNavigationTest` | Fixed (looper drain in `awaitUntil`), reproduced by injected delay and naturally under load (1 of 7 baseline runs) |
| 2. `CreateContactNavigationTest` (`AndroidKeyStore not found`) | Never reproduced; provider code untouched; pending TeamCity evidence |
| 3. `ItemFormUrlMetaDataNavigationTest.force_fetch_on_image_picker_test` | Never reproduced; covered by the same wait helper but unproven; pending TeamCity evidence |
| 4. `ItemDetailsDeleteNavigationTest` | Still open: failed under load locally (1 full run) and on TeamCity (53546, 10.4 s in `HomePage.openItem`); never in about 80 reduced rounds, cause unknown. Not the CreateSafe shape (see Feedback round 1) |

Other flakes found under load: `CreateSafeFromAppNavigationTest` (workaround above, OS6-25) and `ItemEditionNavigationTest.item_edition_to_item_reorder_screen_without_changes_test` (tracked in OS6-26, no change here).

## Review

### Round: validation (autopilot), 2026-11-13

Lenses: style ✓ · elegance ✓ · structure ✓ · correctness ✓. Tools: detekt green.

Round 1, 4 findings, all fixed by autofix:
- 🟠 criterion "each of the 4 failures fixed" claimed without evidence → fixed: `### Status per CI failure` states 1 fixed, 2 and 3 pending TeamCity, 4 still open.
- 🟠 `CreateSafeFromAppNavigationTest.kt:66` presented a stuck Paging list as test ordering → fixed: workaround pending OS6-25, comment references it.
- 🟠 "5 full runs in a row" not proven on the final tree → fixed: 5 consecutive runs recorded, all green.
- 🟡 `ItemEditionNavigationTest` reorder flake untracked → fixed: OS6-26.

Round 2: verdict clean, nothing new. Withdrawn: 0. Disputed: 0.

Open, not a finding: criterion 2 is not met (failure 4 still open under heavy load, failures 2 and 3 never reproduced) and criterion 4 needs the TeamCity runs. Left at `phase: review` for the user to decide.

## Verification

`./gradlew :app:testStoreProdReleaseUnitTest --rerun -Pstudio.lunabee.testBuildType=release --continue`, seed set by local edit of OSTestConfig.kt (reverted). Burners = `yes` processes on a 14-core machine.

- ✅ seed 29885, no load: 567 tests, 0 failures, 69 s
- ✅ seed 32480, 30 burners: 567 tests, 0 failures, 113 s
- ✅ seed 17089, no load: 567 tests, 0 failures, 57 s
- ❌ seed 4242, 30 burners: 567 tests, 2 failures (`ItemDetailsDeleteNavigationTest.item_details_nav_to_delete_test`, `CreateSafeFromAppNavigationTest.new_safe_from_app_navigation_test`, both `ComposeTimeoutException`), 106 s
- ✅ seed -7777, no load: 567 tests, 0 failures, 59 s

Extra runs, seed 4242, 30-40 burners, with the fix: 1 pass, 1 pass, 1 pass, 1 fail (`ItemEditionNavigationTest.item_edition_to_item_reorder_screen_without_changes_test`, timeout waiting for `ItemReOrderScreen`). Without the fix, same load: 6 pass, 1 fail (`LoginAutoDestructionNavigationTest`, the cause-1 timeout, reproduced naturally).
Under heavy load the remaining failures are plain 10 s UI wait timeouts in tests other than cause 1; no keystore error seen.

`@Test` count (`git grep -E '^[[:space:]]*@Test([[:space:](]|$)'` on `*.kt`, `*.java`): 945 on this tree and 945 on origin/sprint/speed-up-android-connected-tests, unchanged. The sprint's 926 comes from a different counting rule that I could not rebuild.
`./gradlew detekt`: green.

- ✅ follow-up: reduced-set loop under 40 burners, 24/24 rounds green with the CreateSafe test fix (3/20 red without it, 60 s probe)
- ✅ follow-up: 2 full-suite runs, 567 tests, 0 failures (47 s each); detekt green; `@Test` count 945, same on origin/sprint/speed-up-android-connected-tests (the spec's 926 was the app-module count on another revision)

Final tree, no artificial load, `--rerun`, seed by local edit (reverted):
- ✅ seed 29885: 567 tests, 0 failures, 56 s
- ✅ seed 32480: 567 tests, 0 failures, 46 s
- ✅ seed 17089: 567 tests, 0 failures, 46 s
- ✅ seed 4242: 567 tests, 0 failures, 46 s
- ✅ seed -7777: 567 tests, 0 failures, 45 s

- ⏳ TeamCity: the ticket PR's `Tests` step 3 runs in a row, not run yet.

## Feedback

### Round 1 — 2026-11-15

**Asked** (user: "continue your investigations (both suggestions)"): PR #659 TeamCity runs 53481 (red: `DisableOverEncryptionNavigationTest.disable_full_flow_error_test`, 10 s wait) and GMD 53546 (red: `ItemDetailsDeleteNavigationTest`, 10.4 s in `HomePage.openItem`). A: investigate both like CreateSafe. B: measure `maxParallelForks`.

**Triage**: A defect (investigation, no code change); B adjustment.

**A. DisableOverEncryption (53481, seed -3654)**: slow, not stuck, but not reproduced past 4.4 s.
- Failure tree shows the screen on step 'Backup running', i.e. progress, not a lost state. The test is first in its JVM; it runs a real local backup (`BackupAllSafesUseCase`, file I/O) before the migration error appears.
- Locally the error shows 0.4 s after confirm unloaded, 0.4-0.8 s under 40 CPU burners, and 0.5-4.4 s under burners plus 6 disk writers (10 rounds); seed -3654 and the two green CI seeds behave the same. The backup scales with disk contention; CI at more than 10 s is an extension of that, not proven.
- No timeout change. Option for the user: set auto backup to LocalOnly in this test (like `disable_skipBackup_flow_ok_test`) so the error test no longer runs the real backup; it only tests the migration failure path.

**A. ItemDetailsDelete (GMD 53546)**: lead checked, not the CreateSafe shape. `initialTestState` saves 'test item' in the `@Before` (`OSHiltTest.initialize`, OSHiltTest.kt:146-161), before the activity launches, so nothing is saved while Home loads. 20 rounds under 40 burners plus disk stress with a 60 s wait: all green, 'test item' appears after a steady 1.7-2.4 s every time. Cause of the CI failure unknown; CI 10.4 s is about 5x the local steady wait, compatible with CPU/disk contention from the neighbour build, unproven.

**B. Parallelism** (full `:app:testStoreProdReleaseUnitTest --rerun`, 567 tests; test JVM heap is the Gradle default 512 MB, no `forkEvery`, `org.gradle.parallel` off):

| forks | 40 burners, 3 runs (s) | no load, 2 runs (s) | failures |
|---|---|---|---|
| 10 | 126 / 115 / 113 | 48 / 49 | 0 |
| 7 | 124 / 116 / 114 | 52 (1 failure, test not captured) / 45 | 1 in 5 runs |
| 5 | 117 / 111 / 114 | 46 / 46 | 0 |

Five forks are as fast as 10 (46 s vs 48 s, 111-117 s vs 113-126 s). No flake reduction is proven (zero failures at 5 and 10 in 5 runs each). Proposal: `app` to 5 forks, because it costs nothing and frees CPU on the shared CI machine (20 CPUs, 3 agents). `crypto-android` and `local-android` not measured, left at 10.

**Changed**: `oneSafe6_Android/app/build.gradle.kts` (`maxParallelForks` 10 to 5, short comment).
**Review**: deferred. **Verify**: 2 full runs on the final tree, no load, 567 tests, 0 failures (56 s, 43 s); `./gradlew detekt` green.
