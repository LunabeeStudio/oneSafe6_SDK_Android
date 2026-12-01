# CLAUDE.md — oneSafe6_KMP

This file extends the root `CLAUDE.md`. Read that first; this one is specific to the Kotlin Multiplatform subtree.

## Coding conventions

Kotlin conventions for every KMP module (see root `CLAUDE.md` → *Coding conventions*). `compose.md` does not apply here (no UI):

@../.lunabee/agents/conventions/style.md
@../.lunabee/agents/conventions/elegance.md
@../.lunabee/agents/conventions/architecture.md
@../.lunabee/agents/conventions/testing.md

## Role in the product

`oneSafe6_KMP/` holds **all the pure-Kotlin code that needs to run on both platforms**. It is the lowest-level layer of the app in terms of dependencies (domain + error + crypto + Bubbles) and the highest-level layer in terms of reuse (every Android `:app` feature and every iOS framework module depends on it).

It targets three Kotlin platforms: `jvm`, `iosArm64`, `iosSimulatorArm64`. Android consumes it as plain JVM Gradle dependencies (via the `jvm()` target — there is **no `android()` target**, on purpose, to avoid dragging the Android SDK into the shared modules). iOS consumes it as a single **static Objective-C framework** named `oneSafeKmp`, produced by `:oneSafe6_KMP:shared`.

## Module map

The KMP subtree hosts the shared modules below. Gradle project IDs don't always match the folder name (notably `crashlyticsDummy/` → `:crashlytics-dummy`, and `framework/password-strength/` → `:framework-password-strength`):

