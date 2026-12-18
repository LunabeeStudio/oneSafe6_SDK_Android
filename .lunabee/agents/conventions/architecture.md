# Kotlin — Architecture

> Convention module · lens: **structure**. Module map, layers, DI wiring and KMP source-set rules are in `CLAUDE.md`, `oneSafe6_Android/CLAUDE.md` and `oneSafe6_KMP/CLAUDE.md` — read them, never re-derive. This file holds the review rules on top.

## Principles

- **YAGNI** — build what the task needs now. No param, interface or config with one caller and no near-term second use.
- **SOLID** — one reason to change per class; extend with new implementations, not a growing `when`; implementations honor their contract; small focused interfaces; depend on abstractions at layer boundaries.
- **DRY** — no copy-paste, no re-implementation of something the codebase already has (search `:oneSafe6_KMP:domain` use cases and `:app:common-ui` / `:app:core-ui` first).
- **Composition over inheritance** — no `open` domain hierarchies; dependencies are constructor params.
- **Constructor injection** — Hilt on Android, `@Inject` from `:oneSafe6_KMP:common` in KMP. Never a second DI, never a service locator in business code.
- **Testability** — a unit that can't be built in a test from its constructor is a design finding.

## Layers (as the repo does them)

`ui → use case → repository → data source`, dependencies pointing inward only.

- **Use case** — `FooUseCase` class, `@Inject constructor`, one `operator fun invoke`, returns `LBResult<T>` / `LBFlowResult<T>` for failures the caller handles. Domain use cases live in `:oneSafe6_KMP:domain` (or the feature's `*-domain` module); feature-local ones in the feature module's `usecase/`.
- **Repository** — interface in the domain module, `FooRepositoryImpl` in the repository module, bound in `:dependency-injection`. Returns domain models, never Room entities or DTOs.
- **Errors** — the `OSError` sealed hierarchy (`oneSafe6_KMP/CLAUDE.md` → *error/*). Never `catch (e: Exception)` and return `null`.

## Screens

Group by feature: `feature/<name>/` holds its `FooDestination.kt`, `FooNavigation.kt`, `FooScreen.kt`, `FooUiState.kt` and the state holder, with sub-packages per sub-feature. No global `viewmodels/` or `repositories/` packages.

Two patterns coexist during the LBPresenter migration (PR #523):

- **MVVM (develop today)** — `@HiltViewModel FooViewModel` exposing `StateFlow<FooUiState>`; `FooRoute` in `FooScreen.kt` collects it with `hiltViewModel()`, wires the `FooNavigation` callbacks, then calls the stateless `FooScreen`.
- **LBPresenter (after #523)** — `FooAction` / `FooUiState` / `FooReducer` (`@GenerateReducerFactory`) / `FooPresenter` / `FooNavScope`; `FooDestination` calls `PresentScreen`. Migration recipe: skill `migrate-screen-to-presenter-os6`.

Rule: follow the pattern of the module you touch; never mix both in one screen. UDF either way: UI renders state and sends events; state changes only in the ViewModel / reducer.

## Review checklist

- YAGNI / DRY / single responsibility respected.
- Layer boundary crossed (UI reaching a data source, entity leaking out of the repository) = finding.
- Feature module depending on another feature module = finding.
- Missing `missingDimensionStrategy` or KMP target misuse = see the platform `CLAUDE.md` pitfalls.
