# KMP Migration — Session Notes

Snapshot of completed work + next steps. Branches: `feature/kmp` (PR 397, landed), `feature/common-room` (PR 427, open).

## Session 2026-05-26 (feature/common-room — Room KMP migration wrap-up, PR 427)

Branch `feature/common-room`, PR 427 opened against `develop`. Builds on the `feature/kmp` work — moves the bulk of `:oneSafe6_KMP:local-room` to commonMain so Android + iosArm64 + iosSimulatorArm64 + macosArm64 all consume the same Kotlin Room database, DAOs, and datasources.

### Done

- **Issues 01–11 landed on the branch prior to this session** (12 commits between `899839e39 feat(kmp): add macosArm64 target to common convention plugin` and `41ba8dc9e feat(shared): wire :local-room datasources into Apple Koin module`). Slice-by-slice: macOS target in common convention; `SqlCipherDriverFactory` expect/actual; `MainDatabase` + `MainDatabaseTransactionManager` to commonMain; `SafeItemRawDao` rewritten with `RoomRawQuery`; 5 filesystem datasources to commonMain with `kotlinx.io.files.Path` constructor injection; 3 settings datasources + proto serializers swapped to `androidx.datastore:datastore-core`; 14 pure-Room datasource impls to commonMain; new `:oneSafe6_Android:local-room-android` Hilt module; 4 `ContentValues` migrations + Android utilities pushed into that module; Apple Koin module (`RoomLocalDataSourceModule.ios.kt`) registering every Apple-side datasource; obsolete Swift `LocalDataSource` impls deleted; `initKoin(...)` signature trimmed.

- **Issue 02b — Apple SQLCipher cinterop — pivoted to mocked cipher init** (commit `9b58d3590 feat(local-room): enable macOS target + mock Apple SQLCipher init`). Vendoring SQLCipher on Kotlin/Native (xcframework / cinterop amalgamation / CocoaPods) is a self-contained engineering task that doesn't fit the migration slice. Pivoted the Apple actual from a runtime `NotImplementedError` stub to a `BundledSQLiteDriver` passthrough that ignores the passphrase. `@Suppress("UNUSED_PARAMETER")` on the ignored `passphrase`. Unblocks iOS / macOS runtime end-to-end (Koin wiring, smoke test, CRUD) at the documented cost of **no encryption at rest on Apple targets**. Android codepath unchanged (Zetetic SqlCipher). Tripwire test `SqlCipherDriverFactoryAppleTest` pins the `BundledSQLiteDriver` return type — fails loudly if SQLCipher gets wired back in without removing the mock.

- **Issue 02c — `room-paging-macosarm64` — closed (misdiagnosis)** (same commit `9b58d3590`). Original premise was that Room 2.8.4 doesn't publish a `macosArm64` variant of `room-paging`. **Wrong.** Verified against `dl.google.com/.../room-paging/2.8.4/room-paging-2.8.4.module`: `macosArm64ApiElements-published` is in the module metadata alongside `iosArm64` / `iosSimulatorArm64` / `iosX64` / android / jvm / linux variants. The real bug was a missing `add("kspMacosArm64", libs.room.compiler)` registration in `oneSafe6_KMP/local-room/build.gradle.kts`. One-line fix; dropped the `targets.removeAll { it.name == "macosArm64" }` opt-out and the stale comment that documented the misdiagnosis.

- **Issue 12 — cross-platform smoke test in `commonTest`** (commit `a828cdeae test(local-room): cross-platform smoke test in commonTest`). Replaced the earlier `macosTest/MacosSmokeTest.kt` `@Ignore` stubs with `oneSafe6_KMP/local-room/src/commonTest/kotlin/.../MainDatabaseSmokeTest.kt`. Since `:local-room` declares no Android test compilation (the module has `kspAndroid` / `kspIosArm64` / `kspIosSimulatorArm64` / `kspMacosArm64` but no `compileTestKotlinAndroid` task), `commonTest` only feeds the Apple test binaries — same test exercises `iosArm64Test`, `iosSimulatorArm64Test`, and `macosArm64Test` without per-target duplication. Test opens the DB via `Room.databaseBuilder<MainDatabase>(name) + setDriver(BundledSQLiteDriver()) + addCallback(MainDatabaseCallback())`, inserts a `RoomSafe` + child `RoomSafeItem`, queries them back, closes, re-opens, asserts persistence (`countAll() == 1`, `findById(...) != null`), deletes, asserts empty. Cleans up the temp DB + WAL sidecars in `@AfterTest`. Wrong-key step deliberately removed — `BundledSQLiteDriver` ignores the passphrase so the assertion would be meaningless until 02b lands SQLCipher.

- **Docs refresh** (commit `e7a48d94a docs(room-kmp): mark issue 12 shipped + refresh status`):
  - `.docs/room-kmp/MACOS_BUILD.md` — current status section reflects: macOS target on, `BundledSQLiteDriver` Apple actual, smoke test live in `commonTest`. Removed all references to the deleted `macosTest/MacosSmokeTest.kt` scaffold. Manual-run procedure trimmed.
  - `.docs/room-kmp/issues/02b-apple-sqlcipher-cinterop.md` — rescoped to the pivot; AC split between "shipped (pivot)" and "deferred (SQLCipher restoration)".
  - `.docs/room-kmp/issues/02c-room-paging-macos.md` — marked `wontfix` with the resolution recorded.
  - `.docs/room-kmp/issues/12-macos-smoke-test.md` — marked shipped, wrong-key AC deferred to 02b, manual-run commands listed.
  - `.docs/room-kmp/issues/README.md` — per-issue status, branch summary, hard-requirement flag for production Apple release.

- **Unrelated cleanup** committed under `db567c484 clean toml`: removed orphaned `androidx-paging-compose` version reference in `gradle/libs.versions.toml`. Library entry `paging-compose` already uses `version.ref = "androidx-paging"`.

- **PR 427 opened**: https://github.com/LunabeeStudio/oneSafe6/pull/427. Base `develop`, head `feature/common-room`. PR body lists the slice-by-slice scope, flags the security trade-off prominently, lists the validation commands. **Notion `DONE:` link placeholder still needs filling in.**

