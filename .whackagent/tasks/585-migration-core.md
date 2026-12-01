---
issue: 585
phase: validated
wiki: "[[safe-migrations]]"
note: Library from LunabeeStudio/LBAndroid#370 (ticket LunabeeStudio/LBAndroid#369), consumed from Maven Central through develop's lunabee-library 4.18.1 (BOM ships migration-core 1.0.0).
created: 2026-10-16
---

## Context / Decisions

spec: issue #585 body (excerpt from the LBAndroid#369 library grill)

Move oneSafe6's per-safe app data migrations (`oneSafe6_Android/app/migration/`) onto the Lunabee library `studio.lunabee.migration:migration-core`, to validate the library before its release. Behaviour stays the same except for the two bug fixes below.

**Library API** (package `studio.lunabee.migration`, source in LBAndroid worktree `369-kmp-app-migration`)
- `LBMigration<in Input>`: `startVersion`, `endVersion`, `suspend fun migrate(input: Input)`. A step throws on failure.
- `LBMigrationRunner<Input>(migrations, lastVersion).run(input, versionStore): LBResult<Unit>`. It saves the version after each step, stops at the first failure, returns any step or store error as `Failure`, rethrows `CancellationException`, fails with `LBMissingMigrationException(fromVersion)` when no step starts at the current version, and runs nothing when the stored version is ≥ `lastVersion`.
- `LBMigrationVersionStore`: `getVersion()` / `setVersion(version)`.

**Setup**
- Bump `lunabee-library` from 4.15.0 to 4.17.0 (only in mavenLocal today). The BOM diff only adds synchronization 2.1.0 and migration 1.0.0; existing pins are unchanged.
- Add a catalog entry `lbmigration = { group = "studio.lunabee.migration", name = "migration-core" }` (version from the BOM) and add it to `app/migration` dependencies. `mavenLocal()` is already in `settings.gradle.kts`.

**Decisions**
- **Steps are built eagerly.** Drop every `dagger.Lazy`; `LoginAndMigrateUseCase` injects the 17 steps directly. Steps have no init work, so building them at each login is negligible. A lazy wrapper would repeat each version pair outside the step.
- **Runner and store live in `LoginAndMigrateUseCase.kt`.** The use case builds `LBMigrationRunner(listOf(...17 steps), MigrationConstant.LastVersion)` as a private val. The "add further migration here, bump LastVersion" comment stays on that list. A private `SafeMigrationVersionStore(safeRepository, input)` class in the same file returns `input.version` from `getVersion()` and calls `safeRepository.setSafeVersion(input.id, v)` from `setVersion(v)`. It is built per login. No new Hilt module, no new folder.
- **Input = `MigrationSafeData0`.** `AppMigration0` and the sealed `AppMigration` interface are deleted. Steps v0→v14 implement `LBMigration<MigrationSafeData0>` directly. `AppMigration15(start, end)` stays as the adapter: it implements `LBMigration<MigrationSafeData0>`, its final `migrate(input)` calls an abstract typed `migrate(migrationSafeData: MigrationSafeData15)` with `input.as15()`. All step `migrate` methods return `Unit` and throw on failure; steps that wrap their body in `OSError.runCatching` call `.getOrThrow()` on it.
- **Failure ends the login.** `LoginAndMigrateUseCase` keeps returning `Failure` when the run fails. The post-migration work (clear unexpected safe id, load safe, load master key, relink files) stays inside `OSError.runCatching` and runs only after a successful run. `setLastPasswordVerification` keeps its place before the migrations. This fixes the infinite loop: today a step returning `Failure` is retried forever because the `while` never advances `version` (`LoginAndMigrateUseCase.kt:146-171`).
- **`MISSING_MIGRATION` is kept.** The use case maps `LBMissingMigrationException` to `OSMigrationError.Code.MISSING_MIGRATION` (message names the from version and `LastVersion`, cause = the library exception). The KMP `error` module and `OSMigrationErrorExt` are not touched.
- **The unconditional `setSafeVersion(id, LastVersion)` after the loop is dropped.** The runner owns every version write. Its only effect today is to pull a version above `LastVersion` down to 17 (test safes at `Int.MAX_VALUE`, or data from a newer app). Such a version is now left as it is.
- **Fix the `as15()` NPE on safes at v14 or lower.** On those safes `encIndexKey` and `encItemEditionKey` are `[0]` placeholders, so `MigrationSafeData0` holds `null`. `MigrationFromV14ToV15` fills them in the DB, but the input object never changes, so `as15()` hits `encIndexKey!!` at V15→16 and the login fails once (the next login re-reads the crypto and succeeds). Fix: the three nullable keys of `MigrationSafeData0` (`encIndexKey`, `encBubblesKey`, `encItemEditionKey`) become `var`, and `MigrationFromV14ToV15` writes the merged keys back into the input after `updateSafeCrypto`. Only V14→15 creates those keys and old steps are frozen, so the DB and the input stay in sync. Rejected: re-reading the crypto from the DB in the adapter (adds a repository to every v15+ step and one query per step).
- **Logging**: the runner logs each step's success and failure. The use case keeps only its overall "migration from vX to vY succeeded" line; per-step log lines in the use case go away.
- **Tests**:
  - The step tests call the throwing `migrate`. A throw fails the test. `MigrationFromV9ToV10Test` drops its 4 `assertSuccess` on the result. `MigrationFromV15ToV16Test` keeps calling the typed `migrate(MigrationSafeData15)`.
  - Two new tests in `LoginAndMigrateUseCaseTest` (Robolectric): a safe at v14 with `[0]` placeholder keys logs in, and a safe with an unknown version fails with `MISSING_MIGRATION` (details in the acceptance criteria).
  - Stop-on-failure, missing step and up-to-date runs are covered by `LBMigrationRunnerTest` in the library; no fake failing step on the oneSafe6 side.