| Folder | Gradle project | Role |
| --- | --- | --- |
| `common/` | `:oneSafe6_KMP:common` | expect/actual annotations (`@Inject`, `@Singleton`), tiny cross-platform utils (`SecureRandom`, `String.removeDiacritics()`, `kotlin.time.Clock` provider). JVM actuals are suffixed `*.jvm.kt` — keep that convention when adding new actuals. |
| `error/` | `:oneSafe6_KMP:error` | Sealed error hierarchy — all other modules throw/return these. |
| `domain/` | `:oneSafe6_KMP:domain` | Pure domain models, repository contracts, and use cases. Mostly `commonMain`; a `jvmMain` slice still hosts `BiometricCryptoRepository`, `FileCryptoRepository`, the Android-paging-bound `SafeItemRepository`/`SafeItemDeletedRepository` interfaces, and a few `androidx.paging`-typed use cases. |
| `crypto/` | `:oneSafe6_KMP:crypto` | Cryptographic utilities built on the `studio.lunabee:doubleratchet` KMM library. |
| `crypto-proto/` | `:oneSafe6_KMP:crypto-proto` | **Wire 6.2.0**-generated proto schema for the encrypted-blob format. `wire { kotlin { javaInterop = false } }`, generated code lands in `commonMain`. Note: the proto field originally called `data` is exposed as `data_` to dodge the Kotlin keyword clash — consumers must use the trailing-underscore name. |
| `bubbles/domain/` | `:oneSafe6_KMP:bubbles-domain` | Bubbles domain layer (safe end-to-end messaging over user-chosen transports). |
| `bubbles/repository/` | `:oneSafe6_KMP:bubbles-repository` | Bubbles repository contracts + default implementations. |
| `messaging/domain/` | `:oneSafe6_KMP:messaging-domain` | Message conversation state machine + proto wire format (uses `kotlinx.serialization.cbor` and `.protobuf`). |
| `messaging/repository/` | `:oneSafe6_KMP:messaging-repository` | Messaging repository contracts + default implementations. |
| `import-export/domain/` | `:oneSafe6_KMP:import-export-domain` | Import/export domain layer (use cases, models, repository contracts). Mostly `commonMain`; uses `kotlinx.io.files.Path`, `kotlinx.io.RawSource`, `kotlinx.datetime`, and `studio.lunabee.onesafe.domain.model.uri.OSUri` instead of `java.io.File` / `InputStream` / `java.time` / `java.net.URI`. Zip extraction is abstracted via the `ArchiveUnzipper` interface (impl lives in `:oneSafe6_KMP:import-export-repository/jvmMain`). A handful of use cases that still depend on JVM-only types (`SafeItemRepository`/paging, `ZipFolderUseCase`, `RelinkFilesUseCase`) live in `jvmMain`. |
| `import-export/repository/` | `:oneSafe6_KMP:import-export-repository` | Default implementations of import/export repositories + `ArchiveUnzipperImpl` (JVM `java.util.zip`-backed). `commonMain` + `jvmMain` split. |
| `import-export/proto/` | `:oneSafe6_KMP:import-export-proto` | **Wire 6.2.0**-generated proto schema for the archive format. Generated code in `commonMain`; jvm + iosArm64 + iosSimulatorArm64 targets. Field naming follows Wire's defaults (snake_case preserved, the `value` field is exposed as `value_`). |
| `import-export/core/` | `:oneSafe6_KMP:import-export-core` | Archive read/write engines (`AbstractExportEngine`, `BackupExportEngineImpl`, `ShareExportEngineImpl`, `ImportEngineImpl`, `ImportCacheDataSource`). All `commonMain` since the `java.io` → `kotlinx.io` migration; locale-aware `formatAppendItemDateTime(Instant)` is `expect`/`actual` (JVM uses `DateTimeFormatter.ofLocalizedDate(SHORT)`, iOS is currently a stub — `NSDateFormatter` wiring pending). |
| `remote/` | `:oneSafe6_KMP:remote` | Ktor-based remote data sources (`ForceUpgradeApi`, `UrlMetadataApi`). All `commonMain`. `UrlMetadataApi.downloadImage` writes responses via `kotlinx.io.SystemFileSystem.sink(path).buffered().write(bytes)` instead of ktor's JVM-only `File.writeChannel()`. |
| `repository/` | `:oneSafe6_KMP:repository` | Default implementations of domain repositories. Mostly `commonMain`; the paging-pinned `SafeItemRepositoryImpl`, `SafeItemDeletedRepositoryImpl`, `SafeItemLocalDataSource` plus the JVM-only file/icon datasource impls remain in `jvmMain`. |
| `local-room/` | `:oneSafe6_KMP:local-room` | Room database, DAOs, entities, migrations. **Uses the `kmp-library-android-convention` plugin** (Android + iOS targets) plus the `androidx.room` Gradle plugin. Room KMP runtime via `androidx.room:room-runtime` + `androidx.sqlite:sqlite-bundled`; KSP'd for `kspAndroid`/`kspIosArm64`/`kspIosSimulatorArm64`. Most entities, DAOs, converters, and `SQLiteConnection`-based migrations live in `commonMain`. The SqlCipher build factory (`MainDatabase.build(...)`), `Context`-backed datasources, paging-bound `MessageDao`/`SafeItemRawDao`, and the `ContentValues`-based migrations (`RoomMigration3to4`, `12to13`, `19to20`, `25to26`) live in `androidMain`. |
| `framework/password-strength/` | `:oneSafe6_KMP:framework-password-strength` | nbvcxz wrapper for password strength checks. JVM-only target today (nbvcxz is JVM-only); iOS actual deferred. |
| `crashlytics/` | `:oneSafe6_KMP:crashlytics` | iOS-only Crashlytics setup (CrashKiOS + `lblogger.crashlytics`). |
| `crashlyticsDummy/` | **`:oneSafe6_KMP:crashlytics-dummy`** ⚠ | No-op replacement for open-source / App Store builds. **Folder is camelCase (`crashlyticsDummy`) but Gradle project ID is kebab-case with a hyphen (`crashlytics-dummy`).** This mismatch is intentional — follow both when grepping. |
| `shared/` | `:oneSafe6_KMP:shared` | **iOS-only** entry point. Produces the `oneSafeKmp` static framework and bootstraps Koin from Swift. Not consumed by Android. |

A `local-proto/` folder also exists under `oneSafe6_KMP/` (Wire-style scaffold) but is **not yet wired into `settings.gradle.kts`**: the live module is still `:local-proto` under `oneSafe6_Android/local-proto/` (Google `protobuf-kotlinlite`). The KMP migration was attempted and reverted because of a persistent Hilt-KSP `'ForceUpgradeProtoData' could not be resolved` error — see `KMP_MIGRATION_NOTES.md`.

## Build conventions

Three convention plugins live in `buildSrc/src/main/kotlin/`:

