# CLAUDE.md — oneSafe6_Android

This file extends the root `CLAUDE.md`. Read that first; this one is specific to the Android app and every Gradle module under `oneSafe6_Android/`.

## Coding conventions

Kotlin conventions for every Android module (see root `CLAUDE.md` → *Coding conventions*):

@../.lunabee/agents/conventions/style.md
@../.lunabee/agents/conventions/elegance.md
@../.lunabee/agents/conventions/architecture.md
@../.lunabee/agents/conventions/compose.md
@../.lunabee/agents/conventions/testing.md

## Role in the product

`oneSafe6_Android/` contains **every Android Gradle module** — the `:app` itself, all the library modules, Compose feature modules, Hilt DI glue, crypto backends, the IME, the widget, lint-check plugins, and the benchmarks. KMP modules live in a sibling folder (`oneSafe6_KMP/`) and are consumed here as plain `jvm()` Gradle dependencies via `projects.oneSafe6KMP.*`.

The module layout is **physically grouped** (one folder per domain concern like `bubbles/`, `import-export/`, `messaging/`, `crypto-android/`) but **flat in Gradle**: every module is declared at the root of the project path (`:app`, `:app:login`, `:bubbles`, `:bubbles-crypto-android`, `:import-export-android`, `:import-export-domain`, `:messaging`, …). The root `settings.gradle.kts` sets each `project().projectDir` explicitly to wire the two views together. When you see a Gradle coordinate like `:bubbles-crypto-android` in a dependency list, the actual source lives at `oneSafe6_Android/bubbles/crypto-android/`.

## Module map

**`:app`** (Gradle `application`, `namespace = "studio.lunabee.onesafe"`) — the entry point. Hilt `@HiltAndroidApp` on `OneSafeApp`, Compose navigation, WorkManager configuration, FlorisBoard bootstrap. Inside `:app/` there are several app-level library sub-modules:

- `:app:core-ui` — design system / core composables. Published artifact (`onesafe-publish`).
- `:app:core-ui:checks` — lint-check plugin for `:app:core-ui`.
- `:app:common-ui` — shared UI widgets and navigation-type adapters.
- `:app:common-ui:checks` — lint-check plugin for `:app:common-ui`.
- `:app:login`, `:app:settings`, `:app:migration`, `:app:help`, `:app:message-companion` — Compose feature modules. Several of these carry an `environment` flavor dimension (`dev` / `store`).

**Domain / data layer**:

- `:local-android` — Android-specific local storage glue (Hilt providers, file/icon `Context`-backed datasources, Proto-DataStore wiring) sitting on top of the KMP Room database in `:oneSafe6_KMP:local-room`.
- `:local-proto` — Proto-DataStore schemas for local preferences (Google `protobuf-kotlinlite`).

Domain, repository, remote, common utils, and crypto proto live in `:oneSafe6_KMP:{domain,repository,remote,common,crypto-proto}`. Consumers depend on them via `projects.oneSafe6KMP.*`.

**Crypto**:

- `:crypto-android` — Android crypto implementation. **Two flavors** in a `crypto` dimension: `jce` (default, BouncyCastle + Conscrypt) and `tink` (Google Tink). Published as `jceRelease` (see `build.gradle.kts` → `publishing { singleVariant("jceRelease") }`). Implements the `:oneSafe6_KMP:crypto` interfaces plus the JVM-only `BiometricCryptoRepository` / `FileCryptoRepository` slices.
- `:crypto-android:checks` — lint-check plugin enforcing crypto-dispatcher usage (`EnforceCryptoDispatcherDetector`).
- `:bubbles-crypto-android` — Android implementation of the Bubbles crypto engines declared in KMP `:oneSafe6_KMP:crypto`.

**Bubbles / messaging**:

- `:bubbles` — Android-side Bubbles wiring (workers, notifications, channel adapters).
- `:messaging` — Android-side messaging wiring (conversation UI plumbing, channel hand-off).

Both depend heavily on the KMP `:oneSafe6_KMP:bubbles-*` and `:oneSafe6_KMP:messaging-*` modules.

**Import/export** (lives under `oneSafe6_Android/import-export/`, Gradle IDs use hyphens):

