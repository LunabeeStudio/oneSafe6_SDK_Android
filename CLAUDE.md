# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project identity

oneSafe 6 is a digital safe by Lunabee Studio. All user data is encrypted at rest with ChaCha20-Poly1305 in an encrypted local database; the master key is derived from a user master password (biometric unlock optional). Zero-knowledge: no Lunabee server stores user data — the only remote calls are force-upgrade checks and URL-metadata lookups for item favicons. Notable features: encrypted import/export (archive format), end-to-end encrypted messaging over user-chosen transports ("Bubbles", built on Double Ratchet), secure sharing, and platform autofill providers (Android Autofill Service, iOS AutoFill Credential Provider). Apache 2.0 license; the repository is public so the security and privacy claims can be audited.

## Top-level layout

The repo is a **single multi-platform workspace** (not three independent repos):

- `oneSafe6_Android/` — every Android Gradle module (app, libraries, lint-check plugins, benchmarks, tests). Structurally flat — sub-paths are merely physical; all Gradle project IDs are defined in the root `settings.gradle.kts`.
- `oneSafe6_iOS/` — the `oneSafe.xcodeproj` (no SPM / CocoaPods / Tuist), its in-project framework modules under `Modules/`, features under `Features/`, the `AutoFillCredentialProvider` and `Share` app extensions, Fastlane config, SwiftLint config, and Danger rules.
- `oneSafe6_KMP/` — Kotlin Multiplatform modules targeting `jvm`, `iosArm64`, `iosSimulatorArm64`. Consumed by Android as plain Gradle dependencies, and shipped to iOS as a single static Objective-C framework named **`oneSafeKmp`** produced by `:oneSafe6_KMP:shared`.
- `oneSafe6_common/` — version-controlled non-code assets shared across platforms (archive format protos, Bubbles assets, etc.). Referenced from the Android `:app` via `resources.srcDir(...)`.
- `buildSrc/` — Gradle convention plugins: `android-library`, `kotlin-library`, `kmp-library-common-convention`, `kmp-library-jvm-convention`, `application-flavors`, `onesafe-publish`. Also the `AndroidConfig`, `ProjectConfig`, `EnvConfig`, `OSDimensions` constants, the `ManagedDevices` helper (Gradle Managed Device `pixel6Api36`) and the `CleanProtoTask`.
- `docs/` — Dokka KMP documentation (scaffolding; mostly empty).
- `oneSafe6_iOS/Commons_iOS/` — git submodule with shared iOS scripts only (string download, SwiftGen, SwiftLint runners). Init with `git submodule update --init --recursive`.

The **same `./gradlew`** at the root drives Android builds, KMP library builds, and the KMP→iOS framework link step. `settings.gradle.kts` includes all modules with explicit `projectDir` overrides because sources are grouped by platform folder, not by Gradle hierarchy.

## KMP ↔ iOS integration (non-obvious)

- Xcode's main app target runs a Run Script phase that invokes `./gradlew :oneSafe6_KMP:shared:link${BUILD_TYPE}FrameworkIos${PLATFORM}` and copies the framework output to `oneSafe6_KMP/shared/build` (referenced by the Xcode build setting `ONESAFE6_KMP_PATH`). **Building the iOS app requires a working Gradle + JDK 21 environment.**
- SKIE (touchlab) is applied on `:oneSafe6_KMP:shared` to improve Swift interop (sealed classes, coroutines, flows).
- DI is split: **Hilt** on Android, **Koin** on iOS. The `oneSafe6_KMP:common` module declares `@Inject` / `@Singleton` as `expect annotation class` — the JVM actual is a `typealias` to `javax.inject.Inject` / `javax.inject.Singleton` (consumed by Hilt); the iOS actual is a standalone annotation class, effectively a no-op. Koin on iOS does **not** consume these annotations; bindings are declared manually via the Koin DSL inside `:oneSafe6_KMP:shared`'s `iosMain` modules (see `KoinHelper.kt`, `BubblesUseCaseModule.kt`, etc.).
- Crashlytics on KMP-iOS is swapped at link time via the `KOTLIN_FRAMEWORK_ACTIVATE_CRASHLYTICS` env var (`:oneSafe6_KMP:crashlytics` vs `:oneSafe6_KMP:crashlytics-dummy`). Open-source iOS release additionally applies `oneSafe6_iOS/patches/crashlytics_remove.patch` via the Fastlane `apply_patch_if_needed` lane when `REMOVE_CRASHLYTICS=true` — regenerate that patch via `oneSafe6_iOS/scripts/createCrashlyticsRevertPatch.sh` after changing the model module's deps.

