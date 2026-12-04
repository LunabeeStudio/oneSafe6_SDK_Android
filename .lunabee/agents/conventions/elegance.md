# Kotlin — Elegance (idiomatic Kotlin)

> Convention module · lens: **elegance**. The "real Kotlin, not Java written in Kotlin" gate.

## Code speaks for itself

Names and structure carry meaning. Need a comment to explain *what* the code does? Rename or restructure instead.

## Idiomatic Kotlin

- **`val` over `var`.** Read-only collection types in APIs; mutable only local or private.
- **`data class` for models**, `@JvmInline value class` for wrapped primitives that must not mix up.
- **Closed state as `sealed`**, not boolean soup or magic strings. `when` on a sealed type is exhaustive — no `else` hiding new cases.
- **Null-safety over sentinels.** No `-1` / `""` meaning "absent". No `!!` unless the invariant is obvious; else `requireNotNull` / `checkNotNull` with a message.
- **Collection transforms** (`map`, `mapNotNull`, `associateBy`, `firstOrNull`, `fold`) over index loops and mutable accumulators.
- **Early return** (`?: return`, `require`, `check`) to flatten the happy path.
- **Default + named arguments** over overload chains and builders.
- **Scope functions sparingly** — no nesting, no `it` shadowing.
- **Advanced features** (DSL, delegation, `inline`/`reified`, operators) only when they cut real complexity.

## Concurrency

- `suspend` for one-shot, `Flow` for streams, `StateFlow` for observable state.
- Lifecycle-bound scopes only. Never `GlobalScope`; `runBlocking` only in tests.
- **Inject dispatchers** with the repo qualifiers (`@DefaultDispatcher`, `@FileDispatcher`, `@RemoteDispatcher`, `@CryptoDispatcher`). Crypto work goes on the crypto dispatcher (lint `EnforceCryptoDispatcherDetector`).
- Switch dispatchers inside the function doing blocking work, not at each call site.
- Never swallow `CancellationException`.
- No RxJava / `LiveData` / callbacks in new code.
