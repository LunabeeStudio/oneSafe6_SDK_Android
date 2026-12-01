---
issue: 576
phase: validated
wiki:
note: Starts from branch feature/generic_core_lint (commit c177d8b29) — cherry-pick it first, delete that branch once this lands.
created: 2026-10-07
---

## Context / Decisions

Source: issue #576 — branch `feature/generic_core_lint` replaces the 7 hand-written rule objects of `:app:core-ui:checks` (`OSTextRule`, `OSTextFieldRule`, `OSDialogRule`, `OSSwitchRule`, `OSInputChipRule`, `OSModalBottomSheetRule`, `OSEdgeToEdgeRule` + `OSCodeDetector`) with one generic `CoreUiDetector` driven by `src/main/resources/core_rules.txt` (`lib.package.Method -> core.package.Method`, one mapping per line).

- **Starting point**: branch `wa/576-generic-core-ui-lint` forked from `develop`; first commit = cherry-pick of `c177d8b29` (keeps original authorship). `feature/generic_core_lint` deleted after landing.
- **Edge-to-edge mapping kept** (`androidx.activity.enableEdgeToEdge -> studio.lunabee.onesafe.utils.oSDefaultEnableEdgeToEdge`). On develop `OSEdgeToEdgeRule` never fired (compared package to `"androidx.activity.enableEdgeToEdge"`, real package is `androidx.activity`); the generic detector makes it fire. The 3 existing calls legitimately need custom bar styles → `@SuppressLint("NonCoreUiComposable")` on the `enableEdgeToEdge(...)` call expression itself (feedback round 1): `core-ui/.../utils/ComponentActivityExt.kt` (`oSDefaultEnableEdgeToEdge` itself), `app/.../feature/camera/CameraActivity.kt`, `app/.../feature/fileviewer/mediaplayer/MediaPlayerScreen.kt`.
- **One issue id**: a single `Issue` instance, id `NonCoreUiComposable`, registered once in `OSIssueRegistry` and passed to every `context.report` (no freshly built `Issue` per call). Per-call message names both sides, e.g. `Use OSText (studio.lunabee.onesafe.atom.text) instead of androidx.compose.material3.Text`. Generic brief description / explanation. `NonCoreExtension` id dropped (referenced nowhere). Existing `@SuppressLint("NonCoreUiComposable")` in `HelpDebugDrawer.kt` / `DebugDrawer.kt` keep working.
- **Quick-fix**: uniform rename + import — `.replace().text(libMethod).with(coreMethod).imports("<corePackage>.<coreMethod>").reformat(true)`, name `Replace by \`<coreMethod>\`` / shared name `Replace all by \`<coreMethod>\``. Replaces develop's FQN + `shortenNames()` because an FQN-qualified extension call (`studio.lunabee.onesafe.utils.oSDefaultEnableEdgeToEdge()`) is invalid Kotlin. Arguments left untouched (same as develop — fix is a starting point).
- **Parser**: pure `parseCoreRules(text: String): List<CoreReplaceData>`. Lines trimmed; blank lines and `#` comments skipped; malformed line (no `->` or several, empty side, side without a `.` package) → `error("core_rules.txt:<line>: malformed mapping '<raw>'")`. Missing resource → error too (no `.orEmpty()` that silently disables every rule).
- **Package matching**: `context.evaluator.getPackage(method)?.qualifiedName` replaces `PsiMethod.getPackageName()` (`ClsFileImpl`-only, never matches source stubs in lint tests); `PsiMethodExt.kt` deleted.
- **Tests** in `:app:core-ui:checks` (`src/test/kotlin/studio/lunabee/onesafe/checks/`), `lint-tests` setup like `crypto-android/checks` (`testImplementation(libs.lint.api)`, `libs.lint.tests`, `libs.kotlin.test`), androidx APIs stubbed with plain `kotlin()` files.
- **Out of scope**: `:app:common-ui:checks` (single `MultiProcessRebirth` rule, specific message — config file is YAGNI). Arg-aware quick-fixes.
- Layout: stays flat in package `studio.lunabee.onesafe.checks` (small module); `rule/` folder removed with the per-rule objects.

## Acceptance criteria

- `:app:core-ui:checks` has no per-rule classes left; adding a rule = one line in `core_rules.txt`.
- `OSIssueRegistry.issues` holds exactly one issue, id `NonCoreUiComposable`, and the detector reports that same instance.
- Lint test: `androidx.compose.material3.Text("a")` → 1 warning `NonCoreUiComposable`, message naming `OSText` and `androidx.compose.material3.Text`; quick-fix output = `OSText("a")` + `import studio.lunabee.onesafe.atom.text.OSText`.
- Lint test: `enableEdgeToEdge()` on a `ComponentActivity` → 1 warning; quick-fix output = `oSDefaultEnableEdgeToEdge()` + `import studio.lunabee.onesafe.utils.oSDefaultEnableEdgeToEdge`, valid Kotlin.
- Lint test: a same-named method from another package (e.g. a local `fun Text(s: String)`) → no warning.
- Lint test: call inside a function annotated `@SuppressLint("NonCoreUiComposable")` → no warning.
- Lint test: call expression annotated `@SuppressLint("NonCoreUiComposable")` → no warning.
- Parser unit tests: blank lines and `#` comments ignored; trailing newline yields no extra mapping; each malformed kind throws with the line number in the message.
- `./gradlew :app:core-ui:checks:test` green.
- Lint on `:app` (dev beta debug variant): `NonCoreUiComposable` findings identical to develop's (no new location, none lost), `lint-baseline.xml` unchanged; the 3 `enableEdgeToEdge` sites silent thanks to their call-level suppression.
- `./gradlew :app:assembleDevBetaDebug`, `./gradlew allTests`, `./gradlew detekt` green.

