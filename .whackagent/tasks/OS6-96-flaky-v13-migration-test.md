---
issue: OS6-96
phase: validated
type: bug
wiki:
note: Unattended run (autopilot, 2026-11-30). Spec from the card, TeamCity build 55617.
created: 2026-11-30
---

## Context / Decisions

TeamCity build 55617 (PR #738, seed 10746) failed on `MigrationFromV13ToV14Test.run_migrationFromV13ToV14_test`
(`oneSafe6_Android/app/migration/src/test/kotlin/studio/lunabee/onesafe/migration/MigrationFromV13ToV14Test.kt`):
`OSStorageError(code=UNKNOWN_DATABASE_ERROR) cause=SQLiteConstraintException: UNIQUE constraint failed: Contact.id`.

Cause: `defaultContact()` draws each contact id with `testUUIDs.random(OSTestConfig.random)` from the 1000 fixed
`testUUIDs`. The test creates two contacts, so both draws can return the same id. The second `createContactUseCase`
call then breaks the primary key. History: 1 failure in 270 PR builds.

Reproduce: `cd oneSafe6_Android && python3 ci/set_test_seed.py --seed 10746`, then
`./gradlew :app:migration:testStoreReleaseUnitTest -Pstudio.lunabee.testBuildType=release`. Run the whole module:
the other tests consume `OSTestConfig.random` first. Revert `OSTestConfig.kt` after.

Production is not affected: contact ids come from `Uuid.random()` (`CreateInvitationUseCase`,
`AcceptInvitationUseCase`).

Decisions:
- Fix in the test only. Every id `defaultContact()` builds (`id` and `sharedConversationId`) comes from one shuffled
  copy of `testUUIDs`, so no two ids repeat in the test. (autopilot assumption)
- `sharedConversationId` has no unique constraint in `Contact`, but two contacts sharing one conversation id is not a
  real state, so it gets distinct ids too. (autopilot assumption)
- Other uses of `testUUIDs.random(` were checked. `WriteMessageScreenTest` draws one `contactId` per mocked UI state
  and never stores it, so it cannot collide. It stays unchanged. (autopilot assumption)

## Acceptance criteria

- [x] The failure is reproduced locally with seed 10746 before the fix.
- [x] With the fix, the same seed passes the whole `:app:migration` unit test task.
- [x] The two contacts of `MigrationFromV13ToV14Test` never share an `id` or a `sharedConversationId`, whatever the seed.
- [x] No test removed, `@Ignore`d or weakened.
- [x] `:app:migration` unit tests and `./gradlew detekt` green.

## Implementation

`MigrationFromV13ToV14Test.kt`: a private `uniqueUuids` iterator over `testUUIDs.shuffled(OSTestConfig.random)`.
`defaultContact()` takes `uniqueUuids.next()` for `id` and for `sharedConversationId`. The 4 ids are drawn from 1000
distinct values, so they never repeat, whatever the seed. The shuffle still uses `OSTestConfig.random`, so a run stays
reproducible from its seed.

Reproduction: seed 10746, whole `:app:migration:testStoreReleaseUnitTest -Pstudio.lunabee.testBuildType=release`
before the fix: 45 tests, 1 failed, `MigrationFromV13ToV14Test > run_migrationFromV13ToV14_test`, `OSStorageError`
caused by `SQLiteConstraintException`. Same test, seed and exception as TeamCity build 55617.

`:app:assembleDevBetaDebug` and `allTests` were not run: the change is in one test file of `:app:migration`.

## Verification

- Seed 10746, whole `:app:migration` unit test task: red before the fix, green after.
- Default seed, whole `:app:migration` unit test task: green.
- `./gradlew detekt`: green.
- No app runtime check: the change is test-only.

## Review

### validation (autopilot)

LENSES: style ✓ · elegance ✓ · structure ✓ · correctness ✓. No focused topic matched the diff.
Verdict clean, no finding. Autofix changed nothing.
