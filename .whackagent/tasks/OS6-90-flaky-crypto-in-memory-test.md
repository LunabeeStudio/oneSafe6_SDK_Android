---
issue: OS6-90
phase: validated
type: bug
wiki:
note: Unattended run (autopilot + fixing-flaky-tests, 2026-11-20). Card created by the run, from TeamCity build 54219.
created: 2026-11-20
---

## Context / Decisions

Nightly `Pull Request` build 54219 (#3732, `develop`, agent `bare-macstudio-0`) failed on one test:
`AndroidMainCryptoRepositoryTest.isCryptoDataInMemory_test`, line 311,
`assertTrue(repository.isCryptoDataInMemory(10.milliseconds))` → `AssertionError: Expected value to be true.`
The keys were loaded: the `Duration.ZERO` check on the line before passed.

History: 2 failures in the last 300 runs of this test. The other one (build 53181) was a missing Hilt generated
file, not this assertion. The code has not changed since #397; build 54219 only brought the logback bump (#723).

Cause: `AndroidMainCryptoRepository.isCryptoDataInMemory(timeout)` arms `timeout(timeout)` before the combined key
flow has emitted. The emission takes several tasks on the crypto dispatcher (`Dispatchers.Default.limitedParallelism(1)`).
When that single worker stalls longer than the timeout (GC pause, descheduled thread on a loaded agent), the timer's
resume is queued ahead of the remaining emission tasks and the call returns `false` with the keys loaded.

Decisions:
- Fix in product code, not in the test: return `true` at once when the keys are already loaded, and only arm the
  timeout when they are not. Same result in the app, no wall-clock race for loaded keys. (autopilot assumption)
- Add a regression test that stalls the crypto dispatcher on every task (15 ms, more than the 10 ms timeout).
  Existing tests are left unchanged. (autopilot assumption)
- Out of scope: the `isCryptoDataInMemory(1.seconds)` check in the same test still races a 100 ms load in real time.
  It has a 900 ms margin and has not failed in the last 300 runs. (autopilot assumption)

## Acceptance criteria

- [x] The failure is reproduced locally before the fix, with its cause named in `## Implementation`.
- [x] `isCryptoDataInMemory(timeout)` returns `true` whenever the keys are loaded, whatever the timeout and however slow the crypto dispatcher.
- [x] A regression test fails without the fix and passes with it.
- [x] No test removed, `@Ignore`d or weakened.
- [x] `:crypto-android` unit tests (Jce and Tink) and `./gradlew detekt` green.
- [ ] On TeamCity, the PR build is green 5 runs in a row. (gauntlet runs after the PR opens)

## Implementation

Reproduction (temporary probes, reverted):

| Probe | Misses of `isCryptoDataInMemory(10.milliseconds)` with keys loaded |
|---|---|
| idle, 2000 calls | 0/2000 |
| 42 `yes` CPU burners (14 cores), 2000 calls, ×2 | 0/2000, 0/2000 |
| `Dispatchers.Default` busy (28 coroutines, 20 ms spins), 200 calls | 0/200 |
| crypto dispatcher stalls 15 ms on 1 task in 4, 200 calls, before fix | **148/200** |
| same, after fix | 0/200 |

Load alone does not reproduce it: the crypto dispatcher queue is FIFO, so the timer cannot pass emission tasks
already queued. A stall of the worker during the emission is what lets the timer win.

Fix: `AndroidMainCryptoRepository.isCryptoDataInMemory`, finite positive timeout branch:
`isCryptoDataInMemoryFlow().first() || withTimeoutOrNull(timeout) { isCryptoDataInMemoryFlow().first { it } } ?: false`.
`withTimeoutOrNull` replaces `Flow.timeout` + `catch (TimeoutCancellationException)`: it only swallows its own timeout,
so an outer cancellation now propagates, and the `FlowPreview` opt-in goes.

Regression test: `AndroidMainCryptoRepositoryTest.isCryptoDataInMemory_stalled_dispatcher_test`, a repository on a
dispatcher that sleeps 15 ms before each task. Without the fix: red 3/3, same `AssertionError` as CI. With it: green.

## Verification

| Check | Result |
|---|---|
| `isCryptoDataInMemory_stalled_dispatcher_test` without the fix | red 4/4, `AssertionError: Expected value to be true.` |
| `isCryptoDataInMemory*` tests with the fix, `--rerun` | green 5/5 (×2 rounds) |
| `:crypto-android:testJceDebugUnitTest :crypto-android:testTinkDebugUnitTest` | green |
| `./gradlew detekt` | green |
| Runtime check | n/a: repository logic with no UI change, the tests are the proof |

## Review

### validation (autopilot), 2026-11-20

Lenses: style ✓ · elegance ✓ · structure ✓ · correctness ✓ · concurrency ✓ (focused verifier).
Autofix, 2 rounds: `withTimeoutOrNull` instead of `Flow.timeout` + `catch`; test `createRepository(dispatcher)` factory
instead of a copied constructor call, placed with the private helpers; Given / When / Then blank lines.
Verdict: clean.
