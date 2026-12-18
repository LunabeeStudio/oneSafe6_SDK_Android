# Flaky tests

Every test that fails on CI without a change that explains it gets one entry here, kept for good. The goal is to stop "fix on fix": a fix that only moves the symptom shows up as the same entry failing again after its fix landed.

Robolectric harness, CI seed and pitfalls: [[android-tests]]. Compose 1.12 instrumented crash: `.docs/compose-1.12-test-instability/`.

## Rules

1. **Look here first.** Before you touch a flaky test, find its entry (search the test name and its class). Read what was already tried.
2. **One entry per root cause**, not per test. A cluster of tests failing together in one build is one entry.
3. **Evidence before a fix.** Fill *Seen in* with TeamCity builds from at least two unrelated branches, or one branch with no related change. Write the seed and the agent of each build (see *Collect evidence*).
4. **A fix names its root cause.** "Raised the timeout", "added a wait", "added a retry" are not root causes. When one of them is the right change, say what was slow and why.
5. **A recurrence reopens the entry.** When a fixed entry fails again on a branch that contains its fix, move it back to *Open*, add the build to *Seen in*, and say under *Attempts* why the previous fix was not enough. Never write a second entry for the same test.
6. **Close with proof.** An entry moves to *Fixed* with the fix commit. It stays there.

## Collect evidence

```sh
teamcity run tests <build> --failed                    # failed tests
teamcity run log <build> --failed --raw                # stacks + compose tree dump
teamcity run log <build> --raw | grep "Use seed"       # CI seed, replay with ci/set_test_seed.py --seed <n>
teamcity api "/app/rest/builds/id:<build>?fields=agent(name),branchName,revisions(revision(version))"
# History of one test, all branches
teamcity api "/app/rest/testOccurrences?locator=test:(name:<fully.qualified.Class.method>),status:FAILURE,count:50&fields=testOccurrence(build(id,branchName,startDate))"
# Is a fix in the failing revision?
git merge-base --is-ancestor <fix-commit> <build-revision> && echo contains-fix
```

Builds below are TeamCity *Pull Request* job ids (`LunabeeStudio_Android_OneSafe_PullRequest`).

## Open

### `ItemDetailsDeleteNavigationTest.item_details_nav_to_delete_test`