- **`kmp-library-common-convention`** — base for every KMP module. Declares the two iOS Kotlin/Native targets (`iosArm64`, `iosSimulatorArm64`), opts in to `kotlin.experimental.ExperimentalObjCName`, pins the `kotlinx-coroutines-bom`, and adds `-Xexpect-actual-classes` + `-opt-in=kotlin.time.ExperimentalTime` to `freeCompilerArgs`.
- **`kmp-library-jvm-convention`** — adds the `jvm()` target on top of the common one. Used by every KMP module **except** `:shared`, `:local-room`, and `:local-proto`.
- **`kmp-library-android-convention`** — adds the `com.android.kotlin.multiplatform.library` plugin on top of the common one (so the module declares an `androidLibrary { compileSdk; minSdk }` block instead of a `jvm()` target). Used by `:local-room` (and would be used by the `:local-proto` lift if it ever lands). This is the right pick when the module needs Room KMP, SqlCipher, or any other Android-SDK-typed runtime piece.

So a typical KMP module's `build.gradle.kts` is just:

```kotlin
plugins {
    `kmp-library-jvm-convention`
    alias(libs.plugins.lbDokka)
}

kotlin {
    jvm()
    iosSimulatorArm64()
    iosArm64()

    sourceSets {
        commonMain.dependencies { ... }
    }
}
```

The explicit `jvm()` / `iosSimulatorArm64()` / `iosArm64()` calls inside the `kotlin { }` block are **redundant** with the convention plugin but are kept for readability — the plugin tolerates them.

`:shared` is the exception: it applies `org.jetbrains.kotlin.multiplatform` directly plus `ksp`, `skie`, and `lbDokka`. It does **not** declare a `jvm()` target — it is iOS-only. See the next section.

### Wire (proto codegen)

`:oneSafe6_KMP:crypto-proto` and `:oneSafe6_KMP:import-export-proto` use **Square Wire 6.2.0** (`alias(libs.plugins.wire)`) instead of Google `protobuf-gradle-plugin` + `protobuf-kotlinlite`. Always set `wire { kotlin { javaInterop = false } }` — the default emits Java-style `Builder` helpers that pull JVM-only deps and break iOS compilation. With `javaInterop = false`, Wire emits pure Kotlin into `commonMain`. Consumer-side rules:

- Construct messages via constructors + `copy()`, not the old DSL builders.
- Encode/decode via `Message.ADAPTER.encode(msg)` / `Message.ADAPTER.decode(bytes)` — no `parseFrom` / `toByteArray` extensions.
- Bytes are `okio.ByteString`, not `com.google.protobuf.ByteString`. Use `byteArray.toByteString()` / `.toByteArray()`.
- Wire keeps the proto naming verbatim (snake_case stays snake_case). Kotlin keyword fields (`data`, `value`) get a trailing underscore (`data_`, `value_`).
- Repeated fields are exposed as `List`, not `*List`-suffixed accessors.

## `:shared` — the iOS framework entry point

`shared/build.gradle.kts` has three non-obvious jobs:

1. **Produce `oneSafeKmp.framework`.** It declares `iosSimulatorArm64()` + `iosArm64()`, then for each target configures `binaries.framework` with `baseName = "oneSafeKmp"`, `isStatic = true`, `binaryOption("bundleId", "oneSafeKmp")`, and `export(...)` for the six public modules: `bubbles-domain`, `bubbles-repository`, `messaging-domain`, `messaging-repository`, `error`, `crypto`. Anything not exported will be stripped out or become internal in the framework's public headers.

2. **Apply SKIE.** The `libs.plugins.skie` (touchlab/SKIE) plugin post-processes the generated Objective-C headers to give Swift clients nicer names and a better mapping for sealed classes, coroutines, `Flow`, and `Result`. This is why Swift can `switch` exhaustively on KMP sealed errors and use `.onResult()` for KMP `Result` types (see `oneSafe6_iOS/CLAUDE.md` for the Swift side).