## Commonly used commands

All Gradle commands are run from the repo root.

**Tests (repo-wide aggregates defined in root `build.gradle.kts`):**

```
./gradlew allTests             # all module unit tests (picks the right flavor per module)
./gradlew allConnectedTests    # all modules' instrumented tests on a connected device
./gradlew allManagedDeviceTests -Pandroid.experimental.androidTest.numManagedDeviceShards=2 -Pstudio.lunabee.onesafe.instrumentedTestProcess=true
                               # same tests on the Gradle Managed Device pixel6Api36 (headless AVD booted by Gradle, 2 shards)
```

**Static analysis (required before PR — see PR template):**

```
./gradlew detekt
```

**Android-specific build / install / test / lint / Compose compiler commands:** see `oneSafe6_Android/CLAUDE.md`.

**Dev CLI** (`./os6`, Python via [uv](https://docs.astral.sh/uv/): `brew install uv`, no install step; `os6 -> tools/cli/os6`). Bare `./os6` in a terminal opens the dashboard (devices, run / logs / stop / clear app (c) / dev action); `OS6_NO_TUI=1` or no TTY prints the help. Commands (`--help` at every level):

```
./os6 android [--device <serial>] [--clear-app]   # install devBetaDebug, start it, capture its log to tools/cli/.run/android.log
./os6 devices                                     # one <serial><TAB><model> line per ready device
./os6 logs                                        # follow that log
./os6 stop [--device <serial>]                    # force-stop the app and the capture
./os6 clear [--device <serial>]                   # wipe the app data (kills the app) and stop the capture; no build, no install, no launch
./os6 action <id> [k=v…] [--device <serial>]… [--timeout N]   # dev action; `action --list` for the catalog
./os6 doctor                                      # check git, JDK 21, Android SDK + compileSdk platform, adb, gradlew, uv
uv run --project tools/cli pytest                 # CLI tests (also `ruff check`, `ruff format --check`)
```

`.lunabee/actions.json` exposes them to `/lb-cli`.

**Dev action deeplink** (dev flavor only, `:app/src/dev/.../dev/action/`): `onesafedev://action/<id>?k=v…` runs one headless debug-drawer operation (`DevAction`, registered in `DevActionModule`; the drawer calls the same classes). Logcat tag `DevAction`: output lines, then `OK action=<id> [key=value …]` or `FAILED action=<id> <reason>`. Actions needing an unlocked safe fail with `safe locked` / `no safe` (call `unlock` first). `./os6 action <id> [k=v…]` fires one on every ready device and prints its result (`./os6 action --list` prints every action with its params). It sends the intent through the device shell stdin, not argv, since adbd logs argv and the URI may carry a password; do the same when driving by hand (`echo "am start -a android.intent.action.VIEW -d '<uri>'" | adb shell`). See [docs/features/dev-actions.md](docs/features/dev-actions.md).

**KMP framework for iOS (manual):**

```
./gradlew :oneSafe6_KMP:shared:linkDebugFrameworkIosSimulatorArm64
./gradlew :oneSafe6_KMP:shared:linkReleaseFrameworkIosArm64
```

Normally invoked automatically from Xcode's Run Script phase.

**iOS:**

- Open `oneSafe6_iOS/oneSafe.xcodeproj` and pick a scheme: `oneSafeDev` (daily dev), `oneSafe` (production), `oneSafePlus` (Plus variant with its own entitlements), or `AutoFillCredentialProvider`.
- Release via Fastlane from `oneSafe6_iOS/`: `bundle exec fastlane release` (imports shared lanes from `/Users/lunabeestudio/iOS/Fastlane/lanes/buildLanes`; set `REMOVE_CRASHLYTICS=true` for open-source builds).
- SwiftLint config: `oneSafe6_iOS/.swiftlint.yml`. Notable custom rules: `disable_print` (use `log(type:level:message:)` instead of `print`), `missing_var_type` (error — always declare var/let types), and `whitespace_opening_statement`. `oneSafe6_KMP` is excluded from SwiftLint.
- Strings are managed via Loco (token in `oneSafe6_iOS/Loco/apiToken`); `DownloadStrings` scheme wraps `Commons_iOS/scripts/downloadStrings.sh`.

## Architecture (all platforms)

The codebase follows **Clean Architecture** with a repository pattern, organized as concentric module layers. The rough dependency direction is `ui → use-cases / app → domain → repository → data sources / crypto`.

**KMP shared layers** (`oneSafe6_KMP/` — see `oneSafe6_KMP/CLAUDE.md` for the full module table):

- `error` — sealed error hierarchy (`OSAppError`, `OSCryptoError`, `OSDomainError`, `OSRepositoryError`, `OSStorageError`, `OSRemoteError`, `OSImeError`, `OSMigrationError`, `OSDriveError`, `OSImportExportError`, plus `BubblesCryptoError`, `BubblesDomainError`, `BubblesDoubleRatchetError`, `BubblesMessagingError`). Every layer returns these, every platform extends them (see `commonui/error/` extensions on Android).
- `domain` — pure Kotlin domain models, repository contracts, and use cases (mostly `commonMain`; a thin `jvmMain` slice still pinned by `androidx.paging` consumers and a few `java.io`/`java.time` interop call sites).
- `crypto` — shared cryptography utilities; uses the Double Ratchet library (`studio.lunabee:doubleratchet`, hosted on Lunabee Artifactory). The `MainCryptoRepository` interface lives in `commonMain`; JVM-only slices live in `:oneSafe6_KMP:domain/jvmMain` as `BiometricCryptoRepository` (`javax.crypto.Cipher`) and `FileCryptoRepository` (`java.io` streams).
- `crypto-proto` — Wire-generated proto schema for the encrypted-blob format.
- `bubbles/domain` + `bubbles/repository` (Gradle IDs `:oneSafe6_KMP:bubbles-domain` / `:oneSafe6_KMP:bubbles-repository`) — the "Bubbles" feature: E2E-encrypted communication channel over user-chosen transports (Telegram, email, …), built on Double Ratchet.
- `messaging/domain` + `messaging/repository` (Gradle IDs `:oneSafe6_KMP:messaging-domain` / `:oneSafe6_KMP:messaging-repository`) — message conversation state machine, proto wire format.
- `import-export/domain` + `import-export/repository` + `import-export/proto` + `import-export/core` — archive format domain, default repository implementations, Wire-generated proto schema, and the encryption/zip engines.
- `local-room` — Room database, DAOs, entities, migrations. Targets Android + iOS via the `kmp-library-android-convention` Gradle plugin and Room's KMP support (`androidx.sqlite:sqlite-bundled` + `androidx.room:room-runtime` KSP'd for `kspAndroid` / `kspIosArm64` / `kspIosSimulatorArm64`). Most entities/DAOs already in `commonMain`; the SqlCipher build factory and a handful of paging-pinned files remain in `androidMain`.
- `repository` — default repository implementations (mostly `commonMain`; a few paging-pinned files remain in `jvmMain`).
- `remote` — Ktor-based remote data sources (force-upgrade + URL metadata). All `commonMain`.
- `framework/password-strength` — nbvcxz wrapper for password strength checks (jvmMain only — nbvcxz is JVM-only; iOS will get its own actual when needed).
- `common` — cross-platform DI annotation abstractions (`@Inject`, `@Singleton` as `expect annotation class`; see DI note above) and tiny utils (`SecureRandom`, `removeDiacritics`).
- `crashlytics` + `crashlyticsDummy` (Gradle IDs `:oneSafe6_KMP:crashlytics` / `:oneSafe6_KMP:crashlytics-dummy`) — two interchangeable Crashlytics backends swapped at link time via the `KOTLIN_FRAMEWORK_ACTIVATE_CRASHLYTICS` env var, so the open-source iOS build can link a stub.
- `shared` — the **iOS-only** entry point; exports the KMP modules above into the `oneSafeKmp` framework and wires the Koin DI modules (`KoinHelper.kt`, `BubblesUseCaseModule.kt`, `MessagingUseCaseModule.kt`, …) in `iosMain`.

Cross-platform API conventions used in `commonMain`: file IO via `kotlinx.io.files.Path` + `kotlinx.io.RawSource`/`RawSink` (not `java.io.File` / `InputStream` / `OutputStream`), time via `kotlin.time.Instant` + `kotlinx.datetime.LocalDateTime` (not `java.time.*`), URIs via `studio.lunabee.onesafe.domain.model.uri.OSUri` (not `java.net.URI`), DI via the `expect annotation class Inject` / `Singleton` from `:oneSafe6_KMP:common` (aliased to `javax.inject.*` on JVM, no-op on iOS).

**Android modules** — see `oneSafe6_Android/CLAUDE.md` for the full module map, build flavors, multi-process setup, DI architecture, and lint plugins.

**iOS modules** (all are in-project Xcode framework targets under `oneSafe6_iOS/Modules/`): `Errors`, `Haptics`, `Model`, `Storage`, `Server`, `CoreCrypto`, `ThumbnailsCaching`, `ThumbnailArchive`, `QuickLookArchivePreview`, `Extensions`, `Assets`, `DesignSystem`, `Protocols`, `Presenters`, `Repositories`, `UseCases`, `Debug`, `DependencyInjection`. Feature modules live under `Features/` (e.g. `SignInFeature`). App targets: `oneSafe`, `oneSafePlus`, `oneSafeDev`, plus the `AutoFillCredentialProvider` and `Share` extensions.

## Toolchain versions & repos

- Gradle **9.4.1**, Android Gradle Plugin **9.2.0**, Kotlin **2.3.20**, KSP **2.3.6**, JDK **21**.
- `compileSdk` = **37.2** (`AndroidConfig.CompileSdk` + `CompileSdkMinor`), `targetSdk` = **37**, `minSdk` = **24** (app) / **23** (libraries).
- Version source of truth: `buildSrc/src/main/kotlin/AndroidConfig.kt` (`VersionName`, `VersionCode`). Override at build time via `ANDROID_VERSION_CODE` / `ANDROID_VERSION_NAME` env vars.
- Dependency catalog: `gradle/libs.versions.toml`. Uses Lunabee's `studio.lunabee:bom` for their own libs (lbcore, lblogger, lbcompose-theme, …).
- `settings.gradle.kts` pulls from three Lunabee Artifactory repos (`double-ratchet-kmm`, `florisboard-library-local`, `jetpref-local`) plus Maven Central snapshots. A read-only public API key is checked in as the default for `artifactory_consumer_api_key`; set `artifactory_consumer_username` / `artifactory_consumer_api_key` Gradle properties to override.
- Gradle configuration cache and build cache are **enabled by default** (`gradle.properties`). Some tasks (protobuf codegen, lint baseline updates) may need `--no-configuration-cache`.

## Cross-platform development discipline

Android and iOS are expected to stay feature-consistent. Each platform ships its own PR template with an explicit cross-check checkbox:

- `.github/pull_request_template.md` (used for Android / root PRs): *"📡 I checked on iOS how it was done and fill their ticket with any specific information if it's not done yet"*
- `oneSafe6_iOS/pull_request_template.md` (used for iOS PRs): *"📡 I checked on Android how it was done and fill their ticket with any specific information if it's not done yet"*

Notion tickets are linked as `DONE: <full Notion URL>` in the PR's *Motivation and Context* section.

Reviewer assignment is driven by `.github/CODEOWNERS`: the `*` rule requests both `@LunabeeStudio/android-devs` and `@LunabeeStudio/ios-devs` on any cross-cutting change, and the `/oneSafe6_Android/` and `/oneSafe6_iOS/` rules narrow the request to the corresponding team. `.github/labeler.yml` is purely cosmetic — the `actions/labeler` workflow only applies the `🤖 Android`, `🍎 iOS`, and `🫏 KMP` labels based on the changed paths; it does **not** assign reviewers.

## Available MCP connectors

Claude Code sessions opened on this repo usually have the Lunabee MCP connectors wired in. **Check for and use them before falling back to manual copy-paste from the user.** Typical fits:

- **Notion** — fetch the ticket referenced by the `DONE: <full Notion URL>` line in a PR's *Motivation and Context*, look up cross-platform specs (the iOS ticket that mirrors an Android ticket, or vice versa), read investigation notes, or update / comment on a ticket. Preferred over asking the user to paste ticket content.
- **Figma** — pull design context when implementing or reviewing UI: `get_design_context`, `get_screenshot`, `get_variable_defs`, `get_metadata`, Code Connect mappings. Use this before asking the user to describe a frame or re-screenshot a design.
- **Lunabee rules** — exposes `list_platforms`, `get_platform_context`, and `get_effective_rules`. These rules are the canonical source of truth for Lunabee conventions on this codebase and cover much more than review: coding style, naming, architecture and layering, Compose / SwiftUI patterns, testing conventions, security checks, etc. Consult them in **two** situations:
    - **Before writing or modifying code** on a given platform, call `get_effective_rules` for that platform (Android, iOS, KMP, …) so the code you produce already matches the team's conventions instead of being corrected at review time. `get_platform_context` provides broader per-platform guidance when useful.
    - **Whenever the user asks for a code review** (including via the `/review` or `/security-review` slash commands), call `list_platforms` then `get_effective_rules` for the platform(s) touched by the diff and use the returned rules as the review checklist.
    - Don't rely solely on generic best practices — the Lunabee rules encode team-specific conventions that supersede them.

If a connector that would help isn't currently available in the session, say so explicitly rather than silently working around it — the user can then install / connect it.

## Coding conventions

Team conventions live in `.lunabee/agents/conventions/` and apply to every change, with or without the whackagent `/wa-*` skills. Project-wide rules (loaded here):

@.lunabee/agents/conventions/onesafe.md

Kotlin modules — `style.md`, `elegance.md`, `architecture.md`, `compose.md`, `testing.md` — are imported by `oneSafe6_Android/CLAUDE.md` and `oneSafe6_KMP/CLAUDE.md`. Read them before writing or reviewing Kotlin outside those subtrees (e.g. `buildSrc/`). When a convention changes, edit the module, not a `CLAUDE.md`.

## Per-module drill-downs

The root-level guidance above is intentionally kept compact. For deeper platform-specific context, add a `CLAUDE.md` inside the relevant directory (`oneSafe6_Android/CLAUDE.md`, `oneSafe6_iOS/CLAUDE.md`, `oneSafe6_KMP/CLAUDE.md`) — Claude Code will load it automatically when working inside that subtree.

## Agent skills

### Issue tracker

Issues live as markdown files under `.docs/<feature-slug>/issues/`; PRDs at `.docs/<feature-slug>/PRD.md`. See `.docs/agents/issue-tracker.md`.

### Triage labels

Five canonical roles (`needs-triage`, `needs-info`, `ready-for-agent`, `ready-for-human`, `wontfix`) — defaults, no overrides. See `.docs/agents/triage-labels.md`.

### Domain docs

Multi-context layout (lazily created by `/grill-with-docs`; files may not exist yet — proceed silently if absent): `CONTEXT-MAP.md` at the root points at per-platform `CONTEXT.md` files (`oneSafe6_Android/`, `oneSafe6_iOS/`, `oneSafe6_KMP/`); system-wide ADRs land under `.docs/adr/`. See `.docs/agents/domain.md` for the protocol.

<!-- lb-board -->
## Board

Tickets live on a Plane board. Before you work on a ticket or open a pull request, read
[.lunabee/board/BOARD.md](.lunabee/board/BOARD.md) and follow it: name the ticket key (`OS6-12`) in the branch or
PR title, claim the ticket before changing it, never move a card yourself.
<!-- /lb-board -->
