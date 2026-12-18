# Compose 1.12.0 re-entrant measure aborts the instrumented test run

Status: ready-for-human

## Summary

Since compose-bom `2026.08.00` (compose-ui **1.12.0**, up from **1.11.4**), instrumented tests
intermittently die with:

```
java.lang.IllegalArgumentException: performMeasureAndLayout called during measure layout
```

When the exception lands on the app's main thread it is uncaught and kills the app process. The
instrumentation run then aborts partway:

```
[Step 12/18] Test run failed to complete. Instrumentation run failed due to Process crashed.
```

Build 45518 ran **626** of **842** tests before dying. Every other build in the window ran all 842.
This is the damaging part: a truncated run reports "2 failures" while ~216 tests silently never
executed, so a green-ish build no longer means the suite passed.

## Evidence

Test-occurrence history over the last 120 runs per test (TeamCity REST):

| Test | Record | Failures |
|---|---|---|
| `UiFieldTest.ui_field_label_test_test` | 118 pass / 2 fail | both on `pull/500`, Aug 25–26 |
| `MultiSafeScreenTest.can_go_to_create_new_safe` | 119 pass / 1 fail | `pull/500` only |
| `ItemDetailActionNavigationTest.action_move` | 119 pass / 1 fail | `pull/500` only |
| `TextUiFieldTest.number_kind_with_non_digit_text_test` | 119 pass / 1 fail | `pull/500` only |

History goes back to 2026-06-10. Zero occurrences before `pull/500`, the branch that carries the
Compose bump. Not a pre-existing flake.

The two observed stacks are the same race seen from either side:

- **Test-thread side** (test fails, run survives) — build 45398:
  `MeasureAndLayoutDelegate.measureAndLayout` ← `AndroidComposeView.measureAndLayoutForTest`
  ← `AndroidComposeUiTestEnvironment` (`ComposeUiTest.android.kt:557`) ← `TestMonotonicFrameClock.performFrame`
- **Main-thread side** (process crash, run aborts) — build 45518:
  `MeasureAndLayoutDelegate.measureOnly` ← `AndroidComposeView.onMeasure` ← `ViewRootImpl.performTraversals`
  ← `Choreographer.doFrame` ← `Looper.loop` ← `ActivityThread.main`

A third symptom belongs to the same family. Build 45533:

```
android.view.ViewRootImpl$CalledFromWrongThreadException:
  Only the original thread that created a view hierarchy can touch its views.
at android.view.ViewRootImpl.checkThread(ViewRootImpl.java:9456)
at android.view.ViewRootImpl.requestLayout(ViewRootImpl.java:1825)
at android.view.ViewRootImpl.notifyInsetsChanged(ViewRootImpl.java:1806)
...
at android.view.ImeInsetsSourceConsumer.hide(ImeInsetsSourceConsumer.java:68)
```

Hiding the IME ran on the test thread and touched the view hierarchy. Different exception, same
underlying problem: with 1.12.0 the v1 test APIs let work that requires the main thread run on the
test thread instead.

`MeasureAndLayoutDelegate` is unchanged between 1.11.4 and 1.12.0 apart from one unrelated
`isAttached` guard, and the test driver (`onPerformTraversals` → `measureAndLayoutForTest`) is
byte-identical. So the guard did not tighten — the re-entrancy is new.

Two `AndroidComposeView` changes in 1.12.0 are the likely cause:

```diff
-val resend = if (sendPointerUpdate) resendMotionEventOnLayout else null
+val resend = if (sendPointerUpdate) resendMotionEventOnLayout else layoutChildViewsIfNeeded
```

```diff
 override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
     trace("AndroidOwner:onMeasure") {
+        if (!root.isAttached) {
+            root.attach(this)
+        }
```

`layoutChildViewsIfNeeded` is new in 1.12.0 and calls `child.layout(...)` on `AndroidViewHolder`
children *during* the measure/layout pass. It no-ops when there are no interop views, which is the
case for these tests — so the lazy `root.attach(this)` inside `onMeasure` is the stronger suspect:
it introduces a main-thread measure pass at a point where the test clock may already be driving
layout.

## Why there is no test-side fix

`MultiSafeScreenTest.can_go_to_create_new_safe` is a handful of `waitUntilExactlyOneExists` calls
and one `performClick` — no interop views, no keyboard, no custom layout. Nothing about the
affected tests is unusual, so the race can hit any of the 842. At a ~1.7% per-test hit rate a fix
also cannot be verified: no realistic number of CI runs separates "fixed" from "got lucky".