3. **Swap Crashlytics at link time.** The module checks the `KOTLIN_FRAMEWORK_ACTIVATE_CRASHLYTICS` environment variable:

   ```kotlin
   val activateCrashlytics: Boolean = System.getenv("KOTLIN_FRAMEWORK_ACTIVATE_CRASHLYTICS").toBoolean()

   iosMain.dependencies {
       implementation(libs.koin.core)
       if (activateCrashlytics) {
           implementation(project(":oneSafe6_KMP:crashlytics"))
       } else {
           implementation(project(":oneSafe6_KMP:crashlytics-dummy"))
       }
   }
   ```

   Because `Boolean.toString()` of `null` is `"null"` and `"null".toBoolean() == false`, the default (env var unset) is **dummy**. This matches the open-source build path.

   Both `:crashlytics` and `:crashlytics-dummy` declare the **same** `object studio.lunabee.onesafe.crashlytics.CrashlyticsHelper` with the same `fun setupCrashlytics()` signature. The real one calls `enableCrashlytics()` + `setCrashlyticsUnhandledExceptionHook()` from CrashKiOS and registers `LBCrashlyticsLogWriter`; the dummy is `// Nothing to do in prod`. `:shared` calls `CrashlyticsHelper.setupCrashlytics()` at the top of `initKoin(...)`, so at link time only one implementation is visible.

   Because Xcode runs `./gradlew :oneSafe6_KMP:shared:link${BUILD_TYPE}FrameworkIos${PLATFORM}` as a Run Script phase, you toggle Crashlytics by setting `KOTLIN_FRAMEWORK_ACTIVATE_CRASHLYTICS=true` (or not) in the Xcode scheme or in Fastlane's environment. It is **orthogonal** to the Swift-side `REMOVE_CRASHLYTICS=true` patch — open-source builds use both at once.

## Koin bootstrap on iOS

iOS-side Koin lives in `shared/src/iosMain/kotlin/studio/lunabee/onesafe/di/`:

- `KoinHelper.kt` — exposes `fun initKoin(...)` with ~16 `LocalDataSource` / `Repository` / `BubblesCryptoEngine` parameters. Called from Swift as `KoinHelperKt.doInitKoin(...)` in `AppDelegate.didFinishLaunchingWithOptions`. Starts Koin and installs one combined module built by `logicModule(...)`.
- `LogicModule.kt` — composes seven sub-modules: `bubblesRepositoryModule`, `bubblesDatasourceModule`, `messagingDatasourceModule`, `messagingRepositoryModule`, `bubblesUseCaseModule`, `messagingUseCaseModule`, `doubleRatchetModule`, plus an inline module for `Clock.System`, `CryptoDataMapper`, and the five engine singletons passed in from Swift.
- `BubblesDatasourceModule.kt`, `BubblesRepositoryModule.kt`, `BubblesUseCaseModule.kt`, `MessagingDatasourceModule.kt`, `MessagingRepositoryModule.kt`, `MessagingUseCaseModule.kt`, `DoubleRatchetModule.kt` — the actual Koin DSL bindings.
- `FlowWrapper.kt`, `InstantExt.kt`, `ByteArrayExt.kt` — small Swift-interop helpers.

**Important architectural property:** the datasources (`ContactLocalDataSource`, `MessageLocalDataSource`, etc.) are `interface`s declared in `:bubbles-repository` and `:messaging-repository`. Their **implementations live in Swift** (under `oneSafe6_iOS/Modules/Repositories/`, e.g. `ContactRepositoryImpl`, `SafeMessageRepositoryImpl`). Swift instantiates them via its own `@Provides` DI, and the already-resolved Swift objects are **passed into `initKoin(...)` as parameters**. The crypto engines (`BubblesCryptoEngine`, `BubblesDataHashEngine`, `BubblesKeyExchangeEngine`, `BubblesRandomKeyProvider`) are implemented by `CoreCrypto.shared` on the Swift side and similarly passed in.

There is no `jvmMain` Koin setup here — **Android uses Hilt**, not Koin. `:shared` is iOS-only for this reason.

## `common/` — expect/actual DI annotations

`:oneSafe6_KMP:common` uses the **canonical `expect`/`actual` trick** to let KMP code be annotated with `@Inject` / `@Singleton` in `commonMain` and have those annotations mean different things per platform:

