# Kotlin — Compose

> Convention module · lens: **style**. Screen pattern (MVVM route vs LBPresenter): `architecture.md` → *Screens*. Design-system invariants enforced by the `:app:core-ui:checks` lint.

## Stateless screen

`FooScreen` takes plain state + lambdas (or the single presenter `uiState`), never a ViewModel. It stays previewable and testable on its own.

## Parameters

Required params, then `modifier: Modifier = Modifier` as first optional, then other optionals, then a trailing `content` lambda. `modifier` goes on the root element only. Params stable: `@Stable` / `@Immutable` data, no `MutableState`, no mutable collections. Events named `onX`.

## State and effects

- UI element state in `remember`; what must survive config change in `rememberSaveable`.
- No business logic, I/O or repository access in composables.
- `LaunchedEffect(key)` keyed on what it reads; `LaunchedEffect(Unit)` only for true run-once. Navigation and activity launches never fire during composition.

## Design system

- Components from `:app:core-ui` (`OSText`, `OS*` atoms/molecules) before writing new ones.
- Theme `OSTheme`; spacing and sizes from `OSDimens` (`OSDimens.SystemSpacing.*`). No raw `Color(0x…)` or magic `dp`.
- Text through `LbcTextSpec.StringResource` / `PluralsResource`; `Raw` only in dev UI.

## Test tags

Every interactive or asserted element carries `Modifier.testTag(...)` from `UiConstants.TestTag` (`Screen`, `Item`, `BottomSheet`, …) in `:app:core-ui`. Add the constant there, never an inline string. The implementer drives the emulator by these tags. Missing tag on an interactive element = finding. `contentDescription` on informative icons, `null` on decorative ones.

## Previews

Every screen ships one `@OsDefaultPreview` per UI state, wrapped in `OSPreviewBackgroundTheme` / `OSPreviewOnSurfaceTheme`, fed with fake state.
