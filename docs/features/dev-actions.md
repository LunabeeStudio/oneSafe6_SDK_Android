# Dev actions deeplink

Ported from PR #530 (`develop_synchro`) without the server parts: no server / sharing actions, no sync-setup deeplink. Driven by `./os6 action` (dev CLI, `tools/cli/`).

## What it does

Every headless debug-drawer operation = one dev-only deeplink, so AI agents (and scripts) drive app without adb taps on drawer. 66 actions (`list` included): safe, items/files, settings, one-time resets, diagnostics, backups, Bubbles, danger.

Out of scope (UI-only, adb taps do it): Config change, Navigate to OnBoarding, Print navigation, Launch oS5, loading spinners, palette. Android only.

## Technical surface

- URI `onesafedev://action/<id>?k=v…` — intent-filter host `action`, only in `app/src/dev/AndroidManifest.xml`.
- Entry point: `DevBootstrapper` (`app/src/main/.../dev/`) hooks `MainActivity.onCreate` / `onNewIntent`; returning true consumes the intent. Empty multibound set in store builds (`DevBootstrapperMultibinds`), dev binds `DevActionBootstrapper` in `DevBootstrapperModule`.
- `:app` `src/dev/.../dev/action/`: framework at root (`DevAction`, `DevActionArgs`, `DevActionResult`, `DevActionEffect`, `DevActionRunner`, `DevActionBootstrapper`, `DevActionModule`, `DevActionPreconditions`, `ListDevAction`), one sub-folder per group (`safe/ item/ setting/ reset/ diagnostic/ backup/ bubbles/ danger/`). Shared dev helpers: `dev/DevDeeplink.kt`, `dev/DevDeeplinkBootstrapper.kt`, `dev/database/` (`DevDao`, `DevDatabaseKeyExporter`), `dev/safe/DevSafeFactory`.
- Add action: class `*DevAction` under group folder with `companion const val Id`, plus `@Binds @IntoMap @StringKey(X.Id)` in `DevActionModule`. Registry checks key == id at startup.
- **Single source of truth**: debug drawer calls `viewModel.runDevAction(id, args)` → same classes. `DebugViewModel` holds display state only. Drawer `item-create-fields` / `item-create-children` block the UI with the loading overlay until done (deeplink path does not).
- `DevActionRunner`: `@Singleton`, app scope, one mutex (runs sequential). Logs `RECEIVED action=<id>` when queued, `START`, output lines (batched ≤1000 chars per logcat entry, else logcat drops lines on big lists), final line.
- Effects: `GoHome`, `OpenImport(uri)`, `OpenBackupProvider` → shared flow, `RootDrawer` collects + navigates (`bypassLifecycleCheck` for cold start). Result also in drawer snackbar.
- Tests: `app/src/testDev/.../dev/action/` (request/args parsing, registry, result formatting, runner batching, `DevSetting`).

## Driving it

```bash
./os6 action list                          # catalog (same as --list)
./os6 action unlock password=a             # every ready device; --device <serial> narrows (repeat or comma)
./os6 action create-safe --device emulator-5554 --timeout 60
```

- Each arg percent-encoded, id `[a-z0-9-]+` and param names `[A-Za-z0-9]+` (else exit 1 before touching a device). One id only. Error messages never repeat the rejected word.
- Intent sent through device shell stdin, never argv: adbd logs argv to logcat, and the URI may carry a password.
- Fires on every device first, then polls `logcat -d -v raw -s DevAction -T <device clock>` (0.5 s, `--timeout` default 30 s). Result = lines after the first `START action=<id>` following this request's `RECEIVED action=<id>`, up to its first `OK` / `FAILED`: a run started before this request, or a later one, never matches (a same-id request queued just before can still be taken). `FAILED action=?` counts as the result only before this request's `RECEIVED`, and is skipped after it.
- Re-sends once after 10 s when no `RECEIVED` was logged and main process is gone (intent raced a dying process).
- Output on stdout, prefixed `<serial>: ` with several devices; progress on stderr. Exit 1 when any device FAILED, timed out or lacks the app.
- Dashboard (`./os6`): `a` opens a picker built from the `list` catalog, runs on the selected device only.
  - Catalog fetched once per device per dashboard session (in memory), dropped when `r` reinstalls on that device. Fetch failure → `os6:` error, no picker.
  - Filter field: id or doc contains text (case-insensitive), catalog order kept. Highlight lands on exact id, else first id match, else first row: a doc match never wins over an id one (`lock` must not land on `delete-safe`, doc "Lock and delete…"). Up/Down move, Enter picks, Escape fires nothing.
  - Action with params → form, one field per param. Empty optional not sent; empty required → `<name> is required`, nothing fired. Param name containing `password` = secret: masked field, value never written to output pane. Catalog has no secret flag: a secret named otherwise needs one added to the catalog format.
