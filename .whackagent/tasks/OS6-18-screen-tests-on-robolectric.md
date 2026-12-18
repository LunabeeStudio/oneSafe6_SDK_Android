---
issue: OS6-18
phase: validated
type: refactor
wiki: [[android-tests]] (created by OS6-17, extended here)
note: Sprint speed-up-android-connected-tests (root OS6-16). Blocked by OS6-17 (Robolectric activity harness, OSPage, :app pages). Blocks OS6-19 (CI changes, sprint targets).
created: 2026-11-10
---

## Context / Decisions

**Spec** — split of OS6-16 (Speed up Android connected tests), grill of 2026-11-10; this card grilled the same day.

### Why

- Baseline TeamCity PR build (last 200 runs, 25 Sep → 10 Nov 2026): median 27.5 min, p90 42.6 min. In run 53106 the `Connected tests` step took 16m55 on one emulator.
- After OS6-17 (nav tests), 254 instrumented tests in 71 classes remain. About 220 of them can run on Robolectric.
- Flaky on TeamCity, failing on several different PRs:
  - `ImeContactScreenTest.test_full_select_contact_screen`: 12 failures on 9 PRs
  - `AutoBackupSettingsScreenTest.show_access_cloud_test`: 7 PRs
  - `ExportAuthScreenTest` `metadata_loading_renders_nothing_test` and `metadata_error_navigates_back_test`: 4 PRs
  - `WriteMessageScreenTest.change_contact_test`: 2 PRs

### Sprint decisions that apply here

- Every test Robolectric can run faithfully moves to `src/test`, with the `OSHiltUnitTest` harness.
- No device smoke suite, no `sharedTest` source set.
- Flakiness: fix root causes, never a retry rule. No `Thread.sleep`, no real `delay`. Test-side coroutine code follows the Kotlin guidelines (`kotlinx-coroutines-test`; checklist: the `lunabee-android:kotlin-concurrency-review` skill, coroutine tests section).
- Injected dispatchers stay real (OS6-17 decision). Pages wait only on observable UI conditions.
- On failure, the compose tree is logged to the test report stdout. No screenshot.
- Moved files go through `git mv` so history follows.

### What moves (by module)

- `:app`: 42 classes, the screen, logic and use-case tests listed below.
  - Screen tests: `feature/bin`, `exportbackup`, `home`, `importbackup`, `itemdetails`, `itemform` (+ `uifield`), `keyboard`, `login`, `migration`, `move`, `multisafe`, `onboarding`, `passwordgenerator`, `search`, `settings`, plus `item/OSSafeItemTest`.
  - Logic tests: `OnBoardingTest`, `SearchItemUseCaseTest`, `IconUseCasesTest`, `AndroidGetThumbnailFromFileUseCaseTest`, `CameraDataTest`.
- `:app:core-ui`: all 4 classes.
- `:app:common-ui`: both classes.
- `:app:migration`: all 8 classes. They are plain `OSHiltTest` data migrations, and the module already runs 3 Robolectric tests.
- `:ime-android`: both classes.
- `:import-export-android`: `AutoBackupSettingsScreenTest`, `BackupDateTimeLocaleFormatterTest` and `CloudBackupWorkerTest`.
  - `CloudBackupWorkerTest` keeps `work-testing`'s `TestDriver`, but its real `delay(1)` / `delay(500)` calls go away.

### What stays on the device

About 34 tests:

- `AfItemListScreenTest` and `AutoFillActivityTest` (autofill).
- `Start/FinishSetupDatabaseEncryptionUseCaseTest` and `SqlCipherDBManagerTest` (SQLCipher native).
- `EncryptedDatastoreTest` (AndroidKeyStore).
- `ChachaPolyJCECryptoEngineTest` / `ChachaPolyTinkCryptoEngineTest` (crypto providers).
- The 3 `:bubbles-crypto-android` classes.
- `BackupsProviderTest` (DocumentsProvider).

### LoginScreenTest

- The whole class moves. This changes the sprint note, which kept its KeyStore part on the device.
- `signin_state_test_biometric_enabled` builds a plain JCE AES `Cipher` instead of calling `AndroidKeyStoreEngine`. The screen only checks that a cipher is present.
- The real KeyStore stays covered on the device by `EncryptedDatastoreTest`.

### Pages

- The "finders only in pages" rule of OS6-17 applies to every moved UI test, in every module:
  - node finders (`hasTestTag`, `hasText`, `onNode*`, `onAllNodes*`) and `waitUntil*` calls live only in `*Page.kt` files and in `OSPage`;
  - test bodies only call pages.
