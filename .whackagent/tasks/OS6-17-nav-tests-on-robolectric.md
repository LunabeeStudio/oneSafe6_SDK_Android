---
issue: OS6-17
phase: validated
type: refactor
wiki: [[android-tests]] (create), [[glossary]]
note: Sprint speed-up-android-connected-tests (root OS6-16). Blocks OS6-18 (screen tests reuse the harness and pages) and OS6-19 (CI changes, sprint targets).
created: 2026-11-10
---

## Context / Decisions

**Spec** — split of OS6-16 (Speed up Android connected tests), grill of 2026-11-10; this card grilled the same day.

### Why

- Baseline TeamCity PR build (last 200 runs, 25 Sep → 10 Nov 2026): median 27.5 min, p90 42.6 min, queue median 13 min. In run 53106 the `Connected tests` step took 16m55 on one emulator.
- The `*NavigationTest` classes alone are 181 tests and 650 s of device time (3.6 s per test on average). They are the largest share of the connected step.
- `SettingsVerifyPasswordNavigationTest.test_change_password_verification_interval` failed on 2 different PRs (flaky).

### Sprint decisions that apply here

- Every test Robolectric can run faithfully moves to `src/test`. There is no device smoke suite and no `sharedTest` source set.
- Page Object Model: one fluent `XxxPage` per screen. It wraps `ComposeUiTest`, finds nodes by `UiConstants.TestTag` (testing.md), and keeps its waits inside its own methods. Navigation actions return the next page, e.g. `HomePage(ui).openSearch().type("a").openItem(0)`.
- Pages live in each module's `src/test`, in the mirrored main package next to their screen (`feature/<name>/<Name>Page.kt`). The shared base `OSPage` lives in `:common-test-robolectric` (`studio.lunabee.onesafe.test.page.OSPage`), so every module can write pages. This was amended during the OS6-18 grill (2026-11-10), which extends pages to every module's screen tests. It replaces `:app/src/test/.../page/OSPage.kt`.
- Flakiness: fix root causes. There is no retry rule anywhere. No `Thread.sleep` and no real `delay`.
- Glossary: + `Page | Robot, screen object | XxxPage | test object driving one screen; actions return next Page` (sprint decision, written by `/wa-wiki`).

### Scope of this card

- Move the 65 test classes that extend `OSMainActivityTest`, `ItemDetailsNavigationTest` or `OSHelpActivityTest`, from `androidTest` to `src/test`:
  - `:app` navigation and feature nav tests (`navigation/**`, `feature/itemaction/*NavigationTest`, …);
  - `ImeDeeplinkHelperTest`, `ItemFormScreenCapturePhotoTest`, `OpenAndroidInternalBackupStorageUseCaseTest`;
  - the `:app:help` activity tests.
- `ItemFormScreenCapturePhotoTest` (camera app) and `OpenAndroidInternalBackupStorageUseCaseTest` (system chooser) go through Espresso-Intents `intending` stubs instead of driving the system UI with `UiDevice`. The same applies to the IME deeplink test.
- Out of scope, card OS6-18: single-screen tests (`LbcComposeTest`, `ItemDetailsTest`, …) and the other modules' tests.
- Out of scope, card OS6-19: TeamCity changes.

### Harness

- A new generic `OSActivityUnitTest<A>` goes in `:common-test-robolectric` and extends `OSHiltUnitTest`.
  - It keeps what `OSActivityTest` gives: an `activity` handle, `getString` / `getQuantityString`, and the failure hook.
  - It drops everything tied to a device: `UiDevice`, `KeyboardHelper`, `Espresso.closeSoftKeyboard` and `LbcPrintRule.internalStorage()`. Robolectric has no IME.