- `:import-export-drive` — Google Drive backup integration (Android-only — uses Google Drive Android API).
- `:import-export-android` — Android-specific wiring (SAF, notifications, WorkManager workers).
- `:import-export-repository` — thin `kotlin-library` wrapper that re-exports `projects.oneSafe6KMP.importExportDomain` / `importExportRepository` etc. as a transitive dep alias for Android consumers.

Domain / proto / core / repository for import-export live in `:oneSafe6_KMP:import-export-{domain,proto,core,repository}` (commonMain). `:import-export-proto` uses **Square Wire 6.2.0**.

**Keyboard (IME)**:

- `:ime-domain` — domain layer of the custom keyboard.
- `:ime-android` — the IME itself, derived from [FlorisBoard](https://github.com/florisboard/florisboard) (Lunabee maintains an internal Artifactory mirror via the `florisboard-library-local` / `jetpref-local` repos).

**Widget**:

- `:widget-android` — home-screen widget.

**DI**:

- `:dependency-injection` — the **central Hilt module** (see DI section below). Has `jce` / `tink` flavor source sets and an `environment` dimension consumer.
- `:dependency-injection:test-component` — helpers for instrumented tests to swap bindings.

**Test infrastructure** (under `oneSafe6_Android/test/`):

- `:common-test` — JVM-only test helpers.
- `:common-test-android` — Android instrumented-test helpers. Sources the `oneSafe6_common/archive/test/` fixtures into its resources.
- `:common-test-robolectric` — Robolectric-specific helpers.

**Benchmarks**:

- `:benchmark-android` — microbenchmarks.
- `:macrobenchmark-android` — startup / scrolling macrobenchmarks. Built only against the `benchmark` build type.

**Disabled in settings.gradle.kts**: `mockos5` (was a mock of oneSafe 5 for migration testing, kept in-tree but commented out from `include(...)`).

## Build flavor summary

The root CLAUDE.md already describes the two flavor dimensions on `:app` (`environment` × `store_channel`, `devProd` disabled) and the `crypto` dimension on `:crypto-android`. A few non-obvious details about how flavors propagate across modules:

- Feature modules like `:app:login` **also declare the `environment` dimension** (so `dev` / `store` source sets exist locally for environment-specific overrides).
- Modules that consume `:crypto-android` without wanting to pick a backend add `missingDimensionStrategy("crypto", AndroidConfig.CryptoBackendFlavorDefault)` in their `defaultConfig`. The default is `jce` (see `buildSrc/.../AndroidConfig.kt`).
- Modules that consume an `environment`-flavored module from a non-flavored position add `missingDimensionStrategy(OSDimensions.Environment.value, OSDimensions.Environment.Store)` (see `:crypto-android`, `:dependency-injection`, `:common-test-android`). The choice of `Store` as the library-consumer default is deliberate — it matches the production bundle contract so libraries published as artifacts don't surface dev-only symbols.
- `:dependency-injection` declares the **full crypto dimension** and ships `jce` / `tink` source-set variants (`src/jce/` contains `JCEModule.kt`, `src/tink/` contains `TinkModule.kt`). This is how Hilt knows which crypto backend module to install at compile time.

`OSDimensions` (in `buildSrc/src/main/kotlin/OSDimensions.kt`) and `AndroidConfig` (in `buildSrc/src/main/kotlin/AndroidConfig.kt`) are the canonical constants for dimension names. Always reference them instead of string literals.

## `:app` specifics

### Multi-process setup

`:app/build.gradle.kts` defines a helper `fun ApplicationDefaultConfig.setupProcesses(isTest: Boolean)` (around line 355) that sets three process-name manifest placeholders + `BuildConfig` fields:

- `:main` — the main app UI process.
- `:autofill` — runs `OSAutoFillService` (Android Autofill framework provider).
- `:databasesetup` — runs `FinishSetupDatabaseActivity`, an activity dedicated to opening the encrypted Realm/Room database on a background process so a crash in database setup does not take down the main UI.

When the Gradle property `studio.lunabee.onesafe.instrumentedTestProcess=true` is passed, **all three process names collapse to `:main`** — multi-process is unsupported by the Android instrumented-test framework. The app's `OneSafeApp.onCreate()` branches on `getProcess()` (`OSProcess.kt`) to decide whether to initialize Firebase, the `GlobalMigrationUseCase`, `AutoBackupWorkersHelper`, the FlorisBoard IME, etc. — each process does just enough setup for its own job.

### Build types

- `debug` — Firebase/Crashlytics disabled (`enableCrashlytics = false`), signed with the in-tree `debug.keystore`, or with a keystore from the `EnvConfig.EnvKeystorePath` env var if provided.
- `release` — Firebase enabled, strips `DebugProbesKt.bin` and `.proto` files from the APK.
- `benchmark` — copy of `release` with `matchingFallbacks = ["release"]` and `benchmark-rules.pro`, signed with the debug keystore so `:macrobenchmark-android` can install it on production-like builds.

`testBuildType` is read from `properties["studio.lunabee.testBuildType"]` (default `debug`, set in root `gradle.properties`). Unit tests run against whichever build type this property resolves to.

### `OneSafeApp`

`OneSafeApp : Application(), Configuration.Provider, FlorisManagerProvider` (in `src/main/kotlin/studio/lunabee/onesafe/OneSafeApp.kt`):

- Annotated with `@HiltAndroidApp`.
- Has `@Inject lateinit var ...` for `BackgroundCleanerObserver`, `HiltWorkerFactory`, `AutoBackupWorkersHelper`, `GlobalMigrationUseCase`, `FeatureFlags`, `OSUncaughtExceptionHandler`.
- Uses `dagger.Lazy<T>` for lazy-injected dependencies (avoid the eager Hilt graph walk for things that might not be needed on a given process).
- Branches on `getProcess()` (an `OSProcess` enum) to gate per-process initialization (`process.commonSetup` → Firebase + logger + migration; `process.ime` → FlorisBoard; etc.).
- Overrides `florisManager()` to expose the custom `FlorisManager` backed by `InterceptEditorInstance`.
- Uses `com.jakewharton.processphoenix.ProcessPhoenix.isPhoenixProcess` to skip setup in the phoenix-restart process (process name contains `:phoenix`).

### Other notable app-level classes

- `MainActivity` / `MainActivityViewModel` — Compose host activity, navigation graph entry.
- `FinishSetupDatabaseActivity` / `FinishSetupDatabaseActivityViewModel` — runs in `:databasesetup` process to open/migrate the Realm+Room files.
- `OSAutoFillService` — runs in `:autofill`, implements Android's Autofill framework.
- `ClearFileCacheService` — foreground service that clears tmp files on app shutdown.

## Dependency injection architecture

All Android-side DI goes through **Hilt**. The canonical architecture is:

1. `:app` is annotated `@HiltAndroidApp`.
2. `:dependency-injection` is a library module that declares **every `@Module @InstallIn(SingletonComponent::class)` binding** that isn't feature-specific. Look here first for any `@Provides` / `@Binds` — it is the single source of truth for cross-module wiring:

   - `CryptoModule.kt`, `RepositoryModule.kt`, `RemoteModule.kt`, `DomainModule.kt`, `StorageModule.kt`, `SettingsModule.kt`, `ImportExportModule.kt`, `BubblesDatasourceModule.kt`, `BubblesRepositoryModule.kt`, `MessagingRepositoryModule.kt`.
   - `src/jce/.../JCEModule.kt` and `src/tink/.../TinkModule.kt` — installed by flavor source set. Exactly one is compiled into the app depending on the `crypto` flavor selected.
   - `RenameLegacyDatastore.kt` + its instrumented test — a one-shot JVM utility to rename DataStore files from the oneSafe5 format.

3. Feature modules (`:app:login`, `:app:settings`, …) have their own `@Module` classes for feature-local bindings (view-model qualifiers, feature-flag wiring, etc.) but avoid defining singletons there.

4. `:dependency-injection:test-component` provides `@TestInstallIn` replacements for instrumented tests. The `HiltTestRunner` (referenced as `testInstrumentationRunner = "studio.lunabee.onesafe.test.HiltTestRunner"` in every module's `defaultConfig`) wires this into the test component graph.

**Bridging to KMP**: unlike iOS (which uses Koin and passes Swift objects in via `KoinHelperKt.doInitKoin(...)`), Android lets Hilt handle everything. KMP classes from `:oneSafe6_KMP:*` that are annotated `@Inject` (via the `expect`/`actual` `typealias Inject = javax.inject.Inject` in `:oneSafe6_KMP:common`) are picked up by Hilt exactly like native Android classes. There is **no Koin on Android** — the only Koin usage in the repo is under `oneSafe6_KMP/shared/src/iosMain/`.

The `:app:migration` dependency on `:dependency-injection` and the reverse dependency from `:dependency-injection` on `:app:migration` are both expected — migration needs to be in the graph before anything else opens a database.

## Compose + Kotlin setup

- **Kotlin 2.3.20 compose compiler**: the Compose compiler plugin is applied via `id("org.jetbrains.kotlin.plugin.compose")` at module level. Modules that use Compose set `buildFeatures { compose = true }`.
- **Compose BOM**: `implementation(platform(libs.compose.bom))` pins Compose versions.
- **Context receivers** (aka context parameters): `-Xcontext-parameters` is in `freeCompilerArgs` on `:app` — if you start using context parameters, add the flag to the consumer module too.
- **Compose Compiler reports**: `./gradlew assembleDevRelease -PenableComposeCompilerReports=true` writes recomposition/stability reports to `<module>/build/compose_metrics/`. The plugin arguments are wired conditionally in `:app/build.gradle.kts`.

## `:app/src/main/resources` quirk

`:app` **pulls its `resources.srcDir` from the repo-root `oneSafe6_common/assets/` folder**:

```kotlin
sourceSets {
    named("main") {
        resources.srcDir("${rootDir.path}/oneSafe6_common/assets")
    }
}
```

Anything in `oneSafe6_common/assets/` is packaged as JVM resources in the release APK. This is how the Bubbles asset defaults and the archive format sample data are shared with iOS (which has its own scripts that copy from the same `oneSafe6_common/` folder). `:common-test-android` does the same trick with `oneSafe6_common/archive/test/`.

## Source sets: `src/main/kotlin` **and** `src/main/java`

Modules use the `kotlin/` source root, **not** `java/`. Files under `src/main/java/` still compile (Kotlin source sets include both by default) but the convention is `kotlin/`. When adding a new class, use `src/main/kotlin/studio/lunabee/onesafe/...`.

## Lint check plugins

Three custom Android Lint plugins live alongside the modules they check:

- `:app:core-ui:checks` — enforces `:app:core-ui` design-system invariants (e.g. `OSSwitchRule` to block plain Material `Switch` in favor of the design-system wrapper).
- `:app:common-ui:checks` — `CommonUiCodeDetector` + rules like `CommonUiMethodRule`, `CommonUiProcessPhoenixRule` to catch misuse of `ProcessPhoenix` outside the allowed contexts.
- `:crypto-android:checks` — `EnforceCryptoDispatcherDetector` / `OSCryptoIssueRegistry` to make sure crypto code always dispatches to the crypto-dedicated coroutine dispatcher.

All three use plain `java-library` + `kotlin` plugins (no Android / Hilt). They declare `compileOnly(libs.lint.api)` and `compileOnly(libs.lint.checks)`. They are wired into their parent via `lintChecks(project(":<parent>:checks"))` — e.g. `:crypto-android` has `lintChecks(project(":crypto-android:checks"))` in its dependencies block.

When adding a new lint rule, add a unit test in `src/test/kotlin/` — lint's `LintDetectorTest` + `lint().files(...).run()` gives you CI coverage without needing a real Android project.

## Testing

- **Unit tests** — standard `:module:testReleaseUnitTest` (or the flavor-specific equivalent described in root CLAUDE.md). `:crypto-android` runs both `testJceReleaseUnitTest` and `testTinkReleaseUnitTest`. `maxParallelForks = 10` is set globally.
- **Instrumented tests** — `testInstrumentationRunner = "studio.lunabee.onesafe.test.HiltTestRunner"` across every module. The runner lives in `:common-test-android` and uses a custom `HiltTestApplication` subclass so that Hilt can swap bindings at test time. When writing instrumented tests that need `:databasesetup`-process side effects, set the `studio.lunabee.onesafe.instrumentedTestProcess=true` Gradle property (collapses processes to `:main`).
- **Robolectric tests** — `:common-test-robolectric` provides the shared Robolectric harness. Use it when you need a `Context` without booting an emulator.
- **Mock / fixtures** — `:common-test-android/src/main/resources/testArchiveExtracted/` contains sample archive fixtures sourced from `oneSafe6_common/archive/test/`.
- **Aggregate tasks** — `./gradlew allTests` (unit), `./gradlew allConnectedTests` (instrumented, on a connected device) and `./gradlew allManagedDeviceTests` (instrumented, on the Gradle Managed Device `pixel6Api36`) pick the right per-module variant automatically. The selection logic lives in `Project.setupTestTask` in the root `build.gradle.kts` — if you add a new module with unusual flavors, you may need to extend that logic so the aggregate tasks pick it up. The managed device is declared by `setupManagedDevices()` (`buildSrc/src/main/kotlin/ManagedDevices.kt`), applied by the `android-library` convention and `:app`; it also turns `animationsDisabled` on. Use `allManagedDeviceTests`, never `pixel6Api36Check` / `allDevicesCheck` (they run every variant).

## Benchmarks

- `:benchmark-android` — Jetpack microbenchmark. Built against `testBuildType = release`.
- `:macrobenchmark-android` — Jetpack macrobenchmark. Built against the `benchmark` build type on `:app` (copy of `release` signed with debug). Run with `./gradlew :macrobenchmark-android:connectedBenchmarkReleaseAndroidTest` on a connected device.
- `benchmark-rules.pro` on `:app` disables the most aggressive R8 optimizations so benchmark traces remain readable.

## Dokka documentation

Several modules apply `alias(libs.plugins.lbDokka)` (a Lunabee-wrapped Dokka config). The published KMP docs scaffold lives in the root-level `docs/` project and is mostly empty — don't rely on it for discovery. Run `./gradlew dokkaHtmlMultiModule` for a combined doc tree.

## Publishing

Selected library modules apply the `onesafe-publish` convention plugin (`buildSrc/src/main/kotlin/onesafe-publish.gradle.kts`) to publish Maven artifacts to Lunabee Artifactory (credentials via `artifactory_consumer_username` / `artifactory_consumer_api_key` Gradle properties — see root `settings.gradle.kts`). Applied on at least `:crypto-android` (publishes `jceRelease` with sources jar), `:app:core-ui`, and a handful of other reusable modules. Check each module's `build.gradle.kts` for the actual `publishing { }` block — there's no single global registration.

## Common pitfalls

- **`missingDimensionStrategy` is required** on any module that depends on `:crypto-android` or on an `environment`-flavored module but doesn't declare those dimensions itself. Forgetting one leads to a confusing "cannot choose variant" error. When in doubt: `missingDimensionStrategy("crypto", AndroidConfig.CryptoBackendFlavorDefault)` + `missingDimensionStrategy(OSDimensions.Environment.value, OSDimensions.Environment.Store)`.
- **`devProd` variant is disabled** on `:app`. If Gradle suddenly can't find `:app:installDevProdDebug`, that's because the combination is explicitly disabled in `buildSrc/src/main/kotlin/application-flavors.gradle.kts` (`variantBuilder.enable = false`). The valid variants are `devBetaDebug`, `storeBetaDebug`, `storeBetaRelease`, `storeProdRelease` (and the `benchmark` build type variants).
- **Two `messaging-repository` Gradle coordinates exist**: `:messaging` (Android) and `:oneSafe6_KMP:messaging-repository` (KMP). `:messaging` depends on the KMP one. Don't confuse them.
- **Folder ≠ Gradle path** for several modules. Examples: `bubbles/crypto-android` → `:bubbles-crypto-android`; `import-export/android` → `:import-export-android`; `ime/android` → `:ime-android`; `test/common-test-android` → `:common-test-android`. Search both forms.
- **Instrumented multi-process tests** are unsupported. The test runner forces all three processes to `:main`. Code that relies on process-isolation (e.g. closing the database in `:databasesetup` on crash) cannot be exercised by instrumented tests — write unit tests around `OSProcess` logic instead.
- **Configuration cache** is enabled by default in `gradle.properties`. A handful of tasks (protobuf codegen, `updateLintBaseline`) may need `--no-configuration-cache` to work. The protobuf `CleanProtoTask` is defined in `buildSrc/` specifically to avoid tripping the cache.

## Commonly used commands

All from the repo root.

```
# Daily dev build + install
./gradlew :app:assembleDevBetaDebug
./gradlew :app:installDevBetaDebug

# Production release
./gradlew :app:assembleStoreProdRelease

# A single feature module
./gradlew :app:login:assembleStoreDebug

# Crypto: both backends
./gradlew :crypto-android:assembleJceRelease :crypto-android:assembleTinkRelease

# Tests
./gradlew allTests
./gradlew :crypto-android:testJceReleaseUnitTest :crypto-android:testTinkReleaseUnitTest
./gradlew :app:testStoreProdReleaseUnitTest --tests "studio.lunabee.onesafe.Foo.bar"
./gradlew allConnectedTests                    # requires a connected device / emulator
./gradlew allManagedDeviceTests -Pandroid.experimental.androidTest.numManagedDeviceShards=2 -Pstudio.lunabee.onesafe.instrumentedTestProcess=true   # Gradle boots its own headless AVD

# Static analysis (required by PR template)
./gradlew detekt

# Lint
./gradlew :app:lintStoreProdRelease
./gradlew :app:updateLintBaseline                # regenerates app/lint-baseline.xml

# Compose compiler reports
./gradlew assembleDevRelease -PenableComposeCompilerReports=true

# Macrobenchmark
./gradlew :macrobenchmark-android:connectedBenchmarkReleaseAndroidTest
```

## Cross-platform discipline (Android side)

The Android PR template (`oneSafe6_Android/pull_request_template.md` — check the `.github/` folder at the repo root for the authoritative version) includes the checkbox *"📡 I checked on iOS how it was done and fill their ticket with any specific information if it's not done yet"*. `.github/labeler.yml` auto-labels PRs touching `oneSafe6_Android/` with `🤖 Android` and auto-requests review from `@LunabeeStudio/android-devs`.

When the PR also touches `oneSafe6_KMP/`, the `🫏 KMP` label is added automatically and **both** Android and iOS teams are CODEOWNERS-requested. Treat any KMP-facing change as cross-platform by default: build the iOS framework locally (`./gradlew :oneSafe6_KMP:shared:linkDebugFrameworkIosSimulatorArm64`) before merging to catch SKIE / Kotlin-Native drift early.

## CI (TeamCity)

Project: <https://ci-android.lunabee.studio/project/LunabeeStudio_Android_OneSafe>. Six active build configurations:

- **Pull Request** — VCS trigger on `+:pull/*/merge`, skipped when only `oneSafe6_iOS/**` changed. Runs the PR validation pipeline (assemble, unit + connected tests on emulator, detekt, lint, Danger). Publishes commit status back to GitHub. This is the gate every PR must pass.
- **Build cache** — VCS trigger on `+:refs/pull/*/head` (every PR head push). Warms the Gradle remote build cache so the Pull Request build above is faster.
- **Firebase deploy** — Two active triggers: VCS on `master_android` (publishes the Prod build to Firebase App Distribution) and a scheduled daily run at 02:00 Europe/Paris on `develop` (publishes `devBeta` signed with the Firebase dev key). Two extra `ci/dev` / `ci/plus` VCS triggers exist but are disabled.
- **Release** — Two triggers: scheduled daily at 03:00 Europe/Paris on `develop` builds a nightly with `--version-name-suffix=nightly-<date>`, and VCS on `master_android` publishes a Play Store alpha track release (with `PUBLISH_BETA=true`, `PUBLISH_SOURCES=true`).
- **Deploy doc** — VCS trigger on the default branch. Builds and deploys the Dokka multimodule documentation.
- **Flaky AndroidTest** — No triggers; manual-only re-runner used to bisect flaky instrumented tests outside the main PR pipeline.

Builds run on the `bare-macstudio-2` agent and require `env.ANDROID_SDK_ROOT`. Use the `teamcity` CLI (`teamcity job list --project LunabeeStudio_Android_OneSafe`, `teamcity run ...`) to inspect or trigger builds locally.