- **PR shape**: draft PR pinned on 4.17.0 with no temporary build plumbing. CI cannot resolve mavenLocal artifacts, so CI is red on the draft and the proof is the local build, tests and detekt. The PR stays draft and `/wa-validate` waits until 4.17.0 is on Maven Central and CI is green. Met on 2026-11-10: develop already pins `lunabee-library = "4.18.1"` from Maven Central, and the rebase keeps that pin.
- Android only. iOS has no equivalent of this module.

## Acceptance criteria

- `gradle/libs.versions.toml` declares `lbmigration`, resolved through the `lunabee-library` BOM (4.17.0 or later; develop's 4.18.1 since the 2026-11-10 rebase); `app/migration` depends on it. No other pin changes.
- `LoginAndMigrateUseCase` and the `migration/` steps have no `dagger.Lazy` (`globalmigration/` is out of scope and unchanged), and `app/migration` has no `AppMigration0` and no `AppMigration` sealed interface. Every v0→v14 step implements `LBMigration<MigrationSafeData0>`, and V15→16 and V16→17 extend `AppMigration15`. All step `migrate` methods return `Unit`.
- `LoginAndMigrateUseCase` runs the steps through `LBMigrationRunner` with a per-safe `LBMigrationVersionStore` backed by `SafeRepository.setSafeVersion`. Its hand-written `while` loop and the unconditional `setSafeVersion(id, LastVersion)` are gone.
- Existing `LoginAndMigrateUseCaseTest` cases (login, wrong password, not signed up, already signed in) still pass.
- New test: a safe set to version 14 with `[0]` placeholder `encIndexKey` and `encItemEditionKey` logs in successfully, ends at version 17, and has non-placeholder keys in the DB.
- New test: a safe set to version -1 fails to log in with an `OSMigrationError` whose code is `MISSING_MIGRATION`, and the stored version stays -1.
- The migration step instrumented tests (V4→5, V6→7, V9→10, V10→11, V11→12, V13→14, V15→16) compile against the throwing `migrate` and pass on the emulator.
- `./gradlew :app:assembleDevBetaDebug`, the `app/migration` unit tests and `./gradlew detekt` pass locally.
- On the emulator, an existing up-to-date safe still logs in with password and with biometrics, and its items open.
- Every step from V0→1 to V16→17 has a test that checks its own effect. V4→5, V6→7, V9→10, V10→11, V11→12, V13→14 and V15→16 keep their instrumented tests. The other ten steps have unit tests built on a shared harness (`MigrationStepTest`), so a new step test only seeds its version, runs the step and asserts.
- A full-chain test logs in a safe from every version 0 to 16 through `LoginAndMigrateUseCase`. Each one ends at `LastVersion`, and a second login succeeds.
- A safe still at version 0 logs in: `MigrationFromV0ToV1` also re-encrypts the safe row's `encTest` (copied as V0 by the Room migration 12→13) and the input's `encTest`, so the login after the chain no longer fails with `NO_SAFE_MATCH_KEY`.

## Implementation

Run by `/wa-autopilot` on 2026-10-16, in 2 bricks plus 1 autofix round.

- **Brick 1: library swap.**
  - `gradle/libs.versions.toml` bumps `lunabee-library` to 4.17.0 and adds `lbmigration`. `app/migration/build.gradle.kts` adds `implementation(libs.lbmigration)`.
  - `migration/AppMigration.kt` is renamed to `AppMigration15.kt` (detekt rules `Filename` and `MatchingDeclarationName`). It keeps only the `AppMigration15` adapter; the sealed `AppMigration` and `AppMigration0` are gone.
  - All 17 `MigrationFromVxToVy` steps implement `LBMigration<MigrationSafeData0>` (v15+ through `AppMigration15`) and return `Unit`. Steps that wrap their body use `OSError.runCatching { }.getOrThrow()`. V2→3 and V16→17 use a block body because `edit` / `delete` return non-`Unit` values.
  - `LoginAndMigrateUseCase`:
    - steps are injected directly and listed in `private val runner = LBMigrationRunner(...)`, declared above the `invoke` methods;
    - a private stateless `SafeMigrationVersionStore` sits in the same file;
    - `LBMissingMigrationException` is mapped to `MISSING_MIGRATION`;
    - post-migration work runs only on `Success`, inside `OSError.runCatching`;
    - the overall log line fires when `input.version < LastVersion`.
  - `MigrationFromV9ToV10Test` drops the 4 `assertSuccess` on step results.
- **Brick 2: as15 NPE fix and tests.**
  - The three nullable keys of `MigrationSafeData0` are `var`. `MigrationFromV14ToV15` writes the merged keys back into the input.
  - `MigrationFromV13ToV14` uses `cipherData = it`, because the `var` broke a smart cast.
  - `LoginAndMigrateUseCaseTest` gains `login_from_v14_with_placeholder_keys_test` and `login_with_unknown_version_test`. The v14 test fails without the write-back (implementer checked by removing it temporarily).
- **Wiki**: new page `docs/features/safe-migrations.md`, plus an index line.
- **Proof**:
  - `./gradlew :app:assembleDevBetaDebug` ✅
  - `:app:migration:testDevDebugUnitTest` 15/15 ✅ (LoginAndMigrateUseCaseTest 6/6)
  - `./gradlew detekt` ✅
  - `:app:migration:connectedDevDebugAndroidTest` 15/15 on the emulator ✅
- **Behaviour change accepted by the spec**: a non-`OSError` throwable from a step or from `setSafeVersion` now comes back as a `Failure` and no longer escapes the use case.

## Review

### validation (autopilot) — 2026-10-16

- **Round 1** (style ✓ · elegance ✓ · structure ✓ · correctness ✓): 4 minor findings.
  - [elegance] `MigrationSafeData15.encBubblesKey` had become `var` → reverted to `val` (autofix).
  - [elegance] `SafeMigrationVersionStore` kept a `var version` only for the log → made stateless, and the log now uses `input.version` vs `LastVersion` (autofix).
  - [style] `runner` was declared after the `invoke` methods → moved above them (autofix).
  - [correctness] criterion 2 said "`app/migration` has no `dagger.Lazy`", but `globalmigration/GlobalMigrationUseCase` is out of scope → criterion narrowed in this file, no code change.
- **Round 2** (style ✓ · elegance ✓ · structure ✓ · correctness ✓): clean. All 4 findings are fixed and nothing new was found.
- Tools: detekt ✅ (validation stage).

### validation (readiness) — 2026-11-10

- Entry: `phase: validated`, code untouched since its review, PR draft and CONFLICTING (develop 385 commits ahead). Readiness only, no verifier rerun.
- Rebase onto `origin/develop`, two mechanical conflicts:
  - `gradle/libs.versions.toml`: kept develop's `lunabee-library = "4.18.1"` (Maven Central, BOM ships migration-core 1.0.0) over the branch's 4.17.0.
  - `docs/features/index.md`: kept both index lines (`glossary`, `safe-migrations`).
- Develop never touched `app/migration` since the fork point; `LastVersion` is still 17.
- [tool:build] minor: `LoginAndMigrateUseCaseTest.kt:117` (new `login_with_unknown_version_test`) used the deprecated `assertFailure(value, message)` overload → now `assertFailure(result, OSMigrationError.Code.MISSING_MIGRATION)`. Fixed (test-only, user's yes). The same deprecated calls at lines 68, 76, 87 predate this ticket: left alone.
- Tools: detekt ✅.

### validation — 2026-11-10 (after feedback round 1)

- Scope: ticket range `1232c9f2f^..HEAD` (40 files). Main verifier only (no `review.focus`). The Lunabee rules MCP was unavailable, so the review used `.whackagent/conventions/` and `oneSafe6_Android/CLAUDE.md`.
- Tools: detekt ✅. No open build warnings.
- **Round 1** (style ✓ · elegance ✓ · structure ✓ · correctness ✓): 12 minor findings, all fixed by autofix.
  - [structure] Unused `password` params in `MigrationStepTest` dropped.
  - [structure] `storePlaceholderKeys` moved into `MigrationFromV14ToV15Test` as a private helper.
  - [style] `LegacyV0State` moved after the methods.
  - [elegance] `!!` replaced by `checkNotNull` / `assertNotNull`.
  - [structure] V0 datastore keys `DatastoreMasterKeyTestV0` and `DatastoreSearchIndexKeyV0` moved to `MigrationConstant`.
  - [style] The `MigrationChainTest` loop names the start version in every assertion message. The parameterized-runner half was rejected: no `Parameterized` runner exists in `oneSafe6_Android`. The verifier accepted that.
  - [style] Helper param `step` renamed to `attempt`.
  - [style] `@Config(sdk = [32])` became `Build.VERSION_CODES.S_V2` with a reason. Dropping the pin was rejected, because the test fails on the default Robolectric SDK. The verifier accepted that.
  - [style] `keeps_position_ordering_test` renamed to `sets_position_ordering_test`.
  - [elegance] `MigrationFromV14ToV15Test` uses `PlaceholderKey` and `assertContentEquals`.
  - [style] The step tests moved to the mirrored package `migration/migration/`.
  - [style] Wiki `safe-migrations.md`: "Add a step" now points at the harness, and the write-back note covers V0→1.
- **Round 2**: 1 new minor finding.
  - [structure] `MigrationFromV0ToV1` kept a private copy of `DatastoreUsername` → it now uses `MigrationConstant.DatastoreUsernameV0` (same value). Fixed.
- **Round 3**: clean, all four lenses. Fixed: 13, withdrawn: 0, disputed: 0.
- Autofix touched code after the user's test: test sources, the `MigrationConstant` constants and `MigrationFromV0ToV1` (constants only, no behaviour change), and the wiki.

## Verification

- ✅ The build, unit tests and detekt pass locally against mavenLocal (see Implementation).
- ✅ After the 2026-11-10 rebase onto develop (lunabee-library 4.18.1 from Maven Central): `./gradlew :app:assembleDevBetaDebug`, `./gradlew allTests` and `./gradlew detekt` pass; `:app:migration:connectedDevDebugAndroidTest` 13/13 on a Pixel_10_Pro AVD (API 17); `:app:migration:testDevDebugUnitTest` re-run after the test fix, LoginAndMigrateUseCaseTest 6/6.
- ✅ Instrumented step tests pass on the emulator: V4→5 (2), V6→7 (1), V9→10 (4), V10→11 (1), V11→12 (1), V13→14 (1), V15→16 (2), plus AndroidMultiSafeMigrationProviderTest (1).
- ✅ Password login: on the devBeta app, a safe created through the `create-safe` dev deeplink unlocked after a force-stop and relaunch and showed Home, with no FATAL in logcat.
- ✅ Biometric login on a berth emulator: fingerprint enrolled, "Use biometric" turned on, then force-stop and relaunch. The BiometricPrompt appeared and `emu finger touch 1` unlocked to Home, with no FATAL and no migration error in logcat.
- ✅ Item opens: the Discover tutorial items were created, and "Bank" opened on its detail screen after the biometric login.
- The up-to-date path is proven on a device. The v14 placeholder-keys path and the missing-step path are proven by the unit tests, not on a device.
- The runtime checks ran before autofix round 1. That round changed only `val`, a log condition and member order, with no behaviour change, and the unit tests were re-run after it.
- Screenshots: `/private/tmp/claude-501/-Users-rlatapy-luna-dev-oneSafe-Android/ecb654a1-32fe-4074-b4e3-1b398693f83b/scratchpad/585/` (`home.png`, `bio-login.png`, `item.png`).
- ✅ Feedback round 1 (2026-11-10): `:app:migration:testDevDebugUnitTest` 32/32 (step tests for every step not covered on device, plus login from every version 0..16); `:app:migration:connectedDevDebugAndroidTest` 13/13 on a berth emulator; build, `allTests` and detekt pass. App not re-driven: test-only plus the V0-only path, which the unit tests cover.
- ✅ Validation autofix (2026-11-10): `:app:migration:testDevDebugUnitTest` 32/32, detekt and `:app:assembleDevBetaDebug` pass after round 2; `allTests` and instrumented 13/13 (berth) pass after round 1. The app was not re-driven: the autofix only moved constants and reshaped tests.

## Feedback

### Round 1 — 2026-11-10

- **Asked**: "yes make it all tested with a nice generic/re-usable test architecture" — every migration step tested on its own effect, plus a full-chain test from version 0, on a reusable harness.
- **Triage**: adjustment (coverage beyond the spec; acceptance criteria extended). Route: implementer.
- **Changed**:
  - New unit-test harness under `app/migration/src/test/.../migration/harness/`: `MigrationStepTest` (Robolectric + Hilt base: `seedSafe(version) { populate }`, `runStep`, `assertStepLeavesSafeUntouched`, `assertLoginMigratesToLastVersion`) and `LegacyV0Seeder` (turns a signed-up safe into the real version-0 shape).
  - New step tests under `steps/`: V0→1 (3), V1→2, V2→3, V3→4, V5→6 (2), V7→8, V8→9 (2), V12→13, V14→15 (2), V16→17. Existing instrumented step tests unchanged: they use the androidTest-only `OSHiltTest`, and sharing the base across source sets would need a Gradle `srcDir` change.
  - New `MigrationChainTest`: login from every version 1..16, and from a version-0 safe.
- **Bug found and fixed (user's call: fix in this PR)**: a safe still at version 0 ran all 17 steps, but the first login then failed with `NO_SAFE_MATCH_KEY`.
  - Cause: `RoomMigration12to13` copies the datastore key test into the safe row at DB open, so it is V0-encrypted. `MigrationFromV0ToV1` re-encrypted only the datastore copy. V14→15 and V15→16 also write `input.encTest` back into the row.
  - Fix: `MigrationFromV0ToV1` re-encrypts the safe row's `encTest` and the input's `encTest`. `MigrationSafeData0.encTest` becomes `var`, the same pattern as the keys of V14→15.
  - Before the fix, the V0→1 step test and the V0 chain test fail; after it, they pass.
- **Checked, not changed**: V13→14 decrypts the bubbles key with the stale `input.version`. Real V0 data can't reach that path, because a safe at V0 has no bubbles key (placeholder → null).
- **Warnings**: none new.
- **Review**: deferred to `/wa-validate`.
- **Verify**:
  - `:app:assembleDevBetaDebug`, `allTests` and `detekt` pass.
  - `:app:migration:testDevDebugUnitTest`: 32 tests, 19 of them new.
  - `:app:migration:connectedDevDebugAndroidTest`: 13/13 on a berth emulator.
  - The app itself was not re-driven: this round changed tests and the V0-only path, which the unit tests cover.

