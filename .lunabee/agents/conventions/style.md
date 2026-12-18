# Kotlin — Coding style

> Convention module · lens: **style**. The implementer obeys it too. Formatting is owned by detekt + its ktlint rule set (`./gradlew detekt`): this file holds only what the tools don't check. Project rules (license, KDoc scope, comments, strings): `onesafe.md`.

## Files

One top-level `class` / `interface` / `object` per file, filename = type name. Exceptions: a sealed hierarchy with its subtypes; small private helpers used only by the main type; a screen file holding its `@Composable` route + screen + previews (`SettingsScreen.kt`). Extension-only files named after what they extend or do (`StringExt.kt`), never `Utils.kt`.

Sources under `src/main/kotlin/studio/lunabee/onesafe/...`, not `java/`.

## Naming

- Classes `UpperCamelCase`; functions, properties, locals `lowerCamelCase`.
- **Constants `UpperCamelCase`** (`const val StartChangePasswordFlowArgs`), the repo convention — never `SCREAMING_SNAKE_CASE`.
- Backing property `_state` + public `state`.
- Suffixes: `FooScreen`, `FooUiState`, `FooViewModel` / `FooPresenter`, `FooDestination`, `FooNavigation`, `FooUseCase`, `FooRepository` + `FooRepositoryImpl`, `FooDataSource`. Design-system composables prefixed `OS` (`OSText`).

## Explicit types

Public and internal API declare return and property types, `const val` included (`const val Home: String = "HomeScreen"`). Locals may infer.

## Member order

Properties and `init` → secondary constructors → methods (public → private, related ones grouped) → nested types → `companion object` last.

## Expression bodies

Single expression → `= ...`. Branching or side effects → block body.