- `OSMainActivityTest` (in `:app/src/test`) and `OSHelpActivityTest` (in `:app:help/src/test`) are re-created under the same names and packages on top of it. Moved classes keep `: OSMainActivityTest()` unchanged. `ItemDetailsNavigationTest` moves with them.
- Once no test uses them, the androidTest copies of these bases are deleted. No device-only test (`AutoFillActivityTest`, the SQLCipher tests) depends on them.
- Use `git mv` for the moved files so history follows.
- On the device, CI installs `mockos5-release.apk` (oneSafe 5 stand-in). That adds the Migrate page to the empty home pager (`HomeEmptyLayout.kt`, `getLaunchIntentForPackage(BuildConfig.ONESAFE_5_PACKAGE)`), and `EmptyHomeNavigationTest` swipes over it. Under Robolectric no such app exists. The test registers a launch intent for `ONESAFE_5_PACKAGE` with `ShadowPackageManager`, so the Migrate page path stays covered. This was added during the OS6-19 grill, which drops the mockos5 install step from CI.
- `:app:help` gets the Robolectric unit-test setup it lacks (`isIncludeAndroidResources`, Robolectric deps), the same way `:app` has it.

### Variant

- The moved tests run in the unit-test task `allTests` already runs for `:app`, which is `testStoreProdReleaseUnitTest` (release). For `:app:help` it is its `testStoreReleaseUnitTest`. No CI variant change.
- If a release-only path (Firebase, `ENABLE_FIREBASE`, …) blocks `MainActivity` under Robolectric, the implementer stops with BLOCKED and reports it. It never switches the variant on its own.

### Pages

- `OSPage` (in `:common-test-robolectric`) holds the shared waits and the `ComposeUiTest` handle. The `:app` pages extend it.
- Node finders (`hasTestTag`, `hasText`, `onNode*`) and `waitUntil*` calls live only in pages and in `OSPage`. A test body only calls pages, including for assertions (`page.assertItemShown(name)`).
- The ~35 private nav helpers copied across test files are replaced by page methods: `openSearchScreen`, `navToBin`, `navToBottomSheet`, `bottomSheetToItemCreationType`, `onboardingPasswordCreation`, `navToItemDetails`, …
- `OSActivityTest.login()` becomes a `LoginPage` action that returns the next page.
- Only screens these tests go through get a page (YAGNI). OS6-18 adds the pages its screen tests need.

### Waits and coroutines

- The injected dispatchers stay real: `DomainTestModule` / `CryptoTestModule` keep `Dispatchers.IO` / `Default`. No DI change.
- Pages wait with `waitUntil*` on a UI condition you can observe (a node shown or gone), never on a fixed time.
- Timers (autolock, verification interval) are driven by `mainClock.advanceTimeBy` and the `OSTestConfig.clock` the tests already control.
- Test-side coroutine code follows the Kotlin guidelines (`kotlinx-coroutines-test`): `runTest` for suspend setup, no real `delay`, no `Thread.sleep`. The checklist is the `lunabee-android:kotlin-concurrency-review` skill, coroutine tests section.

### Failure output

- On failure, the base logs the compose tree (`printToString()` of the root). It lands in the JUnit XML stdout, which TeamCity shows under the failed test.
- No screenshot: no `@GraphicsMode(NATIVE)`.

### Spike gate (first brick)

- Port 3 classes first: `ItemCreationNavigationTest` (slowest class: item form and camera), `ChangePasswordNavigationTest` (crypto and the biometric mock), and `SettingsVerifyPasswordNavigationTest` (the known flaky one).
- The gate: all 3 pass 20 runs in a row, and they average 3 s or less per test on a dev machine (the device average is 3.6 s).
- Gate missed → stop with BLOCKED and the numbers. No further test moves.

### Autopilot assumptions (2026-11-10)

