# Android tests

Navigation tests (OS6-17) and screen, component, migration and use-case tests (OS6-18) run on the JVM under Robolectric, not on a device. Device (`androidTest`) tests stay only where a real Android runtime is the point: autofill (`AfItemListScreenTest`, `AutoFillActivityTest`), SqlCipher (`Start/FinishSetupDatabaseEncryptionUseCaseTest`, `SqlCipherDBManagerTest`), AndroidKeyStore (`EncryptedDatastoreTest`), crypto providers (`ChachaPoly*CryptoEngineTest`, `:bubbles-crypto-android`), and the `DocumentsProvider` (`BackupsProviderTest`).

## Where tests run

| Kind | Source set | Task | Runner |
|---|---|---|---|
| Unit, navigation, screen | `src/test` | `./gradlew allTests` | Robolectric, JVM |
| Device | `src/androidTest` | `./gradlew allConnectedTests` | emulator |
| Device, managed | `src/androidTest` | `./gradlew allManagedDeviceTests -Pandroid.experimental.androidTest.numManagedDeviceShards=2 -Pstudio.lunabee.onesafe.instrumentedTestProcess=true` | Gradle Managed Device `pixel6Api36` (Pixel 6, API 36, headless AVD) |

- Root `gradle.properties` sets `studio.lunabee.testBuildType=debug`: `allTests` runs the debug unit-test variants. `:app:testStoreProdReleaseUnitTest` exists only with `-Pstudio.lunabee.testBuildType=release`.
- Device tests that cross processes (autofill, DB setup) need `-Pstudio.lunabee.onesafe.instrumentedTestProcess=true` (process names collapse to `:main`).
- `allConnectedTests` only wires modules that still have files under `src/androidTest*`: a module with no device test builds no test APK.
- `allManagedDeviceTests` selects the same modules and variants as `allConnectedTests`, with tasks named `pixel6Api36<Variant>AndroidTest`. The device is declared by `setupManagedDevices()` in `buildSrc` (`systemImageSource = "aosp-atd"`). It also disables animations for every instrumented run of the module, connected devices included. Never use `pixel6Api36Check` or `allDevicesCheck`: they run every variant.
- detekt analyses `src/test` too.
- CI (TeamCity Pull Request build, step "Tests") runs `allTests` with `-Pstudio.lunabee.testBuildType=release`, so `:app` runs `:app:testStoreProdReleaseUnitTest`. Reproduce a CI-only unit test failure with that property, and run the whole module: some failures only show in the shared JVM.

## Random test config (seed)

`OSTestConfig` (`:common-test`) draws a seed, and from it `random`, the item layout, the camera system and the extra safe ids. Locally the seed is `Random.nextInt()` on every run. `TestConfigTest.export_test_config` prints the config as JSON (`"seed": …`) in the test output.

- **Find the CI seed**: the step "Inject test random seed" runs `ci/set_test_seed.py %SET_TEST_SEED_ARGS%` from `oneSafe6_Android/` and logs `Use seed <n> for testing` (`teamcity run log <id> --raw | grep "Use seed"`).
- **Replay it locally**: `cd oneSafe6_Android && python3 ci/set_test_seed.py --seed <n>`. The script rewrites the seed line in `OSTestConfig.kt`: revert that file afterwards, never commit it.
- **Pin it on CI**: the job parameter `SET_TEST_SEED_ARGS` (empty by default, so a random seed) is passed to the script: `teamcity run start LunabeeStudio_Android_OneSafe_PullRequest --branch pull/<pr> -P SET_TEST_SEED_ARGS="--seed <n>"`.

## Harness

- `:common-test-robolectric` (generic, never depends on `:app`):
  - `OSActivityUnitTest<A>` (extends `OSHiltUnitTest`): launches the activity, screen qualifier `w411dp-h891dp`, EmojiCompat on a direct executor, biometric reported absent. Prints every compose root to stdout on failure (lands in the JUnit XML `system-out`). Helpers: `runActivityTest(intent, …)`, `awaitCondition`, `grantPermissions`, `deliverNextStartedIntent()`.
  - `OSComposeUnitTest`: base for a composable under test without an activity under test (`runComposeTest { setContent … }`, `runActivityComposeTest(FragmentActivity::class.java)` when the screen needs one). Same `w411dp-h891dp` qualifier, compose tree on failure, window put in touch mode as on a device. `OSComposeHiltUnitTest` adds `HiltTestApplication`; the concrete test keeps its own `HiltAndroidRule`.
  - `OSHiltUnitTest`: plain Hilt tests (data migrations, use cases). Base of every Hilt Robolectric test, so all of them get an in-memory `AndroidKeyStore` (`FakeAndroidKeyStoreProvider`), emptied before each test by `FakeAndroidKeyStoreRule`.
  - `runTestForResult { … }` (top-level): `runTest` that returns what its block computed.
  - `page/OSPage`, `OSScreenPage`: base of every page; `XPage(ui).assertShown()` returns the page. Waits bounded at 10 s, `pressBack` through Espresso, `pressBackAndAssertExit`.