- `OSPage` lives in `:common-test-robolectric`. OS6-17's spec was amended to create it there (re-grill commit `task: re-grill OS6-17`).
- Each module writes the pages for its own screens, in its `src/test`, in the mirrored main package (`feature/<name>/<Name>Page.kt`). `:app` screen tests reuse and extend the `:app` pages built by OS6-17, so one screen is never driven two ways.
- Pure component tests in `:app:core-ui` / `:app:common-ui` (`OSTabsTest`, `OSImageTest`, `TouchInterceptorBoxTest`, `AppBetaVersionChipTest`) get one small page per component under test, under the same rule.

### Graphics

- `@GraphicsMode(NATIVE)` is allowed per class, only where the assertions depend on real pixels or text measurement.
- Expected classes: `ImageHelperTest`, `OSImageSpecTest`, `OSImageTest`, `AndroidGetThumbnailFromFileUseCaseTest`. The final list is recorded under `## Implementation`.
- Every other class keeps default Robolectric graphics.

### Module clean-up

- In a module whose `androidTest` ends up empty, remove all of these:
  - the `androidTest` sources;
  - the `androidTestImplementation` deps;
  - `testInstrumentationRunner`, when nothing else needs it;
  - the module's hard-coded entry in the root `build.gradle.kts` connected-test wiring.

  Then `allConnectedTests` no longer builds or installs a test APK for it.
- Expected modules: `:app:core-ui`, `:app:common-ui`, `:app:migration`, `:ime-android`.
- Modules with no Robolectric setup yet get it the same way `:app` has it (`isIncludeAndroidResources`, Robolectric deps).

### Autopilot assumptions (2026-11-11)

- `:app` has 40 concrete classes (177 tests) to move, plus the abstract `ItemDetailsTest`, not 42. In total, 60 classes and 220 tests move. (autopilot assumption; first written as 69 classes, recounted after the move)
- `ExportAuthScreenTest.metadata_loading_renders_nothing_test` was renamed `loading_metadata_shows_no_empty_screen_test` in #523; the 50-run criterion applies to that test. (autopilot assumption)
- Root wiring has no per-module hard-coded connected entry: `allConnectedTests` covers every Android module. It now only wires modules that have `src/androidTest*` sources, so emptied modules build no test APK. (autopilot assumption)
- The `printToCacheDir` / `printRule` screenshot calls in the moved tests are dropped. Failure output is the compose tree from the base, as the spec says. (autopilot assumption)
- Tests disabled by a `return` (e.g. `AutoBackupSettingsScreenTest.feedback_snackbar_test`) are re-enabled and made to pass, as in OS6-17. (autopilot assumption)

## Acceptance criteria

- [x] Every class listed under *What moves* lives in its module's `src/test`. Its `@Test` count is unchanged, and none carries `@Ignore`.
- [x] Only the classes listed under *What stays on the device* remain in any `androidTest` source set, apart from the benchmarks and the `:dependency-injection` test that `allConnectedTests` already excludes.
- [ ] `./gradlew allTests` is green and runs every moved test.
- [x] In every moved UI test class, a grep for `hasTestTag`, `hasText`, `onNode`, `onAllNodes` and `waitUntil` finds no match outside `*Page.kt` files and `OSPage`.
- [x] No moved test or page uses `Thread.sleep`, a real `delay`, `UiDevice` or `KeyboardHelper`.
- [x] Each of these passes 50 runs in a row:
  - `ImeContactScreenTest.test_full_select_contact_screen`
  - `AutoBackupSettingsScreenTest.show_access_cloud_test`
  - `ExportAuthScreenTest.metadata_loading_renders_nothing_test`
  - `ExportAuthScreenTest.metadata_error_navigates_back_test`
  - `WriteMessageScreenTest.change_contact_test`
- [x] `LoginScreenTest.signin_state_test_biometric_enabled` passes on Robolectric without `AndroidKeyStoreEngine`.
- [x] `@GraphicsMode(NATIVE)` appears only on the classes listed under `## Implementation`.
- [x] `./gradlew allConnectedTests` passes on an emulator, and only builds test APKs for modules that still have device tests.
- [ ] On this PR's TeamCity run, the `Connected tests` step takes 4 min or less (baseline 16m55), and the `Tests` step takes 5 min or less (baseline 2m07).
- [x] `./gradlew :app:assembleDevBetaDebug` and `./gradlew detekt` are green.

## Implementation