- **iOS-side Koin wiring rolled back to status quo** (commits `4d78f158f revert(ios-koin): keep Swift Realm Bubbles datasources as the iOS source of truth` and `b7f556a87 revert(ios-koin): keep roomLocalDataSourceModule dormant, drop buildNumber param`). Mid-session audit caught two issues with the original PR's iOS scope:
  - **Split-brain storage backend.** PR's `RoomLocalDataSourceModule.ios.kt` registered Kotlin Room-backed Bubbles + messaging datasources into Koin. But Swift call sites in `UseCase+Bubbles.swift`, `UseCase+Authentication.swift`, `UseCase+Archive.swift` still resolved the Realm-backed Swift impls (`Modules/Repositories/Bubbles/*RepositoryImpl.swift`) through the Swift `DependenciesContainer`. Result: two parallel storage backends in the same process — Swift reads/writes hit Realm, KMP reads/writes hit Room. Existing user data lives in Realm and would have been invisible to KMP code paths after install. Plus the Room data on Apple is currently unencrypted (issue 02b mock), and the Realm files have no file-level encryption either: it was removed in `035df0a51` (2023-04-06), and only fields are encrypted.
  - **Scope creep.** PR wired Kotlin datasources for everything (`SafeItemLocalDataSource`, `IconLocalDataSource`, `FileLocalDatasource`, `ForceUpgradeLocalDatasource`, `LocalBackupLocalDataSource`, `CloudBackupLocalDataSource`, `AutoBackupErrorLocalDataSource`, `RecentSearchLocalDatasource`, `PasswordGeneratorConfigLocalDataSource`, `ImportExportBubblesLocalDatasource`, `SafeItemFieldLocalDataSource`, `SafeItemKeyLocalDataSource`, `IndexWordEntryLocalDataSource`, `SafeLocalDataSource`, `SafeIdCacheDataSource`). iOS only consumes KMP for Bubbles + Messaging paths — KMP code on iOS doesn't read SafeItem / files / settings through Koin, so binding those was overshoot.

  Resolution: revert in two steps.
  1. First commit (`4d78f158f`) — removed the Bubbles + messaging datasource bindings from `RoomLocalDataSourceModule.ios.kt`, restored the Swift-passed-in parameters in `BubblesDatasourceModule.kt`, `MessagingDatasourceModule.kt`, `LogicModule.kt`, `KoinHelper.kt`, restored the 8 `@Inject` properties in `AppDelegate.swift`, removed the `// MARK: - DEPRECATED` comments from the 8 `*RepositoryImpl.swift` files. Kept the new `buildNumber` param to `initKoin(...)`.
  2. Second commit (`b7f556a87`) — kept `RoomLocalDataSourceModule.ios.kt` **dormant** (compiled into the iOS framework but not composed into `LogicModule`'s module list). Dropped the `buildNumber` parameter to `initKoin(...)` since the only consumer (`ForceUpgradeLocalDatasource`) lived inside the now-unreferenced module. `AppDelegate.swift` ended up byte-identical to develop; KoinHelper / LogicModule / BubblesDatasourceModule / MessagingDatasourceModule are identical to develop modulo KDoc additions explaining why the Kotlin Room datasources stay unwired.

  Net effect: PR 427's iOS-side surface is now zero behavioural diff vs develop. Prod iOS app continues to use Swift Realm impls for everything. Bubbles + Messaging Swift datasources are still passed into Koin exactly as before. The Kotlin Room datasources ship in the iOS framework binary (transitive via `:repository` / `:bubbles-repository` / `:messaging-repository`) but are dead code on iOS — easy to compose later when macOS lands or when a future iOS storage migration is planned. `MainDatabaseSmokeTest` in `commonTest` still runs on iOS sim + macOS arm64 to exercise the Room schema cross-platform.

### Notes / chosen patterns

- **`commonTest` is the right home for shared tests when only Apple targets need them.** `:local-room`'s Android target has no test compilation (Android DAO tests live in `:local-android` with Hilt + Robolectric — a different setup). So `commonTest` content only feeds Apple test binaries, no Android stub-actual or expect/actual gymnastics needed. Works for any `:oneSafe6_KMP:*` module that follows the same pattern.

- **`RoomDatabase` is not `AutoCloseable` on KMP.** First draft of the smoke test used `db.use { ... }` and the compiler rejected it. Use a `try { } finally { db.close() }` helper (`private suspend fun withDatabase(block: ...)`).

- **`Room.databaseBuilder<T>(name)`** (KMP signature) works in commonTest as long as the test only runs on Apple targets. On Android, the equivalent is `Room.databaseBuilder(context, klass, name)` — needs a Context, so it cannot live in pure commonMain code. Acceptable here because the Android side already has its own builder under Hilt; the KMP signature is only invoked from Apple builds.

- **`kotlinx.io.files.SystemTemporaryDirectory`** (kotlinx-io 0.9.0+) is the right cross-platform temp-dir API for `commonTest`. Avoid platform-specific paths like `NSTemporaryDirectory()` when the same code can run on multiple targets.

- **Tripwire tests beat documentation for security mocks.** The `SqlCipherDriverFactoryAppleTest` asserting `is BundledSQLiteDriver` is the canonical example: it pins the current (insecure) state and breaks the build if someone re-enables SQLCipher without removing the mock. Cheaper than relying on a docstring or release-checklist line.

- **Always verify upstream artifact availability against the module metadata** (`dl.google.com/android/maven2/<group>/<artifact>/<version>/<artifact>-<version>.module`), not against stale memory or earlier KSP error messages. Saved this migration from a needless paging source-set split.

- **Don't half-migrate cross-platform DI.** When swapping the impl behind an interface that has consumers on both the Swift and the Kotlin side, both sides must move together or neither. The PR's original Apple Koin wiring registered the Kotlin Room-backed Bubbles datasources without migrating the Swift consumers in `UseCase+Bubbles.swift` (and friends) to the KMP use cases, leaving the Swift consumers still hitting the Realm-backed `Protocols.SafeMessageRepository`. Two parallel storage backends in the same process. Always audit `UseCase+*.swift` consumers before flipping a Koin binding from Swift-passed-in to Kotlin-resolved.

- **Dormant Koin modules over deleted files.** Rather than deleting `RoomLocalDataSourceModule.ios.kt` once we decided not to wire it on iOS, we kept it compiled but unreferenced. Reason: macOS will need it as-is, and a future iOS storage migration will need it too. Same approach works for any KMP code that has a clear future consumer but no immediate caller — leaves a "ready to compose" seam without bit-rotting the implementation.

### Verified

- `./gradlew :oneSafe6_KMP:local-room:compileAndroidMain` — green
- `./gradlew :oneSafe6_KMP:local-room:compileKotlinIosSimulatorArm64` — green
- `./gradlew :oneSafe6_KMP:local-room:kspKotlinMacosArm64` — green (real fix for issue 02c)
- `./gradlew :oneSafe6_KMP:local-room:compileKotlinMacosArm64` — green
- `./gradlew :oneSafe6_KMP:local-room:macosArm64Test` — `MainDatabaseSmokeTest` + `SqlCipherDriverFactoryAppleTest` both pass (XML reports under `oneSafe6_KMP/local-room/build/test-results/macosArm64Test/`)
- `./gradlew :oneSafe6_KMP:local-room:iosSimulatorArm64Test` — same two tests, both pass on iOS sim
- `./gradlew :oneSafe6_KMP:shared:linkDebugFrameworkIosSimulatorArm64` — green after the iOS Koin revert (commit `b7f556a87`). PR 427's `oneSafe6_iOS/oneSafe/AppDelegate.swift` is byte-identical to develop; the only iOS-side diffs are KDoc additions in `KoinHelper.kt` / `LogicModule.kt` / `BubblesDatasourceModule.kt` / `MessagingDatasourceModule.kt` and the new dormant `RoomLocalDataSourceModule.ios.kt`.

All run with `--no-configuration-cache` per repo convention.

### Open follow-ups

1. **Issue 02b — vendor SQLCipher on Apple.** Pick xcframework / cinterop amalgamation / CocoaPods, build the `SqlCipherSQLiteDriver` / `Connection` / `Statement` chain mirroring `BundledSQLiteDriver`, call `sqlite3_key(db, passphrase, length)` after `sqlite3_open_v2`. Then re-introduce the wrong-key assertion in `MainDatabaseSmokeTest`. **Hard requirement before any production Apple release.**
2. **CI — provision a macOS TeamCity agent.** PRD lists this as out of scope for the migration but the smoke test stays unrun in CI until a macOS agent is registered. Once provisioned, wire `:oneSafe6_KMP:local-room:macosArm64Test` into a scheduled build (nightly minimum).
3. **Cross-platform DAO test parity.** Current Android DAO tests in `:local-android` (Hilt + Robolectric + `@HiltAndroidTest`) stay authoritative. The smoke test exercises one round-trip on Apple. Broader DAO porting to `commonTest` is a follow-up if cross-platform regression risk justifies the effort.
4. **Notion `DONE:` link** on PR 427 still a placeholder.
5. **`:local-proto` module lift** — still parked (see prior sessions). Not in scope for this PR.
6. **iOS storage migration to Kotlin Room** — deferred. Requires (a) issue 02b SQLCipher restoration, (b) a Realm -> Room data migration for existing users, (c) porting every Swift consumer in `UseCase+Bubbles.swift` / `+Authentication.swift` / `+Archive.swift` / others from `Protocols.XxxRepository` (Realm-backed) to the KMP use cases, (d) re-composing `roomLocalDataSourceModule(...)` in `LogicModule.kt` and re-adding the `buildNumber` parameter to `initKoin(...)`. Until then, `RoomLocalDataSourceModule.ios.kt` stays dormant.
7. **macOS app data layer** — `roomLocalDataSourceModule(...)` is the staging ground. When the macOS host target is added, compose this module in the macOS Koin entry point (analogous to `LogicModule.kt` for iOS).

## Session 2026-05-12 (PR 397 cleanup — ZipEngine, schemas, review replies)

### Done

- **PR 397 review replies** (4 review threads + 1 follow-up answered):
  - `DevDao.fileExist(file: String)`: explained that Room's built-in `Path` adapter generates an internal `Path(File)` ctor that doesn't compile; columns stay typed as `String`, manual `Path ↔ String` at the call site. `FileConverter` deliberately not registered in `MainDatabase`'s `@TypeConverters`.
  - `LoadFileWorker.getString(FieldIdData)!!`: kept the `!!` — `start()` always sets the key; null = corrupted WorkManager data, crash is the right behavior.
  - `BubblesContactCountRepository`: narrow contract in `:domain` exists because `:domain` cannot depend on `:bubbles-domain` (cycle via `:crypto → :domain`). Android impl in `:dependency-injection` is a thin delegate to `ContactRepository.getContactCountFlow`.
  - `RoomMigration25to26` (`ZonedDateTime → Instant`): zone label intentionally dropped — destination type `kotlin.time.Instant` carries no zone, only the absolute moment (epoch ms) which migration preserves. Field is used as `visibleSince` marker — never formatted with original zone.
  - `SafeIdConverter`: cannot be replaced by `UuidConverter` because `SafeId` and `Uuid` are distinct types at KSP source level even though `@JvmInline value class SafeId(val value: Uuid)` erases to `Uuid` at runtime. Asked user to pick: drop converter + use `Uuid` at entity layer (mappers wrap), or keep status quo.

- **`SecuredData.proto` orphan deleted**: Android-side `oneSafe6_Android/crypto-android/src/main/proto/SecuredData.proto` was a stale verbatim duplicate of the KMP canonical version. `crypto-android/build.gradle.kts` has no Wire/protobuf plugin — file was never compiled. `crypto-android` depends on `:oneSafe6_KMP:crypto-proto` and gets `ProtoData` from there. Deleted; module compiles green.

- **`DatastoreEngine.clearDataStore()` simplification**: `dataStore.updateData { data -> data.copy(data_ = emptyMap()) }` → `dataStore.updateData { ProtoData() }`. Cleaner and more idiomatic (explicit reset to default empty state).

- **CI fix `:local-android:compileReleaseUnitTestKotlin`** (build 37633 → 37642 green, 825/825 tests):
  - `RoomBackup.localFile` / `RoomLocalBackup.localFile` migrated from `String` to `kotlinx.io.files.Path` upstream — left two consumers broken.
  - `BackupDaoExt.kt:51`: `localFile: String = id` → `localFile: Path = Path(id)` + `kotlinx.io.files.Path` import.
  - `BackupDaoTest.kt:137`: `"backup_2"` String → `Path("backup_2")`.
  - `BackupDaoTest.kt:159`: `cursor.getStringOrNull(2)` → `cursor.getStringOrNull(2)?.let(::Path)`.

- **`ExportBackupUseCase.kt` — 6 redundant `.toSet()` removed**: `IconRepository.getIcons(safeId)` and `FileRepository.getFiles(safeId)` already return `Set<Path>`. The `.toSet()` calls were leftovers from when these returned `List<...>` pre-migration.

- **`ArchiveUnzipper` interface → `ZipEngine` expect/actual** (per user request to drop the interface, use expect/actual): Renamed and moved alongside `ImportEngine` / `ExportEngine` in the `engine/` package.
  - `oneSafe6_KMP/import-export/domain/src/commonMain/.../engine/ZipEngine.kt`: `expect class ZipEngine(fileDispatcher: CoroutineDispatcher)` with `fun unzip(input: RawSource, destination: Path): Flow<LBFlowResult<Unit>>`. Marked `internal` per follow-up edit.
  - `oneSafe6_KMP/import-export/domain/src/jvmMain/.../engine/ZipEngine.jvm.kt`: actual class with `java.util.zip.ZipFile` impl (lifted verbatim from old `ArchiveUnzipperImpl`). `.flowOn(fileDispatcher)` applied inside the engine so callers no longer need to dispatch themselves. Inline comments `// number of entries in the zip file.` and `// TODO copy "copyTo" method to emit a much better progress.` preserved.
  - `oneSafe6_KMP/import-export/domain/src/iosMain/.../engine/ZipEngine.ios.kt`: `actual class ZipEngine actual constructor(...)` with `TODO("iOS zip engine not implemented yet")`. iOS gets a real impl when needed (parity with the `AppendItemNameFormatter.ios.kt` / `StringExt.ios.kt` pattern).
  - `ArchiveUnzipUseCase`: dropped the `archiveUnzipper: ArchiveUnzipper` ctor param; now instantiates `ZipEngine(fileDispatcher)` directly (mirrors `PasswordStrengthEstimator` pattern). `.flowOn(fileDispatcher)` removed (engine owns it).
  - Deleted: `usecase/ArchiveUnzipper.kt`, `repository/jvmMain/.../ArchiveUnzipperImpl.kt`. Hilt `@Binds bindArchiveUnzipper` removed from `ImportExportModule`.
  - Note: jvm impl moved from `:import-export-repository/jvmMain` to `:import-export-domain/jvmMain` — `expect`/`actual` mandates same module. CLAUDE.md mention of "ArchiveUnzipperImpl lives in :import-export-repository" is now stale.

- **Stale Android Room schemas deleted**: `oneSafe6_Android/local-android/schemas/` (26 JSON files) was a verbatim duplicate of `oneSafe6_KMP/local-room/schemas/` — `@Database` lives in `:oneSafe6_KMP:local-room/androidMain` now, so `local-android` no longer generates schemas. Removed dead `room.schemaLocation` KSP arg. Test asset srcDir redirected to `$rootDir/oneSafe6_KMP/local-room/schemas` so `MigrationTestHelper` still finds them at runtime. 28930 lines of dead JSON gone.

- **`failOnNoDiscoveredTests = false` workaround dropped**: was added in commit `77f6ed1e0` when KMP migration temporarily emptied `local-android` test variants. Module now has 12+ unit tests; flag is stale.

- **Schema drift audit**: verified all `MainDatabase` schemas 1-25 are semantically identical to `develop` (only whitespace re-indented by newer Room KSP — `identityHash` matches across the board). Schema 26 is new (added in this PR). No content drift, only the file move + reformat.

- **PR 397 criticality markdown comment**: posted at https://github.com/LunabeeStudio/oneSafe6/pull/397#issuecomment-4416657189. Tally over 491 non-viewed files: **CRITICAL** 24 (crypto repos, biometric use cases, DB migrations, schemas, `SecuredData.proto`, `MainDatabase`), **HIGH** 326 (KMP use cases 133, shared domain 75, repo impls 35, Room entities 23, archive engines 13, DAOs 8, data sources 7, remote API 7), **MEDIUM** 90, **LOW** 51.

### Notes / chosen patterns

- **`expect class` over interface for platform engines**: the user explicitly prefers `expect`/`actual` over interface + Hilt-bound impl for new platform-flexible engines (`ZipEngine`, follows `PasswordStrengthEstimator` precedent). When the iOS side is a stub, mark with `TODO("...")` body — don't try to half-implement. JVM impl gets the dispatcher as a ctor param, applies `flowOn` internally so callers don't need to know.
- **Schema source of truth = KMP module**. Don't keep duplicate `schemas/` dirs in Android sub-modules — point test asset srcDirs at the KMP one. Saves byte-identical duplicates from drifting silently across formatter upgrades.
- **Room JSON re-indent on KSP version bumps doesn't change semantics**. `identityHash` is the canonical "did the schema actually change" signal — when in doubt, hash that field, not the whole file.
- **`Set<X>.toSet()` is a no-op**. Audit when migrating return types from `List<T>` to `Set<T>` — old `.toSet()` defensive calls become redundant.
- **For `expect`/`actual` engines that need DI on JVM**, instantiate from a `@Inject`-annotated UseCase that already injects what the engine needs (here, `FileDispatcher`). Avoid putting `@Inject` directly on the `expect` declaration — Hilt KSP doesn't fully process `expect` classes; the indirection via the UseCase is cleaner and matches the `PasswordStrengthEstimator` precedent.

### Verified

- `:local-android:testDebugUnitTest` green (schemas reachable via redirected asset srcDir).
- `:app:compileDevBetaDebugKotlin` + `:oneSafe6_KMP:import-export-domain:compileKotlinIosSimulatorArm64` green after ZipEngine refactor.
- TC build 37642 (PR 397) green: 825/825 tests pass — https://ci-android.lunabee.studio/buildConfiguration/LunabeeStudio_Android_OneSafe_PullRequest/37642.

### Open follow-ups

1. **`SafeIdConverter`**: user is deciding between (a) drop converter + change entity columns from `safeId: SafeId` to `safeId: Uuid`, mappers wrap at boundary — gains type-safety loss at the entity layer, but lets `UuidConverter` cover everything; (b) keep status quo (current behavior, converter cost is one class).
2. **`ZipEngine` placement note in CLAUDE.md**: `oneSafe6_KMP/CLAUDE.md` still describes `:import-export-repository` as "Default implementations of import/export repositories + ArchiveUnzipperImpl (JVM java.util.zip-backed)". The unzip impl now lives in `:import-export-domain/jvmMain` (expect/actual constraint). Update next time the file is touched.
3. **Dead do/catch wrappers** in `Modules/Model/Bubbles/*.swift` (from prior session): drop once a full iOS xcodebuild passes — keeps the warning surface clean.

## Session 2026-05-06 (iOS Swift bridge — UUID API drift)

### Context

KMP migrated `studio.lunabee.doubleratchet.model.DoubleRatchetUUID` → `kotlin.uuid.Uuid` (commit `a912076f8`, prior session). SKIE re-exported the type as `KotlinUuid` in the `oneSafeKmp` framework. iOS Swift code on `feature/kmp` still referenced the old SKIE-generated alias `DoubleratchetDoubleRatchetUUID` and the old companion API, breaking `xcodebuild -scheme oneSafeDev`.

### Done

- **Swift-side UUID API swap** across **28 files** under `oneSafe6_iOS/{Modules,oneSafe}/`:
  - Type: `DoubleratchetDoubleRatchetUUID` → `KotlinUuid`
  - Construct from String: `try .companion.fromString(uuidString: x)` → `.companion.parse(uuidString: x)` (apinotes mark `parse` non-throwing — `try` dropped at the consumer, but existing `do/catch` blocks in `Modules/Model/Bubbles/{SafeMessage,SentMessage,EncConversation,EncHandShakeData,Contact,ContactLocalKey}.swift` left intact; `catch` now unreachable → Swift warning, not error).
  - Format to String: `.uuidString()` → `.toHexDashString()` (matches the framework's new `KotlinUuid.toHexDashString()` Swift surface; preserves the canonical `8-4-4-4-12` UUID format for Realm string keys + `Strings`-style consumers).
  - `Modules/Model/Bubbles/ContactSharedKey.swift`: `contactId: UUID` (Foundation) → `contactId: KotlinUuid` — caller `ContactRepositoryImpl.__saveContact` passes `contact.id: KotlinUuid`; prior commit had introduced a bridge bug (Foundation `UUID` instead of the framework type).
- Files touched (mechanical sed, audited): all repo impls under `Modules/Repositories/Bubbles/`, settings repo, all KMP-bridging `Modules/Model/Bubbles/*.swift`, `Modules/UseCases/UseCase+{Archive,Bubbles}.swift`, ~12 Bubbles ViewModels under `oneSafe/Views/Bubbles/`, `oneSafe/oneSafeAppViewModel.swift`, `oneSafe/Views/Path/PathBar/Home/HomePathBarViewModel.swift`.

### Notes / chosen patterns

- `KotlinUuid.toHexDashString()` (Kotlin 2.1+) is the canonical "8-4-4-4-12" formatter — not `description()`/`toString()` (which on KMP enum wrappers prints class names). Keep `toHexDashString` for any Realm-key-typed string column.
- `KotlinUuid.Companion.parse(uuidString:)` is **non-throwing** in the SKIE-generated Swift surface (`__attribute__((swift_name("parse(uuidString:)")))` returns `OSKKotlinUuid * _Nonnull`). The do/catch wrappers in the Model-layer `*.from`/`toKMP*` helpers are now dead; not deleted in this session to keep the diff small. Follow-up: drop the do/catch + `fatalError("Couldn't convert into DoubleRatchetUUID")` blocks once verified no caller relies on a throwing signature.
- `parseOrNull(uuidString:)` exists for callers that need `nil` on bad input — none today, but worth remembering.

### Verified

- `./gradlew :oneSafe6_KMP:shared:linkDebugFrameworkIosSimulatorArm64` → green (rebuilt the framework so the Swift compiler can read the SKIE-updated headers).
- iOS xcodebuild compile is being driven by the user — verification pending on their side.

### Next / follow-ups

1. Drop the dead do/catch wrappers in `Modules/Model/Bubbles/{SafeMessage,SentMessage,EncConversation,EncHandShakeData,Contact,ContactLocalKey}.swift` once a full xcodebuild passes — keeps the warning surface clean.
2. Audit `Modules/Repositories/Archive/ArchiveRepositoryImpl.swift` and `Modules/Storage/Model/Bubbles/RContact.swift` for any other lingering `Doubleratchet*` SKIE names — those files use `ContactSharedKey` constructors that didn't change shape but should be confirmed against the rebuilt header.

## Session 2026-05-05 (evening — PR 397 babysit)

### Done

- **`:import-export-android:compileStoreDebugAndroidTestKotlin` green** (commit `3ad883245`):
  - `AutoBackupSettingsScreenTest.kt`: `java.net.URI` → `studio.lunabee.onesafe.domain.model.uri.OSUri` (driveUri stateflow + helper signatures); `Instant.now(testClock)` → `.toKotlinInstant()` to feed `CloudBackup(date: kotlin.time.Instant)`.
  - `BackupDateTimeLocaleFormatterTest.kt`: `format()` now takes `kotlin.time.Instant`; pass `.toKotlinInstant()` at the four call sites.
  - `CloudBackupWorkerTest.kt`: WorkManager API still uses `java.util.UUID`; swapped `kotlin.uuid.Uuid` → `java.util.UUID` for `getWorkId` return + parameter use.

- **`:app:migration:compileStoreDebugAndroidTestKotlin` green** (commit pushed after `3ad883245`):
  - `MigrationFromV15ToV16Test.kt`: `generateCrypto(...)` is now on `BiometricCryptoRepository` (jvmMain). Swapped the `@Inject MainCryptoRepository` for `BiometricCryptoRepository`.
  - `MigrationFromV4ToV5Test.kt`: `LocalBackup.file` is `kotlinx.io.files.Path`; introduce a small `backupFile()` helper that creates the `File`, calls `createNewFile()`, and returns it so the LocalBackup constructor can take `.asPath()`. `kotlin.time.Instant` lacks `plusSeconds`/`minusSeconds` — use `+ N.seconds` (`kotlin.time.Duration.Companion.seconds`). `MutableClock.setInstant(...)` still takes `java.time.Instant` so wrap with `(...).toJavaInstant()`.

### Verified

- Local: `./gradlew :import-export-android:compileStoreDebugAndroidTestKotlin :app:migration:compileStoreDebugAndroidTestKotlin` → green.
- Local: `./gradlew :app:compileStoreProdDebugAndroidTestKotlin :crypto-android:compileJceDebugAndroidTestKotlin :local-android:compileDebugAndroidTestKotlin :messaging:compileDebugAndroidTestKotlin :bubbles:compileDebugAndroidTestKotlin :widget-android:compileDebugAndroidTestKotlin :ime-android:compileStoreDebugAndroidTestKotlin :app:login:compileStoreDebugAndroidTestKotlin :app:settings:compileDebugAndroidTestKotlin :app:help:compileStoreDebugAndroidTestKotlin :app:message-companion:compileDebugAndroidTestKotlin` → all green (no further KMP-drift fallout in androidTest sources).
- TeamCity PR 397 build **`37431` succeeded** (https://ci-android.lunabee.studio/buildConfiguration/LunabeeStudio_Android_OneSafe_PullRequest/37431).

### Notes / chosen patterns

- For androidTest source sets that still use `java.io.File` for disk-side ops (`createNewFile`, `listFiles`), keep the `File` for those calls and convert at the model boundary with `studio.lunabee.onesafe.files.asPath()`. Don't try to lift these tests off `java.io.File` — `MutableClock`/`SystemFileSystem.metadataOrNull` mismatches make a full migration churn for zero portability gain (these tests are Android-instrumented).
- `MutableClock` (org.threeten.extra) accepts only `java.time.Instant`, so `kotlin.time.Instant.toJavaInstant()` is the canonical bridge in tests.
- WorkManager's `WorkInfo.id` and `getWorkInfoByIdFlow(...)` use `java.util.UUID` — kotlin.uuid.Uuid only flows through the OSes own UUID machinery; don't try to bridge.

## Session 2026-05-04 (afternoon — auto mode)

### Done

- **Wire migration of `:crypto-proto`** → `:oneSafe6_KMP:crypto-proto` (Wire 6.2.0 + KMP). `data` field renamed to `data_` (Kotlin
  keyword clash). `ProtoDataSerializer.kt` rewritten to use `ADAPTER.decode/encode`. Consumer `DatastoreEngine.kt` updated for
  `data_` + `copy()` over `toBuilder()`. Kept the new module in `:dependency-injection` provider chain.
- **Dead module removal**: `:common-protobuf` deleted (unused after Wire migrations).
- **`:local-proto` Wire migration BLOCKED**: persistent Hilt KSP error (`'ForceUpgradeProtoData' could not be resolved`) even after
  package rename + cache cleans + daemon restart. Reverted; root cause unknown — `:crypto-proto` works with the same Wire pattern.
- **Paging swap (point 1 of 3)** — `androidx.paging:paging-common` 3.4.2 is KMP-published. Moved
  `paging-common` from `jvmMain` to `commonMain` in `:oneSafe6_KMP:domain` and `:oneSafe6_KMP:repository`. Lifted to commonMain:
  `SafeItemRepository`, `SafeItemDeletedRepository`, `SafeItemWithIdentifier` (`javaClass` → `this::class`), `ItemNameWithIndex`,
  `GetAllSafeItemsWithIdentifierUseCase`, `GetPagerItemByParentsUseCase`, `GetPagerItemFavoriteUseCase`, `SafeItemLocalDataSource`,
  `SafeItemRepositoryImpl`, `SafeItemDeletedRepositoryImpl`. `javax.inject.Inject` swapped to `studio.lunabee.onesafe.di.Inject`.
- **Mechanical lift (point 2 of 3, partial)**:
  - `:oneSafe6_KMP:local-room` — 21 RoomXxx entity classes moved from androidMain → commonMain (RoomSafe, RoomContact, RoomMessage,
    RoomSafeItem, RoomSafeItemField, RoomSafeItemKey, RoomBackup, RoomAutoBackupError, RoomCtaState, RoomDoubleRange,
    RoomDoubleRatchetConversation, RoomHandShakeData, RoomIndexWordEntry, RoomMessageOrder, RoomRecentSearch, RoomSafeFile,
    RoomSafeSettings, RoomSentMessage, RoomUpdateSafeItem, RoomContactKey). `javaClass` → `this::class` in equals().
  - 16 DAOs lifted (AutoBackupErrorDao, BackupDao, ContactDao, ContactKeyDao, DoubleRatchetConversationDao, HandShakeDataDao,
    IndexWordEntryDao, MessageDao, RecentSearchDao, SafeDao, SafeFileDao, SafeItemDao, SafeItemFieldDao, SafeItemKeyDao,
    SentMessageDao, SettingsDao). Pure Room API; no Hilt rewires.

### Still blocked / next

- **`:local-room/androidMain/dao/SafeItemRawDao.kt`**: uses Android-only `androidx.sqlite.db.SimpleSQLiteQuery` /
  `SupportSQLiteQuery`. Migrating to Room KMP `androidx.room.RoomRawQuery` is non-mechanical (different `@RawQuery` body type).
- **Datasource `*Impl` lift blocked by triplet**: (a) `studio.lunabee.extension.mapValues` from lbextensions JVM-only,
  (b) `MainDatabase` + `runSQL` (utils use Android `SQLException` + `SupportSQLiteDatabase`), (c) interface deps still in
  `:import-export-repository/jvmMain` (`CloudBackupLocalDataSource`, `IndexWordEntryLocalDataSource`, …). Each datasource pulls one of
  the three.
- **DataStore Proto KMP (point 3 of 3)** — not started. `ProtoSerializer.kt` uses `android.content.Context` + `dataStoreFile`. KMP
  DataStore 1.1+ supports `okio.Path`-based factory but the migration cascades through `ForceUpgradeLocalDatasourceImpl`,
  `PasswordGeneratorConfigLocalDataSourceImpl`, `SettingsLocalDataSource`. Substantial refactor; deferred.

### Doubts / choices (auto mode summary)

1. **Skipped `:local-proto` Wire migration**: tried twice with cache cleans / package rename, persistent Hilt KSP `could not be
   resolved` error despite `:crypto-proto` working with the same pattern. Worth a fresh attempt with deeper Hilt classpath
   investigation, but not without user signal — risk of running in circles.
2. **Picked paging swap before mechanical lifts**: paging swap is a one-line build.gradle change unblocking many files; lifts are
   linear. Doing paging first means subsequent lifts compile against the new commonMain interfaces.
3. **Stopped datasource lift after entities + DAOs**: the datasource layer's three-headed blocker (extensions / MainDatabase /
   jvmMain interfaces) means each datasource is a small project. Easier to address as a follow-up alongside DataStore Proto KMP
   since they share the `:import-export-repository/jvmMain` cascade.
4. **`SafeItemRawDao` deferred**: Room KMP's `RoomRawQuery` is genuinely different from `androidx.sqlite.db.SupportSQLiteQuery`
   (typed bind-args API). Each of the ~13 raw queries needs to be hand-translated and the `@RawQuery` method bodies adjusted.

## Session 2026-05-05

### Done

- **`:remote` → `:oneSafe6_KMP:remote`** (commonMain): all 7 sources lifted via `kmp-library-jvm-convention`. `UrlMetadataApi.downloadImage`
  swapped its JVM-only ktor `File.writeChannel()` for kotlinx.io
  (`bodyAsChannel().readRemaining().readByteArray()` + `SystemFileSystem.sink(path).buffered().write(bytes)`); dropped `.asFile()` bridge.
  `javax.inject.Inject` → KMP common alias (4 files). New `ktor-client-core` libs entry. `:dependency-injection` keeps the Android Hilt
  HttpClient provider unchanged. Six consumer build files rewired. JVM + app + detekt green; iOS targets compile but transitively blocked
  by pre-existing `:import-export-domain` iOS issues.

- **Hilt-test missing-binding fix** (`testTinkDebugUnitTest`, etc.): `DomainTestModule` and `FrameworkTestModule` lagged behind
  production providers after the global File→Path migration. Added `@InternalDir(Logs) Path` provider in `DomainTestModule`; switched
  `@ArchiveCacheDir(AutoBackup/Message/Export)` to return `Path` and added the missing `Import` provider in `FrameworkTestModule`.
  `:crypto-android:testTinkDebugUnitTest` now green.

- **`:oneSafe6_KMP:import-export-domain` iOS unblock**:
  - Lifted `domain.model.importexport.ImportMetadata` jvmMain → commonMain (already KMP-friendly).
  - `ExportItem.equals`: `javaClass` → `this::class`.
  - `CloudAutoBackupUseCase`: dropped `studio.lunabee.onesafe.files.delete` (JVM ext) for
    `SystemFileSystem.delete(path, mustExist = false)`.
  - Moved 10 use cases + `AutoBackupItemRepository` that still depend on jvm-only types (`SafeItemRepository`/paging,
    `ZipFolderUseCase`, `RelinkFilesUseCase`) back to `:import-export-domain/jvmMain`: `ExportBackupUseCase`, `ExportShareUseCase`,
    `CloudAutoBackupUseCase`, `LocalAutoBackupUseCase`, `BackupAllSafesUseCase`, `GetMetadataForExportUseCase`,
    `GetMetadataFromArchiveUseCase`, `ShareItemsUseCase`, `GetEnableAutoBackupCtaStateUseCase`. iOS compile of `:import-export-domain`
    now passes; cascades unblock `:oneSafe6_KMP:import-export-core` iOS once its own deps line up.

- **App store-prod unit-test compile fix** (`:app:compileStoreProdDebugUnitTestKotlin`): 5 test files updated for the File→Path /
  InputStream→`kotlinx.io.RawSource` API drift (`AbstractExportUseCaseTest`, `ExportShareUseCaseTest`, `ExportBackupUseCaseTest`,
  `GetMetadataFromArchiveUseCaseTest`, `ImportAuthUseCaseTest`, `MigrateOldArchiveUseCaseTest`) — pass `.asPath()` at engine
  boundaries, `inputStream().asSource()` for ArchiveUnzipUseCase, `SystemFileSystem.source(path)` when `successData` is now a Path.
  `DuplicateItemUseCaseTest` now passes the new `fileCryptoRepository` constructor arg; `OSHiltTest` base adds the shared
  `@Inject` for it.

### Still pending

- iOS link tooling for `linkDebugTestIosSimulatorArm64` errors with `xcrun exit 72` (system Xcode issue, unrelated).
- iOS compile cascade for `:oneSafe6_KMP:import-export-core` still blocked by `:import-export-domain/jvmMain` use cases that need
  the paging unblock (or a `SafeItemListRepository`-style narrow-slice extraction) before `ExportShareUseCase` & co. can lift back to
  commonMain.
- `:benchmark-android` androidTest source has unresolved `CryptoEngineBenchmark` references — predates this session.

## Session 2026-05-04

### Done

- **Wire migration for proto** (`:import-export-proto`): swapped `protobuf-gradle-plugin` + javalite for **Square Wire 6.2.0**. New module
  `:oneSafe6_KMP:import-export-proto` (commonMain via `kmp-library-jvm-convention`, jvm + iosArm64 + iosSimulatorArm64 targets all green).
  Generated Kotlin types live in `commonMain`, `wire-runtime` is `implementation` so Wire/okio don't leak to consumers. Old
  `oneSafe6_Android/import-export/proto/` deleted. Consumer rewrites: `Archive.ADAPTER.encode/decode`, constructors instead of DSL builders,
  okio `ByteString`, snake_case proto field names (Wire keeps proto naming — no Java auto-camelCase), `value` field renamed `value_` by Wire.
  Validated on emulator-5554.

- **`:import-export-core` → `:oneSafe6_KMP:import-export-core`**: relocated to `oneSafe6_KMP/import-export/core/` and most files migrated to
  `commonMain`. Files in `commonMain` now: `ArchiveConstants`, `OkioProtoExt`, `ProtoArchiveKindExt`, `ImportCacheDataSource(+Impl)`,
  `AbstractExportEngine`, `BackupExportEngineImpl`, `ShareExportEngineImpl`, `ImportEngineImpl`, plus new `PathExt.kt` (kotlinx.io
  helpers `recreateDirectory`, `deleteRecursively`, `writeBytes`, `copyTo`). `jvmMain` empty.
  - File IO migrated `java.io.File` → `kotlinx.io.files.Path` + `SystemFileSystem` everywhere.
  - `java.io.IOException` → `kotlinx.io.IOException`.
  - `java.time.LocalDateTime` / `DateTimeFormatter.ofLocalizedDate` for `buildAppendItemName` → expect/actual
    `formatAppendItemDateTime(Instant)`. JVM actual uses `DateTimeFormatter.ofLocalizedDate(SHORT) + "HH:mm"` (full locale fidelity
    preserved). iOS actual is currently a TODO stub emitting `yyyy-MM-dd HH:mm` via kotlinx-datetime — see TODO comment in
    `AppendItemNameFormatter.ios.kt`; wire `NSDateFormatter` later.
  - `javax.inject.{Inject,Singleton}` → `studio.lunabee.onesafe.di.{Inject,Singleton}` (KMP common alias).
  - `kotlin.time.toJavaInstant` dropped.
  - JVM target green; iOS target transitively blocked by upstream `:import-export-domain` issues (see remaining blockers below).

- **Crypto interface split** to free `MainCryptoRepository` of jvm-only types and lift it to commonMain:
  - **`BiometricCryptoRepository`** (jvmMain) — extracted `generateCrypto(... biometricCipher: Cipher?)`,
    `regenerateAndOverrideLoadedCrypto(...)`, `enableBiometric(Cipher, ByteArray?)`. Consumers updated:
    `EnableBiometricUseCase`, `MigrationFromV14ToV15`, `MigrationFromV15ToV16`, `AndroidEditCryptoRepository`. `AndroidMainCryptoRepository`
    implements both. Hilt binding added.
  - **`FileCryptoRepository`** (jvmMain) — extracted `decrypt(File, key, KClass)`, `getDecryptStream`, `getEncryptStream`,
    `getFileEditionEncryptStream`, `getFileEditionDecryptStream`, `encrypt(OutputStream, ByteArray)`. Consumers updated:
    `GetPlainFileUseCase`, `AddAndRemoveFileUseCase`, `GetIconUseCase`, `DuplicateItemUseCase` (domain) +
    `ItemEditionFileFieldManager`, `SaveVideoFromCameraForItemEditingUseCase`, `SaveImageFromCameraForItemEditingUseCase`,
    `AndroidGetCachedThumbnailUseCase` (app). Hilt binding added.
  - **`MainCryptoRepository`** lifted to commonMain (interface now KMP-friendly, no `java.io.*` / `javax.crypto.Cipher`).

- **`SafeItemBinRepository`** (commonMain) — narrow KMP-friendly slice of `SafeItemRepository` exposing only
  `setDeletedAndRemoveFromFavorite(Uuid?, Instant, SafeId)`. Lets `MoveToBinItemUseCase` move to commonMain without dragging in the
  `androidx.paging`-bound full `SafeItemRepository`. `SafeItemRepositoryImpl` implements both; `RepositoryModule` binds same singleton.

- **Domain lifts to commonMain** (each its own commit):
  - Models: `SafeItem`, `SafeItemField`, `SafeItemIdName`, `ItemFieldDataToIndex`, `CrossSafeData` annotation.
  - Repositories: `IconRepository`, `FileRepository`, `SafeItemFieldRepository`, `SafeItemKeyRepository`, `MainCryptoRepository`.
  - Use cases: `IsSafeReadyUseCase`, `ItemDecryptUseCase`, `CreateIndexWordEntriesFromItemUseCase`,
    `CreateIndexWordEntriesFromItemFieldUseCase`, `MoveToBinItemUseCase`, `CleanForAlphaIndexingUseCase`,
    `SortItemNameUseCase`.
  - Common util: `SortedAncestors`.
  - JVM-isms swapped: `Map.toSortedMap()` → `toList().sortedBy { it.first }`, `Map.getOrDefault` → `?: emptyList()`,
    `equals` `javaClass` checks → `this::class != other::class`.

- **`String.removeDiacritics()` expect/actual** in `:oneSafe6_KMP:common`:
  - `commonMain`: `expect fun String.removeDiacritics(): String`.
  - `jvmMain`: `java.text.Normalizer.NFD` + `\\p{Mn}+` strip.
  - `iosMain`: TODO stub returning the input unchanged (cinterop path with `decomposedStringWithCanonicalMapping` didn't resolve cleanly;
    revisit when iOS feature parity is needed). See TODO comment in `StringExt.ios.kt`.

- **Test fixups**: `:import-export-android` unit tests + `:app` androidTest call sites that still passed `File` updated to `.asPath()`.
  `ExportShareUseCaseTest` updated to Wire APIs (`Archive.ADAPTER::decode`).

### Verified

- `:oneSafe6_KMP:{common,domain,import-export-domain,import-export-proto,import-export-core,messaging-domain}:jvmTest` — green.
- `:app:assembleDevBetaDebug` — green; installed + launched on emulator-5554, no FATAL.
- iOS targets green for `:oneSafe6_KMP:{common,domain,import-export-proto}` (iosArm64 + iosSimulatorArm64).
- `./gradlew detekt` — green.

### Known issues (pre-existing, not this session)

- **Hilt codegen failure** in unit tests across `:crypto-android`, `:import-export-android`, `:app`:
  `dagger.hilt.android.internal.testing.root.DaggerDefault_HiltComponents_SingletonC` cannot be resolved.
  Confirmed via `git stash` baseline before any session changes — same failure. Likely Dagger / Hilt version mismatch with KSP. Blocks
  `allTests` and `assembleAndroidTest` for these modules.
- **iOS native link tooling** (`linkDebugTestIosSimulatorArm64`) fails with `xcrun exit code 72` — system / Xcode tooling glitch, not a
  code issue.
- **`:benchmark-android`** androidTest source has unresolved `CryptoEngineBenchmark` references — predates this session.
- **`:oneSafe6_KMP:import-export-domain` iOS compile** still broken upstream (referenced types `ImportMetadata`, `ExportItem.javaClass`,
  `CloudAutoBackupUseCase.delete`, `ExportBackupUseCase` deps `SafeItemRepository`/`ZipFolderUseCase`/`RelinkFilesUseCase`). Cascades to
  `:import-export-core` iOS compile.

### Next steps

1. Lift remaining `:import-export-domain` jvm-only references (mostly the same `javaClass`/`getOrDefault` story we just cleared in
   `:domain` + the `SafeItemRepository`/`ZipFolderUseCase`/`RelinkFilesUseCase` cross-deps still living in non-KMP modules). Once that
   lands, `:import-export-core` iOS compile should pass.
2. Investigate the Hilt codegen failure (start with KSP / hilt-compiler version alignment in `gradle/libs.versions.toml`). Gates
   `allTests` + `assembleAndroidTest`.
3. Replace iOS TODO stubs with real impls:
   - `String.removeDiacritics` on iOS — `NSString.decomposedStringWithCanonicalMapping` strip combining marks (cinterop import to be
     resolved), or lossy ASCII via `dataUsingEncoding(NSASCIIStringEncoding, allowLossyConversion = true)`.
   - `formatAppendItemDateTime` on iOS — `NSDateFormatter` with `NSDateFormatterShortStyle` + `"HH:mm"`.
4. Continue with the `androidx.paging` → `app.cash.paging:paging-common` swap (still the main remaining structural blocker for
   `SafeItemRepository`-bound code).

## Main remaining blockers (current)

Verified 2026-05-03 against tree on `feature/kmp` (HEAD `84182e540`). Updated 2026-05-04 with session-2 progress.

1. **`androidx.paging` → `app.cash.paging:paging-common`** — only platform-portability blocker still pinning live code to JVM/Android. Affects:
   - `:oneSafe6_KMP:repository/jvmMain`: `SafeItemLocalDataSource.kt`, `SafeItemRepositoryImpl.kt`, `SafeItemDeletedRepositoryImpl.kt` (last 3 files in jvmMain that still import `androidx.paging.PagingConfig`/`PagingData`).
   - `:oneSafe6_KMP:local-room/androidMain`: `MessageDao`, `SafeItemRawDao`, `MessageLocalDataSourceImpl`, `SafeItemLocalDataSourceImpl`.
2. **Android-only platform APIs** (will stay in `androidMain` indefinitely or until refactored):
   - SqlCipher + Room build factory: `MainDatabase`, `MainDatabaseTransactionManager`, `SqlCipherDBManager`.
   - `Context`-backed file dirs: `FileLocalDatasourceImpl`, `IconLocalDataSourceImpl`.
   - File-typed cache contracts: `LocalBackupFileCacheDataSource`, `LocalBackupLocalDataSourceImpl` (still bridge `java.io.File` for `:import-export-repository/jvmMain`).
   - Proto DataStore Hilt wiring: `ForceUpgradeLocalDatasourceImpl`, `PasswordGeneratorConfigLocalDataSourceImpl`, `datastore/*Serializer.kt`, `SettingsLocalDataSource`.
   - Legacy migration APIs: `RoomMigration3to4`, `RoomMigration12to13`, `RoomMigration19to20`, `RoomMigration25to26` (use `ContentValues` / `SQLiteDatabase` / `android.database.SQLException` — not yet ported to `SQLiteConnection`).
   - Utils: `SQLHelper`, `SupportSQLiteDatabaseExt`, `InputStreamExt`.
3. **`:oneSafe6_KMP:repository/jvmMain` cleanup** — most remaining files there have **no actual blocker imports** anymore (Instant + java.io migrations cleared the original reasons). They only need:
   - `javax.inject.Inject` → `studio.lunabee.onesafe.di.Inject` import swap (KMP `expect` from `:common`).
   - Move file from `jvmMain/` → `commonMain/`.
   Files in this state: `AutoLockRepositoryImpl`, `SettingsRepository`, `SupportOSRepositoryImpl`, `SupportOSDataSource`, `SafeSettingsLocalDataSource`, `FileRepositoryImpl`, `IconRepositoryImpl`, `FileLocalDatasource`, `IconLocalDataSource`, `AutoBackupItemRepositoryImpl`, `BubblesSafeRepositoryImpl`, `IndexWordEntryRepositoryImpl`, `SafeItemFieldRepositoryImpl`, `SafeItemKeyRepositoryImpl`, `IndexWordEntryLocalDataSource`, `SafeItemFieldLocalDataSource`, `SafeItemKeyLocalDataSource`. (The reference table at the bottom of this file still lists these as `[java.time]` / `[domain jvmMain]` — that's stale; see `## Files left in :oneSafe6_KMP:repository:jvmMain (reference)` for the post-migration mapping.)
4. **`:oneSafe6_KMP:local-room/androidMain` cleanup** — same story for ~30 entities/DAOs/datasources that are now CLEAN of blocker imports but still physically in `androidMain`. The FK chain is no longer cross-cut by `java.time.Instant`; lifting these is a mechanical move (+ `Inject` swap + verify Room KSP picks them up from `commonMain`). Examples: `RoomSafeItem`, `RoomSafeSettings`, `RoomBackup`, `RoomContact`, `RoomMessage`, `RoomSafeItemField`, `SettingsDao`, `SafeItemDao`, `ContactDao`, `BackupDao`, `MessageOrder`, `RecentSearchDao`, `SafeDao`, plus their corresponding `*LocalDataSourceImpl` files.
5. ~~**Android `:import-export-domain` shell**~~ — **DONE** (2026-05-04). Empty Android shell deleted, `include(":import-export-domain")` removed from `settings.gradle.kts`. All consumers were already pointing at `projects.oneSafe6KMP.importExportDomain`. Verified `:app:assembleDevBetaDebug` + dependent modules compile.

6. ~~**`:oneSafe6_KMP:import-export-domain` jvmMain → commonMain**~~ — **DONE** (2026-05-04). All 41 files lifted to `commonMain`. Type replacements applied:
   - `java.io.File` → `kotlinx.io.files.Path`
   - `java.io.InputStream` → `kotlinx.io.RawSource`
   - `java.net.URI` → new value class `studio.lunabee.onesafe.domain.model.uri.OSUri`
   - `java.time.LocalDateTime` / `DateTimeFormatter` → `kotlinx.datetime.LocalDateTime` + `LocalDateTime.Format { ... }`
   - `java.util.zip.ZipFile` → new `ArchiveUnzipper` interface in commonMain; concrete `ArchiveUnzipperImpl` lives in `:oneSafe6_KMP:import-export-repository/jvmMain` and is wired through Hilt
   - `javax.inject.Inject` → `studio.lunabee.onesafe.di.Inject`
   Cascading consumer updates: `FrameworkModule` providers now return `Path` for `ArchiveCacheDir(*)`; ~15 Android callers updated (ViewModels, ImportSaveDataDelegate, ExportWorker, messaging use cases). `DomainModule` adds a Path provider for `InternalDir(Logs)` alongside the existing File provider so legacy callers keep compiling.

### Major unblocks since last revision of this file

- **`java.time.Instant` → `kotlin.time.Instant` migration: DONE** across the whole codebase (commits `d6b9c3018`, `c688c0f89`, `44f421f45`, `d72879fcc`, `adc1a2bbb`, `84182e540`). Was the biggest single blocker. Only one remaining `java.time` reference in `:oneSafe6_KMP`: `RoomMigration25to26.kt` (legacy `android.database` migration — kept in androidMain anyway).
- **FK chain in `:local-room`** no longer Instant-blocked — every entity / DAO that was transitively pinned by `RoomSafeItem`/`RoomSafeSettings`/etc. now has clean imports.
- **`:oneSafe6_KMP:repository/jvmMain`** went from **14 files → 3 files** that genuinely need to stay (paging-only). The other 17 are awaiting a mechanical move.

## Completed (this session)

### Repository module → KMP

`:repository` (Android Gradle JVM-only library) lifted into
`:oneSafe6_KMP:repository`, then portable subset moved to `commonMain`.

- New module: `oneSafe6_KMP/repository/` w/ `kmp-library-jvm-convention`
- Old module deleted: `oneSafe6_Android/repository/`
- 11 consumer build files updated (`project(":repository")` →
  `projects.oneSafe6KMP.repository`)
- `settings.gradle.kts` updated

Source split:

| Source set | Count | Reason |
|------------|------:|--------|
| `commonMain` | 14 | Portable: only domain types in `commonMain`, no JVM-specific deps |
| `jvmMain` | 14 | Use `java.io.*`, `java.time.*`, `androidx.paging`, or domain types still in `:domain` jvmMain |

`commonMain` files:
- Datasources: `ForceUpdateRemoteDatasource`, `UrlMetadataRemoteDataSource`,
  `SafeLocalDataSource`, `PasswordGeneratorConfigLocalDataSource`,
  `RecentSearchLocalDatasource`, `ForceUpgradeLocalDatasource`,
  `GlobalSettingsLocalDataSource`, `SafeIdCacheDataSource`
- Repo impls: `ClipboardRepositoryImpl`, `ForceUpgradeRepositoryImpl`,
  `PasswordGeneratorConfigRepositoryImpl`, `RecentSearchRepositoryImpl`,
  `SafeRepositoryImpl`, `UrlMetadataRepositoryImpl`

`jvmMain` files (java.io / java.time / paging):
- Datasources: `FileLocalDatasource`, `IconLocalDataSource`,
  `SafeItemLocalDataSource`, `SafeSettingsLocalDataSource`,
  `SupportOSDataSource`
- Repo impls: `AutoLockRepositoryImpl`, `FileRepositoryImpl`,
  `IconRepositoryImpl`, `SafeItemDeletedRepositoryImpl`,
  `SafeItemRepositoryImpl`, `SettingsRepository`, `SupportOSRepositoryImpl`

`jvmMain` files (depend on JVM-only domain types — `SafeItemKey`,
`SafeItemField`, `IndexWordEntry`, `IsSafeReadyUseCase`,
`SafeItemRepository`):
- Datasources: `SafeItemFieldLocalDataSource`, `SafeItemKeyLocalDataSource`,
  `IndexWordEntryLocalDataSource`
- Repo impls: `AutoBackupItemRepositoryImpl`, `BubblesSafeRepositoryImpl`,
  `IndexWordEntryRepositoryImpl`, `SafeItemFieldRepositoryImpl`,
  `SafeItemKeyRepositoryImpl`

Code changes:
- `javax.inject.Inject/Singleton` → `studio.lunabee.onesafe.di.Inject/Singleton`
  (KMP expect/actual via `:oneSafe6_KMP:common`)
- `UrlMetadataRemoteDataSource.@Throws` augmented w/
  `kotlin.coroutines.cancellation.CancellationException` (KMP suspend rule)

### Build verification

- `:oneSafe6_KMP:repository:compileKotlinJvm` ✅
- `:oneSafe6_KMP:repository:compileKotlinIosSimulatorArm64` ✅
- `:app:assembleDevBetaDebug` ✅

### Commits made

```
1bc1c8236 refactor(kmp): consolidate :common-jvm, :domain-jvm, :repository into KMP modules; extract password-strength framework
7dde747d5 refactor(error): add ErrorCode factory method, drop legacy jvm.get extension
c79a0427f chore(build): drop iosX64 target, bump androidx-datastore, switch to paging-common
```

## Prior sessions (context)

- `:common-jvm` deleted, contents lifted to `:oneSafe6_KMP:common`
  (`CharArrayExt`, `FlowExt`, `LBResultExt`, `DataStorePreferencesExt`,
  `SecureRandom` w/ jvm+ios actuals)
- `:domain-jvm` deleted, tests relocated to
  `:oneSafe6_KMP:domain/src/jvmTest/`
- nbvcxz wrapper extracted as `:oneSafe6_KMP:framework:password-strength`
- `OSError.ErrorCode` refactor: factory method `get(message, cause)` on
  interface, each subhierarchy provides override (Option B pattern). Drops
  `studio.lunabee.onesafe.jvm.get` extension function.
- `Uuid` migration (commit `a912076f8`)
- Detekt + license header fixes

## Next steps

### To unblock further KMP common lift

`:oneSafe6_KMP:domain/jvmMain` was previously the upstream blocker for
`:repository`. As of this revision the relevant types (`SafeItemKey`,
`SafeItemField`, `IndexWordEntry`, `AutoLockRepository`,
`SafeItemRepository`, `IsSafeReadyUseCase`, …) have been lifted to
`commonMain` (or no longer block — see top "Main remaining blockers" §3).
There is no longer a domain-side blocker for the `:repository` cleanup —
just the mechanical Inject swap + file move.

### Paging types in commonMain

`androidx.paging.PagingConfig` / `PagingData` are JVM-only via
`paging-common`. Still blocks `SafeItemRepositoryImpl`,
`SafeItemDeletedRepositoryImpl`, `SafeItemLocalDataSource` (in
`:repository`) plus `MessageDao`, `SafeItemRawDao`, the corresponding
`*LocalDataSourceImpl`s in `:local-room`. `app.cash.paging:paging-common`
is the KMP drop-in replacement — investigate when iOS feature parity is
needed.

### `java.io.File` / `InputStream` callers — IN PROGRESS

Migrating `java.io` → `kotlinx.io` across stack.

Mapping:
- `java.io.File` → `kotlinx.io.files.Path`
- `java.io.InputStream` → `kotlinx.io.RawSource`
- File ops (`.exists()`, `.delete()`, `.length()`) → `kotlinx.io.files.SystemFileSystem.{exists,delete,metadataOrNull}(path)`

Direction: prefer pure kotlinx.io APIs at call sites over JVM compat extensions
(no expect/actual — kotlinx.io already KMP).

#### Phase 1 — DONE (pushed `77a6254e3`)

`:oneSafe6_KMP:common/src/jvmMain/.../files/PathExt.kt`: JVM compat extensions
(`mkdirs`, `parentFile`, `listFiles`, `inputStream`, etc.) for stopgap use at
JVM-only callers during migration.

#### Phase 2 — DONE

Stack-wide swap of `java.io.File` → `kotlinx.io.files.Path` and
`java.io.InputStream` → `kotlinx.io.RawSource`:

- Domain contracts: `FileRepository`, `IconRepository` ✅
- Repo datasource interfaces: `FileLocalDatasource`, `IconLocalDataSource` ✅
- Repo impls: `FileRepositoryImpl`, `IconRepositoryImpl` ✅
- `:local-room/androidMain` impls: kept `java.io.File` internally, convert
  at boundary via `asPath()` / `asFile()` ✅
- Caller fixes (use cases + Android sources): `DeleteFileAssociatedWithItemsUseCase`,
  `DuplicateItemUseCase`, `GetIconUseCase`, `GetPlainFileUseCase`,
  `AddAndRemoveFileUseCase`, `RelinkFilesUseCase`, `ExportBackupUseCase`,
  `ExportShareUseCase`, `ImportEngineImpl`, `BuildDiagnosticUseCase`,
  `HelpDebugViewModel`, `DebugViewModel`, `VideoDelegate`, `LoadFileWorker`,
  `AndroidGetCachedThumbnailUseCase` ✅

Build verified: `:app:assembleDevBetaDebug` ✅

#### Phase 3 — TODO (out of current scope)

`MainCryptoRepository` still uses `java.io.File`/`InputStream`/`OutputStream`
+ `javax.crypto.Cipher` (latter has no KMP equivalent). Migration deferred.

`GetPlainFileUseCase` return type changed from `LBResult<File>` to
`LBResult<Path>`. Direct callers may need adjusting if they bypassed
`.asFile()` / `.toString()`.

`ExportData.icons`/`files` still `Set<File>`. Conversions added at call sites
(`mapTo(mutableSetOf()) { it.asFile() }`). Consider migrating model when
downstream impl can be made KMP-portable.

### Remaining JVM-only Android Gradle modules

Per root `CLAUDE.md`, candidates for KMP lift:
- ~~`:import-export-domain`~~ — DONE 2026-05-04 (shell deleted, include removed from `settings.gradle.kts`).
- `:remote` (Ktor-based remote data sources — Ktor is KMP)
- `:common-protobuf` (proto schemas)
- `:import-export-core` (some logic JVM-only, may be portable)
- `:import-export-repository` — depends on file-typed contracts in androidMain (`LocalBackupLocalDataSource.getFile: File?`); refactor those to `Path` first.

## `:oneSafe6_KMP:local-room` → KMP — IN PROGRESS

The module already declares `androidLibrary` + `iosArm64` + `iosSimulatorArm64`
targets via `kmp-library-android-convention`, with KSP + Room compiler
configured for all three. The global `java.time.Instant` →
`kotlin.time.Instant` migration has landed, which removed the FK-chain
blocker. The remaining lift is mostly mechanical (Inject swap + file
move) plus the paging-common swap for the last 4 androidMain files.

### Done

- **Pure entities & DAOs** (`commonMain`): `RoomDoubleRatchetKey`,
  `RoomEnqueuedMessage`, `RoomSafeCrypto`, `RoomSafeCryptoUpdate`,
  `RoomDriveSettings`, `RoomAppVisit`, `ItemIdWithAlphaIndex`,
  + DAOs: `EnqueuedMessageDao`, `DoubleRatchetKeyDao`, `DaoUtils`,
  `RoomMigrationSpec11to12`.
- **Converters in `commonMain`**: `SafeIdConverter`, `UuidConverter`,
  `DurationConverter`, `FileConverter` (rewritten for kotlinx.io.files.Path
  ↔ String). `ZonedDateTimeConverter` stays in androidMain (uses
  java.time.ZonedDateTime). `FileConverter` is *not* registered in
  `MainDatabase`'s `@TypeConverters` — Room's built-in
  kotlinx.io.files.Path adapter generates `Path(File)` calling an
  internal kotlinx.io constructor that doesn't compile and shadows the
  user-defined converter; columns stay typed as String, with manual
  Path/File construction at the call site.
- **Migration files in `commonMain`**: `RoomMigration8to9`, `9to10`,
  `13to14`, `15to16`, `16to17`, `22to23`, `24to25` — all converted to
  `migrate(SQLiteConnection)` and `studio.lunabee.onesafe.di.Inject`.
  `RoomMigration22to23` swapped `java.time.Clock` → `kotlin.time.Clock`.
  `addRecursiveCheckTriggers` / `addUniqueBiometricKeyTrigger` are now
  `SQLiteConnection` extensions; `MainDatabaseCallback` overrides
  `onCreate(SQLiteConnection)`.
- **Datasources in `commonMain`**: `SafeIdMemoryDataSource`,
  `EnqueuedMessageLocalDataSourceImpl`, `DoubleRatchetKeyLocalDatasourceImpl`,
  `TransactionProvider` (uses `useWriterConnection { immediateTransaction }`).
- **`java.io.File` → `String`**: Room columns store paths as plain TEXT —
  `RoomSafeFile.file`, `RoomBackup.localFile`, `RoomLocalBackup.localFile`,
  `BackupDao.getFile`, `SafeFileDao.removeFile/getAllFiles`. Consumers
  construct `Path(it)` / `File(it)` / read `.path` at the call site.
  `LocalBackupLocalDataSource.getFile` interface still returns `File?` —
  the bridge stays internal to the Android datasource impl.
- **Domain prerequisite**: `IndexWordEntry` and `SafeItemKey` lifted from
  `:domain/jvmMain` → `commonMain` (drop `javaClass` equality in
  `SafeItemKey`).

### Blockers — files still in `androidMain` and why

**Unblocked since Instant migration — pending mechanical move to commonMain**:
After the global `java.time.Instant` → `kotlin.time.Instant` migration
landed, the FK chain is no longer cross-cut. The following files have
**no remaining blocker imports** (verified by grep) and just need the
`javax.inject.Inject` → `studio.lunabee.onesafe.di.Inject` swap and a
`git mv` to commonMain:
- Entities (all 20): `RoomSafeItem`, `RoomSafeItemField`,
  `RoomSafeSettings`, `RoomContact`, `RoomBackup`, `RoomCtaState`,
  `RoomUpdateSafeItem`, `RoomMessage`, `RoomSafe`, `RoomSafeFile`,
  `RoomSafeItemKey`, `RoomIndexWordEntry`, `RoomContactKey`,
  `RoomDoubleRatchetConversation`, `RoomHandShakeData`,
  `RoomRecentSearch`, `RoomSentMessage`, `RoomAutoBackupError`,
  `RoomDoubleRange`, `RoomMessageOrder`.
- DAOs (15 of 17): all DAOs except `MessageDao` and `SafeItemRawDao`
  (which still use `androidx.paging`).
- Datasources: `AutoBackupErrorLocalDataSourceImpl`,
  `CloudBackupLocalDataSourceImpl`, `ContactKeyLocalDataSourceImpl`,
  `ContactLocalDataSourceImpl`, `ConversationLocalDatasourceImpl`,
  `ForceUpgradeLocalDatasourceImpl`,
  `HandShakeDataLocalDatasourceImpl`,
  `ImportExportBubblesLocalDatasourceImpl`,
  `IndexWordEntryLocalDataSourceImpl`,
  `PasswordGeneratorConfigLocalDataSourceImpl`,
  `RecentSearchLocalDataSourceImpl`,
  `SafeItemFieldLocalDataSourceImpl`,
  `SafeItemKeyLocalDataSourceImpl`,
  `SafeLocalDataSourceImpl`,
  `SentMessageLocalDatasourceImpl`,
  `SettingsLocalDataSource`.
  (Caveat for `ForceUpgradeLocalDatasourceImpl` /
  `PasswordGeneratorConfigLocalDataSourceImpl` — they import their
  Android-only Proto DataStore serializers; they only move once the
  DataStore Proto KMP migration lands. Same for `SettingsLocalDataSource`
  which depends on `datastore/*Serializer.kt`.)

**Still genuinely blocked** — paging:
- `MessageDao`, `SafeItemRawDao`, `MessageLocalDataSourceImpl`,
  `SafeItemLocalDataSourceImpl` — all import `androidx.paging`.

**Genuine `androidMain` (Android-only APIs)** — keep here:
- `MainDatabase.kt` (SqlCipher + `Room.databaseBuilder(context)`)
- `MainDatabaseCallback` (still in `MainDatabase.kt`)
- `MainDatabaseTransactionManager` (Android `Context.deleteDatabase`)
- `SqlCipherDBManager.kt` (SqlCipher Android)
- `FileLocalDatasourceImpl`, `IconLocalDataSourceImpl` (Android `Context`
  for `filesDir`/`cacheDir`)
- `LocalBackupLocalDataSourceImpl`, `LocalBackupFileCacheDataSource`
  (`File`-typed contracts in `:import-export-repository/jvmMain`)
- `SettingsLocalDataSource` (impl wires Android Proto DataStore)
- `ForceUpgradeLocalDatasourceImpl`, `PasswordGeneratorConfigLocalDataSourceImpl`,
  `datastore/*` (Proto DataStore — Android-only here, KMP DataStore exists
  but the Hilt + Context backing is Android-specific)
- `RoomMigration3to4`, `12to13`, `19to20` (use `ContentValues` /
  `SQLiteDatabase` Android APIs)
- `utils/SQLHelper.kt` `runSQL` (catches `android.database.SQLException`)
- `utils/SupportSQLiteDatabaseExt.kt` `addUniqueBiometricKeyTrigger` —
  kept for `RoomMigration12to13` (which still uses the legacy API).
  Canonical version is the `SQLiteConnection` extension in `commonMain`.
- `utils/InputStreamExt.kt` (`java.io.InputStream`/`OutputStream`)

### Next steps to unblock further commonMain lift

1. **Mechanical lift of unblocked files** (top-of-file Main blockers §4) —
   ~30 entities/DAOs/datasources can move from `androidMain` →
   `commonMain` now. No code changes needed beyond the
   `javax.inject.Inject` → `studio.lunabee.onesafe.di.Inject` swap. Verify
   Room KSP still picks them up (ensure `MainDatabase`'s `@Database` entity
   list, `@TypeConverters`, and migration list resolve correctly across
   source-set boundaries).

2. **`androidx.paging` → `app.cash.paging:paging-common`** — unblocks the
   last 4 paging-pinned files in `:local-room/androidMain`
   (`MessageDao`, `SafeItemRawDao`, `MessageLocalDataSourceImpl`,
   `SafeItemLocalDataSourceImpl`) and the last 3 in `:repository/jvmMain`
   (`SafeItemLocalDataSource`, `SafeItemRepositoryImpl`,
   `SafeItemDeletedRepositoryImpl`).

3. **DataStore (Proto) on KMP** — `androidx.datastore:datastore-core` has
   KMP support; the Hilt `@DataStore` qualifier providers stay Android,
   but the serializer + flow code can move to `commonMain`. Unblocks
   `ForceUpgradeLocalDatasourceImpl`,
   `PasswordGeneratorConfigLocalDataSourceImpl`, `SettingsLocalDataSource`.

4. **`utils/SupportSQLiteDatabaseExt`** — drop once `RoomMigration12to13`
   migrates to `SQLiteConnection` (it currently uses `ContentValues` +
   `SQLiteDatabase` — would need a rewrite via `connection.prepare(...)`
   parametric statements). Same for `RoomMigration3to4`, `19to20`, `25to26`.

5. **`MainDatabase.kt` split** — eventually the `abstract class
   MainDatabase` declaration could move to `commonMain` (with all DAOs
   and entities lifted), keeping the build factory + SqlCipher hookup in
   `androidMain` via `actual fun build(...)` or a separate provider.


### Sanity checks before merge

- `./gradlew detekt` (PR template requirement)
- `./gradlew :oneSafe6_KMP:shared:linkDebugFrameworkIosSimulatorArm64`
  (verify SKIE/iOS framework still links)
- `./gradlew allTests`
- `./gradlew allConnectedTests` (instrumented)

## Files left in `:oneSafe6_KMP:repository:jvmMain` (reference)

Updated 2026-05-03. `[paging]` = genuinely blocked (`androidx.paging`
import). `[move]` = no actual blocker, just awaiting `Inject` swap +
file move.

```
src/jvmMain/kotlin/studio/lunabee/onesafe/repository/
├── datasource/
│   ├── FileLocalDatasource.kt              [move]
│   ├── IconLocalDataSource.kt              [move]
│   ├── IndexWordEntryLocalDataSource.kt    [move]
│   ├── SafeItemFieldLocalDataSource.kt     [move]
│   ├── SafeItemKeyLocalDataSource.kt       [move]
│   ├── SafeItemLocalDataSource.kt          [paging]
│   ├── SafeSettingsLocalDataSource.kt      [move]
│   └── SupportOSDataSource.kt              [move]
└── repository/
    ├── AutoBackupItemRepositoryImpl.kt     [move]
    ├── AutoLockRepositoryImpl.kt           [move]
    ├── BubblesSafeRepositoryImpl.kt        [move]
    ├── FileRepositoryImpl.kt               [move]
    ├── IconRepositoryImpl.kt               [move]
    ├── IndexWordEntryRepositoryImpl.kt     [move]
    ├── SafeItemDeletedRepositoryImpl.kt    [paging]
    ├── SafeItemFieldRepositoryImpl.kt      [move]
    ├── SafeItemKeyRepositoryImpl.kt        [move]
    ├── SafeItemRepositoryImpl.kt           [paging]
    ├── SettingsRepository.kt               [move]
    └── SupportOSRepositoryImpl.kt          [move]
```
