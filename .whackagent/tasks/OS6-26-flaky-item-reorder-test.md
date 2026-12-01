---
issue: OS6-26
phase: validated
type: bug
wiki:
note: Unattended grill (autopilot + fixing-flaky-tests, 2026-11-20).
created: 2026-11-20
---

## Context / Decisions

`ItemEditionNavigationTest.item_edition_to_item_reorder_screen_without_changes_test` failed in 5 of the last 300
TeamCity runs, each on a different PR: 54305 (pull/725), 53958 (pull/705), 53867 (pull/694), 53711 (pull/671/merge),
53547 (pull/656/merge). Latest error (54305): `AssertionError: Failed to assert the following: (is not enabled)` on
`SaveAction` of the reorder screen. OS6-24 also saw a 10 s timeout waiting for `ItemReOrderScreen` under heavy local load.

Lead from the code:
- `ItemFormViewModel` starts in `Idle`, then loads the item off the main thread and appends its fields:
  `_uiFields.value += initialInfo.fields`. The form renders and accepts input while it loads
  (`ItemFormScreen`: `Initializing -> // no-op but render fields`).
- The test opens the edit form, adds 2 fields at once and opens the reorder screen. It never waits for the item's own
  field. On a slow agent the load lands after that.
- `ItemReOrderScreen` keeps the list it was opened with (`remember { mutableStateOf(initialList) }`), while the caller
  recomputes `initialList` from `uiFields` on every recomposition. Once the loaded field is appended, the two lists differ,
  so `isReOrderSaveEnabled` returns `true` with no change by the user.

Decisions:
- Reproduce first by delaying the item load in a temporary probe. (autopilot assumption)
- Fix the test: wait until the item's loaded field is shown before acting on the form. A user cannot add a field within
  the few ms the load takes, and the form renders during the load on purpose, so the product is not changed. Blocking
  input during the load is a product call, left to the team. (autopilot assumption)
- Scope: this test, plus any test of `ItemEditionNavigationTest` that acts on the form before its fields are loaded. No
  timeout raise, no retry rule. (autopilot assumption)
- Proof: red with the probe before the fix, green after; then the PR build green 5 runs in a row on TeamCity.

## Acceptance criteria

- [x] The failure is reproduced locally before the fix, with its cause named in `## Implementation`.
- [x] The test waits for the item's loaded fields before it edits the form; no `WaitTimeoutMillis` raise, no retry or rerun rule.
- [x] With the item load delayed, the test fails before the fix and passes after it.
- [x] No test removed, `@Ignore`d or weakened.
- [x] `ItemEditionNavigationTest` green locally, and `./gradlew detekt` green.
- [x] On TeamCity, the PR build is green 5 runs in a row.

## Implementation

Run like CI: `./gradlew :app:testStoreProdReleaseUnitTest -Pstudio.lunabee.testBuildType=release` (the default
`testBuildType=debug` from `gradle.properties` does not create that task).

Reproduction (temporary probes in `ItemFormViewModel` init and the test pages, reverted):

| Probe | Result |
|---|---|
| item load delayed 0.2 / 0.5 / 1 / 1.5 / 2.5 / 4 s | pass: the load lands before `openReorder` or after the assertion |
| timing trace, 1.5 s delay | `addField` +0.2 s, `addField` +0.5 s, `openReorder` +0.66 s, `assertSaveDisabled` +0.71 s, load not landed: the failure window is ~50 ms |
| load held until the reorder screen shows, before fix | **red**: `AssertionError: Failed to assert the following: (is not enabled)` on `SaveAction`, same node bounds as CI build 54305 |
| same probe (released when the reorder screen shows, else after 3 s), without the test fix | **red** |
| same probe, with the fix | green 3/3, whole class |

Cause: the edit form is interactive while the item's fields load. `ItemFormViewModel` appends them when the load lands
(`_uiFields.value += initialInfo.fields`). The test added 2 fields and opened the reorder screen before that. When the
load landed with the reorder screen open, `ItemFormScreen` recomputed `initialList` from `uiFields` (3 fields) while
`ItemReOrderScreen` kept the list it was opened with (2 fields), so `isReOrderSaveEnabled` returned `true`.

Fix (test only):
- `ItemFormPage.assertFieldActionShown(name)`: waits for the field's action button, the counterpart of
  `assertFieldActionGone`. `setInitialInfo` sets every loaded field in one block, so one field shown = load landed.
- `item_edition_to_item_reorder_screen_without_changes_test`: waits for the item's own field before adding fields.
- `item_edition_without_reorder_option_test`: same wait. It was not flaky but passed before anything loaded; it now
  checks the real case, one field and no reorder option (KDoc updated).
- The other tests of the class already wait for the load through a field tag, the item name or a card's reorder button.

## Verification

| Check | Result |
|---|---|
| `ItemEditionNavigationTest`, clean (probes removed), `--rerun` | green 5/5 |
| `./gradlew detekt` | green |
| Runtime check | n/a: test-only change |
| TeamCity gauntlet, PR #728 on `13a7b8743` | green 5/5: 54436, 54437, 54438, 54445, 54446. Earlier breaks: 54377 (infra, emulator hang), 54434 (other flake `ItemDetailsDeleteNavigationTest`, logged as OS6-91) |

## Review

### validation (autopilot), 2026-11-20

Lenses: style ✓ · elegance ✓ · structure ✓ · correctness ✓ (no concurrency or recomposition code touched).
Autofix: KDoc of `item_edition_without_reorder_option_test` ("No field" → "One field"); `## Implementation` added.
