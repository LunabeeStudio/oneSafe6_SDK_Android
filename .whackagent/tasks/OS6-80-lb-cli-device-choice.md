---
issue: OS6-80
phase: validated
type: feature
created: 2026-11-18
---

## Context / Decisions

Source: user request of 2026-11-18: "Update actions exposed to lb-cli to get interactive choice for 'run android' command so we can choose the target device".

- lb-cli (0.4.0) supports a `choices` command on a param: the panel and the `/lb-cli` skill run it and ask which value to use when it lists 2 or more, then pass it with the param's flag.
- `./os6 devices` already prints one `<serial><TAB><model>` line per ready device, the exact `value<TAB>label` format `choices` expects, in ~0.2 s (lb-cli stops a `choices` command after 10 s).
- Scope extended by the user to every action taking `--device`: `run android`, `stop android`, `actions android`.

## Acceptance criteria

- [x] `run android` asks which device to use when several are connected, listed by `./os6 devices`.
- [x] `stop android` and `actions android` ask the same way.
- [x] `lb-cli validate` accepts the manifest.

## Implementation

- `.lunabee/actions.json`: `"choices": "./os6 devices"` on the `device` param of the three actions.

## Verification

- `lbcli.py validate` → `ok, 6 actions`.
- `resolve` on `run android`, `stop android`, `actions android` → `ask: ["device"]`; `resolve run android --device emulator-5554` → `./os6 android --device emulator-5554`.
- `choices device run android` → 7 connected devices, model as label. `./os6 devices` runs in ~0.2 s (lb-cli timeout 10 s).
- No device → empty output, exit 0: lb-cli asks nothing, the CLI's own message applies. adb missing → exit 1: lb-cli leaves the param out.

## Review

### validation

- Tools: `./gradlew detekt` green.
- Verifier: style ✓ · elegance ✓ · structure ✓ · correctness ✓ — `actions.json` clean.
  - 🟡 task file `## Review` still said "No wa-verifier round" (autopilot delivery skipped it) — fixed: this round replaces it.
- Noted, not a finding: `actions android` with 2+ devices now lists on the picked device only, not on all of them; the catalog is the same on every device.
- Verdict: clean. Autofix changed no code.