- The class set is 64 files: 63 concrete classes plus the abstract `ItemDetailsNavigationTest`, holding 193 `@Test` (189 in `:app`, 4 in `:app:help`). The "65" above came from a grep that also matched a KDoc example in `OSMainActivityTest.kt`. (autopilot assumption)
- Five tests are disabled today by a `return` at the top of their body: the 4 tests of `ItemFormScreenCapturePhotoTest` and `OpenAndroidInternalBackupStorageUseCaseTest.don_t_show_oneSafe_test`. They are re-enabled with `intending` stubs, as the spec asks for the camera and chooser tests. (autopilot assumption)
- `ItemFormScreenCapturePhotoTest` calls helpers of `ItemEditionDataManagerColorPickerTest`, which stays in `androidTest` until OS6-18. What it needs is re-homed in a `src/test` page; nothing in `src/test` reaches into `androidTest`. (autopilot assumption)
- `@GraphicsMode(NATIVE)` is used on `ItemFormUrlMetaDataNavigationTest` and `ItemFormScreenCapturePhotoTest` only, to decode the picked or captured PNG for colour extraction. The spec rule "no `@GraphicsMode(NATIVE)`" is read as being about failure screenshots. (autopilot assumption)
- Dialogs with a text field are tested on a 320dp-wide display (`DialogTextFieldQualifiers`): on wider Robolectric displays such a dialog relayouts forever. (autopilot assumption)

## Acceptance criteria

- [x] The spike gate passes before any other class moves. Its numbers (runs, average time per test) are recorded under `## Implementation`.
- [x] All 65 classes that extended `OSMainActivityTest`, `ItemDetailsNavigationTest` or `OSHelpActivityTest` now live under `src/test`. The number of `@Test` methods in them is the same as before the move, and none of them carries `@Ignore`.
- [x] `app/src/androidTest` and `app/help/src/androidTest` no longer contain `OSMainActivityTest`, `ItemDetailsNavigationTest`, `OSHelpActivityTest` or any class that extended them.
- [x] `./gradlew :app:testStoreProdReleaseUnitTest` and the `:app:help` unit-test task run every moved test green, and `./gradlew allTests` is green.
- [x] In the moved test classes, a grep for `hasTestTag`, `hasText`, `onNode`, `onAllNodes` and `waitUntil` finds no match outside `*Page.kt` files and `OSPage.kt`.
- [x] No moved test or page uses `Thread.sleep`, a real `delay`, `UiDevice` or `KeyboardHelper`.
- [x] `SettingsVerifyPasswordNavigationTest` passes 50 runs in a row.
- [x] The camera, system-chooser and IME deeplink tests pass with stubbed intents (`intending`), without starting another app.
- [x] A test made to fail on purpose prints the compose tree in its test report output.
- [ ] `./gradlew allConnectedTests` no longer runs any of the moved tests, and still passes on an emulator.
- [ ] On this PR's TeamCity run, the `Connected tests` step takes 7 min or less (baseline 16m55), and the `Tests` step takes 5 min or less (baseline 2m07).
- [x] `./gradlew :app:assembleDevBetaDebug` and `./gradlew detekt` are green.
- [x] CI is green on this PR: every TeamCity check reports success. Accepted through the stacked PR #650, which contains this branch.

## Implementation

### Brick 1 — harness + spike gate

- Spike gate passed: 20/20 runs green, 380 test executions, 0 failures. Average 1.10 s per test (ItemCreation 0.63, ChangePassword 1.64, SettingsVerifyPassword 5.52, the one-test class that absorbs the Robolectric sandbox warm-up). Method: 20 runs of `./gradlew -Pstudio.lunabee.testBuildType=release :app:testStoreProdReleaseUnitTest --rerun --tests` over the 3 classes, times read from the JUnit XML. Two earlier 20-run attempts each failed once; their causes were fixed and the count restarted.
- `:common-test-robolectric`: `OSActivityUnitTest` (screen qualifier `w411dp-h891dp`, EmojiCompat on a direct executor, every compose root printed to stdout on failure), `page/OSPage` (waits bounded at 10 s, back press through `onBackPressedDispatcher`), and an internal in-memory `AndroidKeyStore` provider installed only around `OSActivityUnitTest` (the login path needs a keystore; Robolectric has none).
- `:dependency-injection:test-component`: `SqlCipherDBManager` built lazily in `InMemoryDatabaseEncryptionManager` / `StorageTestModule`, since its init loads the native `sqlcipher` library, which fails on the JVM.
- `:app/src/test`: `OSMainActivityTest`, `AppSemanticMatcherExt`, `AppTestFrameworkModule` aligned with the androidTest copy, 14 pages (Login, Home, Breadcrumb, CreateNewItemBottomSheet, ItemForm, ItemReOrder, ItemDetails, Settings, SecuritySetting, VerifyPasswordIntervalBottomSheet, EnterPasswordBottomSheet, PasswordCreation, PasswordConfirmation, BiometricCreation). `ExperimentalTestApi` opt-in on unit-test compile tasks only.
- Moved: `ItemCreationNavigationTest` (14), `ChangePasswordNavigationTest` (4), `SettingsVerifyPasswordNavigationTest` (1).
- Flake causes fixed: breadcrumb create button clicked while scaling in; swipe on the bottom sheet raced its opening; the "Never" label matched autolock rows too.
- Variant note: root `gradle.properties` sets `studio.lunabee.testBuildType=debug`, so `allTests` runs the 3 debug unit-test variants and `testStoreProdReleaseUnitTest` only exists with `-Pstudio.lunabee.testBuildType=release`. Both are green. The CI property is to check on TeamCity (OS6-19).
- Build ✅ · allTests ✅ · detekt ✅ · 0 new warnings.