- By hand: pipe `am start -a android.intent.action.VIEW -d '<uri>'` to `adb -s <serial> shell` (stdin) and read `adb -s <serial> logcat -s DevAction`.

## Protocol (agents rely on it)

- Logcat tag `DevAction`. Final line `OK action=<id> [k=v …]` or `FAILED action=<id> <reason>`. Data lines printed before it. Malformed URI → `FAILED action=? …`.
- `OK` line values never contain spaces: split the line on spaces to read the `k=v` pairs.
- Action ids match `[a-z0-9-]+`; anything else (percent-decoded control chars included) → `FAILED action=? …`.
- Catalog (`list`): `action=<id> doc=…` + `action=<id> param=<name> required|optional doc=…`, then `OK action=list count=N`. Keep format stable (`./os6` dashboard picker and agents parse it).
- Unknown id / unknown param (even empty `?typo=`) / bad value → FAILED fast; enum errors list accepted values.
- Status lines outside a run (`RECEIVED`, `LOCKED`, `LOCK_FAILED`) are not final lines.

## Notable decisions

- **Unlock first, always**: every safe-scoped action (settings + resets included) fails with `safe locked` / `no safe`. Locked multisafe has no reliable "current safe"; old drawer fallback (first safe id) could hit wrong safe. `unlock?password=` action (default `a`), idempotent. No `safeId=` param.
- **Explicit ids, never on-screen selection**: `itemId`, `fieldId`, `contactId`. Read actions give them: `list-items`, `item-info`, `list-contacts`.
- **No confirm guard** on destructive actions (same as drawer). `setup-benchmark` locks safe before `clearAllTables` (else crash on loaded master key).
- **Secrets**: args never logged (`DevActionRequest.toString` masked). Exceptions: `change-password`, `create-safe` print generated throwaway password (agent needs it). `create-safe` tries every one-letter password but `a` in random order, skipping those another safe uses, then FAILED `no free one-letter password`.
- **Bounded waits under mutex**: `lock delaySeconds=N` schedules on app scope, returns `scheduledInSeconds=N`, logs `LOCKED` later. `local-backup-trigger` waits ≤25 s, FAILED `retrying` when worker backs off.
- `database-encryption` setting: asking for the current enabled state is a no-op (`*WithError` → FAILED `database encryption already enabled|disabled`), checked before the database is closed, as the drawer only offers the other state. Failure still launches `FinishSetupDatabaseActivity` (only way to reopen closed DB); loading overlay deliberately not stopped (unblocked UI hit closed DB → crash).
- `DevItemLookup` checks the safe is unlocked before any read. It maps the `IllegalStateException` Room's generated DAO throws on a missing row of `getSafeItemField` to `unknown field`, other errors propagate: this branch has no nullable `getSafeItemFieldOrNull` / `getSafeItemOrNull` (server-branch repository additions). A field of another safe also reports `unknown field`.
- Same side effects as the screens: `change-password` disables biometric unlock when it was enabled (as `ChangePasswordConfirmationViewModel`); `cloud-backup-restore-last` / `cloud-backup-delete-oldest` refresh the Drive list, never the local cache.
- `reset-osk-onboarding` only clears the onboarding done flag; FAILED `oneSafe K is the selected keyboard` when it is, since Bubbles settings then hides the onboarding card anyway.
- Only production changes: `LocalBackupWorker.getWorkRequest` internal → public (drawer local backup NPE'd, safe id never passed); `MainActivity` dev bootstrapper hook; `GlobalSettingsDataStore` setters store given value (previously always stored `true`, made `reset-osk-tutorial` no-op).

## Known gaps

- Not verified on device: cloud backup success (no Google account on emulators).