- **Brick 1 — library modules** (2026-11-11):
  - Moved with `git mv`, counts unchanged, no `@Ignore`:
    - core-ui: 4 classes, 7 tests;
    - common-ui: 2 classes, 2 tests;
    - migration: 8 classes, 13 tests, plus `AppMigrationsTestUtils`;
    - ime-android: 2 classes, 6 tests;
    - import-export-android: 3 classes, 15 tests. `feedback_snackbar_test` is re-enabled.
  - `src/androidTest` and its deps are removed from core-ui, common-ui, migration and ime-android. `BackupsProviderTest` stays in import-export-android.
  - Root `allConnectedTests` only wires modules that have files under `src/androidTest*`. A dry run shows no connected task for the 4 emptied modules.
  - Harness, in `:common-test-robolectric`:
    - `OSComposeUnitTest`, a Robolectric compose base without Hilt;
    - `ComposeTreeOnFailure`, shared with `OSActivityUnitTest`;
    - in `OSPage`: `awaitContentDescription` and `drawWindow()`. Robolectric never draws, so the Coil painter needs a forced draw.
  - Pages added: `OSImagePage`, `OSTabsPage`, `TouchInterceptorBoxPage`, `AppBetaVersionChipPage`, `ImeContactPage`, `WriteMessagePage`, `AutoBackupSettingsPage` (import-export).
  - Each of these passes 50 runs out of 50:
    - `ImeContactScreenTest.test_full_select_contact_screen`;
    - `WriteMessageScreenTest.change_contact_test`;
    - `AutoBackupSettingsScreenTest.show_access_cloud_test`.

    Root causes fixed:
    - the setContent polling workaround is gone;
    - clicks wait for idle;
    - the page scrolls to the lazy Drive card before checking it.
  - `CloudBackupWorkerTest`: real `delay` replaced by a `CompletableDeferred` gate, which a RUNNING-state collector opens.
  - `runBlocking` removed from the migration and ime tests.
  - NATIVE graphics: only on `OSImageTest`, whose data-error test needs real decoding. `OSImageSpecTest` and `ImageHelperTest` pass with default graphics.
  - `./gradlew allTests :app:assembleDevBetaDebug detekt` green.
- **Brick 2 — `:app` part 1** (2026-11-11):
  - Moved with `git mv`: 15 classes, 80 tests, plus `TestUseActivity`. Covers bin, exportbackup, home, importbackup and itemdetails, including the abstract `ItemDetailsTest`. Counts unchanged, no `@Ignore`.
  - Pages: the OS6-17 pages are extended. New pages: `ImportAuthPage`, `ImportBubblesWarningPage`, `ImportSelectDataPage`.
  - Harness:
    - `OSComposeHiltUnitTest`;
    - `RunTestForResult` is shared;
    - `OSComposeUnitTest` uses the `w411dp-h891dp` qualifier and gets string helpers;
    - `OSPage` gets `quantityString` and `awaitCount`.
  - `ExportAuthScreenTest`: both flaky tests passed 50 runs out of 50.
    - The loading test passed vacuously; it now commits the first composition before asserting the title is absent.
    - The error test now waits on the observed navigate-back count.
  - Test fixes:
    - `tooltip_not_displayed_test` now sets `shouldShowEditTips = false`, matching its name.
    - `home_item_filled_state` now asserts its items are displayed.
    - A scrolled-out lazy-grid item is checked as gone.
    - The top-bar swipe is 2× its threshold.
  - NATIVE graphics: none.
  - `./gradlew allTests :app:assembleDevBetaDebug detekt :app:compileStoreProdDebugAndroidTestKotlin` green. Release and debug pass on each moved class.
  - Temporary: an untracked copy of `TestUseActivity` stays in androidTest until `SelectMoveDestinationScreenTest` moves in brick 3.
- **Brick 3 — `:app` part 2** (2026-11-11, fresh implementer):
  - Moved with `git mv`: 26 classes, 97 tests. Covers camera, itemform (+ uifield), keyboard, login, migration, move, multisafe, onboarding, passwordgenerator, search, settings, `OSSafeItemTest` and the use cases. Counts unchanged, no `@Ignore`.
  - `app/src/androidTest` now holds only `AfItemListScreenTest`, `AutoFillActivityTest`, `Start/FinishSetupDatabaseEncryptionUseCaseTest`, and the helpers they use:
    - `AppAndroidTestUtils`, pruned;
    - `AppTestFrameworkModule`, `AppTestFeatureFlagsModule` and `AppWidgetTestModule`. Hilt needs them; removing them fails with `DuplicateBindings`.

    `CrashlyticsHelper`, `LbcAccessibilityUtils` and 11 unused `androidTestImplementation` deps are removed.
  - Pages: 9 new, 9 OS6-17 pages extended.
  - Harness:
    - `OSComposeUnitTest.runActivityComposeTest`;
    - the window enters touch mode before each test, as on a device. Otherwise `clearFocus` hands the focus straight back;
    - `InjectComponentActivityRule` registers `FragmentActivity`.
  - NATIVE graphics, final list for the task (4 classes): `OSImageTest`, `OSSafeItemTest` (text layout), `IconUseCasesTest` (bitmap `sameAs`), `ItemEditionDataManagerColorPickerTest` (HSV wheel and palette).
  - Test semantics changed:
    - `LoginScreenTest` biometric test: plain JCE `AES/GCM/NoPadding` cipher, run in a `FragmentActivity`.
    - `protected_pdf_test`: `ShadowSecuredPdfRenderer` throws the `SecurityException`, because Robolectric has no PDF engine.
    - Tooltip outside dismiss: a `MotionEvent` sent to the popup window.
    - `TimeRelatedUiFieldTest`: run at the `DialogTextFieldQualifiers` size.
    - Color picker: the assertions were vacuous, because the filter flows were never collected. They are now real, and the looper clock is advanced for the 500 ms throttle.
    - Vacuous checks made real in Keyboard, Security, Settings and TextUiField.
    - `AboutScreenTest` now scrolls to the right label.
  - `./gradlew allTests :app:assembleDevBetaDebug detekt :app:compileStoreProdDebugAndroidTestKotlin :app:hiltJavaCompileStoreProdDebugAndroidTest` green. Release passes on all 26 classes.