- **Seen in**: 53718, 53935, 53981, 54089, 54262, 54434, 54559, 54687, 54696, 56206, 56219 (pull/671 to pull/762, Nov 17 to Dec 4).
- **Attempts**: OS6-24 (`f547ded6c`, Nov 16, `awaitUntil` drains the main looper before each check). Still fails on 56219 (pull/762, Dec 4), whose revision contains that fix.
- **Status**: open, no root cause. It opens an item from a paged list: on its next failure, check whether the [wedged UI dispatcher](#paged-lists-stuck-on-their-placeholders-for-the-rest-of-a-test-jvm-12-test-cluster) is back before looking elsewhere.

### `ItemFormScreenPasswordGeneratorTest.save_generated_password_in_text_field_test`

- **Seen in**: 55325 (pull/737), 56600 (pull/776), 56774 (develop, Dec 8).
- **Attempts**: none.

### `ItemEditionNavigationTest` reorder tests

- **Tests**: `item_edition_to_item_reorder_screen_without_changes_test`, `reorder_fields_kind_test`.
- **Seen in**: 53547, 53711, 53867, 53958, 54079, 54305, 54507 (Nov 15 to Nov 23).
- **Attempts**: OS6-26 (`8a091d19c`, Nov 22, waits for the item's field before editing). 54507 (pull/727, Nov 23) does not contain it. No failure seen after it so far: move to *Fixed* if none shows by early January.
- **Notes**: [[android-tests]] also lists it as rare, on debug under heavy load, only in the full shared JVM.

### Single sightings (watch)

Move one to its own entry on its second failure.

| Test | Builds |
|---|---|
| `CreateSafeFromAppNavigationTest.new_safe_from_app_navigation_test` | 54882 (develop, Nov 26) |
| `ItemDetailActionNavigationTest.display_action_not_deleted` | 56948 (pull/780) |
| `ItemDetailsDeletedNavigationTest.item_details_deleted_nav_back_to_bin_on_remove` | 56219 (pull/762) |
| `ItemDetailsDuplicateNavigationTest.item_details_nav_to_duplicate_test` | 53623 (pull/666) |
| `VerifyPasswordNavigationTest.wrong_password_navigate_back_from_top_bar_test` | 53608 (pull/666) |
| `ImeContactScreenTest` (`test_full_select_contact_screen`, `test_empty_select_contact_screen`) | 53542 (pull/662), 54065 (pull/716) |

## Fixed

### Paged lists stuck on their placeholders for the rest of a test JVM (12-test cluster)

- **Tests**: `ItemDetailsCorruptedNavigationTest` (5), `ItemDetailsRestoreNavigationTest` (5), `ItemDetailsFieldFullScreenNavigationTest.item_detail_to_field_full_screen_test`, `SearchNavigationTest.open_navigate_back_from_item_after_search`. Build 53700 also had `BinNavigationTest.bin_nav_item_details` and `FavoriteNavigationTest.home_to_favorite_to_item_details_test`: any test that waits on a paged list.
- **Symptom**: `ComposeTimeoutException ... contains 'test item' | 'Indecipherable' ... still not satisfied after 10000 ms` in `HomePage.openItem` / `openCorruptedItem`, with a suppressed `Main looper has queued unexecuted runnables`. The compose tree shows home with "My items" on one `OSShimmerSafeItem` forever. All tests of one Gradle fork that come after a given point fail together; each passes alone.
- **Seen in**: 53700 (pull/495, Nov 17), 56508 (pull/773, seed -28969), 56603 (pull/776, seed -6711), 56957 (pull/755, seed 28407), 57140 (develop, seed -24945). Reproduced locally every time with `./gradlew :app:testStoreProdReleaseUnitTest -Pstudio.lunabee.testBuildType=release` and seed -24945.
- **Root cause**: paging-compose's `LazyPagingItems` collects on `AndroidUiDispatcher.Main`, one instance per test JVM. That dispatcher posts one handler message, sets `scheduledTrampolineDispatch`, and queues every later task behind that message. Robolectric clears the main looper queue between tests. A non-UI Robolectric test never idles the main looper, so when a coroutine leaked by an earlier UI test dispatches on it during that test, the message is dropped at the reset. The flag stays set, nothing is posted again, and every later `LazyPagingItems` of the fork keeps its initial `refresh = Loading`. Seen locally at the end of `SearchItemUseCaseTest.search_match_item_test`, the test right before the cluster in CI build 56603 too. Gradle deals test classes to 5 forks, so whether such a test runs after a UI test, and before the paged-list tests, in the same fork changes with the class set and the timings.
- **How it was found**: in the failing test, Room, the pager, a paging load collected off the UI (`PagingDataPresenter` on `Dispatchers.Default`) and the item mapper all worked; every thread was idle; reflection on `AndroidUiDispatcher.Main` showed `scheduledTrampolineDispatch=true` with 16 queued tasks.
- **Ruled out**: seed (layout and extra safes differ between failing builds), `OSTestConfig.clock` (reset in `OSHiltTest.injectAndInit`), Robolectric's paused clock (it advances during waits), the EmojiCompat executor change (#769, the cluster predates it).
- **Fix**: `DrainMainLooperRule` (`:common-test-robolectric`), applied by `OSHiltUnitTest` and `OSComposeUnitTest`, idles the main looper when a test finishes, before Robolectric clears it. Regression test: `DrainMainLooperRuleTest` (`:app`), which fails without the rule. The full `:app` suite passes with seeds -24945 and -28969.
- **If it comes back**: a test JVM whose paged lists stay on placeholders after this fix means a task reached `AndroidUiDispatcher.Main` after the rule ran (Robolectric's own teardown). Check `scheduledTrampolineDispatch` through reflection in the failing test, as above.

### Keystore removed under a coroutine left running by the previous test

- **Tests**: `SetupAutoDestructionNavigationTest.display_warning_auto_backup_test` both times; any Robolectric Hilt test can be the one that reports it.
- **Symptom**: `KeyStoreException: AndroidKeyStore not found` thrown by `AndroidWorkerCryptoRepository.encrypt` from `EncryptPasswordAutoDestructionUseCase` in `LoginFromPasswordDelegateImpl.loginFromPassword`. Reported by the failing test's `OSHiltTest.injectAndInit` `runTest`, as `UncaughtExceptionsBeforeTest` (57486) or as the exception itself with a suppressed `Main looper has queued unexecuted runnables` (56515). The stdout shows the test starting and ending at once.
- **Seen in**: 56515 (develop, Dec 6, seed -13749), 57486 (pull/792, Dec 14, seed 5725, `bare-macstudio-0`).
- **Root cause**: `OSActivityUnitTest` installed `FakeAndroidKeyStoreProvider` in its `@Before` and removed it in its `@After`. A test that logs in through the login screen launches the auto-destruction password encryption on the crypto dispatcher (`Dispatchers.Default`, a real thread). When the test ends first, the encryption runs with no `AndroidKeyStore`. `KeyStoreException` is not an `OSError`, so `OSError.runCatching` rethrows it, and the coroutine fails as uncaught. kotlinx-coroutines-test reports it in the next `runTest`. The window was wide: `OSHiltTest.injectAndInit` (signup and login, PBKDF2) runs before the subclass `@Before` that reinstalled the provider.
- **Fix**: `FakeAndroidKeyStoreProvider` is never removed, only emptied by `FakeAndroidKeyStoreRule`, which `OSHiltUnitTest` applies before every `@Before`, so every Robolectric Hilt test gets the keystore. Regression test: `FakeAndroidKeyStoreRuleTest` (`:app`). #795.
- **If it comes back**: the same stack with this fix means a provider from another Robolectric sandbox was being replaced (`reset` removes and re-adds it) right when the leaked encryption ran. Check for a `@Config(sdk = …)` class in the fork.
- **Product note**: a `KeyStoreException` on a device would escape the same way and crash the app at login. Not fixed here: mapping it to an `OSCryptoError` in `AndroidKeyStoreEngine` would make `retrieveOrGenerateSecretKey` generate a new key over an existing one.

| Test | Root cause | Fix |
|---|---|---|
| `MigrationFromV13ToV14Test.run_migrationFromV13ToV14_test` | Two contacts could draw the same id from `testUUIDs` (seed 10746): `UNIQUE` constraint | OS6-96 `47afbbe41` |
| `AndroidMainCryptoRepositoryTest.isCryptoDataInMemory_test` | `isCryptoDataInMemory(timeout)` armed the timeout before reading the key state; a stalled crypto dispatcher reported loaded keys as missing | OS6-90 `be08e076c` |
| Robolectric navigation waits (several tests) | Compose `waitUntil` does not run what other threads post to the Robolectric main looper | OS6-24 `f547ded6c` (see open entry above for a test it did not cure) |
| `AutoBackupSettingsScreenTest.show_access_cloud_test` | "No compose hierarchies found" | #511 `655267d8b` |
| `BubbleScreenNavigationTest.navigate_to_bubbles_no_contact_land_on_contact_page` | Product bug: `BubblesHomeScreen` kept the selected tab | #511 `655267d8b`. Seen again in 53834 and 53935 (Nov 18-19): reopen if it fails once more |
| `AutoFillActivityTest.launch_test` | Instrumented wait timeout | #511 `655267d8b` |
| `OSTestConfig.cameraSystem` = `InApp` | Compose test timeout with the in-app camera | Pinned to `CameraSystem.External` (`FIXME <flaky>` in `OSTestConfig`): not root-caused |