## Implementation

Base: cherry-pick of `c177d8b29` (original author kept), then on top:

- `CoreRulesParser.kt` (new) — pure `parseCoreRules(text)`: trims, skips blank / `#` lines, malformed line → `error("core_rules.txt:<n>: malformed mapping '<raw>'")`.
- `CoreUiDetector.kt` — single `CoreUiIssue` (id `NonCoreUiComposable`; PascalCase per detekt `PropertyName`) reported for every call; rules loaded lazily, missing resource → `checkNotNull` error; package via `context.evaluator.getPackage(method)`; name match on `node.methodName` (source name — `method.name` is Compose-mangled, e.g. `Text-Nvy7gAk`, for inline-class params); `getApplicableMethodNames()` `.distinct()` (cherry-picked code visited `Text` twice → duplicate incidents); quick-fix = rename + `.imports(<fqn>)`.
- `OSIssueRegistry.kt` — `issues = listOf(CoreUiDetector.CoreUiIssue)`.
- `PsiMethodExt.kt` deleted. `core_rules.txt` — 2-line `#` header on format.
- `build.gradle.kts` — `testImplementation(libs.kotlin.test, libs.lint.api, libs.lint.tests)`.
- Tests: `CoreRulesParserTest.kt` (5), `CoreUiDetectorTest.kt` (5; `allowMissingSdk()`, `Text` fix test skips `TestMode.IMPORT_ALIAS` — rename can't match an aliased call, out of scope).
- `@SuppressLint("NonCoreUiComposable")` on the `enableEdgeToEdge(...)` call in `oSDefaultEnableEdgeToEdge` (`ComponentActivityExt.kt`), `CameraActivity.onCreate`, `MediaViewerScreen` (`MediaPlayerScreen.kt`) — moved from function level in feedback round 1.

Proof (JDK 21): `./gradlew :app:core-ui:checks:test` 10/10 ✅ · `./gradlew :app:assembleDevBetaDebug` ✅ · `./gradlew allTests` ✅ · `./gradlew detekt` ✅.

## Review

### validation — 2026-10-07

Tools: `./gradlew detekt` exit 0. Verifier LENSES: style ✓ · elegance ✓ · structure ✓ · correctness ✓.

Round 1 findings (all fixed by autofix):
- minor [structure] `core_rules.txt` name declared twice (detector + parser) → one `internal const val CoreRulesFile` in `CoreRulesParser.kt`.
- minor [style] `coreReplaceDataList` public → `private`.
- nit [correctness] `isQualified()` accepted `a..Text` / `a.b.Text x` (silently dead rule) → every segment non-empty Java identifier; 2 parser test cases added.
- nit [style] `core_rules.txt` missing trailing newline → added.
- nit [style] registry test `assertEquals` → `assertSame`.

Round 2 findings (fixed): nit [style] `isQualified` split over 3 lines → block body; nit [structure] explanation hard-coded file name → `$CoreRulesFile`.

Round 3: clean.

## Verification

Lint-only change, no app runtime surface — runtime proof = `:app` lint run diffed against develop's report.

- ✅ `./gradlew :app:lintDevBetaDebug`: 193 warnings (1 filtered by baseline), same as develop.
- ✅ `NonCoreUiComposable` incidents: develop 9 / branch 9, identical locations (none new, none lost). First branch run lost 4 (mangled names) → fixed via `node.methodName`.
- ✅ 0 `NonCoreExtension`; the 3 `enableEdgeToEdge` sites visited and silenced by suppression.
- ✅ `oneSafe6_Android/app/lint-baseline.xml` unchanged.
- ✅ Lint tests: `Text("a")` → 1 warning + fix `OSText("a")` + import; `enableEdgeToEdge()` → 1 warning + fix `oSDefaultEnableEdgeToEdge()` + import; foreign-package `Text` silent; `@SuppressLint` silent; registry = 1 issue.

Round 1 (2026-10-07): ✅ `:app:lintDevBetaDebug` 193 warnings, `NonCoreUiComposable` 9/9 identical vs develop, 3 sites silent with call-level suppression, baseline unchanged · ✅ `:app:core-ui:checks:test` 11/11 (new expression-level suppress test) · ✅ `detekt` · ✅ `:app:assembleDevBetaDebug`.

Validation (2026-10-07, after autofix): ✅ `:app:core-ui:checks:test` 11/11 · ✅ `detekt` · ✅ `:app:lintDevBetaDebug` `NonCoreUiComposable` 9/9 vs develop (after round-1 parser change; round 2 = equivalent rewrite).

## Feedback

### Round 1 — 2026-10-07

- **Asked**: "Could we move @SuppressLint("NonCoreUiComposable") to the enableEdgeToEdge line instead of enclosing fun"
- **Triage**: adjustment (narrower suppression scope). Route: implementer (3 files + proof that lint honors expression-level suppression).
- **Changed**: annotation moved from function level onto the `enableEdgeToEdge(...)` call expression in `ComponentActivityExt.kt`, `CameraActivity.kt`, `MediaPlayerScreen.kt`; new `CoreUiDetectorTest` case for expression-level `@SuppressLint`. Criteria updated.
- **Review**: deferred to /wa-validate.
- **Verify**: ✅ lint diff unchanged vs develop, 11/11 checks tests, detekt, assemble green.
- **Rule captured**: none.