- `:app` `src/test`: `OSMainActivityTest`, one `*Page` per screen in the screen's mirrored package, shared by navigation and screen tests (one screen is never driven two ways). `:app:help` `src/test`: `OSHelpActivityTest` + help pages. Library modules (`:app:core-ui`, `:app:common-ui`, `:ime-android`, `:import-export-android`) keep their pages in their own `src/test`. Modules share no test sources, so a screen tested both in its own module and from `:app` (`WriteMessageScreen`, `AutoBackupSettingsScreen`) has one page per module, each in the mirrored package.
- `:dependency-injection:test-component`: SqlCipher built lazily (its native library does not load on the JVM).

## Rules for a test

- Tests talk to pages only. Finders (`hasTestTag`, `hasText`, `onNode`, `onAllNodes`) and `waitUntil` live in `*Page.kt` / `OSPage.kt`.
- No `Thread.sleep`, real `delay`, `runBlocking`, `UiDevice`, `KeyboardHelper` (no IME under Robolectric).
- Intents to other apps (camera, chooser) are stubbed with Espresso-Intents `intending` (`espresso-intents`); nothing else starts.
- `startActivity` on the singleTask `MainActivity` is not delivered by Robolectric: capture it and re-deliver with `deliverNextStartedIntent()`.

## Robolectric pitfalls (solved, keep in mind)

- **Dialog with a text field** relayouts forever on displays wider than the 320dp dialog width (main thread loops in `performTraversals`, then OOM). Run such tests with `@Config(qualifiers = OSTestQualifiers.DialogTextField)` (`w320dp-h891dp`).
- **SDK pins cost a boot**: a class `@Config(sdk = [...])` other than the module default makes Robolectric load and instrument a second android-all jar in that fork (`MigrationFromV3ToV4Test` dropped its SDK 32 pin: 23 s on CI to 0.1 s). Pin only to cover an `SDK_INT` branch. The module default is Robolectric's (SDK 37), or a module-wide `src/test/resources/**/robolectric.properties` (`:app` and `:import-export-android` at 32, among others).
- **Slow first test** of a module or fork is the Robolectric, Hilt and Compose boot (3 to 25 s on CI). Its siblings take 0.1 s. Fewer forks means fewer boots.
- **Bitmaps and text layout** are fake in legacy graphics mode: tests that read pixels or measure text need `@GraphicsMode(NATIVE)` on the class. Current list: `OSImageTest`, `OSSafeItemTest`, `IconUseCasesTest`, `ItemEditionDataManagerColorPickerTest`, `ItemFormUrlMetaDataNavigationTest`, `ItemFormScreenCapturePhotoTest`. Keep the rest on default graphics.
- **Nothing is drawn** unless asked: a Coil painter never requests its size, so pages call `drawWindow()` before waiting on a loaded image.
- **Touch mode**: injected touches skip the view root, so the window stays out of touch mode and `clearFocus` hands focus straight back. `OSComposeUnitTest` enters touch mode first.
- **Popups** (tooltips) are outside compose input injection: dispatch a `MotionEvent` to the popup window.
- **No PDF engine**: `PdfRenderer` sees an empty document; `ShadowSecuredPdfRenderer` (in `:app` tests) stands in for a protected PDF.
- **Absence checks** pass vacuously on a screen that is not there yet: assert the screen is shown (or the first composition committed) before asserting a node is absent; a scrolled-out lazy item is disposed, so check it as gone.
- **`FileProvider`** caches its path strategy statically per JVM while each test has its own cache dir: `OSActivityUnitTest` clears it on release.
- **`@BindValue` in an abstract test base is ignored**: Hilt scopes it to the declaring class. Declare it in each concrete test, or bind the fake in a test `@InstallIn` module (an `@Provides` wins over an `@Inject` constructor; `:app:help` does this in `HelpTestModule`).
- **Async results on real IO threads** arrive between UI actions: pages wait for loaded content (`HomePage.awaitDataLoaded()`, sheet gone, new node shown) before clicking.
- **Main looper drained after each test**: `AndroidUiDispatcher.Main` (paging-compose) lives for the whole test JVM and stops for good if Robolectric drops its pending message between tests. `DrainMainLooperRule`, applied by `OSHiltUnitTest` and `OSComposeUnitTest`, idles the main looper when a test finishes. A Robolectric test that builds its own runner or rules outside these bases adds the rule itself.
- **Keystore never removed**: the fake `AndroidKeyStore` stays registered between tests. Work started by a test (the login screen's auto-destruction password encryption, on the crypto dispatcher) can finish after it, and threw `KeyStoreException` once the provider was gone; the next test's `runTest` reported it. `FakeAndroidKeyStoreRule` runs before every `@Before`, `OSHiltTest.injectAndInit` included.
- **Flaky tests** are tracked in [[flaky-tests]]: read it before fixing one, add to it after.
- After a test dependency change, stale KSP/Hilt outputs can fail with "missing generated file": rerun `kspStoreBetaDebugUnitTestKotlin` and `hiltJavaCompileStoreBetaDebugUnitTest` with `--rerun --no-build-cache`.

## Links

- Tasks: OS6-17 navigation tests, OS6-18 screen tests (sprint "Speed up Android connected tests"). CI and managed devices: OS6-19.