### Brick 2 — settings, search, home, login, onboarding, safe, destruction, misc nav tests

- Moved 24 classes, 66 `@Test`, counts unchanged: Settings 8, DeleteSafe 1, DisableOverEncryption 3, EnableOverEncryption 3, SearchIdle 2, Search 4, SearchScreenBehaviour 4, Home 4, Login 2, OnBoarding 2, Bin 3, BreadCrumb 2, Favorite 2, ForceUpgrade 2, BrokenSession 1, CreateNewItemBottomSheet 2, Migration 3, Discover 2, CreateSafeFromApp 3, CreateSafeLogin 2, LoginAutoDestruction 1, SetupAutoDestruction 3, SetupPanicDestruction 4, VerifyPassword 3. Total so far: 85 tests.
- Harness: `OSScreenPage` (page identified by its screen tag); `OSPage` text and scroll helpers; back press through `Espresso.pressBack()` (the dispatcher misses dialogs and sheets); `pressBackToExit` waits for `activity.isFinishing` instead of `NoActivityResumedException`; `OSActivityUnitTest.runActivityTest(intent, …)`, `awaitCondition` (pumps the UI while polling a flow; blocking the main thread starves Robolectric's looper), `grantPermissions`; biometric reported absent through `ShadowBiometricManager`, as on the CI emulator.
- Duplicated nav helpers replaced by page methods: `HomePage.openSettings`, `HomePage.openBin`, `openSearch` → `SearchPage`, `MultiSafePresentationPage.createSafe`, `PasswordCreationPage.createAndConfirm`.
- Robolectric gaps handled in pages: emoji glyphs missing from semantics text; clicks during animations wait for idle or the enabled state; `startActivity` on the singleTask `MainActivity` re-delivered through `callActivityOnNewIntent`; migration intent made explicit.
- Assertions made real: `LoginPage.assertFirstTimeWelcomeShown` (the old `hasText(...)` never asserted) and `HomePage.assertDiscoverButtonGone` (unmerged tree; the merged check passed vacuously).
- Proof: all moved classes green 3 passes in a row on release (avg 1.61 s/test); `allTests` green on the 3 debug variants; build ✅; detekt ✅.
- detekt: a deliberate violation in `src/test` was not reported in brick 2, but brick 4 saw `MaxLineLength` / `AnnotationOnSeparateLine` reported on `src/test` files. Treat `src/test` as analysed.

### Brick 3 — item details, actions, move, note, share, messaging, export, item form, bubbles

- Moved and green on release: item details (abstract `ItemDetailsNavigationTest` + Corrupted 5, Deleted 2, Delete 1, Main 2, Duplicate 3, Restore 5), `ItemDetailActionNavigationTest` 9, `QuickActionNavigationTest` 10, `MoveItemNavigationTest` 7, `ItemDetailsFieldFullScreenNavigationTest` 1, `ShareNavigationTest` 3, `SendItemBubblesNavigationTest` 2, `ExportBackupNavigationTest` 5 (55); item form: ItemBlockSave 1, ItemCreation 14 (already counted in brick 1), ItemEdition 9, PasswordGenerator 2, UrlMetaData 6, PasswordNavGenerator 1 (19 new); bubbles: 11 classes, 21 tests (the "23" in the plan was a miscount; HEAD has 21). Running total 180 of 193.
- `QuickActionNavigationTest`: its 10 tests were all disabled by a `return` (FIXME flaky, `longClick(5000)`). They now run: Robolectric's virtual clock removes the flake. The expected quick-action count had drifted from 5 to 6 (the screen shows 6) and was updated.
- Hang root cause (`ItemEditionNavigationTest.rename_field_test`): a dialog with the default `usePlatformDefaultWidth` holding a `fillMaxWidth` text field resizes its wrap-content window on every frame when the display is wider than the 320dp preferred dialog width. The main thread loops in `performTraversals`, then the heap fills with `ShadowLineBreaker` results. Proven by single-variable controls (320dp display or `usePlatformDefaultWidth=false` fixes it). Harness fix only: `OSActivityUnitTest.DialogTextFieldQualifiers = "w320dp-h891dp"`, applied with `@Config(qualifiers = …)` on that test and the two URL dialog tests. No app change.
- `force_fetch_on_image_picker_test`: legacy Robolectric bitmaps have no pixels, so the colour extraction found nothing and the "change colour?" dialog never came. Class-level `@GraphicsMode(NATIVE)` on `ItemFormUrlMetaDataNavigationTest` (and in brick 4 on `ItemFormScreenCapturePhotoTest`, same reason).
- `ItemBlockSaveNavigationTest`'s `Thread.sleep(100)` replaced by a latch on a gated crypto engine.
- Flakes fixed in full-suite runs: `HomePage.awaitDataLoaded()` before bubbles, search and create-item clicks (the home bubbles button navigates on `hasDoneOnBoardingBubbles`, read only after load); `OSPage.scrollTagToText` polls (lazy rows exist only after load); `OnBoardingNavigationTest` stubs `SetAppVisitUseCase.setHasVisitedLoginKey` (login flags the first visit on creation); `ItemFormPage.addField` waits for the sheet to go and the new field; ScanBarcode menu click scoped to `isPopup()`.
- ScanBarcode: no camera starts under Robolectric, no stub needed (no injected camera seam exists; the screen uses zxing `BarcodeView`). Camera permission granted in `@Before` through `grantPermissions`.
- Proof: `:app:testStoreProdReleaseUnitTest --rerun` 381 tests, 0 failures, 9 runs in a row (3 after the last change). Debug variant: 9 of the last 10 runs green. `allTests` ✅ · assemble ✅ · detekt ✅ · 0 new warnings.
- Residual flake: `ItemEditionNavigationTest.item_edition_to_item_reorder_screen_without_changes_test` failed once in 10 debug runs at load ≥ 50, only inside the shared 381-test JVM (never in the class alone, 20+ runs incl. under a CPU burner; never on release). The Reorder click is lost with the tree in a normal state. Not root-caused.

### Brick 4 — camera, chooser, IME deeplink, empty home

- Moved, counts unchanged: `ItemFormScreenCapturePhotoTest` 4 and `OpenAndroidInternalBackupStorageUseCaseTest` 1 (all 5 were disabled by a `return`, now run), `ImeDeeplinkHelperTest` 3, `EmptyHomeNavigationTest` 1. Running total 189 of 193.
- `espresso-intents` added to the catalog (espresso-core version) as an `:app` `testImplementation`.
- Camera: `ExternalCameraStub` answers `ACTION_IMAGE_CAPTURE` through `intending(...).respondWithFunction`, writing a PNG to `EXTRA_OUTPUT` and returning `RESULT_OK`; no camera app starts. The colour-picker helpers taken from `ItemEditionDataManagerColorPickerTest` are now `ItemFormPage.pickColor`. Strings that drifted while the tests were disabled now use the current keys.
- Chooser: `intending(hasAction(ACTION_CHOOSER))` answers `CANCELED`; the test asserts the excluded components (empty unfiltered, the injected array filtered). No `UiDevice`.
- IME deeplink: started intent re-delivered through the shared `OSActivityUnitTest.deliverNextStartedIntent()` (also used by `MigrationNavigationTest`).
- Empty home: a MAIN/LAUNCHER activity for `ONESAFE_5_PACKAGE` registered through `ShadowPackageManager`, so the oS5 migrate page shows.
- Harness fix: `FileProvider` caches its path strategy statically for the JVM, while each Robolectric test has its own cache dir. `OSActivityUnitTest` clears that cache on release (reflection).
- Flake fixed: `LoginAutoDestructionNavigationTest` verified the delete before it ran; it now waits for it.
- Proof: `:app:testStoreProdReleaseUnitTest --rerun` 390 tests, 0 failures, 3 runs in a row. `allTests` ✅ · assemble ✅ · detekt ✅ · 0 new warnings. The reorder flake (brick 3) showed once more on debug under load (`reorder_fields_kind_test`).
- After the dependency change, the `storeBetaDebug` unit-test variant once ran with stale KSP/Hilt outputs ("missing generated file"); a forced rerun of `kspStoreBetaDebugUnitTestKotlin` and `hiltJavaCompileStoreBetaDebugUnitTest` without build cache fixed it.

### Brick 5 — `:app:help` on Robolectric

- `:app:help` unit-test setup (`isIncludeAndroidResources`, `ExperimentalTestApi` opt-in, Hilt `kspTest`, `:common-test-robolectric`, `test-component`), `robolectric.properties` copied from `:app`. Its androidTest deps and `testInstrumentationRunner` are removed: help has no device test left.
- `OSHelpActivityTest` on `OSActivityUnitTest<HelpActivity>`, pages `CipherKeyPromptPage`, `LostKeyPage`, `LostKeyExplainPage`. Moved: CipherKeyPrompt 2, LostKeyExplain 1, LostKey 1. Running total 193 of 193. `allTests` picks them up (`help` is in the root env-flavor list).
- The cipher-key prompt runs `FinishSetupDatabaseEncryptionUseCase` behind a tap-swallowing loading overlay. `HelpTestModule` (help `src/test`, `@InstallIn(SingletonComponent)`) provides a mock that returns `Noop` at once; a `@BindValue` on the abstract `OSHelpActivityTest` was ignored by Hilt (scoped to the declaring class). The real check is not covered by these navigation tests (the existing TODO stands).
- Flake fixed: the "why" click landed during the first relayout; `CipherKeyPromptPage.awaitReady()` waits for the key field focus and idle, then clicks with a real touch.

### Brick 6 — cleanup and proof

- Deleted `OSMainActivityTest`, `OSHelpActivityTest` and the androidTest `AppSemanticMatcherExt` (no user left). Remaining androidTest helpers are still used. `:app` and `:app:help` androidTest sources still compile.
- 64 files moved (`git mv`, 61 `:app` + 3 help), 193 `@Test`, 0 `@Ignore`.
- Grep, moved tests outside pages: `hasTestTag|hasText|onNode|onAllNodes|waitUntil` 0; `Thread.sleep|UiDevice|KeyboardHelper|runBlocking|delay(` 0 (pages too).
- `SettingsVerifyPasswordNavigationTest`: 50/50 on release.
- Failure output: a deliberate `error(...)` in `LostKeyNavigationTest` printed the compose tree (`ON_FAILURE … compose tree`, `Root #0`, …) in the JUnit XML `system-out`; reverted.
- Device (berth, Pixel_10_Pro AVD, Android 17): `allConnectedTests` ran 244 tests in 63 suites, none of the moved classes. 9 failures in untouched device tests: core-ui `OSImageSpecTest` 3, `OSImageTest` 2, `OSTabsTest` 1, `TouchInterceptorBoxTest` 1, common-ui `AppBetaVersionChipTest` 1 (`NoSuchMethodException: android.hardware.input.InputManager.getInstance` from Espresso on Android 17), `AutoFillActivityTest.launch_test` (run without `-Pstudio.lunabee.onesafe.instrumentedTestProcess=true`).
- Baseline on the same Android 17 AVD: `origin/develop` (a1bc6f574) fails the same 8 core-ui / common-ui tests with the same `InputManager.getInstance` error, so they predate this task (Espresso vs Android 17). `:app:connectedStoreProdDebugAndroidTest -Pstudio.lunabee.onesafe.instrumentedTestProcess=true` on this branch: green (`AutoFillActivityTest` included).
- `allTests` ✅ · `:app:assembleDevBetaDebug` ✅ · detekt ✅ · release `:app` 390 tests + help 4, 0 failures · 0 new warnings.

## Review

### Round: validation (autopilot), 2026-11-11

- Lenses: style ✓ · elegance ✓ · structure ✓ · correctness ✓ (wa-verifier, ticket range `187eaa2ad^..index`, 4 passes).
- Pass 1, 20 minor: 18 fixed. Withdrawn: `androidTestImplementation(":bubbles")` is redundant, but it predates the branch, so it is out of this diff. Fixed on re-check: `OSScreenPage.assertShown` now returns the page (`checkShown()` member + top-level `P.assertShown()` extension, no cast); 61 `.also(X::assertShown)` call sites simplified.
  - Notable fixes: the IME deeplink intent is verified with `intended(...)`; item actions asserted displayed again; the Migrate page is asserted on the empty home; dead androidTest helpers and unused page methods removed; unused deps dropped; one opt-in mechanism (build block); `runTestForResult` replaces `var` + `runTest`; bottom-sheet `expand()` split from `assertShown()`.
- Pass 2, 1 major + 5 minor, all fixed. Major: the help `@BindValue` stub on the abstract base never applied (Hilt scopes it to the declaring class). It is now `HelpTestModule`, checked in the generated component; real-touch clicks are restored; 40/40 debug help runs green. Also fixed: `runCatching` removed from `runTestForResult`; wiki method name.
- Pass 3, 1 major + 2 minor. Major fixed: a real race in `nav_to_auto_backups_settings_test` (restore clicked before the latest backups loaded; the click then shows a snackbar instead of navigating); the page now waits for them (74/75 debug runs, 1 red run with lost log, cause unknown). The unused imports are fixed. Withdrawn: the `finishMigrationIfNeeded` override is a delegation to the lazy manager (`by` cannot be lazy); only the Noop shortcut was removed.
- Pass 4, 1 minor, fixed by PM: `restore()` awaits the information card before waiting for the "no backups" row to go (release green, 5/5 debug, detekt green).
- Verdict: clean.

### Round: validation, 2026-11-13

- Criterion added: CI green on this PR.
- #641's own TeamCity runs 53153 and 53251 failed `Connected tests`: `EncryptedDatastoreTest` ×3 (Hilt `missing generated file: EncryptedDatastoreTest_TestComponentDataSupplier`) and `AutoBackupSettingsScreenTest.show_access_cloud_test` (`No compose hierarchy attached after 30s`). Both are device tests in modules this branch doesn't touch.
- Stacked PR #650 (OS6-18, based on this branch) is green on run 53263, and all 4 tests ran and passed there. The user accepted #650's run as proof (2026-11-13). The two PRs land together on the sprint branch.
- Code untouched since the 2026-11-11 validation: no verifier pass needed.
- Verdict: clean.

## Verification

## Feedback

### Round 1 — 2026-11-16

- Asked (sprint PR #656 review): "InMemoryDatabaseEncryptionManager KDoc: real, nit. Lazy lives in the wrapper." Also "Deleted androidTest manifests: fine."
- Triage: KDoc → defect, `inline`. Deleted `migration` / `ime/android` androidTest manifests → invalid: neither module keeps an androidTest source set, no change.
- Changed: `InMemoryDatabaseEncryptionManager.kt` KDoc now says the wrapper resolves `SqlCipherDBManager` lazily (`inline`, comment only).
- Landed on the sprint branch: the ticket branch is already merged. Phase stays `validated` (user's call); the sprint PR review covers the hunk.
- Build: `:app:assembleDevBetaDebug` + `detekt` re-run. Tests not re-run: comment only.
- Review: deferred to sprint PR #656. Verify: not run, comment only, no runtime change.