- `commonMain/.../Inject.kt` — `expect annotation class Inject()`
- `jvmMain/.../Inject.kt` — `actual typealias Inject = javax.inject.Inject` (→ Hilt picks it up on Android)
- `iosMain/.../Inject.kt` — `actual annotation class Inject()` (→ a plain retained-at-runtime annotation; Koin doesn't read it, but it makes the annotation site compile on iOS)

`@Singleton` follows the same pattern (no `typealias` on JVM though — the `jvmMain/Singleton.kt` aliases to `javax.inject.Singleton`).

The `-Xexpect-actual-classes` compiler flag (set by the convention plugin) is what allows `actual annotation class` — by default Kotlin forbids `expect` classes that aren't interfaces or enums, but that rule was relaxed behind this opt-in flag.

When writing a new `commonMain` class, `@Inject`-annotate constructors **as if you were writing Hilt code** — on Android Hilt will do the work; on iOS the annotation is a no-op, but the same class is wired up through Koin in one of the `iosMain` modules of `:shared`.

## `error/` — the one hierarchy that crosses every boundary

All error types flow up through `error/src/commonMain/kotlin/studio/lunabee/onesafe/error/`:

- `OSError.kt` — root marker.
- App/domain/infra: `OSAppError`, `OSDomainError`, `OSRepositoryError`, `OSStorageError`, `OSRemoteError`, `OSCryptoError`, `OSImeError`, `OSMigrationError`, `OSDriveError`, `OSImportExportError`.
- Bubbles-specific: `BubblesCryptoError`, `BubblesDomainError`, `BubblesDoubleRatchetError`, `BubblesMessagingError`.
- `FlowExt.kt`, `ThrowableExt.kt` — small helpers used by the crypto/repository layers.

**This is the module that shows up everywhere.** Every other KMP module depends on it, Android's `commonui/error/` extends it, and SKIE exposes each sealed hierarchy as a Swift enum. Adding a new error case should be an informed decision — it changes the Swift `switch` exhaustiveness contract, and may also require a localized string in the Assets module on each platform.

## Dependency graph between KMP modules

Arrow `A --> B` reads "A depends on B". Every KMP module also depends on `error` (omitted from the graph below to keep it readable).

```mermaid
flowchart TD
    domain --> common
    crypto --> domain
    crypto --> crypto-proto
    bubbles-domain --> crypto
    bubbles-repository --> bubbles-domain
    messaging-domain --> bubbles-domain
    messaging-repository --> messaging-domain

    repository --> domain
    repository --> common
    remote --> domain

    import-export-domain --> domain
    import-export-domain --> messaging-domain
    import-export-repository --> import-export-domain
    import-export-repository --> import-export-proto
    import-export-core --> import-export-domain
    import-export-core --> import-export-proto
    import-export-core --> crypto

    local-room --> domain
    local-room --> repository
    local-room --> import-export-domain
    local-room --> messaging-domain

    subgraph iOS only
      shared
      crashlytics_choice["crashlytics | crashlytics-dummy"]
    end
    shared --> bubbles-repository
    shared --> messaging-repository
    shared --> crypto
    shared --> common
    shared --> koin-core
    shared --> crashlytics_choice
```

Two notable shapes:

- `:domain` is small — feature-specific domain logic lives inside `:bubbles-domain` / `:messaging-domain` / `:import-export-domain`. `:domain` is closer to a shared-primitives bag.
- `:crypto` depends on `:bubbles-domain` (not the other way around) because the Bubbles crypto engine interfaces are declared there. `:bubbles-repository` then depends on `:crypto`. This is unusual direction but intentional — the interfaces live with the feature that consumes them.
- `:local-room` is the only module with `androidMain` source. It still pulls `paging-runtime`, `sqlcipher-android`, and the Android Proto-DataStore Hilt wiring on the Android side; the iOS side compiles via Room KMP + `sqlite-bundled`.

## Artifactory & external dependencies

`settings.gradle.kts` (at the repo root) adds three Lunabee Artifactory repos consumed by KMP modules:

- `double-ratchet-kmm` — serves `studio.lunabee:doubleratchet` (libs.doubleratchet alias). This is the KMM implementation of the Signal Double Ratchet protocol used by Bubbles. Source at https://github.com/LunabeeStudio/Double_Ratchet_KMP.
- `florisboard-library-local`, `jetpref-local` — Android-only, used by `:ime-android`.

The `libs.lunabee.bom` platform BOM is applied in every `commonMain.dependencies { }` block — it pins versions of `lbcore`, `lblogger`, and related Lunabee libs.

Other notable `commonMain` deps repeated across modules: `kotlinx-coroutines-core`, `kotlinx-datetime`, `kotlinx-io-core` (for `Path` / `RawSource`-based file IO across the import/export + repository stack), `kotlinx-serialization-cbor` / `-protobuf` (for message wire format), `wire-runtime` (`api`'d by the two proto modules so consumers transitively see `okio.ByteString`), `androidx.paging:paging-common` (KMP-published; lives in `commonMain` of `:domain` and `:repository`), `co.touchlab:crashkios` (iOS-only in `:crashlytics`), `io.insert-koin:koin-core` (iOS-only in `:shared`).

## Tests

Per-module test task is `allTests` (see the root `build.gradle.kts` aggregator). Only `:messaging-domain` and `:import-export-domain` currently have JVM test source sets (under `src/jvmTest/` and `src/commonTest/` respectively). There are **no `iosTest`** source sets yet — all tests run on the JVM. When adding tests for cross-platform code, put them in `commonTest` if the test only uses KMP APIs, or `jvmTest` if it needs JUnit 4 / mockk.

`./gradlew allTests` at the repo root runs this test set along with every other module's unit tests.

## Common pitfalls

- **Don't add an `android()` target to a KMP module that doesn't already use `kmp-library-android-convention`.** The separation between `jvm()` and Android-AGP-typed targets is deliberate — adding an Android target via the wrong convention plugin pulls the Android SDK into `commonMain` and breaks the `iosArm64` target. The only module that legitimately mixes Android + iOS targets today is `:local-room`.
- **`:shared` is iOS-only.** If you accidentally add a JVM target to it, the Android build will start pulling Koin + CrashKiOS transitively.
- **`crashlyticsDummy` folder vs `crashlytics-dummy` Gradle ID.** Search both when you touch this.
- **Changing the public surface of `:bubbles-*`, `:messaging-*`, `:error`, or `:crypto` changes the `oneSafeKmp` framework's Swift headers.** SKIE output can look different after a minor Kotlin change — if the iOS build suddenly fails on Swift-side names, do a `./gradlew :oneSafe6_KMP:shared:cleanLinkDebugFrameworkIosSimulatorArm64` and re-link.
- **Sealed class changes break Swift `switch` exhaustiveness.** Treat every new sealed subclass as a two-platform change.
- **JVM actuals must be suffixed `*.jvm.kt`** in `:oneSafe6_KMP:common`. The convention is to mirror the `commonMain` name with a `.jvm` segment before the extension (`SecureRandom.kt` in `commonMain` → `SecureRandom.jvm.kt` in `jvmMain`). Same for iOS actuals (`*.ios.kt`). Don't reuse the bare `Foo.kt` name across source sets.
- **`SecureRandom.nextInt(min, max)` uses composition, not inheritance.** Subclassing `java.security.SecureRandom` worked locally but threw `NoSuchMethodError: No super method nextInt(II)I` on Android emulator runtimes that ship Java 17's `RandomGenerator` interface. Keep the JVM actual as a `class SecureRandom` that **wraps** a `java.security.SecureRandom` instance.
- **Wire field renames.** Wire renames Kotlin keyword fields with a trailing underscore: `data` → `data_`, `value` → `value_`. Consumers must use the renamed accessor.
- **Regenerate the Crashlytics patch on the iOS side** after changing the `Model` module's dependencies that interact with `oneSafeKmp` — see `oneSafe6_iOS/CLAUDE.md` "Fastlane & open-source cleanup".

## Manual commands

From the repo root:

```
# Build all KMP modules (unit tests on JVM)
./gradlew :oneSafe6_KMP:shared:assemble
./gradlew allTests          # includes every KMP module's allTests task

# Build the iOS framework manually (Xcode does this automatically)
./gradlew :oneSafe6_KMP:shared:linkDebugFrameworkIosSimulatorArm64
./gradlew :oneSafe6_KMP:shared:linkReleaseFrameworkIosArm64

# Build the real-Crashlytics variant of the framework
KOTLIN_FRAMEWORK_ACTIVATE_CRASHLYTICS=true ./gradlew :oneSafe6_KMP:shared:linkReleaseFrameworkIosArm64

# Dokka documentation (scaffolding only — docs/ is mostly empty)
./gradlew :oneSafe6_KMP:shared:dokkaHtml
```

The Android build consumes KMP modules as plain Gradle dependencies, so `./gradlew :app:assembleDevBetaDebug` transitively builds every `:oneSafe6_KMP:*` module's `jvm` target.

## Cross-platform discipline (KMP side)

`.github/labeler.yml` auto-labels any PR touching `oneSafe6_KMP/` with `🫏 KMP` and auto-requests review from both `@LunabeeStudio/android-devs` and `@LunabeeStudio/ios-devs` via CODEOWNERS. Treat the KMP layer as a **joint contract**: any breaking change here will surface on both platforms at once, usually through SKIE's generated Swift headers and Hilt's generated JVM code. When in doubt, build `:app:assembleDevBetaDebug` **and** `:oneSafe6_KMP:shared:linkDebugFrameworkIosSimulatorArm64` before opening the PR.