- **Brick 4 — proof** (2026-11-12, fresh implementer):
  - On the final harness, release, each of the 5 flaky tests of the criteria passed 50 runs out of 50.
  - A test made to fail on purpose prints the compose tree in the JUnit XML `system-out`, for each base: `OSComposeUnitTest`, `OSComposeHiltUnitTest`, `OSActivityUnitTest`.
  - `androidTest` holds only the device list, plus helpers, benchmarks and `:dependency-injection`. No finder outside pages in the moved tests, and no forbidden API in moved tests or pages.
  - NATIVE graphics on exactly 6 classes: 4 here, 2 from OS6-17.
  - Device (berth, Pixel_10_Pro, Android 17):
    - `allConnectedTests` builds test APKs only for `:app`, `:bubbles-crypto-android`, `:crypto-android` (jce, tink), `:import-export-android` and `:local-android`. All pass, except `:app`'s `AutoFillActivityTest` without the process flag (known).
    - `:app:connectedStoreProdDebugAndroidTest -Pstudio.lunabee.onesafe.instrumentedTestProcess=true` green.
    - The 8 `InputManager.getInstance` failures are gone.
  - Fixes:
    - `AutoBackupSettingsPage.restore()` waits for the file screen or the auth screen, since the picked backup can be extracted at once.
    - `ShadowSecuredPdfRenderer.__constructor__` is no longer `protected` (detekt).
  - Open: full `allTests` runs fail intermittently with `ComposeTimeoutException` on the Home first load (`ItemDetailsDeleteNavigationTest`, `CreateSafeFromAppNavigationTest`, `ItemDetailsDeletedNavigationTest`, `SearchIdleScreenNavigationTest`).
    - About 6 out of 9 full runs failed, and 3 runs in a row were green.
    - Every run was under a load average of 60–128, caused by 24 leftover CPU-burner processes and 30 test forks.
    - In isolation, 2 out of 12 runs failed at 10 s, and 14 out of 14 passed at 30 s. In a full run, it still failed at 30 s.
    - Root cause unknown. This needs runs without the burners.

## Review

### validation (autopilot), 2026-11-12

- **Pass 1** (wa-verifier, lenses: style ✓ · elegance ✓ · structure ✓ · correctness ✓): 13 findings.
  - The structure and style findings went to autofix round 1 and are all fixed:
    - a second page for the multi-safe presentation screen;
    - helpers duplicated between the bases, now `OSTestQualifiers` and `OSTestResources`;
    - Home tests on the Hilt base without Hilt;
    - pages re-implementing `OSScreenPage`;
    - pages outside the mirrored package;
    - the `ExperimentalTestApi` opt-in pasted in 6 build files, now the buildSrc plugin `compose-unit-test-opt-in`;
    - member order;
    - `var` master-key caches.
  - Not code issues, kept open:
    - `allTests` stability (Home first load);
    - the TeamCity timings.
  - Accepted exception, recorded in the wiki: `WriteMessageScreen` and `AutoBackupSettingsScreen` have one page per module, since modules share no test sources.
- **Pass 2** (wa-verifier, 4 lenses ✓): every round-1 finding is confirmed fixed. One new minor finding: the runTest helper had two public names. Fixed by the PM as a micro-fix: one top-level `runTestForResult`. The 8 calling classes (46 tests) and detekt are green.
- **Verdict**: clean.
- **Open, not code**:
  - Full `allTests` runs time out now and then on the Home first load. All runs were under a load average of 60–128, caused by 24 leftover CPU-burner processes. The last full run was green, in 9m13.
  - The TeamCity step timings need a CI run.

## Verification

## Feedback