The proper fix is upstream, in one of two places:

1. **Compose** — the re-entrancy itself (report drafted below).
2. **`studio.lunabee.compose:lbcandroidtest`** — `LbcComposeTest.invoke` uses the v1
   `runComposeUiTest` / `runAndroidComposeUiTest`. Compose 1.12.0 deprecates both in favour of
   `androidx.compose.ui.test.v2.*`, which swap `UnconfinedTestDispatcher` for
   `StandardTestDispatcher` specifically to stop this class of race. `LbcComposeTest` is external
   to this repo, so the migration has to happen in the library first.

## Decision

Hold `compose-bom` at `2026.06.01` (compose-ui 1.11.4) on PR #500, letting every other bump in that
PR through. This removes the cause outright rather than working around it.

The downgrade lives only in `gradle/libs.versions.toml`; `renovate.json` is deliberately **not**
changed, so nothing stops Renovate proposing `2026.08.00` again. Whoever handles that bump needs
this issue first. If the reprompting becomes noisy, the repo already has the pattern to suppress
it — the `androidx.datastore` `allowedVersions` rule in `renovate.json` — but that was explicitly
left out of scope here.

Earlier position on this PR was to take 1.12.0 and accept the risk; reversed in favour of the
downgrade.

If 1.12.0 is ever taken before the upstream fix lands, watch for builds whose test count is below
842. That is the signature of a truncated run, and it is invisible in the pass/fail status.

## Follow-up

- [ ] File the upstream Compose bug (draft below)
- [ ] Ask Lunabee to migrate `lbcandroidtest`'s `LbcComposeTest` to `androidx.compose.ui.test.v2`
- [ ] Re-evaluate once either lands

## Upstream report draft (issuetracker.google.com — Jetpack Compose)

> **Title:** Compose UI 1.12.0: "performMeasureAndLayout called during measure layout" intermittently crashes the app process during instrumented tests
>
> **Version:** androidx.compose.ui 1.12.0 (compose-bom 2026.08.00). Not reproducible on 1.11.4 (compose-bom 2026.06.01).
>
> After upgrading compose-bom from 2026.06.01 to 2026.08.00, our instrumented Compose UI test suite
> (842 tests, `runComposeUiTest`) intermittently fails with
> `IllegalArgumentException: performMeasureAndLayout called during measure layout`.
> Roughly 1.7% of individual tests hit it; when it surfaces on the main thread it is uncaught and
> kills the app process, aborting the whole instrumentation run.
>
> A third symptom in the same family is `ViewRootImpl$CalledFromWrongThreadException` from
> `ImeInsetsSourceConsumer.hide` -> `notifyInsetsChanged` -> `requestLayout` -> `checkThread`, i.e. IME
> teardown running on the test thread rather than the main thread.
>
> It reproduces on trivial tests — one affected test only calls `waitUntilExactlyOneExists` a few
> times and one `performClick`, with no `AndroidView` interop, no IME, and no custom layout.
>
> Two stacks, apparently the two sides of one race:
>
> (A) test thread: `MeasureAndLayoutDelegate.measureAndLayout` ← `AndroidComposeView.measureAndLayoutForTest`
> ← `AndroidComposeUiTestEnvironment` `onPerformTraversals` ← `TestMonotonicFrameClock.performFrame`
>
> (B) main thread: `MeasureAndLayoutDelegate.measureOnly` ← `AndroidComposeView.onMeasure`
> ← `ViewRootImpl.performTraversals` ← `Choreographer.doFrame`
>
> `MeasureAndLayoutDelegate` and the test-side `onPerformTraversals` driver are effectively
> unchanged between 1.11.4 and 1.12.0, so this looks like new re-entrancy rather than a tightened
> assertion. The `root.attach(this)` newly performed inside `AndroidComposeView.onMeasure` in
> 1.12.0 looks like the most likely trigger, with `layoutChildViewsIfNeeded` (also new, invoked
> during the measure/layout pass) as a second candidate for trees that do contain interop views.
>
> Expected: the test frame clock's `measureAndLayoutForTest()` and the Choreographer traversal
> should not be able to overlap, or the re-entrancy should be tolerated rather than throwing.
