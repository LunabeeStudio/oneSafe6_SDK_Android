# Kotlin — Testing

> Convention module · lens: **style**. Test infrastructure (runners, Hilt test components, Robolectric harness, fixtures, aggregate tasks, multi-process limits) is in `oneSafe6_Android/CLAUDE.md` → *Testing* and `oneSafe6_KMP/CLAUDE.md` → *Tests*. This file holds what to write.

## Stack (match it, never add another)

- JUnit 4 `org.junit.Test` on Android; `kotlin.test` in KMP `commonTest` and for assertions.
- Base classes: `OSHiltUnitTest` (Robolectric + Hilt, `:common-test-robolectric`), `OSHiltTest` (instrumented, `:common-test-android`), `OSMainActivityTest` (`:app` instrumented), `LbcComposeTest` (Lunabee Compose UI).
- MockK for collaborators, the repo norm. Hand-written fakes only when one is reused across tests.
- `kotlinx-coroutines-test` `runTest`; no `Thread.sleep`, no real delays.

## Shape

- `FooTest` for `Foo`, mirrored package under the test source set.
- Names: snake_case ending in `_test` (`show_bottomSheet_test`), the dominant repo style.
- Given / When / Then blocks separated by a blank line; one behavior per test.

## UI and navigation

- Compose tests find nodes by `UiConstants.TestTag` (`compose.md`), never by localized text.
- Screen refactors are gated by instrumented navigation tests green before and after (see the presenter migration).
