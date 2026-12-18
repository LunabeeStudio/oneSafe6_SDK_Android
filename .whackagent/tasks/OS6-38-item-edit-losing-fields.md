---
issue: OS6-38
phase: validated
type: bug
wiki: []
note: Found by the OS6-36 autopilot (desktop item form, PR #678). KMP fix, Android and desktop both call it. Grilled unattended by /wa-autopilot.
created: 2026-11-17
---

## Context / Decisions

Editing an item can silently lose all its fields. `UpdateItemUseCase` (KMP `domain`, jvmMain) calls
`UpdateFieldsUseCase`, which runs `SafeItemFieldRepository.deleteByItemId(itemId)` and then
`AddFieldUseCase(itemId, fields)`. The re-add returns an `LBResult` that nobody reads. When it fails (field
encryption, index creation or the database insert), the old fields are already gone, the new ones were never saved,
and `UpdateItemUseCase` still returns `Success`. Android's item edition (`SaveItemAndFieldEditionDelegate`) and the
desktop item form (OS6-36) both use this path.

The user asked for the fields to be rolled back on failure: a failed edit must leave the item's fields exactly as they
were before the edit.

What the code says (read for this grill):
- `AddFieldUseCase(itemId, itemFieldsData)` encrypts the fields (`EncryptFieldsUseCase`), builds their search index
  entries (`CreateIndexWordEntriesFromItemFieldUseCase`), then calls `SafeItemFieldRepository.save(fields, entries)`,
  which inserts both in one Room transaction (`TransactionProvider.runAsTransaction`).
- `SafeItemFieldLocalDataSourceImpl.deleteByItemId` runs a bare `DELETE`, outside any transaction.
- `IndexWordEntry.field_match` has `ON DELETE CASCADE` on `SafeItemField`: deleting a field deletes its index entries.
- `deleteByItemId` has a single caller in the whole repo: `UpdateFieldsUseCase`.
- `UpdateItemUseCase` updates the item row (name, icon, color, name index) **before** the fields, and adds/removes
  files **after** them.

Decisions taken while grilling this ticket (all **(autopilot assumption)**):
- **Rollback = one database transaction.** Replace the delete-then-add with a single repository call that deletes the
  item's fields and inserts the new ones (with their index entries) inside one `TransactionProvider.runAsTransaction`.
  A failure inside it rolls the whole replace back, so the old fields and their index entries stay. No manual snapshot
  and restore: a transaction cannot half-restore, a hand-written restore can.
- **Encrypt and index before touching the database.** The new fields are encrypted and their index entries built
  first, outside the transaction. A failure there returns before anything is deleted.
- **API shape.** Add `replaceByItemId(itemId, safeItemFields, indexWordEntries)` (name may follow the file's style) to
  `SafeItemFieldRepository`, `SafeItemFieldLocalDataSource`, their implementations, and a DAO-level path that runs in
  one transaction. Remove `deleteByItemId` from every layer once it has no caller (YAGNI). New public KMP API gets
  KDoc (`review.public_doc: kmp-only`).
- **No copy of the encrypt + index step.** `AddFieldUseCase` and `UpdateFieldsUseCase` share it (for example a small
  internal use case or a function both call). The implementer picks the shape; duplicated zip/encrypt/index code is
  not acceptable.
- **Failure is reported.** `UpdateFieldsUseCase` returns `LBResult<…>`; `UpdateItemUseCase` fails with the same error
  when the field replace fails (for example `getOrThrow()` inside its `OSError.runCatching`).
- **Files are not touched after a field failure.** `UpdateItemUseCase` stops before `addAndRemoveFileUseCase`, so a
  failed edit neither deletes the files of the kept fields nor saves files for fields that were not saved.
- **Scope stays on fields.** The item row update (name, icon, color) that runs before the fields is not rolled back
  when the fields fail: no data is lost there, and making it atomic too would need a transaction across use cases
  (the domain layer has no transaction access today). Named in the report so the user can ask for it.
- **No UI change.** Android already handles a `Failure` from `UpdateItemUseCase` (error shown, form kept). Desktop
  inherits the fix through the same use case. iOS does not call this use case.
- **Tests.** Prove the rollback where the transaction lives: a test that seeds an item with fields, runs the replace
  with data that makes the insert fail inside the transaction (for example a field whose `itemId` breaks the foreign
  key, or a fake DAO/datasource that throws after the delete), then asserts the original fields and their index
  entries are still there. Plus a use case test: `UpdateItemUseCase` returns `Failure` and the item keeps its fields
  when the field step fails. Keep the existing `UpdateItemUseCaseTest` cases green.
- **Runtime proof.** Android emulator: edit an item's fields (rename one, add one, remove one), save, reopen: the
  edit is saved. The failure path is proved by the tests, not on device.

## Acceptance criteria

- [x] When saving the new fields of an item fails, the item keeps exactly the fields (values, order, kinds) and the
      search index entries it had before the edit.
- [x] When saving the new fields fails, `UpdateItemUseCase` returns a `Failure` instead of `Success`.
- [x] When the new fields cannot be encrypted or indexed, nothing is deleted from the database.
- [x] When saving the new fields fails, no file of the item is added or removed.
- [x] A successful item edit still replaces the fields as before (added, removed and changed fields all saved, search
      by field value still finds the item).
- [x] Automated tests cover the rollback and the reported failure.

## Implementation

- Brick 1 — transactional field replace. `SafeItemFieldRepository.replaceByItemId(itemId, safeItemFields, indexWordEntries)` (domain contract, repository impl, `SafeItemFieldLocalDataSource` + Room impl) deletes the item's fields and inserts the new fields and their index entries inside one `TransactionProvider.runAsTransaction`. `deleteByItemId` removed from the repository and datasource layers; the DAO query stays, used only inside that transaction.
- Brick 1 — new `PrepareFieldsToSaveUseCase` (domain jvmMain, `usecase/item`): encrypts fields and builds their index entries. Shared by `AddFieldUseCase` and `UpdateFieldsUseCase`, no duplicated encrypt/index code.
- Brick 1 — `UpdateFieldsUseCase` prepares first (outside the transaction), then calls `replaceByItemId`, and returns `LBResult<Unit>`.
- Brick 2 — `UpdateItemUseCase` calls `updateFieldsUseCase(...).getOrThrow()` inside its `OSError.runCatching`: a field failure returns `Failure` and `addAndRemoveFileUseCase` is never reached.
- Tests: `SafeItemFieldRepositoryTest` (rollback on an FK failure after the delete, plus the success swap) and `UpdateItemFieldFailureTest` (`@BindValue` mock of `PrepareFieldsToSaveUseCase` returning fields with a missing item id; asserts `Failure`, unchanged fields and index entries, files untouched), both in the Android app unit tests (Hilt + real database).
- Desktop (track `develop_windows`, OS6-36): `UpdateFieldsUseCase` now also needs `PrepareFieldsToSaveUseCase` and the default dispatcher in its Koin binding once this lands there.

## Verification

- build: `./gradlew :app:assembleDevBetaDebug` green; `./gradlew :oneSafe6_KMP:shared:compileKotlinIosSimulatorArm64` green.
- tests: `./gradlew allTests` green except `ItemDetailsDeleteNavigationTest.item_details_nav_to_delete_test` (Compose timeout under full-suite load, unrelated); re-run alone green.
- tools: `./gradlew detekt` green.
- runtime (emulator-5554 leased via berth, devBetaDebug, fresh safe): item with fields "alphaval" and "bravoval"; edit renames alphaval to alphavalZED, adds charlieval, deletes bravoval, save → details show exactly alphavalZED and charlieval; search "charlieval" finds the item; search "bravoval" finds nothing.
- failure path proved by tests only, not on device (as decided). "Encrypt/index failure deletes nothing" rests on code order in `UpdateFieldsUseCase` (prepare runs before `replaceByItemId`), no dedicated test.

## Review

### validation (autopilot) — 2026-11-17

Lenses: style ✓ · elegance ✓ · structure ✓ · correctness ✓ · concurrency ✓ (focused verifier, clean).
Round 1: 2 🟡 style findings, both fixed by autofix — copied `Created by` / `Last modified` header lines removed from `PrepareFieldsToSaveUseCase.kt`; `SafeItemFieldReplaceTest` renamed `SafeItemFieldRepositoryTest` (testing.md: `FooTest` for `Foo`).
Round 2: clean. 0 withdrawn, 0 disputed.
