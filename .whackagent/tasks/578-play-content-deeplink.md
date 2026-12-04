---
issue: 578
phase: validated
wiki:
note: Found on Play Console → Deep links, app version 744 (6.4.10-nightly).
created: 2026-10-08
---

## Context / Decisions

Play Console → Deep links reports `content://` on `studio.lunabee.onesafe.MainActivity` as **Deep link not working — BROWSABLE category attribute failed**.

The flagged filter in `oneSafe6_Android/app/src/main/AndroidManifest.xml` is the open-file filter (`VIEW` + `DEFAULT`, `mimeType="*/*"`, schemes `content` + `file`). It lets file managers open `.os6lsc` archives / files with oneSafe (`MainActivity.handleIntent` → import or `handleFile`). It is not a web deep link. Play treats every `VIEW` filter that declares a `<data android:scheme>` as a deep link and expects `BROWSABLE`.

- **No `BROWSABLE`** (autopilot assumption). Adding it lets web pages fire this filter through browser `intent:` URIs: import flow driven from the web, `file://` URIs plus the `DeleteOnImportExtraKey` extra. Too much attack surface for a safe app, only to silence a report.
- **Fix = drop both explicit `<data android:scheme>` lines, keep `mimeType="*/*"`** (autopilot assumption). Per `IntentFilter.matchData`, a filter with a MIME type and no scheme matches `content:` and `file:` URIs by default, so file-open matching stays the same. Without a declared scheme Play no longer lists the filter as a deep link.
- Side effect: the filter also matches a `VIEW` intent with a type and no data. `MainActivity` already ignores a null `intent.data`. Accepted.
- `https` Bubbles App Link (already `BROWSABLE`) and `ui://florisboard` (FlorisAppActivity, already deep linked) stay unchanged.
- Android only. iOS has no equivalent manifest.

Feedback round 1 — Play Console "Custom schemes" also flags:
- `content://com.lunabee.onesafe.migrationprovider/migration` on MainActivity (2 issues). This is the oneSafe 5 → 6 migration filter (custom `${applicationId}.MIGRATION` action). Fix the same way: drop `scheme`/`host`/`path`, keep action + `DEFAULT` + `mimeType="*/*"`. The filter still matches the `content:` URI oneSafe 5 sends. `MigrationManager.isAllowedMigrationIntent` checks the action and the caller package signature, so the host/path in the filter never was a security check (autopilot assumption).
- `content://` on `dev.patrickgold.florisboard.app.FlorisAppActivity`. This is FlorisBoard's library "Import Extension" `VIEW` filter (`content` scheme, `application/vnd.florisboard.extension+zip` + `application/octet-stream`). oneSafe does not offer keyboard extension import from file managers. The filter also competes with oneSafe for `application/octet-stream` files (chooser shows "Import Extension"). Remove it via a `tools:node="remove"` override in `ime/android` manifest (autopilot assumption). The library's `SEND` "Import Extension" filter is not a deep link and is out of scope.

## Acceptance criteria

- [x] The `MainActivity` open-file `VIEW` filter declares no `android:scheme` and no `BROWSABLE` category; `mimeType="*/*"` kept.
- [x] Merged manifest of `:app:assembleDevBetaDebug` still resolves `MainActivity` for a `VIEW` intent with a `content://` URI and a MIME type (`adb shell cmd package query-activities` or `am start` on device).
- [x] Opening a file through `VIEW` (`content://` URI from a FileProvider/file manager) still reaches oneSafe on device.
- [x] The MainActivity `MIGRATION` filter declares no `scheme`/`host`/`path`; action, `DEFAULT` and `mimeType="*/*"` kept. A `${applicationId}.MIGRATION` intent with a `content://com.lunabee.onesafe.migrationprovider/migration/migration` URI still resolves to MainActivity.
- [x] The merged manifest has no FlorisAppActivity `VIEW` filter with `content` scheme. The `ui://florisboard` `BROWSABLE` filter and the `SEND` filters stay.
- [x] A `VIEW` `content://` `application/octet-stream` intent resolves to oneSafe MainActivity only (no "Import Extension" match).
- [ ] Play Console Deep links no longer lists `content://`, `file://` or the migration URI on the next uploaded build (user check — agent cannot see Play Console).

## Implementation

- `oneSafe6_Android/app/src/main/AndroidManifest.xml`:
  - MainActivity open-file `VIEW` filter: dropped `<data android:scheme="content|file">` and kept `mimeType="*/*"`.
  - `MIGRATION` filter: dropped `scheme`/`host`/`path` and kept `mimeType="*/*"`.
  - One why-comment above both filters.
- `oneSafe6_Android/ime/android/src/main/AndroidManifest.xml`:
  - FlorisAppActivity override gains `<intent-filter tools:node="remove">`, mirroring the library's content-scheme "Import Extension" `VIEW` filter.
  - Also `android:exported="true"` (the library value). The merger requires it once the activity carries an intent-filter override.
- Build `:app:assembleDevBetaDebug` ✅ · detekt ✅. `allTests` not run: the change is manifest-only, with no code under test.

## Review

### validation (autopilot) — 2026-10-08
- LENSES: style ✓ · elegance ✓ · structure ✓ · correctness ✓
- Round 1, 3 minor style findings, all on XML comments:
  - The comment pointed back to the MIGRATION filter.
  - Ragged 133-char line.
  - Unclear "it" in the ime comment, and the Play Console reason was missing.
- Autofix (inline by main thread): one comment above both MainActivity filters, rewrapped to ≤110 chars; the ime comment reworded. Re-verified: clean.

## Verification

Round 0 + feedback round 1, emulator-5554 (API 36), devBetaDebug:
- ✅ Merged manifest: open-file `VIEW` = `VIEW` + `DEFAULT` + `mimeType */*`; `MIGRATION` = action + `DEFAULT` + `mimeType */*`; 0 `scheme="content"` left; https Bubbles App Link intact.
- ✅ `query-activities` `VIEW` `content://…/x.os6lsc` and `file:///sdcard/Download/x.os6lsc` (`application/octet-stream`) → oneSafe MainActivity, no FlorisAppActivity.
- ✅ `am start -a VIEW -d content://media/external/downloads/23 -t application/octet-stream -p studio.lunabee.onesafe.dev` → MainActivity directly. Before round 1 it opened ResolverActivity because Floris "Import Extension" also matched.
- ✅ `query-activities -a studio.lunabee.onesafe.dev.MIGRATION -d content://com.lunabee.onesafe.migrationprovider/migration/migration` → MainActivity.
- ✅ `VIEW` `ui://florisboard/` → FlorisAppActivity (untouched).
- ✅ https query for plain URL → 0 oneSafe matches (no `BROWSABLE` added).
- ⏳ Play Console deep links report: user check on next uploaded build.
- Not run: real oneSafe 5 → 6 migration (needs oneSafe 5 installed).

## Feedback

### Round 1 — 2026-10-08
- Asked: "check all deeplinks" + Play Console Custom schemes list (`content://`, `file://`, `content://com.lunabee.onesafe.migrationprovider/migration` on MainActivity; `content://` + `ui://florisboard/` on FlorisAppActivity).
- Triage:
  - `content://` / `file://` MainActivity: defect, already fixed.
  - Migration filter: adjustment.
  - FlorisAppActivity `content://`: adjustment.
  - `ui://florisboard`: already deep linked, untouched.
- Changed: MIGRATION filter scheme-less; Floris "Import Extension" `VIEW` filter removed via manifest override; criteria updated.
- Review: clean after 1 autofix round (comments). Verify: green on emulator.
